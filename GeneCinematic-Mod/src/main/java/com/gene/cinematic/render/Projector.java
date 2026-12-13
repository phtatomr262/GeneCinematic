package com.gene.cinematic.render;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 记录本帧的视图 / 投影矩阵，把世界坐标换算成屏幕像素（OpenGL 坐标，左下角为原点），给后处理用。 */
public final class Projector {
    private Projector() {}

    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJ = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO;
    private static boolean valid;

    public static void capture(Matrix4f view, Matrix4f proj, Vec3 camera) {
        VIEW.set(view);
        PROJ.set(proj);
        cam = camera;
        valid = true;
    }

    /** 返回 {x, y}（像素，GL 坐标）或 null（在相机后面）。 */
    public static float[] project(Vec3 world, int width, int height) {
        if (!valid) return null;
        Vector4f v = new Vector4f((float) (world.x - cam.x), (float) (world.y - cam.y), (float) (world.z - cam.z), 1f);
        VIEW.transform(v);
        PROJ.transform(v);
        if (v.w <= 0.05f) return null;
        float nx = v.x / v.w, ny = v.y / v.w;
        return new float[]{(nx * 0.5f + 0.5f) * width, (ny * 0.5f + 0.5f) * height};
    }

    /** 世界里半径 r 的球在屏幕上大约多少像素（用相机距离估算）。 */
    public static float pixelRadius(Vec3 world, double r, int height, double fovDeg) {
        double d = Math.max(0.5, world.distanceTo(cam));
        double ang = Math.atan(r / d);
        return (float) (ang / Math.toRadians(fovDeg) * height * 2);
    }

    public static Vec3 camera() {
        return cam;
    }
}
