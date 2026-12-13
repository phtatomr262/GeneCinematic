package com.gene.cinematic.bridge;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一个副本实例（= 一个世界）里一个正在播放的场景。
 * 时间全部用服务器刻（Bukkit.getCurrentTick()），TPS 下降时和 MM 的 delay 一起变慢，始终对齐。
 */
public final class Session {

    public record EventRecord(String name, int sceneTick, long serverTick, Map<String, String> params) {}

    public final String world;
    public final String scene;
    public final SceneConfig cfg;
    public final double[] anchor;
    public final long seed;
    /** elapsed = 当前服务器刻 - startTick。 */
    public final long startTick;

    public volatile boolean skipped;
    public volatile long skipTick;
    public volatile boolean stopped;
    public volatile long lastEventTick;
    public UUID firstPlayer;

    public final List<EventRecord> events = new ArrayList<>();
    /** 已经同意跳过的玩家。 */
    public final Set<UUID> skipVotes = ConcurrentHashMap.newKeySet();
    /** 已经收到过 PLAY/SYNC 的玩家（避免同一刻重复发）。 */
    public final Map<UUID, Long> delivered = new ConcurrentHashMap<>();
    /** 会话期间对 MOD 玩家隐藏的实体。 */
    public final Set<UUID> hiddenEntities = ConcurrentHashMap.newKeySet();

    public Session(String world, String scene, SceneConfig cfg, double[] anchor, long seed, long startTick) {
        this.world = world;
        this.scene = scene;
        this.cfg = cfg;
        this.anchor = anchor;
        this.seed = seed;
        this.startTick = startTick;
        this.lastEventTick = startTick;
    }

    public int elapsed(long now) {
        return (int) Math.max(0, now - startTick);
    }

    public boolean ended(long now) {
        if (stopped) return true;
        if (skipped) return now >= skipTick + cfg.skipTailTicks;
        if (cfg.eventOnly()) {
            return now - lastEventTick > Math.max(cfg.idleTimeout, cfg.eventTtl);
        }
        return elapsed(now) >= cfg.duration;
    }

    /** 粒子过滤只在时间轴正常播放期间生效，跳过或结束后立刻停止。 */
    public boolean filtering(long now) {
        return !stopped && !skipped && !cfg.eventOnly() && cfg.particleFilterRadius > 0 && !ended(now);
    }

    public synchronized void addEvent(String name, long now, Map<String, String> params) {
        int st = elapsed(now);
        // 同一刻、同名、同参数的事件只记一次（MM 的 @pir 对每个玩家各调用一次机制）
        for (EventRecord r : events) {
            if (r.serverTick == now && r.name.equals(name) && r.params.equals(params)) return;
        }
        events.add(new EventRecord(name, st, now, new LinkedHashMap<>(params)));
        lastEventTick = now;
        if (events.size() > 128) events.remove(0);
    }

    public synchronized List<EventRecord> liveEvents(long now) {
        events.removeIf(r -> now - r.serverTick > cfg.eventTtl);
        return new ArrayList<>(events);
    }

    public boolean sameAnchor(double[] a) {
        if (a == null) return true;
        return Math.abs(a[0] - anchor[0]) < 0.01 && Math.abs(a[1] - anchor[1]) < 0.01 && Math.abs(a[2] - anchor[2]) < 0.01;
    }
}
