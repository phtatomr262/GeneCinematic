package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.scene.PosRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * camera：演出镜头（一镜到底）。按关键帧平滑移动镜头，镜头始终看向关键帧的 look 点。
 * 开头从玩家自己的视角平滑过渡进来，结尾平滑过渡回玩家视角；中途加入的玩家也会先过渡再接上。
 * 只改「画面从哪里看」，不移动玩家、不改服务器上的任何东西。玩家可以在 MOD 设置里关掉（cinematicCamera）。
 *
 * 参数：
 *   keys        关键帧数组，每帧 { "t": 刻（相对效果开始）, "pos": 坐标, "look": 坐标,
 *                                  "roll": 度(0), "fov": 度(不写 = 玩家自己的 FOV),
 *                                  "pos_fallback" / "look_fallback": 实体找不到时用的坐标 }
 *               坐标写法和其他效果一样：@命名点、@命名点+dx,dy,dz、@anchor+dx,dy,dz、@entity:名字
 *   blend_in    开头从玩家视角过渡进来的刻数（40）
 *   blend_out   结尾过渡回玩家视角的刻数（40）
 *   lock_move   演出镜头期间屏蔽移动按键（true；只是本地输入，跳过键照常可用）
 *   avoid_walls 镜头卡进方块时往 look 点方向拉出来（true）
 *   max_distance 玩家离锚点超过这么远就不接管（128）
 */
public final class CameraEffect extends Effect {

    private record Key(double t, PosRef pos, PosRef posFb, PosRef look, PosRef lookFb, double roll, double fov) {}

    private final List<Key> keys = new ArrayList<>();
    private double firstSeen = Double.NaN;

    @Override
    public void init() {
        JsonElement arr = p.raw("keys");
        if (arr == null || !arr.isJsonArray()) return;
        for (JsonElement el : (JsonArray) arr) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            try {
                keys.add(new Key(o.get("t").getAsDouble(), PosRef.parse(o.get("pos")), PosRef.parse(o.get("pos_fallback")),
                        PosRef.parse(o.get("look")), PosRef.parse(o.get("look_fallback")),
                        o.has("roll") ? o.get("roll").getAsDouble() : 0, o.has("fov") ? o.get("fov").getAsDouble() : 0));
            } catch (RuntimeException ignored) {
                // 写错的关键帧跳过（加载 JSON 时会提示）
            }
        }
        keys.sort((a, b) -> Double.compare(a.t, b.t));
    }

    private Vec3 resolve(PosRef r, PosRef fb, Vec3 prev, float partial) {
        Vec3 v = r == null ? null : r.resolve(scene, ctx, partial);
        if (v == null && fb != null) v = fb.resolve(scene, ctx, partial);
        if (v == null) v = prev != null ? prev : scene.anchor();
        return v;
    }

    /** 非均匀时间的三次 Hermite（Catmull-Rom 切线），速度连续、不会在关键帧处顿一下；首尾切线为 0（缓入缓出）。 */
    private static double[] hermite(double[] ts, Vec3[] ps, double t) {
        int n = ps.length;
        if (n == 1 || t <= ts[0]) return new double[]{ps[0].x, ps[0].y, ps[0].z};
        if (t >= ts[n - 1]) return new double[]{ps[n - 1].x, ps[n - 1].y, ps[n - 1].z};
        int i = 0;
        while (i < n - 2 && t > ts[i + 1]) i++;
        double h = Math.max(1e-6, ts[i + 1] - ts[i]);
        double u = (t - ts[i]) / h;
        Vec3 m0 = tangent(ts, ps, i), m1 = tangent(ts, ps, i + 1);
        double u2 = u * u, u3 = u2 * u;
        double h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
        Vec3 a = ps[i], b = ps[i + 1];
        return new double[]{
                h00 * a.x + h10 * h * m0.x + h01 * b.x + h11 * h * m1.x,
                h00 * a.y + h10 * h * m0.y + h01 * b.y + h11 * h * m1.y,
                h00 * a.z + h10 * h * m0.z + h01 * b.z + h11 * h * m1.z};
    }

    private static Vec3 tangent(double[] ts, Vec3[] ps, int i) {
        int n = ps.length;
        if (i == 0 || i == n - 1) return Vec3.ZERO;
        double dt = ts[i + 1] - ts[i - 1];
        if (dt <= 1e-6) return Vec3.ZERO;
        // 停留（前后两帧位置相同）时切线为 0，镜头稳稳停住
        return ps[i + 1].subtract(ps[i - 1]).scale(1.0 / dt);
    }

    private static double smooth(double x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    @Override
    public void frame(FrameState fs, double t) {
        if (keys.isEmpty() || !GcConfig.cinematicCamera()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (mc.player.position().distanceTo(scene.anchor()) > p.num("max_distance", 128)) return;

        if (Double.isNaN(firstSeen)) firstSeen = t;
        float partial = (float) (t - Math.floor(t));
        double local = t - start;

        int n = keys.size();
        double[] ts = new double[n];
        Vec3[] pp = new Vec3[n], ll = new Vec3[n];
        Vec3 prevP = null, prevL = null;
        for (int i = 0; i < n; i++) {
            Key k = keys.get(i);
            ts[i] = k.t;
            pp[i] = prevP = resolve(k.pos, k.posFb, prevP, partial);
            ll[i] = prevL = resolve(k.look, k.lookFb, prevL, partial);
        }
        double[] cp = hermite(ts, pp, local);
        double[] cl = hermite(ts, ll, local);
        Vec3 pos = new Vec3(cp[0], cp[1], cp[2]);
        Vec3 look = new Vec3(cl[0], cl[1], cl[2]);

        // roll / fov 线性插值
        double roll = 0, fov = 0;
        for (int i = 0; i < n - 1; i++) {
            Key a = keys.get(i), b = keys.get(i + 1);
            if (local >= a.t && local <= b.t) {
                double u = smooth((local - a.t) / Math.max(1e-6, b.t - a.t));
                roll = a.roll + (b.roll - a.roll) * u;
                fov = a.fov <= 0 || b.fov <= 0 ? (a.fov > 0 && u < 0.5 ? a.fov : b.fov > 0 && u >= 0.5 ? b.fov : 0) : a.fov + (b.fov - a.fov) * u;
                break;
            }
        }
        if (local >= keys.get(n - 1).t) {
            roll = keys.get(n - 1).roll;
            fov = keys.get(n - 1).fov;
        }

        double blendIn = p.num("blend_in", 40), blendOut = p.num("blend_out", 40);
        double inFrom = Math.max(start, firstSeen);
        double wIn = blendIn <= 0 ? 1 : smooth((t - inFrom) / blendIn);
        int end = endTick();
        double wOut = end == Integer.MAX_VALUE || blendOut <= 0 ? 1 : smooth((end - t) / blendOut);
        double w = Math.min(wIn, wOut);
        if (w <= 0) return;

        Vec3 d = look.subtract(pos);
        double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.max(1e-6, horiz)));

        if (w >= fs.camWeight) {
            fs.camWeight = w;
            fs.camPos = pos;
            fs.camLook = look;
            fs.camYaw = yaw;
            fs.camPitch = pitch;
            fs.camRoll = (float) roll;
            fs.camFov = fov;
            fs.camLockMove = p.bool("lock_move", true);
            fs.camAvoidWalls = p.bool("avoid_walls", true);
        }
    }
}
