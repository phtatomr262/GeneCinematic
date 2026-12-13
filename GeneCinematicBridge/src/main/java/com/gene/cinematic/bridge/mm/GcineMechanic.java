package com.gene.cinematic.bridge.mm;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import com.gene.cinematic.bridge.SceneConfig;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.placeholders.PlaceholderString;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * MM 机制 gcine。目标 = 要收到这条消息的玩家（一般写 @pir{r=96}），没装 MOD 的目标直接跳过、不发包。
 * 机制本身不改变任何游戏状态。
 *
 *   - gcine{scene=wasteground_awaken;event=start;anchor=-386,75,-165} @pir{r=96}
 *   - gcine{scene=wasteground_awaken;event=beam_thick} @pir{r=96}
 *   - gcine{scene=wasteground_bombard;event=strike;pos=@caster;delay=50;radius=6} @pir{r=96}
 *   - gcine{scene=wasteground_awaken;event=bind;bind=axel;entity=@caster} @pir{r=96}
 *
 * 坐标参数（anchor / pos）可以写 "x,y,z"、MM 占位符拼出来的 "<caster.l.x>,<caster.l.y>,<caster.l.z>"，
 * 或者 @caster / @origin / @target / @trigger。
 * 实体参数 entity 可以写 @caster / @target / @trigger 或数字实体 ID。
 * 额外参数：args=键1:值1|键2:值2（原样转发给客户端，场景 JSON 里用 $键 引用）。
 */
final class GcineMechanic implements ITargetedEntitySkill {

    private final GeneCinematicBridge plugin;
    private final PlaceholderString scene;
    private final PlaceholderString event;
    private final PlaceholderString anchor;
    private final PlaceholderString pos;
    private final PlaceholderString delay;
    private final PlaceholderString radius;
    private final PlaceholderString seed;
    private final PlaceholderString entity;
    private final PlaceholderString bind;
    private final PlaceholderString args;
    private final String line;

    GcineMechanic(GeneCinematicBridge plugin, MythicLineConfig cfg) {
        this.plugin = plugin;
        this.line = cfg.getLine();
        this.scene = cfg.getPlaceholderString(new String[]{"scene", "s"}, "");
        this.event = cfg.getPlaceholderString(new String[]{"event", "e"}, "start");
        this.anchor = cfg.getPlaceholderString(new String[]{"anchor", "a"}, "");
        this.pos = cfg.getPlaceholderString(new String[]{"pos", "p", "location", "l"}, "");
        this.delay = cfg.getPlaceholderString(new String[]{"delay", "d"}, "");
        this.radius = cfg.getPlaceholderString(new String[]{"radius", "r"}, "");
        this.seed = cfg.getPlaceholderString(new String[]{"seed"}, "");
        this.entity = cfg.getPlaceholderString(new String[]{"entity", "ent"}, "");
        this.bind = cfg.getPlaceholderString(new String[]{"bind", "b"}, "");
        this.args = cfg.getPlaceholderString(new String[]{"args"}, "");
    }

    /**
     * MM 的目标选择器默认会把「创造 / 旁观模式」的玩家过滤掉，除非机制自己声明要选中他们。
     * gcine 只负责通知客户端播画面，不改游戏状态，所以创造模式的管理员也要能收到。
     * （1.0.0 没写这个，管理员用创造模式测试时 @pir 选不到任何人，导演什么都不发。）
     */
    @Override
    public boolean getTargetsCreatives() {
        return true;
    }

    @Override
    public SkillResult castAtEntity(SkillMetadata data, AbstractEntity target) {
        if (target == null || !target.isPlayer()) return SkillResult.INVALID_TARGET;
        Entity be = target.getBukkitEntity();
        if (!(be instanceof Player player)) return SkillResult.INVALID_TARGET;

        String sc = str(scene, data, target);
        String ev = str(event, data, target).toLowerCase(Locale.ROOT);
        if (sc.isEmpty()) {
            plugin.getLogger().warning("gcine 缺少 scene 参数：" + line);
            return SkillResult.INVALID_CONFIG;
        }
        // 解析在当前线程做（占位符依赖技能上下文），真正发包切回主线程
        final double[] anchorVec = resolveVec(str(anchor, data, target), data, target);
        final String seedStr = str(seed, data, target);
        final Map<String, String> params = new LinkedHashMap<>();
        double[] p = resolveVec(str(pos, data, target), data, target);
        if (p == null && ev.equals("strike")) p = casterLoc(data); // 没写 pos 的轰炸默认取施法者位置
        if (p != null) params.put("pos", fmt(p[0]) + "," + fmt(p[1]) + "," + fmt(p[2]));
        putIfSet(params, "delay", str(delay, data, target));
        putIfSet(params, "radius", str(radius, data, target));
        String ent = resolveEntity(str(entity, data, target), data, target);
        putIfSet(params, "entity", ent);
        putIfSet(params, "bind", str(bind, data, target));
        String extra = str(args, data, target);
        if (!extra.isEmpty()) {
            for (String kv : extra.split("\\|")) {
                int i = kv.indexOf(':');
                if (i > 0) params.put(kv.substring(0, i).trim(), kv.substring(i + 1).trim());
            }
        }

        Runnable run = () -> {
            switch (ev) {
                case "start", "play" -> {
                    Long sd = null;
                    if (!seedStr.isEmpty()) {
                        try { sd = Long.parseLong(seedStr); } catch (NumberFormatException ignored) { sd = (long) seedStr.hashCode(); }
                    }
                    plugin.service().start(player, sc, anchorVec, sd, -1);
                }
                case "stop" -> plugin.service().stop(player, sc);
                case "skip" -> {
                    var s = plugin.service().get(player.getWorld().getName(), sc);
                    if (s != null) plugin.service().performSkip(s, plugin.service().leaderOf(s, player));
                }
                default -> plugin.service().event(player, sc, ev, params);
            }
        };
        if (Bukkit.isPrimaryThread()) run.run();
        else Bukkit.getScheduler().runTask(plugin, run);
        return SkillResult.SUCCESS;
    }

    private static void putIfSet(Map<String, String> m, String k, String v) {
        if (v != null && !v.isEmpty()) m.put(k, v);
    }

    private static String str(PlaceholderString ps, SkillMetadata data, AbstractEntity target) {
        if (ps == null) return "";
        String v;
        try {
            v = ps.get(data, target);
        } catch (Throwable t) {
            v = ps.get();
        }
        return v == null ? "" : v.trim();
    }

    private static double[] casterLoc(SkillMetadata data) {
        try {
            AbstractEntity c = data.getCaster().getEntity();
            if (c != null) {
                var l = c.getBukkitEntity().getLocation();
                return new double[]{l.getX(), l.getY(), l.getZ()};
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static double[] resolveVec(String s, SkillMetadata data, AbstractEntity target) {
        if (s == null || s.isEmpty()) return null;
        switch (s.toLowerCase(Locale.ROOT)) {
            case "@caster", "@self" -> {
                return casterLoc(data);
            }
            case "@origin" -> {
                AbstractLocation o = data.getOrigin();
                return o == null ? null : new double[]{o.getX(), o.getY(), o.getZ()};
            }
            case "@target" -> {
                var l = target.getBukkitEntity().getLocation();
                return new double[]{l.getX(), l.getY(), l.getZ()};
            }
            case "@trigger" -> {
                AbstractEntity t = data.getTrigger();
                if (t == null) return null;
                var l = t.getBukkitEntity().getLocation();
                return new double[]{l.getX(), l.getY(), l.getZ()};
            }
            default -> {
                return SceneConfig.parseVec(s);
            }
        }
    }

    private static String resolveEntity(String s, SkillMetadata data, AbstractEntity target) {
        if (s == null || s.isEmpty()) return "";
        try {
            switch (s.toLowerCase(Locale.ROOT)) {
                case "@caster", "@self" -> {
                    return String.valueOf(data.getCaster().getEntity().getBukkitEntity().getEntityId());
                }
                case "@target" -> {
                    return String.valueOf(target.getBukkitEntity().getEntityId());
                }
                case "@trigger" -> {
                    AbstractEntity t = data.getTrigger();
                    return t == null ? "" : String.valueOf(t.getBukkitEntity().getEntityId());
                }
                default -> {
                    return s.matches("-?\\d+") ? s : "";
                }
            }
        } catch (Throwable t) {
            return "";
        }
    }

    private static String fmt(double d) {
        return String.format(Locale.ROOT, "%.3f", d);
    }
}
