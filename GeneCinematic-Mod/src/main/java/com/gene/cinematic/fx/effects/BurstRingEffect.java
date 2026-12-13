package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import com.gene.cinematic.scene.Easing;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * burst_ring：一圈向外的光环爆开（面向相机的像素圆环 + 向外飞的像素点）。
 * 参数：pos、radius(5)、ticks(8)、color(#FF3030)、count(28)
 */
public final class BurstRingEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 8) + 4;
    }

    @Override
    public void init() {
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        Random r = new Random(seed);
        int col = color("color", 0xFFFF3030, start);
        double radius = p.num("radius", 5, start), ticks = Math.max(1, p.num("ticks", 8, start));
        int n = PixelParticles.scaled(p.num("count", 28, start), r);
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            double sp = radius / ticks * (0.8 + r.nextDouble() * 0.5);
            PixelParticles.add(new Particle(Sprite.STAR, c.x, c.y, c.z).vel(d.x * sp, d.y * sp, d.z * sp).drag(0.88)
                    .life((int) ticks + 8 + r.nextInt(8)).size(0.3f, 0.05f).frame(r.nextInt(4))
                    .color(0xFFFFFFFF, mulAlpha(col, 0)), scene);
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        double ticks = Math.max(1, p.num("ticks", 8, t));
        double k = Math.min(1, age(t) / ticks);
        double r = p.num("radius", 5, t) * Easing.EASE_OUT.apply(k);
        int col = color("color", 0xFFFF3030, t);
        double a = 1 - k;
        rc.billboard(Sprite.RING, 0, Blend.ADD, c.x, c.y, c.z, (float) r, 0, mulAlpha(col, a));
        rc.billboard(Sprite.GLOW, 0, Blend.ADD, c.x, c.y, c.z, (float) (r * 0.6 + 0.5), 0, mulAlpha(0xFFFFFFFF, a * 0.8));
    }
}
