package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * beam：两点之间的像素光束（面朝相机的带状网格 + 32px 流动贴图），UV 滚动表示能量流向（from -> to），带泛光。
 *
 * 参数：from、to、width(0.15)、color(#FF2020)、core_color(#FFD0D0)、texture、core_texture、tile(1.0 格一张图)、
 *      uv_speed(1.5 格/秒)、bloom(1.0)、jitter(0.03 抖动)、grow(10 刻射出)、start_frac(0)、end_frac(1)、
 *      dots(6 个流动亮点)、dot_size(0.16)、flicker(0/1 不稳定断续)、flicker_off(2 刻)、alpha(1)
 * 以上数值、颜色都可以在时间轴里 animate（加粗、变色、收回）。
 */
public final class BeamEffect extends Effect {

    private Sprite flow, core;
    private double flowDist;     // 累计流动距离（格），速度变化时不跳
    private double lastSpeed;

    @Override
    public void init() {
        flow = Sprite.of(p.str("texture", null), Sprite.BEAM_FLOW, p.integer("texture_frames", 1));
        core = Sprite.of(p.str("core_texture", null), Sprite.BEAM_CORE, 1);
        // 中途开始时，按当前速度估算已经流过的距离
        flowDist = p.num("uv_speed", 1.5, start) / 20.0 * Math.max(0, scene.now() - start);
    }

    @Override
    public void tick(int now) {
        lastSpeed = p.num("uv_speed", 1.5, now) / 20.0;
        flowDist += lastSpeed;
    }

    private boolean flickerOff(double t) {
        if (p.num("flicker", 0, t) < 0.5) return false;
        int period = 30; // 平均每 1.5 秒断一次
        long slot = (long) Math.floor((t - start) / period);
        double offAt = 4 + hash01(seed, slot) * (period - 8);
        double inSlot = (t - start) - slot * period;
        return inSlot >= offAt && inSlot < offAt + p.num("flicker_off", 2, t);
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 a = pos("from", rc.partial());
        Vec3 b = pos("to", rc.partial());
        if (a == null || b == null) return;
        if (flickerOff(t)) return;
        double len = a.distanceTo(b);
        if (len < 0.01) return;

        double grow = p.num("grow", 10, t);
        double head = Math.min(p.num("end_frac", 1, t), grow <= 0 ? 1 : Math.min(1, age(t) / grow));
        double tail = Math.max(0, p.num("start_frac", 0, t));
        if (head <= tail) return;

        double width = p.num("width", 0.15, t);
        double alpha = p.num("alpha", 1, t);
        int color = mulAlpha(color("color", 0xFFFF2020, t), alpha);
        int coreColor = mulAlpha(color("core_color", 0xFFFFD0D0, t), alpha);
        double jitter = p.num("jitter", 0.03, t);
        double tile = p.num("tile", 1.0, t);
        double flowNow = flowDist + lastSpeed * rc.partial();

        // 沿光束分段（每 0.5 格一段），段上加像素级抖动（每 2 刻换一次，像不稳定电流）
        int segs = Math.max(2, (int) Math.ceil(len * (head - tail) / 0.5));
        Vec3 dir = b.subtract(a);
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        long jSlot = (long) Math.floor(t / 2);
        List<Vec3> pts = new ArrayList<>(segs + 1);
        for (int i = 0; i <= segs; i++) {
            double f = tail + (head - tail) * i / segs;
            Vec3 pt = a.add(dir.scale(f));
            if (jitter > 0 && i > 0 && i < segs) {
                double jx = (hash01(seed + i, jSlot) - 0.5) * 2 * jitter;
                double jy = (hash01(seed - i, jSlot) - 0.5) * 2 * jitter;
                pt = pt.add(side.scale(jx)).add(up.scale(jy));
            }
            pts.add(pt);
        }
        int n = pts.size();
        float[] w = new float[n], wc = new float[n], wb = new float[n];
        int[] c = new int[n], cc = new int[n], cb = new int[n];
        double bloom = p.num("bloom", 1.0, t);
        for (int i = 0; i < n; i++) {
            w[i] = (float) width;
            wc[i] = (float) (width * 0.45);
            wb[i] = (float) (width * (3 + bloom * 2));
            c[i] = color;
            cc[i] = coreColor;
            cb[i] = mulAlpha(color, 0.28 * Math.min(2, bloom));
        }
        // 从 from 往 to 流：U 起点随流动距离减小（贴图向 to 方向移动）
        double uStart = -flowNow / tile + tail * len / tile;
        if (bloom > 0 && Quality.bloom()) rc.ribbon(Sprite.GLOW, Blend.ADD, pts, wb, cb, 0, Math.max(0.5, width * 6));
        rc.ribbon(flow, Blend.ADD, pts, w, c, uStart, tile);
        rc.ribbon(core, Blend.ADD, pts, wc, cc, uStart, tile);

        // 流动亮点：一串向 to 方向移动的像素点
        int dots = p.integer("dots", 6);
        float dotSize = (float) (p.num("dot_size", 0.16, t) * Math.max(1, width / 0.15 * 0.6));
        for (int k = 0; k < dots; k++) {
            double f = ((double) k / dots + flowNow / len) % 1.0;
            if (f < tail || f > head) continue;
            Vec3 d = a.add(dir.scale(f));
            rc.billboard(Sprite.EMBER, 1, Blend.ADD, d.x, d.y, d.z, dotSize, 0, coreColor);
        }
        // 头部亮点（射出过程中）
        if (head < 1 && head > tail) {
            Vec3 h = a.add(dir.scale(head));
            rc.billboard(Sprite.GLOW, 0, Blend.ADD, h.x, h.y, h.z, (float) (width * 5), 0, color);
        }
    }
}
