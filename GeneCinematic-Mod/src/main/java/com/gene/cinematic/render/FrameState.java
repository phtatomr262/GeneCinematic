package com.gene.cinematic.render;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 每帧开始时由所有效果汇总出来的「全屏」状态：镜头震动、FOV、色差、扭曲、隐藏 HUD。
 * 计算在 RenderTickEvent(START)，之后镜头事件、后处理、GUI 都读这一份。
 */
public final class FrameState {

    public record Distort(Vec3 pos, double radius, double strength) {}

    public static FrameState current = new FrameState();

    public float shakeYaw, shakePitch, shakeRoll;
    public double fovAdd;
    public float chroma;
    public boolean hideHud;
    public final List<Distort> hazes = new ArrayList<>();
    /** 冲击波环：pos 中心，radius 当前半径（格），strength 强度。 */
    public final List<Distort> shocks = new ArrayList<>();

    public void reset() {
        shakeYaw = shakePitch = shakeRoll = 0;
        fovAdd = 0;
        chroma = 0;
        hideHud = false;
        hazes.clear();
        shocks.clear();
    }

    public boolean needsPost() {
        return chroma > 0.001f || !hazes.isEmpty() || !shocks.isEmpty();
    }
}
