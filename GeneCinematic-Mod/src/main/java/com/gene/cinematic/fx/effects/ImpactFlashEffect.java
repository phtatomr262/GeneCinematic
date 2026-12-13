package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * impact_flash：落地爆炸的瞬时「动态光」。原版没有真正的动态光源，这里用贴地的大范围叠加光斑把周围地面照亮，
 * 再加一个竖直方向的像素闪光。低画质关闭地面光斑（只保留闪光）。
 * 参数：pos、radius(10)、ticks(8)、color(#CFE8FF)、stars(16)
 */
public final class ImpactFlashEffect extends Effect {

    private double groundY = Double.NaN;

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 8) + 2;
    }

    @Override
    public void init() {
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        Random r = new Random(seed);
        int col = color("color", 0xFFCFE8FF, start);
        int n = PixelParticles.scaled(p.num("stars", 16, start), r);
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()) + 0.3, r.nextGaussian()).normalize();
            double sp = 0.2 + r.nextDouble() * 0.35;
            PixelParticles.add(new Particle(Sprite.STAR, c.x, c.y + 0.3, c.z).vel(d.x * sp, d.y * sp, d.z * sp).gravity(0.02).drag(0.9)
                    .life(10 + r.nextInt(10)).size(0.35f, 0.05f).frame(r.nextInt(4)).color(0xFFFFFFFF, mulAlpha(col, 0)), scene);
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        if (Double.isNaN(groundY)) groundY = Ground.top(c.x, c.y, c.z) + 0.06;
        double k = Math.min(1, age(t) / Math.max(1, p.num("ticks", 8, t)));
        double a = (1 - k) * (1 - k);
        double radius = p.num("radius", 10, t);
        int col = color("color", 0xFFCFE8FF, t);
        if (Quality.dynamicLight()) {
            rc.groundQuad(Sprite.GLOW, 0, Blend.ADD, c.x, groundY, c.z, radius * (0.6 + 0.4 * k), 0, mulAlpha(col, a * 0.9));
        }
        rc.billboard(Sprite.GLOW, 0, Blend.ADD, c.x, groundY + 1.2, c.z, (float) (radius * 0.45 * (1 - k * 0.5)), 0, mulAlpha(0xFFFFFFFF, a));
        rc.billboard(Sprite.STAR, 2, Blend.ADD, c.x, groundY + 1.2, c.z, (float) (radius * 0.5), (float) (k * 0.6), mulAlpha(col, a));
    }
}
