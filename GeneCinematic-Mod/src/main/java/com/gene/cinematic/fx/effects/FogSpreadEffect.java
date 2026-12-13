package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * fog_spread：地面扩散的黑雾（大颗像素烟 + 少量红色火星）。
 * 参数：pos、radius_from(0.5)、radius_to(4)、ticks(30 扩散用时)、hold(60)、fade(20)、color(#2A0808)、
 *      ember_color(#FF2020)、density(1.0)、height(1.6)
 */
public final class FogSpreadEffect extends Effect {

    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public int naturalDuration() {
        return (int) (p.num("ticks", 30) + p.num("hold", 60) + p.num("fade", 20) + 40);
    }

    @Override
    public void tick(int now) {
        double a = now - start;
        double ticks = p.num("ticks", 30, now), hold = p.num("hold", 60, now);
        if (a > ticks + hold) return; // 淡出阶段不再生成，现有烟自然消散
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double k = Math.min(1, a / Math.max(1, ticks));
        double radius = p.num("radius_from", 0.5, now) + (p.num("radius_to", 4, now) - p.num("radius_from", 0.5, now)) * (1 - (1 - k) * (1 - k));
        int col = color("color", 0xFF2A0808, now);
        int ember = color("ember_color", 0xFFFF2020, now);
        double gy = Ground.top(c.x, c.y, c.z);
        double height = p.num("height", 1.6, now);
        int n = PixelParticles.scaled(6 * p.num("density", 1.0, now) * (a < ticks ? 1.6 : 0.7), r);
        for (int i = 0; i < n; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double rr = radius * (0.35 + r.nextDouble() * 0.65);
            double out = 0.015 + r.nextDouble() * 0.02;
            int life = 30 + r.nextInt(25);
            PixelParticles.add(new Particle(Sprite.SMOKE, c.x + Math.cos(ang) * rr, gy + r.nextDouble() * height * 0.6, c.z + Math.sin(ang) * rr)
                    .vel(Math.cos(ang) * out, 0.006 + r.nextDouble() * 0.01, Math.sin(ang) * out).drag(0.97)
                    .life(life).size(0.7f + r.nextFloat() * 0.5f, 1.3f + r.nextFloat() * 0.5f)
                    .color(mulAlpha(col, 0.9), mulAlpha(col, 0)).blend(Blend.ALPHA)
                    .roll(r.nextFloat() * 6.28f, (r.nextFloat() - 0.5f) * 0.03f), scene);
        }
        if (r.nextDouble() < 0.5) {
            double ang = r.nextDouble() * Math.PI * 2;
            PixelParticles.add(new Particle(Sprite.EMBER, c.x + Math.cos(ang) * radius * 0.5, gy + 0.1, c.z + Math.sin(ang) * radius * 0.5)
                    .vel(0, 0.04, 0).life(25).size(0.08f, 0.02f).color(ember, mulAlpha(ember, 0)), scene);
        }
    }
}
