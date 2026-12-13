package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import com.gene.cinematic.scene.Easing;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;

/**
 * trail：跟随实体的像素光带拖尾（阿克塞尔飞入 BOSS 胸口）。
 * follow = "@entity:axel+0,1.2,0"（服务器 bind 事件绑定的实体 ID）；实体不在（中途加入、没绑定）时，
 * 按 from -> to 在 ticks 刻内插值（ease）走一遍预设路径，效果一样。
 *
 * 参数：follow、from、to、ticks(60)、ease(ease_in)、width(0.6)、color(#FF2020)、length(6 格)、embers(每刻 2)
 */
public final class TrailEffect extends Effect {

    private final LinkedList<Vec3> hist = new LinkedList<>();
    private final Random r = new Random();

    @Override
    public void init() {
        r.setSeed(seed);
    }

    private Vec3 head(float pt, double t) {
        Vec3 h = posRef("follow") != null ? pos("follow", pt) : null;
        if (h != null) return h;
        Vec3 a = pos("from", pt), b = pos("to", pt);
        if (a == null || b == null) return null;
        double ticks = Math.max(1, p.num("ticks", 60, t));
        double k = Easing.of(p.str("ease", "ease_in")).apply(Math.min(1, age(t) / ticks));
        if (age(t) > ticks) return null; // 路径走完，拖尾自然收尾
        return a.add(b.subtract(a).scale(k));
    }

    @Override
    public void tick(int now) {
        Vec3 h = head(0, now);
        double maxLen = p.num("length", 6, now);
        if (h != null) {
            if (hist.isEmpty() || hist.getFirst().distanceToSqr(h) > 0.0004) hist.addFirst(h);
            int col = color("color", 0xFFFF2020, now);
            int n = PixelParticles.scaled(p.num("embers", 2, now), r);
            for (int i = 0; i < n; i++) {
                PixelParticles.add(new Particle(r.nextBoolean() ? Sprite.EMBER : Sprite.SPARK, h.x + r.nextGaussian() * 0.2, h.y + r.nextGaussian() * 0.2, h.z + r.nextGaussian() * 0.2)
                        .vel(r.nextGaussian() * 0.02, r.nextGaussian() * 0.02, r.nextGaussian() * 0.02).life(14 + r.nextInt(10))
                        .size(0.16f, 0.03f).frame(r.nextInt(4)).color(lerpColor(0xFFFFFFFF, col, 0.5), mulAlpha(col, 0)), scene);
            }
        } else if (!hist.isEmpty()) {
            hist.removeLast(); // 源头没了：尾巴往前收
            if (!hist.isEmpty()) hist.removeLast();
        }
        // 截断到最大长度
        double acc = 0;
        Vec3 prev = null;
        int keep = 0;
        for (Vec3 v : hist) {
            if (prev != null) acc += prev.distanceTo(v);
            if (acc > maxLen) break;
            prev = v;
            keep++;
        }
        while (hist.size() > Math.max(keep, 1)) hist.removeLast();
    }

    @Override
    public void render(RenderCtx rc, double t) {
        if (hist.isEmpty()) return;
        List<Vec3> pts = new ArrayList<>(hist.size() + 1);
        Vec3 h = head(rc.partial(), t);
        if (h != null) pts.add(h);
        pts.addAll(hist);
        if (pts.size() < 2) return;
        int n = pts.size();
        double width = p.num("width", 0.6, t);
        int col = color("color", 0xFFFF2020, t);
        float[] w = new float[n], wc = new float[n], wb = new float[n];
        int[] c = new int[n], cc = new int[n], cb = new int[n];
        for (int i = 0; i < n; i++) {
            double k = 1 - (double) i / (n - 1);   // 头 1 -> 尾 0
            w[i] = (float) (width * (0.2 + 0.8 * k));
            wc[i] = w[i] * 0.4f;
            wb[i] = w[i] * 3;
            c[i] = mulAlpha(col, k);
            cc[i] = mulAlpha(0xFFFFE0E0, k);
            cb[i] = mulAlpha(col, k * 0.3);
        }
        if (Quality.bloom()) rc.ribbon(Sprite.GLOW, Blend.ADD, pts, wb, cb, 0, 2);
        rc.ribbon(Sprite.BEAM_FLOW, Blend.ADD, pts, w, c, -t * 0.2, 1);
        rc.ribbon(Sprite.BEAM_CORE, Blend.ADD, pts, wc, cc, 0, 1);
        Vec3 hd = pts.get(0);
        rc.billboard(Sprite.GLOW, 0, Blend.ADD, hd.x, hd.y, hd.z, (float) (width * 1.6), 0, mulAlpha(col, 0.8));
    }
}
