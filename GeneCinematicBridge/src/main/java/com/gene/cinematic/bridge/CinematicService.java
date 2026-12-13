package com.gene.cinematic.bridge;

import com.gene.cinematic.bridge.net.Proto;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 场景会话管理：开始 / 事件 / 停止 / 跳过 / 中途加入补发 / 定时校时。
 * 会话按「世界名 + 场景 ID」隔离，DungeonPlus 每个副本实例是一个独立世界，所以多个废弃地实例互不影响。
 *
 * 只在主线程调用（MM 机制如果在异步线程执行，会先切回主线程）。
 */
public final class CinematicService {

    private final GeneCinematicBridge plugin;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    /** 给 Netty 线程用：世界名 -> 需要拦截粒子的区域 {x, y, z, r²}。 */
    private final Map<String, double[][]> filterZones = new ConcurrentHashMap<>();
    private long lastSyncTick;

    public CinematicService(GeneCinematicBridge plugin) {
        this.plugin = plugin;
    }

    private static String key(String world, String scene) {
        return world + "|" + scene;
    }

    public static long now() {
        return Bukkit.getCurrentTick();
    }

    public Collection<Session> sessions() {
        return sessions.values();
    }

    public Session get(String world, String scene) {
        Session s = sessions.get(key(world, scene));
        if (s != null && s.ended(now())) {
            end(s);
            return null;
        }
        return s;
    }

    public List<Session> inWorld(String world) {
        List<Session> list = new ArrayList<>();
        long now = now();
        for (Session s : sessions.values()) {
            if (s.world.equals(world) && !s.ended(now)) list.add(s);
        }
        return list;
    }

    // ------------------------------------------------------------------ 开始

    /**
     * 开始播放。同一世界同一场景已经在播（同一锚点），只给这名玩家补发当前进度，不重新开始。
     *
     * @param forceElapsed 大于等于 0 时强制从这一刻重新开始（/gcine play 用）
     */
    public Session start(Player p, String scene, double[] anchor, Long seed, int forceElapsed) {
        SceneConfig cfg = plugin.scene(scene);
        String world = p.getWorld().getName();
        long now = now();
        Session s = get(world, scene);
        if (s != null && forceElapsed < 0 && s.sameAnchor(anchor)) {
            deliver(s, p, false);
            return s;
        }
        if (s != null) end(s);
        double[] a = anchor != null ? anchor
                : cfg.defaultAnchor != null ? cfg.defaultAnchor
                : new double[]{p.getLocation().getX(), p.getLocation().getY(), p.getLocation().getZ()};
        long sd = seed != null ? seed : ThreadLocalRandom.current().nextLong();
        int el = Math.max(0, forceElapsed);
        s = new Session(world, scene, cfg, a, sd, now - el);
        s.firstPlayer = p.getUniqueId();
        sessions.put(key(world, scene), s);
        rebuildFilter(world);
        plugin.debug("会话开始 " + world + " / " + scene + " 锚点 " + fmt(a) + " 种子 " + sd + " elapsed " + el);
        deliver(s, p, false);
        return s;
    }

    /** 给一名玩家发 PLAY（刚开始）或 SYNC（中途加入 / 重连）。 */
    private void deliver(Session s, Player p, boolean forceSync) {
        if (!plugin.registry().activeFor(p.getUniqueId(), s.scene)) return;
        long now = now();
        Long last = s.delivered.get(p.getUniqueId());
        if (!forceSync && last != null && last == now) return; // 同一刻已经发过
        s.delivered.put(p.getUniqueId(), now);
        int elapsed = s.elapsed(now);
        List<Session.EventRecord> evs = s.liveEvents(now);
        if (!forceSync && elapsed <= 1 && evs.isEmpty() && !s.cfg.eventOnly()) {
            Proto.Out o = new Proto.Out(Proto.S_PLAY).utf(s.scene)
                    .f64(s.anchor[0]).f64(s.anchor[1]).f64(s.anchor[2])
                    .i64(s.seed).varInt(elapsed);
            plugin.send(p, o.bytes());
        } else {
            plugin.send(p, syncFull(s, now, evs));
        }
        // 会话期间已经隐藏的实体，对这名玩家也隐藏
        for (UUID id : s.hiddenEntities) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid() && e.getWorld().getName().equals(s.world)) p.hideEntity(plugin, e);
        }
    }

    private byte[] syncFull(Session s, long now, List<Session.EventRecord> evs) {
        Proto.Out o = new Proto.Out(Proto.S_SYNC).utf(s.scene).varInt(s.elapsed(now)).bool(true)
                .f64(s.anchor[0]).f64(s.anchor[1]).f64(s.anchor[2]).i64(s.seed)
                .bool(s.skipped).varInt(s.skipped ? (int) Math.max(0, s.skipTick - s.startTick) : 0)
                .varInt(evs.size());
        for (Session.EventRecord r : evs) {
            o.utf(r.name()).varInt(r.sceneTick()).varInt(r.params().size());
            for (Map.Entry<String, String> e : r.params().entrySet()) o.utf(e.getKey()).utf(e.getValue());
        }
        return o.bytes();
    }

    // ------------------------------------------------------------------ 事件

    /** 自定义事件：发给这名玩家，并记录在会话里（中途加入时补发）。 */
    public void event(Player p, String scene, String name, Map<String, String> params) {
        SceneConfig cfg = plugin.scene(scene);
        String world = p.getWorld().getName();
        long now = now();
        Session s = get(world, scene);
        if (s == null && cfg.eventOnly()) {
            s = new Session(world, scene, cfg, new double[]{0, 0, 0}, ThreadLocalRandom.current().nextLong(), now);
            s.firstPlayer = p.getUniqueId();
            sessions.put(key(world, scene), s);
            plugin.debug("事件型会话开始 " + world + " / " + scene);
        }
        if (s != null) {
            s.addEvent(name, now, params);
            // 事件型场景的第一次：先让客户端建好场景
            if (cfg.eventOnly() && !s.delivered.containsKey(p.getUniqueId())) {
                deliver(s, p, true);
                return; // SYNC 里已经包含这条事件
            }
        }
        if (!plugin.registry().activeFor(p.getUniqueId(), scene)) return;
        Proto.Out o = new Proto.Out(Proto.S_EVENT).utf(scene).utf(name).varInt(params.size());
        for (Map.Entry<String, String> e : params.entrySet()) o.utf(e.getKey()).utf(e.getValue());
        plugin.send(p, o.bytes());
    }

    // ------------------------------------------------------------------ 停止

    /** 给一名玩家发 STOP，并结束这个世界里的会话。scene 为空 = 全部。 */
    public void stop(Player p, String scene) {
        String world = p.getWorld().getName();
        for (Session s : inWorld(world)) {
            if (scene == null || scene.isEmpty() || s.scene.equals(scene)) {
                s.stopped = true;
                end(s);
            }
        }
        if (plugin.registry().active(p.getUniqueId())) {
            plugin.send(p, new Proto.Out(Proto.S_STOP).utf(scene == null ? "" : scene).bytes());
        }
    }

    private void end(Session s) {
        if (sessions.remove(key(s.world, s.scene), s)) {
            rebuildFilter(s.world);
            plugin.debug("会话结束 " + s.world + " / " + s.scene);
        }
    }

    public void endWorld(String world) {
        for (Session s : new ArrayList<>(sessions.values())) {
            if (s.world.equals(world)) {
                s.stopped = true;
                end(s);
            }
        }
        filterZones.remove(world);
    }

    // ------------------------------------------------------------------ 跳过

    /** 玩家按了跳过（客户端 SKIP_REQUEST）。 */
    public void skipRequest(Player p, String scene) {
        Session s = get(p.getWorld().getName(), scene);
        if (s == null || s.skipped || !s.cfg.skippable) return;
        if (!s.cfg.skipPermission.isEmpty() && !p.hasPermission(s.cfg.skipPermission)) {
            p.sendMessage("§7你还不能跳过这段演出");
            return;
        }
        Player leader = leaderOf(s, p);
        switch (s.cfg.skipMode) {
            case ANY -> {
                performSkip(s, leader);
                return;
            }
            case LEADER -> {
                if (leader != null && leader.getUniqueId().equals(p.getUniqueId())) {
                    performSkip(s, leader);
                } else {
                    s.skipVotes.add(p.getUniqueId());
                    broadcastVotes(s, 0, 1);
                }
                return;
            }
            default -> {
                s.skipVotes.add(p.getUniqueId());
                List<Player> voters = voters(s);
                s.skipVotes.removeIf(id -> voters.stream().noneMatch(v -> v.getUniqueId().equals(id)));
                int agreed = s.skipVotes.size();
                int total = voters.size();
                if (total > 0 && agreed >= total) {
                    performSkip(s, leader);
                } else {
                    broadcastVotes(s, agreed, total);
                }
            }
        }
    }

    /** 能投票的人：副本世界里装了 MOD 的玩家（没装 MOD 的不算票）。 */
    private List<Player> voters(Session s) {
        List<Player> list = new ArrayList<>();
        World w = Bukkit.getWorld(s.world);
        if (w == null) return list;
        for (Player p : w.getPlayers()) {
            if (!plugin.registry().activeFor(p.getUniqueId(), s.scene)) continue;
            if (!s.cfg.skipPermission.isEmpty() && !p.hasPermission(s.cfg.skipPermission)) continue;
            list.add(p);
        }
        return list;
    }

    private void broadcastVotes(Session s, int agreed, int total) {
        byte[] b = new Proto.Out(Proto.S_SKIP_VOTE).utf(s.scene).varInt(agreed).varInt(total).bytes();
        for (Player p : voters(s)) plugin.send(p, b);
    }

    /** 跳过成立：通知所有装了 MOD 的人播结尾，再按配置执行服务器逻辑（MM 技能 / 控制台命令）。 */
    public void performSkip(Session s, Player leader) {
        if (s.skipped) return;
        long now = now();
        s.skipped = true;
        s.skipTick = now;
        rebuildFilter(s.world);
        plugin.getLogger().info("跳过演出 " + s.world + " / " + s.scene + "（队长 " + (leader == null ? "-" : leader.getName()) + "）");
        byte[] b = new Proto.Out(Proto.S_SKIP).utf(s.scene).bytes();
        World w = Bukkit.getWorld(s.world);
        if (w != null) {
            for (Player p : w.getPlayers()) {
                if (plugin.registry().activeFor(p.getUniqueId(), s.scene)) plugin.send(p, b);
            }
        }
        Player caster = leader;
        if (caster == null && w != null && !w.getPlayers().isEmpty()) caster = w.getPlayers().get(0);
        if (caster != null) {
            for (String skill : s.cfg.onSkipMythicSkills) {
                if (!plugin.mythic().castSkill(caster, skill)) {
                    plugin.getLogger().warning("跳过时执行 MM 技能失败：" + skill + "（MythicMobs 没装或技能不存在）");
                }
            }
        }
        for (String cmd : s.cfg.onSkipCommands) {
            String c = cmd.replace("{leader}", caster == null ? "" : caster.getName())
                    .replace("{world}", s.world).replace("{scene}", s.scene);
            if (c.startsWith("/")) c = c.substring(1);
            if (c.isBlank() || c.contains("这里由我们填")) continue;
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c);
            } catch (Exception e) {
                plugin.getLogger().warning("跳过时执行命令失败：" + c + " -> " + e);
            }
        }
    }

    /** 队长：先看 config 里的 PlaceholderAPI 变量，再看第一个触发演出的玩家，最后用发起人。 */
    public Player leaderOf(Session s, Player requester) {
        if (!s.cfg.leaderPlaceholder.isBlank() && requester != null) {
            String name = plugin.papi(requester, s.cfg.leaderPlaceholder);
            if (name != null && !name.isBlank()) {
                Player p = Bukkit.getPlayerExact(name.trim());
                if (p != null) return p;
            }
        }
        if (s.firstPlayer != null) {
            Player p = Bukkit.getPlayer(s.firstPlayer);
            if (p != null && p.getWorld().getName().equals(s.world)) return p;
        }
        return requester;
    }

    // ------------------------------------------------------------------ 中途加入 / 重连 / 校时

    /** 玩家进入世界、重连、或刚发来 HELLO：补发这个世界里所有正在播的场景。 */
    public void catchUp(Player p) {
        plugin.trackWorld(p);
        if (!plugin.registry().active(p.getUniqueId())) return;
        for (Session s : inWorld(p.getWorld().getName())) {
            deliver(s, p, true);
        }
    }

    /** 每秒执行：清理结束的会话；每 sync-interval 刻给所有人发一次只含 elapsed 的 SYNC。 */
    public void tick() {
        long now = now();
        for (Session s : new ArrayList<>(sessions.values())) {
            if (s.ended(now)) end(s);
        }
        int interval = plugin.syncInterval();
        if (interval <= 0 || now - lastSyncTick < interval) return;
        lastSyncTick = now;
        for (Session s : sessions.values()) {
            if (s.skipped || s.cfg.eventOnly()) continue;
            World w = Bukkit.getWorld(s.world);
            if (w == null) continue;
            byte[] b = new Proto.Out(Proto.S_SYNC).utf(s.scene).varInt(s.elapsed(now)).bool(false).bytes();
            for (Player p : w.getPlayers()) {
                if (plugin.registry().activeFor(p.getUniqueId(), s.scene) && s.delivered.containsKey(p.getUniqueId())) {
                    plugin.send(p, b);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 粒子过滤 / 实体隐藏

    private void rebuildFilter(String world) {
        long now = now();
        List<double[]> zones = new ArrayList<>();
        for (Session s : sessions.values()) {
            if (s.world.equals(world) && s.filtering(now)) {
                double r = s.cfg.particleFilterRadius;
                zones.add(new double[]{s.anchor[0], s.anchor[1], s.anchor[2], r * r});
            }
        }
        if (zones.isEmpty()) filterZones.remove(world);
        else filterZones.put(world, zones.toArray(new double[0][]));
    }

    /** Netty 线程调用。 */
    public double[][] filterZones(String world) {
        return world == null ? null : filterZones.get(world);
    }

    /** MM 刷出怪物时调用：如果在需要隐藏的列表里，对装了 MOD 的玩家隐藏。 */
    public void onMythicSpawn(Entity e, String mobType) {
        if (e == null || mobType == null) return;
        String world = e.getWorld().getName();
        long now = now();
        for (Session s : inWorld(world)) {
            if (!s.filtering(now) || !s.cfg.hideMobsForModPlayers.contains(mobType)) continue;
            double dx = e.getLocation().getX() - s.anchor[0];
            double dz = e.getLocation().getZ() - s.anchor[2];
            if (dx * dx + dz * dz > s.cfg.hideRadius * s.cfg.hideRadius) continue;
            s.hiddenEntities.add(e.getUniqueId());
            // 等一刻再隐藏：实体刚生成时可能还没发给客户端
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!e.isValid()) return;
                for (Player p : e.getWorld().getPlayers()) {
                    if (plugin.registry().activeFor(p.getUniqueId(), s.scene)) p.hideEntity(plugin, e);
                }
            });
        }
    }

    public static String fmt(double[] a) {
        return a == null ? "null" : String.format("%.1f,%.1f,%.1f", a[0], a[1], a[2]);
    }

    public String describe(Player p) {
        StringBuilder sb = new StringBuilder();
        long now = now();
        for (Session s : inWorld(p.getWorld().getName())) {
            sb.append("\n §7- §f").append(s.scene).append(" §7第 §f").append(String.format("%.1f", s.elapsed(now) / 20.0))
                    .append("§7 秒").append(s.skipped ? " §e(已跳过)" : "")
                    .append(s.filtering(now) ? " §a(粒子拦截中)" : "")
                    .append(" §7事件 ").append(s.liveEvents(now).size());
        }
        return sb.length() == 0 ? " §7（没有正在播放的场景）" : sb.toString();
    }

    public boolean anyFor(String world) {
        return sessions.values().stream().anyMatch(s -> Objects.equals(s.world, world));
    }
}
