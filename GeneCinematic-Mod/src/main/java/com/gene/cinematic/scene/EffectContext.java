package com.gene.cinematic.scene;

import net.minecraft.world.phys.Vec3;

import java.util.Map;

/** 效果实例的上下文：来自哪个服务器事件（轰炸落点等），时间轴里的效果没有事件。 */
public record EffectContext(String eventName, Vec3 eventPos, Map<String, String> eventParams, int offsetTick) {
    public static final EffectContext TIMELINE = new EffectContext(null, null, Map.of(), 0);
}
