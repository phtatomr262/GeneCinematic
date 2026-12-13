package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * heat_haze：区域热浪扭曲（屏幕空间，像素量化）。后处理关闭时（低画质 / 光影）改为上升的淡色像素热气。
 * 参数：pos、radius(1.6)、strength(0.15)、height(1.2 扭曲中心离地高度)
 */
public final class HeatHazeEffect extends Effect {

    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public void frame(FrameState fs, double t) {
        if (!Quality.postFx()) return;
        Vec3 c = pos("pos", (float) (t - Math.floor(t)));
        if (c == null) return;
        double env = envelope(t, 10, 10);
        fs.hazes.add(new FrameState.Distort(c.add(0, p.num("height", 1.2, t), 0), p.num("radius", 1.6, t), p.num("strength", 0.15, t) * env));
    }

    @Override
    public void tick(int now) {
        if (Quality.postFx()) return;
        Vec3 c = pos("pos", 0);
        if (c == null || r.nextDouble() > 0.4) return;
        double radius = p.num("radius", 1.6, now);
        double a = r.nextDouble() * Math.PI * 2;
        double gy = Ground.top(c.x, c.y, c.z);
        PixelParticles.add(new Particle(Sprite.GLOW, c.x + Math.cos(a) * radius * r.nextDouble(), gy + 0.2, c.z + Math.sin(a) * radius * r.nextDouble())
                .vel(0, 0.04, 0).drag(1).life(24).size(0.25f, 0.4f).color(0x30FF8060, 0x00FF8060).blend(Blend.ADD), scene);
    }
}
