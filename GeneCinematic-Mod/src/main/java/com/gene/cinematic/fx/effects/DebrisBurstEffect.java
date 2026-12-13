package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * debris_burst：爆炸碎片飞溅（客户端物理小方块 + 像素碎片 + 火花 + 烟团）。
 * 参数：pos、count(24)、speed(0.6 格/刻)、lifetime(60)、size(0.35)、color(#6B5A4E)、spark_color(#FFB060)、
 *      smoke(true)、up(0.6 向上偏向)
 */
public final class DebrisBurstEffect extends Effect {

    private final List<DebrisBody> bodies = new ArrayList<>();
    private final Random r = new Random();

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("lifetime", 60) + 20;
    }

    @Override
    public void init() {
        r.setSeed(seed);
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        int count = PixelParticles.scaled(p.num("count", 24), r);
        double speed = p.num("speed", 0.6, start);
        double size = p.num("size", 0.35, start);
        double up = p.num("up", 0.6, start);
        int col = color("color", 0xFF6B5A4E, start);
        int spark = color("spark_color", 0xFFFFB060, start);
        for (int i = 0; i < count; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()) * up + 0.3, r.nextGaussian()).normalize();
            double sp = speed * (0.4 + r.nextDouble() * 0.6);
            float s = (float) (size * (0.4 + r.nextDouble() * 0.8));
            if (i % 2 == 0) {
                DebrisBody b = new DebrisBody(c.x, c.y, c.z, s, s * (0.4f + r.nextFloat() * 0.6f), s * (0.6f + r.nextFloat() * 0.8f), r.nextInt(4), col,
                        new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f), 0.2f + r.nextFloat() * 0.4f, 0.04, 2,
                        Ground.topOr(c.x, c.y, c.z, 1, 32, c.y - 6));
                b.retrack = true;
                b.vx = d.x * sp;
                b.vy = d.y * sp;
                b.vz = d.z * sp;
                bodies.add(b);
            } else {
                PixelParticles.add(new Particle(Sprite.SHARD, c.x, c.y, c.z).vel(d.x * sp, d.y * sp, d.z * sp).gravity(0.04).drag(0.98)
                        .life(30 + r.nextInt(30)).size(s, s * 0.8f).frame(r.nextInt(4)).color(col, mulAlpha(col, 0)).blend(Blend.ALPHA)
                        .roll(r.nextFloat() * 6.28f, (r.nextFloat() - 0.5f) * 0.5f).ground(c.y - 12), scene);
            }
            // 火花
            Vec3 d2 = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize();
            PixelParticles.add(new Particle(Sprite.SPARK, c.x, c.y, c.z).vel(d2.x * speed * 0.8, d2.y * speed * 0.8, d2.z * speed * 0.8)
                    .gravity(0.03).drag(0.92).life(10 + r.nextInt(10)).size(0.2f, 0.05f).frame(r.nextInt(4))
                    .color(0xFFFFFFFF, mulAlpha(spark, 0)), scene);
        }
        if (p.bool("smoke", true)) {
            int n = PixelParticles.scaled(14, r);
            for (int i = 0; i < n; i++) {
                Vec3 d = new Vec3(r.nextGaussian(), r.nextDouble(), r.nextGaussian()).normalize();
                PixelParticles.add(new Particle(Sprite.SMOKE, c.x, c.y, c.z).vel(d.x * 0.08, d.y * 0.06, d.z * 0.08).drag(0.93)
                        .life(30 + r.nextInt(30)).size(0.8f, 1.8f).color(0xE0302828, 0x00302828).blend(Blend.ALPHA)
                        .roll(r.nextFloat() * 6.28f, 0.01f), scene);
            }
        }
    }

    @Override
    public void tick(int now) {
        for (DebrisBody b : bodies) b.tick();
    }

    @Override
    public void render(RenderCtx rc, double t) {
        double life = p.num("lifetime", 60, t);
        double a = age(t);
        double alpha = a < life ? 1 : 1 - (a - life) / 20.0;
        for (DebrisBody b : bodies) b.render(rc, rc.partial(), 0, alpha, Sprite.SCRAP);
    }
}
