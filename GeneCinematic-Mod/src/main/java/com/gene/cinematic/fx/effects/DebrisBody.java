package com.gene.cinematic.fx.effects;

import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 一块客户端废铁：翻滚、受重力、落地弹跳 1~2 次、停留、下沉淡出。纯视觉，没有碰撞、不和玩家交互。 */
final class DebrisBody {
    double x, y, z, px, py, pz, vx, vy, vz;
    final Quaternionf rot = new Quaternionf();
    final Quaternionf prevRot = new Quaternionf();
    final Vector3f spinAxis;
    float spin;            // 每刻转多少弧度
    final float sx, sy, sz; // 半尺寸
    final int frame;
    final int color;
    double groundY;
    int bounces;
    int maxBounces;
    double bounce = 0.35;
    double gravity;
    boolean resting;
    int restAge;
    int age;
    boolean landedEvent;   // 本刻第一次落地（外面用来放尘土和声音）
    /** 飞溅的碎片会横向飞出很远：每几刻重新找一次脚下的地面。 */
    boolean retrack;

    DebrisBody(double x, double y, double z, float sx, float sy, float sz, int frame, int color, Vector3f axis, float spin, double gravity,
               int maxBounces, double groundY) {
        this.x = px = x;
        this.y = py = y;
        this.z = pz = z;
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.frame = frame;
        this.color = color;
        this.spinAxis = axis.normalize();
        this.spin = spin;
        this.gravity = gravity;
        this.maxBounces = maxBounces;
        this.groundY = groundY;
    }

    void tick() {
        px = x;
        py = y;
        pz = z;
        prevRot.set(rot);
        landedEvent = false;
        age++;
        if (resting) {
            restAge++;
            return;
        }
        if (retrack && age % 3 == 0) groundY = Ground.topOr(x, y, z, 1, 32, groundY);
        vy -= gravity;
        x += vx;
        y += vy;
        z += vz;
        rot.rotateAxis(spin, spinAxis.x, spinAxis.y, spinAxis.z);
        double bottom = groundY + Math.min(sy, Math.min(sx, sz));
        if (y <= bottom && vy < 0) {
            y = bottom;
            if (bounces == 0) landedEvent = true;
            if (bounces < maxBounces && Math.abs(vy) > 0.08) {
                vy = -vy * bounce;
                vx *= 0.55;
                vz *= 0.55;
                spin *= 0.5f;
                bounces++;
            } else {
                vy = 0;
                vx = vz = 0;
                resting = true;
            }
        }
    }

    void render(RenderCtx rc, float pt, double sink, double alpha, Sprite tex) {
        if (alpha <= 0.01) return;
        double rx = px + (x - px) * pt, ry = py + (y - py) * pt - sink, rz = pz + (z - pz) * pt;
        Quaternionf q = new Quaternionf(prevRot).slerp(rot, pt);
        int a = (int) (255 * Math.max(0, Math.min(1, alpha)));
        int col = (color & 0x00FFFFFF) | (a << 24);
        rc.box(tex, frame, rx, ry, rz, q, sx, sy, sz, col, Ground.light(rx, ry, rz));
    }
}
