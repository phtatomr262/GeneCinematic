package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * fade_entity：让实体「从雾里显形」。
 *
 * ArcartX 的模型由 ArcartX 自己渲染，本 MOD 不碰它的渲染（保证兼容后续版本），所以做不到真正改透明度。
 * 这里按需求文档第 14 章问题 4 的退化方案：在实体出现的这段时间里，用足够浓的像素烟柱把模型「出现的瞬间」遮住，
 * 烟柱逐渐变稀，模型就像是从雾里走出来。
 *
 * 参数：follow（"@entity:axel"，找不到时用 follow_fallback 或 pos）、ticks(30)、height(2.4)、radius(0.9)、
 *      color(#140606)、density(1.5)
 */
public final class FadeEntityEffect extends Effect {

    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 30) + 40;
    }

    @Override
    public void tick(int now) {
        double ticks = p.num("ticks", 30, now);
        double a = now - start;
        if (a > ticks) return;
        Vec3 c = pos("follow", 0);
        if (c == null) c = pos("pos", 0);
        if (c == null) return;
        double k = 1 - a / ticks; // 越往后越稀
        double h = p.num("height", 2.4, now), rad = p.num("radius", 0.9, now);
        int col = color("color", 0xFF140606, now);
        int n = PixelParticles.scaled(10 * p.num("density", 1.5, now) * (0.3 + k), r);
        for (int i = 0; i < n; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double rr = rad * Math.sqrt(r.nextDouble());
            PixelParticles.add(new Particle(Sprite.SMOKE, c.x + Math.cos(ang) * rr, c.y + r.nextDouble() * h, c.z + Math.sin(ang) * rr)
                    .vel(Math.cos(ang) * 0.01, 0.01, Math.sin(ang) * 0.01).drag(0.96)
                    .life(16 + r.nextInt(14)).size(0.6f + r.nextFloat() * 0.3f, 1.0f)
                    .color(mulAlpha(col, 0.95), mulAlpha(col, 0)).blend(Blend.ALPHA)
                    .roll(r.nextFloat() * 6.28f, 0), scene);
        }
    }
}
