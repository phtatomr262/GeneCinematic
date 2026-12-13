package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import com.gene.cinematic.scene.Easing;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * projectile_trail：从高空落向某点的炮弹拖尾（只画拖尾和光，炮弹模型仍由服务器的 ArcartX 实体显示）。
 * 按时间插值：t=start 在 from，start+ticks 到 to。服务器炮弹是匀速 projectile，默认 linear 正好对得上。
 * 参数：from（默认 "@event+0,30,0"）、to（默认 "@event"）、ticks(40)、ease(linear)、color(#A8D8FF)、width(0.35)、length(8)
 */
public final class ProjectileTrailEffect extends Effect {

    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 40) + 4;
    }

    private Vec3 from(float pt) {
        Vec3 v = posRef("from") != null ? pos("from", pt) : null;
        if (v == null) {
            Vec3 to = to(pt);
            return to == null ? null : to.add(0, 30, 0);
        }
        return v;
    }

    private Vec3 to(float pt) {
        Vec3 v = posRef("to") != null ? pos("to", pt) : null;
        if (v != null) return v;
        return ctx.eventPos() != null ? ctx.eventPos() : null;
    }

    private Vec3 headAt(double t, Vec3 a, Vec3 b) {
        double ticks = Math.max(1, p.num("ticks", 40, t));
        double k = Easing.of(p.str("ease", "linear")).apply(Math.min(1, age(t) / ticks));
        return a.add(b.subtract(a).scale(k));
    }

    @Override
    public void tick(int now) {
        Vec3 a = from(0), b = to(0);
        if (a == null || b == null || age(now) > p.num("ticks", 40, now)) return;
        Vec3 h = headAt(now, a, b);
        int col = color("color", 0xFFA8D8FF, now);
        int n = PixelParticles.scaled(3, r);
        for (int i = 0; i < n; i++) {
            PixelParticles.add(new Particle(r.nextBoolean() ? Sprite.STAR : Sprite.EMBER, h.x + r.nextGaussian() * 0.15, h.y + r.nextDouble() * 0.6, h.z + r.nextGaussian() * 0.15)
                    .vel(r.nextGaussian() * 0.02, 0.02, r.nextGaussian() * 0.02).life(10 + r.nextInt(8)).size(0.18f, 0.03f).frame(r.nextInt(4))
                    .color(0xFFFFFFFF, mulAlpha(col, 0)), scene);
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 a = from(rc.partial()), b = to(rc.partial());
        if (a == null || b == null) return;
        double ticks = Math.max(1, p.num("ticks", 40, t));
        double over = age(t) - ticks;
        Vec3 h = headAt(t, a, b);
        Vec3 dir = b.subtract(a);
        double total = dir.length();
        if (total < 0.01) return;
        Vec3 unit = dir.scale(1 / total);
        double len = Math.min(p.num("length", 8, t), h.distanceTo(a));
        if (over > 0) len *= Math.max(0, 1 - over / 4); // 落地后尾巴迅速收掉
        if (len < 0.05) return;
        Vec3 tail = h.subtract(unit.scale(len));
        int col = color("color", 0xFFA8D8FF, t);
        double width = p.num("width", 0.35, t);
        int n = 8;
        List<Vec3> pts = new ArrayList<>(n);
        float[] w = new float[n], wb = new float[n];
        int[] c = new int[n], cb = new int[n];
        for (int i = 0; i < n; i++) {
            double k = (double) i / (n - 1);   // 0 = 头
            pts.add(h.add(tail.subtract(h).scale(k)));
            w[i] = (float) (width * (1 - k * 0.8));
            wb[i] = w[i] * 3.5f;
            c[i] = mulAlpha(lerpColor(0xFFFFFFFF, col, k), 1 - k);
            cb[i] = mulAlpha(col, (1 - k) * 0.35);
        }
        rc.ribbon(Sprite.GLOW, Blend.ADD, pts, wb, cb, 0, 2);
        rc.ribbon(Sprite.BEAM_CORE, Blend.ADD, pts, w, c, 0, 1);
        if (over <= 0) rc.billboard(Sprite.GLOW, 0, Blend.ADD, h.x, h.y, h.z, (float) (width * 2.2), 0, col);
    }
}
