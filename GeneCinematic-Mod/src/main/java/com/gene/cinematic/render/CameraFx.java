package com.gene.cinematic.render;

import java.util.ArrayList;
import java.util.List;

/** 由效果临时触发的短促震屏（冲击波扫过玩家等），每帧并入 FrameState。 */
public final class CameraFx {
    private CameraFx() {}

    private static final class Kick {
        double strength;
        int total, left;
    }

    private static final List<Kick> KICKS = new ArrayList<>();

    public static void kick(double strength, int ticks) {
        Kick k = new Kick();
        k.strength = strength;
        k.total = k.left = Math.max(1, ticks);
        KICKS.add(k);
    }

    public static void tick() {
        KICKS.removeIf(k -> --k.left <= 0);
    }

    public static double strength() {
        double s = 0;
        for (Kick k : KICKS) s += k.strength * k.left / k.total;
        return s;
    }

    public static void clear() {
        KICKS.clear();
    }
}
