package com.gene.cinematic.bridge;

import com.gene.cinematic.bridge.mm.MythicBridge;
import com.gene.cinematic.bridge.net.ParticleFilter;
import com.gene.cinematic.bridge.net.Proto;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GeneCinematicBridge：服务器管逻辑，客户端 MOD 管画面。
 *
 * 这个插件只做三件事：
 *  1. 记住谁装了 MOD（客户端发 HELLO）；
 *  2. 把 MM / 命令发来的「第几秒发生什么」转成很小的网络包发给装了 MOD 的人；
 *  3. 会话期间对装了 MOD 的人丢弃演出区域的原版粒子包（没装 MOD 的人照常看 MM 保底粒子）。
 *
 * 不改任何游戏状态；跳过时执行什么全部写在 config.yml。
 */
public final class GeneCinematicBridge extends JavaPlugin implements Listener, PluginMessageListener {

    private final ModRegistry registry = new ModRegistry();
    private final Map<String, SceneConfig> scenes = new HashMap<>();
    /** 给 Netty 线程用：玩家 -> 所在世界名。 */
    private final Map<UUID, String> playerWorlds = new ConcurrentHashMap<>();
    private CinematicService service;
    private ParticleFilter particleFilter;
    private MythicBridge mythic;
    private boolean debug;
    private int syncInterval;
    private Method addChannelMethod;
    private Method papiMethod;
    private boolean papiChecked;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        service = new CinematicService(this);
        mythic = MythicBridge.create(this);

        getServer().getMessenger().registerOutgoingPluginChannel(this, Proto.CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, Proto.CHANNEL, this);
        getServer().getPluginManager().registerEvents(this, this);

        BridgeCommand cmd = new BridgeCommand(this);
        if (getCommand("gcine") != null) {
            getCommand("gcine").setExecutor(cmd);
            getCommand("gcine").setTabCompleter(cmd);
        }

        particleFilter = new ParticleFilter(this);
        for (Player p : Bukkit.getOnlinePlayers()) {
            trackWorld(p);
            particleFilter.inject(p);
            requestHello(p);
        }

        Bukkit.getScheduler().runTaskTimer(this, () -> service.tick(), 20L, 20L);
        getLogger().info("GeneCinematicBridge 已启动，协议版本 " + Proto.PROTOCOL
                + "，MythicMobs " + (mythic.available() ? "已对接（机制 gcine、条件 gcineinstalled / gcineall）" : "未安装"));
    }

    @Override
    public void onDisable() {
        if (particleFilter != null) {
            for (Player p : Bukkit.getOnlinePlayers()) particleFilter.uninject(p);
        }
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
    }

    public void loadSettings() {
        reloadConfig();
        debug = getConfig().getBoolean("debug", false);
        syncInterval = getConfig().getInt("sync-interval-ticks", 400);
        scenes.clear();
        ConfigurationSection sec = getConfig().getConfigurationSection("scenes");
        if (sec != null) {
            for (String id : sec.getKeys(false)) {
                ConfigurationSection s = sec.getConfigurationSection(id);
                if (s != null) scenes.put(id, new SceneConfig(id, s));
            }
        }
    }

    // ------------------------------------------------------------------ 访问器

    public ModRegistry registry() { return registry; }
    public CinematicService service() { return service; }
    public MythicBridge mythic() { return mythic; }
    public int syncInterval() { return syncInterval; }
    public Map<String, SceneConfig> sceneConfigs() { return scenes; }

    public SceneConfig scene(String id) {
        return scenes.computeIfAbsent(id, SceneConfig::fallback);
    }

    public void debug(String msg) {
        if (debug) getLogger().info("[debug] " + msg);
    }

    public String worldOf(UUID player) {
        return playerWorlds.get(player);
    }

    public void trackWorld(Player p) {
        playerWorlds.put(p.getUniqueId(), p.getWorld().getName());
    }

    // ------------------------------------------------------------------ 收发

    public void send(Player p, byte[] data) {
        if (p == null || !p.isOnline()) return;
        if (!p.getListeningPluginChannels().contains(Proto.CHANNEL)) {
            // Forge 客户端一般会在登录时注册通道；没注册时补一次（CraftPlayer#addChannel，非 API，反射调用）
            try {
                if (addChannelMethod == null) {
                    addChannelMethod = p.getClass().getMethod("addChannel", String.class);
                }
                addChannelMethod.invoke(p, Proto.CHANNEL);
            } catch (Throwable ignored) {
                // 拿不到就只能等客户端注册
            }
        }
        p.sendPluginMessage(this, Proto.CHANNEL, data);
    }

    private void requestHello(Player p) {
        send(p, new Proto.Out(Proto.S_HELLO_REQUEST).bytes());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!Proto.CHANNEL.equals(channel) || message.length == 0) return;
        try {
            Proto.In in = new Proto.In(message);
            int type = in.u8();
            switch (type) {
                case Proto.C_HELLO -> {
                    int protocol = in.varInt();
                    String version = in.utf();
                    int quality = in.u8();
                    boolean enabled = in.bool();
                    registry.put(player.getUniqueId(), new ModRegistry.ClientInfo(protocol, version, quality, enabled, CinematicService.now()));
                    if (protocol != Proto.PROTOCOL) {
                        getLogger().warning(player.getName() + " 的 GeneCinematic 协议版本 " + protocol
                                + " 与服务器 " + Proto.PROTOCOL + " 不一致，按未安装处理（走 MM 保底）。MOD 版本 " + version);
                    } else {
                        debug(player.getName() + " HELLO：MOD " + version + "，画质 " + quality + "，" + (enabled ? "启用" : "已关闭"));
                    }
                    service.catchUp(player);
                }
                case Proto.C_SKIP_REQUEST -> {
                    String scene = in.utf();
                    service.skipRequest(player, scene);
                }
                case Proto.C_SCENE_MISSING -> {
                    String scene = in.utf();
                    registry.markMissing(player.getUniqueId(), scene);
                    getLogger().warning(player.getName() + " 的客户端没有场景 " + scene + "（资源包缺失或 JSON 错误），对他走 MM 保底。");
                }
                default -> debug("未知包类型 0x" + Integer.toHexString(type) + " 来自 " + player.getName());
            }
        } catch (Exception e) {
            getLogger().warning("解析 " + player.getName() + " 的 gene:cinematic 包失败：" + e);
        }
    }

    // ------------------------------------------------------------------ 事件

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        trackWorld(p);
        particleFilter.inject(p);
        // 客户端 HELLO 可能比 join 早到也可能晚到：晚 1 秒再请求一次，并补发当前进度
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (registry.get(p.getUniqueId()) == null) requestHello(p);
            else service.catchUp(p);
        }, 20L);
    }

    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent e) {
        if (Proto.CHANNEL.equals(e.getChannel()) && registry.get(e.getPlayer().getUniqueId()) == null) {
            requestHello(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        registry.remove(e.getPlayer().getUniqueId());
        playerWorlds.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangeWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        trackWorld(p);
        // 离开原来的世界：让客户端清掉那边的场景
        if (registry.active(p.getUniqueId()) && service.anyFor(e.getFrom().getName())) {
            send(p, new Proto.Out(Proto.S_STOP).utf("").bytes());
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (p.isOnline()) service.catchUp(p);
        }, 10L);
    }

    @EventHandler
    public void onWorldUnload(WorldUnloadEvent e) {
        service.endWorld(e.getWorld().getName());
    }

    // ------------------------------------------------------------------ PlaceholderAPI（软依赖，反射调用）

    public String papi(Player p, String text) {
        if (!papiChecked) {
            papiChecked = true;
            if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
                try {
                    Class<?> c = Class.forName("me.clip.placeholderapi.PlaceholderAPI");
                    papiMethod = c.getMethod("setPlaceholders", org.bukkit.OfflinePlayer.class, String.class);
                } catch (Throwable t) {
                    getLogger().warning("PlaceholderAPI 反射失败：" + t);
                }
            }
        }
        if (papiMethod == null) return text;
        try {
            return (String) papiMethod.invoke(null, p, text);
        } catch (Throwable t) {
            return text;
        }
    }
}
