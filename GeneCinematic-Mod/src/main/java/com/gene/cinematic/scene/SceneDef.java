package com.gene.cinematic.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * 一个场景 JSON（assets/<命名空间>/scenes/<id>.json）。
 * duration = 0 表示事件型场景（没有时间轴，只按服务器事件播放，例如轰炸）。
 */
public record SceneDef(
        String id,
        String source,
        int duration,
        boolean skippable,
        Map<String, Vec3> anchors,
        List<JsonObject> timeline,
        Map<String, JsonArray> events,
        JsonArray onSkip
) {
    public boolean eventOnly() {
        return duration <= 0;
    }
}
