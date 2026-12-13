package com.gene.cinematic.fx;

import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.scene.EffectContext;
import com.gene.cinematic.scene.ParamSet;
import com.gene.cinematic.scene.PosRef;
import com.gene.cinematic.scene.SceneInstance;
import com.google.gson.JsonElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 所有效果的基类：开始 / 每刻更新 / 每帧渲染 / 结束。参数全部来自场景 JSON（ParamSet，可做插值）。
 *
 * 时间都是「场景刻」：start = 效果开始的刻，t = 当前场景时间（带小数，用于平滑插值）。
 * until（结束刻）由 JSON 指定；不写则用 naturalDuration()（一次性效果播完即结束）。
 */
public abstract class Effect {

    protected String type;
    protected String id;
    protected SceneInstance scene;
    protected EffectContext ctx;
    protected ParamSet p;
    protected int start;
    protected int until = -1;
    protected long seed;
    private final Map<String, PosRef> posCache = new HashMap<>();

    public final void setup(String type, String id, SceneInstance scene, EffectContext ctx, ParamSet params, int start, int until, long seed) {
        this.type = type;
        this.id = id;
        this.scene = scene;
        this.ctx = ctx;
        this.p = params;
        this.start = start;
        this.until = until;
        this.seed = seed;
    }

    /** 创建后调用一次（已知道 start / until / 参数）。 */
    public void init() {}

    /** 不写 until 时效果持续多少刻；-1 = 一直持续到场景结束。 */
    public int naturalDuration() {
        return -1;
    }

    /** 中途加入（seek）时如果已经开始了一段时间，是否还要补出来。瞬时效果（闪光、震屏、声音）返回 false。 */
    public boolean lateJoinable() {
        return true;
    }

    public int endTick() {
        if (until >= 0) return until;
        int n = naturalDuration();
        return n < 0 ? Integer.MAX_VALUE : start + n;
    }

    public void forceEnd(int tick) {
        until = tick;
    }

    /** 每个客户端刻（20 Hz）。 */
    public void tick(int now) {}

    /** 世界内渲染（每帧）。 */
    public void render(RenderCtx rc, double t) {}

    /** 镜头 / 后处理 / HUD 状态（每帧，渲染之前）。 */
    public void frame(FrameState fs, double t) {}

    /** 屏幕覆盖层（每帧，GUI 阶段）。 */
    public void overlay(GuiGraphics g, int w, int h, double t) {}

    public void dispose() {}

    // ------------------------------------------------------------------ 工具

    public String id() { return id; }
    public String type() { return type; }
    public ParamSet params() { return p; }
    public int start() { return start; }

    protected double age(double t) {
        return t - start;
    }

    /** 读取坐标参数（缓存解析结果）。找不到实体 / 命名点时返回 fallback 参数，再不行返回锚点。 */
    protected Vec3 pos(String key, float partial) {
        PosRef ref = posRef(key);
        if (ref == null) return key.equals("pos") ? scene.anchor() : null;
        Vec3 v = ref.resolve(scene, ctx, partial);
        if (v == null && p.has(key + "_fallback")) {
            PosRef fb = posRef(key + "_fallback");
            if (fb != null) v = fb.resolve(scene, ctx, partial);
        }
        return v;
    }

    protected PosRef posRef(String key) {
        if (posCache.containsKey(key)) return posCache.get(key);
        JsonElement e = p.raw(key);
        PosRef r = null;
        try {
            r = PosRef.parse(e);
        } catch (RuntimeException ignored) {
        }
        posCache.put(key, r);
        return r;
    }

    protected int color(String k, int def, double t) {
        return p.color(k, def, t);
    }

    protected Random rng(long salt) {
        return new Random(seed * 6364136223846793005L + salt * 1442695040888963407L);
    }

    /** 渐入渐出包络：0 -> 1（fadeIn 刻）保持 -> 0（在 endTick 前 fadeOut 刻开始）。 */
    protected double envelope(double t, double fadeIn, double fadeOut) {
        double a = age(t);
        double in = fadeIn <= 0 ? 1 : Math.min(1, Math.max(0, a / fadeIn));
        int end = endTick();
        double out = 1;
        if (end != Integer.MAX_VALUE && fadeOut > 0) out = Math.min(1, Math.max(0, (end - t) / fadeOut));
        return Math.min(in, out);
    }

    public static int mulAlpha(int argb, double a) {
        int al = (int) Math.max(0, Math.min(255, (argb >>> 24) * a));
        return (argb & 0x00FFFFFF) | (al << 24);
    }

    public static int lerpColor(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
        int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
        return (int) (aa + (ba - aa) * t) << 24 | (int) (ar + (br - ar) * t) << 16 | (int) (ag + (bg - ag) * t) << 8 | (int) (ab + (bb - ab) * t);
    }

    /** 确定性哈希随机数 [0,1)。 */
    public static double hash01(long a, long b) {
        long x = a * 0x9E3779B97F4A7C15L ^ (b + 0x632BE59BD9B4E019L) * 0xC2B2AE3D27D4EB4FL;
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 27;
        return (x >>> 11) * 0x1.0p-53;
    }
}
