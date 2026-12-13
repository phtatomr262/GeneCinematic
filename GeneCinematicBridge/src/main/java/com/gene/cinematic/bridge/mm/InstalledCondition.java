package com.gene.cinematic.bridge.mm;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.conditions.IEntityCondition;

/** - gcineinstalled true / false ：目标玩家是否装了 MOD。非玩家一律 false。 */
final class InstalledCondition implements IEntityCondition {

    private final GeneCinematicBridge plugin;

    InstalledCondition(GeneCinematicBridge plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean check(AbstractEntity entity) {
        return entity != null && entity.isPlayer() && plugin.registry().active(entity.getUniqueId());
    }
}
