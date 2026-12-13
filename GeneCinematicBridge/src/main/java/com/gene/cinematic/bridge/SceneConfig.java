package com.gene.cinematic.bridge;

import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;

/** config.yml 里 scenes.<场景ID> 的设置。插件不写死任何副本逻辑，全部从这里读。 */
public final class SceneConfig {

    public enum SkipMode { ALL, LEADER, ANY }

    public final String id;
    /** 场景总时长（刻）。0 = 事件型场景（如轰炸），没有时间轴，只有服务器发来的事件。 */
    public final int duration;
    public final boolean skippable;
    public final SkipMode skipMode;
    public final String skipPermission;
    /** 跳过后客户端播结尾（白闪 + 名牌）的时长，过了这个时间会话才删除。 */
    public final int skipTailTicks;
    public final String leaderPlaceholder;
    public final List<String> onSkipMythicSkills;
    public final List<String> onSkipCommands;
    /** 会话期间，对装了 MOD 的玩家丢弃锚点这个半径内的原版粒子包。0 = 不拦截。 */
    public final double particleFilterRadius;
    /** 会话期间刷出的这些 MM 怪物，对装了 MOD 的玩家隐藏（例如保底用的落石实体）。 */
    public final List<String> hideMobsForModPlayers;
    public final double hideRadius;
    /** 事件在会话里保留多久（刻），中途加入时补发还没结束的事件。 */
    public final int eventTtl;
    /** 事件型场景多久没有新事件就删掉会话。 */
    public final int idleTimeout;
    /** 默认锚点（/gcine play 不在 MM 里调用时用）。 */
    public final double[] defaultAnchor;

    public SceneConfig(String id, ConfigurationSection s) {
        this.id = id;
        this.duration = Math.max(0, s.getInt("duration", 0));
        this.skippable = s.getBoolean("skippable", false);
        SkipMode mode;
        try {
            mode = SkipMode.valueOf(s.getString("skip-mode", "all").trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            mode = SkipMode.ALL;
        }
        this.skipMode = mode;
        this.skipPermission = s.getString("skip-permission", "");
        this.skipTailTicks = s.getInt("skip-tail-ticks", 80);
        this.leaderPlaceholder = s.getString("leader-placeholder", "");
        this.onSkipMythicSkills = new ArrayList<>(s.getStringList("on-skip-mm-skills"));
        this.onSkipCommands = new ArrayList<>(s.getStringList("on-skip-commands"));
        this.particleFilterRadius = s.getDouble("particle-filter-radius", 0);
        this.hideMobsForModPlayers = new ArrayList<>(s.getStringList("hide-mobs-for-mod-players"));
        this.hideRadius = s.getDouble("hide-radius", 64);
        this.eventTtl = s.getInt("event-ttl-ticks", duration > 0 ? duration : 200);
        this.idleTimeout = s.getInt("idle-timeout-ticks", 600);
        this.defaultAnchor = parseVec(s.getString("anchor", null));
    }

    /** 没在 config.yml 里写的场景用这个默认值。 */
    public static SceneConfig fallback(String id) {
        org.bukkit.configuration.MemoryConfiguration m = new org.bukkit.configuration.MemoryConfiguration();
        return new SceneConfig(id, m);
    }

    public boolean eventOnly() {
        return duration <= 0;
    }

    public static double[] parseVec(String s) {
        if (s == null || s.isBlank()) return null;
        String[] p = s.trim().split("[,\\s]+");
        if (p.length != 3) return null;
        try {
            return new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
