package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * heat_haze：区域热气。用上升、左右摆动的半透明像素表现（世界内粒子，不读取屏幕画面）。
 * 1.0.2 及之前是屏幕空间扭曲，在部分渲染 MOD 组合下会整屏变黑，1.0.3 起改成这种做法。
 * 参数：pos、radius(1.6)、strength(0.15 越大热气越浓)、height(1.2 热气升多高)、color(#FF8060)
 */
public final class HeatHazeEffect extends Effect {

    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public void tick(int now) {
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double env = envelope(now, 10, 10);
        if (env <= 0) return;
        double radius = p.num("radius", 1.6, now);
        double strength = p.num("strength", 0.15, now);
        double height = Math.max(0.4, p.num("height", 1.2, now));
        double perTick = strength * 14 * env * (Quality.effective() == Quality.LOW ? 0.4 : 1) * Math.max(0.5, radius / 1.6);
        int n = (int) perTick + (r.nextDouble() < perTick - (int) perTick ? 1 : 0);
        int col = color("color", 0xFFFF8060, now);
        double gy = Ground.top(c.x, c.y, c.z);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double d = radius * Math.sqrt(r.nextDouble());
            int life = 18 + r.nextInt(14);
            double vy = height / life * (0.8 + r.nextDouble() * 0.5);
            // 热气：淡橙色像素往上飘、越飘越淡
            PixelParticles.add(new Particle(Sprite.GLOW, c.x + Math.cos(a) * d, gy + 0.1 + r.nextDouble() * 0.2, c.z + Math.sin(a) * d)
                    .vel((r.nextDouble() - 0.5) * 0.02, vy, (r.nextDouble() - 0.5) * 0.02).drag(0.97).life(life)
                    .size(0.18f + r.nextFloat() * 0.12f, 0.35f).color(mulAlpha(col, 0.22), mulAlpha(col, 0)).blend(Blend.ADD), scene);
            // 偶尔一粒很淡的白色「折光」像素，模拟空气抖动
            if (r.nextDouble() < 0.25) {
                PixelParticles.add(new Particle(Sprite.GLOW, c.x + Math.cos(a) * d * 0.7, gy + 0.3 + r.nextDouble() * height, c.z + Math.sin(a) * d * 0.7)
                        .vel((r.nextDouble() - 0.5) * 0.04, 0.02, (r.nextDouble() - 0.5) * 0.04).drag(0.9).life(8 + r.nextInt(6))
                        .size(0.12f, 0.12f).color(0x18FFFFFF, 0x00FFFFFF).blend(Blend.ADD), scene);
            }
        }
    }
}
