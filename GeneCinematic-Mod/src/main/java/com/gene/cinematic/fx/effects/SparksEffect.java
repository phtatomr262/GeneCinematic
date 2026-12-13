package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * sparks：电火花（跳动的像素折线电弧 + 火星粒子 + 闪烁光点）。
 * 参数：pos、rate(每秒火星数 10)、radius(0.6)、color(#FF4040)、arcs(2 条电弧)、arc_len(1.2)
 */
public final class SparksEffect extends Effect {

    private final Random r = new Random();
    private double acc;
    private final List<List<Vec3>> arcs = new ArrayList<>();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public void tick(int now) {
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double radius = p.num("radius", 0.6, now);
        int col = color("color", 0xFFFF4040, now);
        acc += p.num("rate", 10, now) / 20.0;
        int n = PixelParticles.scaled(Math.floor(acc), r);
        acc -= Math.floor(acc);
        double gy = Ground.top(c.x, c.y, c.z, 1, 12);
        for (int i = 0; i < n; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double sp = 0.05 + r.nextDouble() * 0.12;
            Particle pt = new Particle(r.nextBoolean() ? Sprite.SPARK : Sprite.EMBER,
                    c.x + (r.nextDouble() - 0.5) * radius, c.y + (r.nextDouble() - 0.3) * radius * 0.6, c.z + (r.nextDouble() - 0.5) * radius)
                    .vel(Math.cos(ang) * sp, 0.04 + r.nextDouble() * 0.12, Math.sin(ang) * sp)
                    .gravity(0.02).drag(0.94).life(8 + r.nextInt(10))
                    .size(0.14f + r.nextFloat() * 0.1f, 0.04f)
                    .color(lerpColor(0xFFFFFFFF, col, 0.4), mulAlpha(col, 0))
                    .ground(gy);
            if (pt.sprite == Sprite.SPARK) pt.frame(r.nextInt(4)).roll(r.nextFloat() * 6.28f, (r.nextFloat() - 0.5f) * 0.6f);
            PixelParticles.add(pt, scene);
        }
        // 电弧每 2 刻重新生成一次
        if (now % 2 == 0) {
            arcs.clear();
            int count = p.integer("arcs", 2);
            double arcLen = p.num("arc_len", 1.2, now);
            for (int k = 0; k < count; k++) {
                if (r.nextDouble() < 0.35) continue; // 有时没有，显得一跳一跳
                List<Vec3> pts = new ArrayList<>();
                Vec3 cur = c.add((r.nextDouble() - 0.5) * radius * 0.5, 0, (r.nextDouble() - 0.5) * radius * 0.5);
                Vec3 dir = new Vec3(r.nextDouble() - 0.5, r.nextDouble() * 0.6 - 0.1, r.nextDouble() - 0.5).normalize();
                pts.add(cur);
                int steps = 4 + r.nextInt(3);
                for (int s = 0; s < steps; s++) {
                    dir = dir.add((r.nextDouble() - 0.5) * 1.2, (r.nextDouble() - 0.5) * 1.2, (r.nextDouble() - 0.5) * 1.2).normalize();
                    cur = cur.add(dir.scale(arcLen / steps));
                    pts.add(cur);
                }
                arcs.add(pts);
            }
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        int col = color("color", 0xFFFF4040, t);
        double flick = 0.6 + 0.4 * hash01(seed, (long) t);
        rc.billboard(Sprite.GLOW, 0, Blend.ADD, c.x, c.y, c.z, (float) (p.num("radius", 0.6, t) * 1.4 * flick), 0, mulAlpha(col, 0.7));
        int white = lerpColor(0xFFFFFFFF, col, 0.3);
        for (List<Vec3> a : arcs) {
            int n = a.size();
            float[] w = new float[n];
            int[] cs = new int[n];
            for (int i = 0; i < n; i++) {
                w[i] = 0.07f * (1 - (float) i / n) + 0.02f;
                cs[i] = white;
            }
            rc.ribbon(Sprite.GLOW, Blend.ADD, a, w, cs, 0, 1);
            float[] wb = w.clone();
            int[] cb = new int[n];
            for (int i = 0; i < n; i++) {
                wb[i] = w[i] * 4;
                cb[i] = mulAlpha(col, 0.4);
            }
            rc.ribbon(Sprite.GLOW, Blend.ADD, a, wb, cb, 0, 1);
        }
    }
}
