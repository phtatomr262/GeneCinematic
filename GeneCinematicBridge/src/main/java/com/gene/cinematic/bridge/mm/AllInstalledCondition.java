package com.gene.cinematic.bridge.mm;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;
import io.lumine.mythic.api.skills.conditions.ILocationCondition;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * gcineall{r=96}：以施法者（或位置）为中心，半径 r 内的所有玩家都装了 MOD 才为 true。
 * 用法：- skill{s=废弃地演出_落石;repeat=22;repeati=20} @self ?!gcineall{r=96}
 *      —— 有人没装 MOD 时才刷保底落石实体；全员装了就一块服务器实体都不刷。
 */
final class AllInstalledCondition implements IEntityCondition, ILocationCondition {

    private final GeneCinematicBridge plugin;
    private final double radius;

    AllInstalledCondition(GeneCinematicBridge plugin, MythicLineConfig cfg) {
        this.plugin = plugin;
        this.radius = cfg == null ? 96 : cfg.getDouble(new String[]{"radius", "r"}, 96);
    }

    @Override
    public boolean check(AbstractEntity entity) {
        return entity != null && check(entity.getBukkitEntity().getLocation());
    }

    @Override
    public boolean check(AbstractLocation location) {
        return location != null && check(BukkitAdapter.adapt(location));
    }

    private boolean check(Location c) {
        if (c == null || c.getWorld() == null) return false;
        double r2 = radius * radius;
        for (Player p : c.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(c) <= r2 && !plugin.registry().active(p.getUniqueId())) return false;
        }
        return true;
    }
}
