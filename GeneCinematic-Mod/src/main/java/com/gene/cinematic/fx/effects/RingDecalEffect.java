package com.gene.cinematic.fx.effects;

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
 * ring_decal：贴地旋转的像素符文印记（贴合地面方块顶面），边缘飘起火星。
 * 参数：pos、radius(1.2)、texture(decal/rune_ring)、rotate_speed(30 度/秒)、color(#FF3030)、alpha(1)、
 *      fade_in(10)、fade_out(10)、glow(0.35)、embers(每秒 4)
 */
public final class RingDecalEffect extends Effect {

    private Sprite tex;
    private double angle;     // 累计角度（弧度）：转速变化时不跳
    private double groundY = Double.NaN;
    private double acc;
    private final Random r = new Random();

    @Override
    public void init() {
        tex = Sprite.of(p.str("texture", null), Sprite.RUNE_RING, p.integer("texture_frames", 1));
        r.setSeed(seed);
        // 中途开始：按已过时间积分出当前角度
        for (int k = start; k < scene.now(); k++) angle += Math.toRadians(p.num("rotate_speed", 30, k)) / 20.0;
    }

    private double gy(Vec3 c) {
        if (Double.isNaN(groundY)) groundY = Ground.top(c.x, c.y, c.z) + 0.02;
        return groundY;
    }

    @Override
    public void tick(int now) {
        angle += Math.toRadians(p.num("rotate_speed", 30, now)) / 20.0;
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double radius = p.num("radius", 1.2, now);
        int col = color("color", 0xFFFF3030, now);
        acc += p.num("embers", 4, now) / 20.0 * Math.max(0.5, radius / 1.2);
        int n = PixelParticles.scaled(Math.floor(acc), r);
        acc -= Math.floor(acc);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            PixelParticles.add(new Particle(Sprite.EMBER, c.x + Math.cos(a) * radius, gy(c) + 0.05, c.z + Math.sin(a) * radius)
                    .vel(0, 0.03 + r.nextDouble() * 0.03, 0).drag(0.97).life(20 + r.nextInt(20))
                    .size(0.09f, 0.02f).color(col, mulAlpha(col, 0)), scene);
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        double env = envelope(t, p.num("fade_in", 10, t), p.num("fade_out", 10, t)) * p.num("alpha", 1, t);
        if (env <= 0) return;
        double radius = p.num("radius", 1.2, t);
        int col = color("color", 0xFFFF3030, t);
        double a = angle + Math.toRadians(p.num("rotate_speed", 30, t)) / 20.0 * rc.partial();
        double y = gy(c);
        rc.groundQuad(Sprite.GLOW, 0, Blend.ADD, c.x, y + 0.01, c.z, radius * 1.5, 0, mulAlpha(col, env * p.num("glow", 0.35, t)));
        rc.groundQuad(tex, 0, Blend.ADD, c.x, y + 0.02, c.z, radius, a, mulAlpha(col, env));
        // 内圈反向转的第二层，增加层次
        rc.groundQuad(tex, 0, Blend.ADD, c.x, y + 0.03, c.z, radius * 0.62, -a * 1.6, mulAlpha(col, env * 0.55));
    }
}
