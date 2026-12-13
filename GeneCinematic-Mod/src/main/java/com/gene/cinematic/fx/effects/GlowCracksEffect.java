package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * glow_cracks：BOSS 体表缝隙透出的红光，按心跳节奏脉冲（亮-亮-暗），周期可以随时间缩短。
 *
 * 不读取、不修改 ArcartX 模型：在 BOSS 身体所在的圆柱体表面放一组像素裂纹光条 + 胸口光晕 + 飘散火星，
 * 跟随 follow 实体（或固定在 pos）。
 *
 * 参数：pos（圆柱底部中心）/ follow、radius(4.5)、height(14)、color(#FF2A1A)、pulse_period(24 刻，可 animate)、
 *      intensity(1)、cracks(40)、embers(每秒 8)、chest([0, 11, 0] 光晕位置，相对 pos)、chest_size(2.5)
 */
public final class GlowCracksEffect extends Effect {

    private record Crack(List<Vec3> local, float width) {}

    private final List<Crack> cracks = new ArrayList<>();
    private final Random r = new Random();
    private double phase;
    private double acc;

    @Override
    public void init() {
        r.setSeed(seed);
        Random g = new Random(seed ^ 0x5DEECE66DL);
        int n = p.integer("cracks", 40);
        double rad = p.num("radius", 4.5), h = p.num("height", 14);
        for (int i = 0; i < n; i++) {
            double a = g.nextDouble() * Math.PI * 2;
            double y = h * (0.15 + g.nextDouble() * 0.8);
            double rr = rad * (0.85 + g.nextDouble() * 0.2);
            List<Vec3> pts = new ArrayList<>();
            int segs = 3 + g.nextInt(3);
            double len = 0.6 + g.nextDouble() * 1.4;
            for (int s = 0; s <= segs; s++) {
                double aa = a + (g.nextDouble() - 0.5) * 0.12;
                double yy = y + (s - segs / 2.0) * len / segs + (g.nextDouble() - 0.5) * 0.2;
                pts.add(new Vec3(Math.cos(aa) * rr, yy, Math.sin(aa) * rr));
            }
            cracks.add(new Crack(pts, 0.08f + g.nextFloat() * 0.1f));
        }
        for (int k = start; k < scene.now(); k++) phase += 1.0 / Math.max(2, p.num("pulse_period", 24, k));
    }

    private Vec3 base(float pt) {
        Vec3 c = pos("follow", pt);
        if (c == null) c = pos("pos", pt);
        return c;
    }

    /** 心跳：一大一小两下，然后暗下去。 */
    private static double heartbeat(double f) {
        f = f - Math.floor(f);
        double a = Math.exp(-Math.pow((f - 0.05) / 0.07, 2));
        double b = 0.65 * Math.exp(-Math.pow((f - 0.26) / 0.07, 2));
        return Math.min(1, a + b);
    }

    @Override
    public void tick(int now) {
        phase += 1.0 / Math.max(2, p.num("pulse_period", 24, now));
        Vec3 c = base(0);
        if (c == null) return;
        int col = color("color", 0xFFFF2A1A, now);
        acc += p.num("embers", 8, now) / 20.0;
        int n = PixelParticles.scaled(Math.floor(acc), r);
        acc -= Math.floor(acc);
        for (int i = 0; i < n && !cracks.isEmpty(); i++) {
            Crack ck = cracks.get(r.nextInt(cracks.size()));
            Vec3 lp = ck.local.get(r.nextInt(ck.local.size()));
            Vec3 out = new Vec3(lp.x, 0, lp.z).normalize();
            PixelParticles.add(new Particle(Sprite.EMBER, c.x + lp.x, c.y + lp.y, c.z + lp.z)
                    .vel(out.x * 0.03 + r.nextGaussian() * 0.01, 0.02 + r.nextDouble() * 0.04, out.z * 0.03 + r.nextGaussian() * 0.01)
                    .drag(0.97).life(30 + r.nextInt(30)).size(0.1f + r.nextFloat() * 0.06f, 0.02f).frame(r.nextInt(4))
                    .color(lerpColor(0xFFFFD0A0, col, 0.5), mulAlpha(col, 0)), scene);
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = base(rc.partial());
        if (c == null) return;
        double env = envelope(t, 20, 10);
        double cur = phase + rc.partial() / Math.max(2, p.num("pulse_period", 24, t));
        double beat = heartbeat(cur);
        double k = p.num("intensity", 1, t) * env * (0.3 + 0.7 * beat);
        int col = color("color", 0xFFFF2A1A, t);
        int hot = lerpColor(col, 0xFFFFE0C0, beat * 0.5);
        for (Crack ck : cracks) {
            List<Vec3> pts = new ArrayList<>(ck.local.size());
            for (Vec3 v : ck.local) pts.add(c.add(v));
            int n = pts.size();
            float[] w = new float[n], wb = new float[n];
            int[] cs = new int[n], cb = new int[n];
            for (int i = 0; i < n; i++) {
                w[i] = ck.width;
                wb[i] = ck.width * 5;
                cs[i] = mulAlpha(hot, k);
                cb[i] = mulAlpha(col, k * 0.35);
            }
            rc.ribbon(Sprite.GLOW, Blend.ADD, pts, wb, cb, 0, 2);
            rc.ribbon(Sprite.BOLT, Blend.ADD, pts, w, cs, 0, 1);
        }
        double[] chest = p.vec("chest", new double[]{0, 11, 0}, t);
        if (chest.length == 3) {
            float size = (float) (p.num("chest_size", 2.5, t) * (0.7 + 0.5 * beat));
            rc.billboard(Sprite.GLOW, 0, Blend.ADD, c.x + chest[0], c.y + chest[1], c.z + chest[2], size, 0, mulAlpha(col, k * 0.8));
            rc.billboard(Sprite.GLOW, 0, Blend.ADD, c.x + chest[0], c.y + chest[1], c.z + chest[2], size * 0.4f, 0, mulAlpha(0xFFFFE0D0, k));
        }
    }
}
