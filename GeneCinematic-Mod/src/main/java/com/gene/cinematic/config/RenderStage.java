package com.gene.cinematic.config;

import net.minecraftforge.client.event.RenderLevelStageEvent;

/** 世界内效果在哪个渲染阶段画（/gcinec render stage ... 切换）。 */
public enum RenderStage {
    PARTICLES(RenderLevelStageEvent.Stage.AFTER_PARTICLES, "原版粒子之后"),
    WEATHER(RenderLevelStageEvent.Stage.AFTER_WEATHER, "天气之后"),
    LEVEL(RenderLevelStageEvent.Stage.AFTER_LEVEL, "整个世界画完之后");

    public final RenderLevelStageEvent.Stage stage;
    public final String label;

    RenderStage(RenderLevelStageEvent.Stage stage, String label) {
        this.stage = stage;
        this.label = label;
    }
}
