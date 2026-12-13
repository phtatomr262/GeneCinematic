package com.gene.cinematic.render;

import net.minecraft.world.phys.Vec3;

/**
 * 每帧开始时由所有效果汇总出来的「全屏」状态：演出镜头、镜头震动、FOV、色差、隐藏 HUD。
 * 计算在 RenderTickEvent(START)，之后镜头事件、GUI 都读这一份。
 */
public final class FrameState {

    public static FrameState current = new FrameState();

    public float shakeYaw, shakePitch, shakeRoll;
    public double fovAdd;
    public float chroma;
    public boolean hideHud;

    // ---- 演出镜头（camera 效果写入，ClientEvents 在镜头事件里应用）
    /** 0 = 不接管，1 = 完全接管；中间值 = 和玩家自己的视角混合（开头 / 结尾的过渡）。 */
    public double camWeight;
    public Vec3 camPos, camLook;
    public float camYaw, camPitch, camRoll;
    public double camFov;
    public boolean camLockMove, camAvoidWalls;

    public void reset() {
        shakeYaw = shakePitch = shakeRoll = 0;
        fovAdd = 0;
        chroma = 0;
        hideHud = false;
        camWeight = 0;
        camPos = camLook = null;
        camYaw = camPitch = camRoll = 0;
        camFov = 0;
        camLockMove = camAvoidWalls = false;
    }
}
