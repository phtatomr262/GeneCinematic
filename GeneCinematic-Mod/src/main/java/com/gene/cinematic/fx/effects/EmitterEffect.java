package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * emitter：通用像素粒子发射器（烟柱、火星、光柱碎屑、尘土……）。
 * 参数：pos（或 follow）、sprite(smoke/ember/spark/star/dust/glow/shard)、rate(每秒 20)、burst(开始时一次性数量 0)、
 *      box([0.5,0.5,0.5] 生成区域半尺寸)、radius（写了就改为圆柱区域，配合 height）、height(0)、
 *      velocity([0,0.05,0])、spread(0.02 速度随机)、gravity(0)、drag(0.98)、life([20,40])、size([0.3,0.1])、
 *      color(#FFFFFF)、color_to（默认同色透明）、blend(add/alpha)、ticks（不写 until 时持续多久，默认 20）
 */
public final class EmitterEffect extends Effect {

    private final Random r = new Random();
    private double acc;
    private Sprite sprite;
    private Blend blend;

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 20);
    }

    @Override
    public void init() {
        r.setSeed(seed);
        sprite = Sprite.of(p.str("sprite", "smoke"), Sprite.SMOKE, p.integer("texture_frames", 1));
        blend = "alpha".equalsIgnoreCase(p.str("blend", sprite == Sprite.SMOKE || sprite == Sprite.DUST || sprite == Sprite.SHARD ? "alpha" : "add"))
                ? Blend.ALPHA : Blend.ADD;
        int burst = PixelParticles.scaled(p.num("burst", 0), r);
        if (burst > 0 && scene.now() - start <= 2) emit(start, burst);
    }

    @Override
    public void tick(int now) {
        acc += p.num("rate", 20, now) / 20.0;
        int n = PixelParticles.scaled(Math.floor(acc), r);
        acc -= Math.floor(acc);
        if (n > 0) emit(now, n);
    }

    private void emit(int now, int n) {
        Vec3 c = posRef("follow") != null ? pos("follow", 0) : pos("pos", 0);
        if (c == null) return;
        double[] box = p.vec("box", new double[]{0.5, 0.5, 0.5}, now);
        double radius = p.num("radius", -1, now), height = p.num("height", 0, now);
        double[] v = p.vec("velocity", new double[]{0, 0.05, 0}, now);
        double spread = p.num("spread", 0.02, now);
        double[] life = p.range("life", 20, 40);
        double[] size = p.range("size", 0.3, 0.1);
        int c0 = color("color", 0xFFFFFFFF, now);
        int c1 = p.has("color_to") ? color("color_to", c0, now) : mulAlpha(c0, 0);
        double grav = p.num("gravity", 0, now), drag = p.num("drag", 0.98, now);
        for (int i = 0; i < n; i++) {
            double x, y, z;
            if (radius >= 0) {
                double a = r.nextDouble() * Math.PI * 2, rr = radius * Math.sqrt(r.nextDouble());
                x = c.x + Math.cos(a) * rr;
                z = c.z + Math.sin(a) * rr;
                y = c.y + r.nextDouble() * height;
            } else {
                x = c.x + (r.nextDouble() * 2 - 1) * (box.length > 0 ? box[0] : 0.5);
                y = c.y + (r.nextDouble() * 2 - 1) * (box.length > 1 ? box[1] : 0.5);
                z = c.z + (r.nextDouble() * 2 - 1) * (box.length > 2 ? box[2] : 0.5);
            }
            Particle pt = new Particle(sprite, x, y, z)
                    .vel((v.length > 0 ? v[0] : 0) + r.nextGaussian() * spread, (v.length > 1 ? v[1] : 0) + r.nextGaussian() * spread,
                            (v.length > 2 ? v[2] : 0) + r.nextGaussian() * spread)
                    .gravity(grav).drag(drag).life((int) (life[0] + r.nextDouble() * (life[1] - life[0])))
                    .size((float) size[0], (float) size[1]).color(c0, c1).blend(blend)
                    .roll(r.nextFloat() * 6.28f, (r.nextFloat() - 0.5f) * 0.05f);
            if (sprite.frames() > 1 && sprite != Sprite.SMOKE) pt.frame(r.nextInt(sprite.frames()));
            PixelParticles.add(pt, scene);
        }
    }
}
