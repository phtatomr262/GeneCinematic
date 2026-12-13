package com.gene.cinematic.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 效果参数：JSON 里写的初始值 + 时间轴上的 animate / set 段。
 * 任意数值、颜色、坐标数组都能做插值；求值只依赖「场景时间」，所以从任意一秒开始播放（seek）都是对的。
 *
 * 数值统一存成 double[]：数字 [v]，颜色 [a, r, g, b]（0~255），数组原样。
 */
public final class ParamSet {

    private record Seg(double start, double ticks, double[] from, double[] to, Easing ease) {}

    private final JsonObject base;
    private final Map<String, List<Seg>> anim = new HashMap<>();
    private final Map<String, double[]> baseCache = new HashMap<>();

    public ParamSet(JsonObject base) {
        this.base = base == null ? new JsonObject() : base;
    }

    public JsonObject json() {
        return base;
    }

    public boolean has(String k) {
        return base.has(k) || anim.containsKey(k);
    }

    public JsonElement raw(String k) {
        return base.get(k);
    }

    public String str(String k, String def) {
        JsonElement e = base.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    public boolean bool(String k, boolean def) {
        JsonElement e = base.get(k);
        if (e == null || !e.isJsonPrimitive()) return def;
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isBoolean()) return p.getAsBoolean();
        if (p.isNumber()) return p.getAsDouble() != 0;
        return Boolean.parseBoolean(p.getAsString());
    }

    public int integer(String k, int def) {
        return (int) Math.round(num(k, def, 0));
    }

    /** 不随时间变化的数值。 */
    public double num(String k, double def) {
        return num(k, def, 0);
    }

    /** t 时刻的数值（场景刻，可带小数）。 */
    public double num(String k, double def, double t) {
        double[] v = value(k, t, new double[]{def});
        return v.length > 0 ? v[0] : def;
    }

    /** t 时刻的颜色，返回 ARGB。 */
    public int color(String k, int defArgb, double t) {
        double[] d = new double[]{defArgb >>> 24 & 255, defArgb >> 16 & 255, defArgb >> 8 & 255, defArgb & 255};
        double[] v = value(k, t, d);
        if (v.length != 4) return defArgb;
        return clamp255(v[0]) << 24 | clamp255(v[1]) << 16 | clamp255(v[2]) << 8 | clamp255(v[3]);
    }

    public double[] vec(String k, double[] def, double t) {
        return value(k, t, def);
    }

    /** [最小, 最大] 区间参数，写一个数时两端相同。 */
    public double[] range(String k, double min, double max) {
        JsonElement e = base.get(k);
        if (e != null && e.isJsonArray() && e.getAsJsonArray().size() >= 2) {
            JsonArray a = e.getAsJsonArray();
            return new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble()};
        }
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            double v = e.getAsDouble();
            return new double[]{v, v};
        }
        return new double[]{min, max};
    }

    private static int clamp255(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }

    // ------------------------------------------------------------------ 插值

    /** 在 start 时刻起、ticks 刻内，把 key 从 from（可为空 = 当时的值）变到 to。 */
    public void animate(String key, double[] from, double[] to, double start, double ticks, Easing ease) {
        anim.computeIfAbsent(key, k -> new ArrayList<>()).add(new Seg(start, Math.max(0, ticks), from, to, ease));
        anim.get(key).sort((a, b) -> Double.compare(a.start, b.start));
    }

    /** 解析 animate / set 写法：值可以是 目标值，或 [起始值, 目标值]。 */
    public void animateJson(String key, JsonElement value, double start, double ticks, Easing ease) {
        double[] from = null;
        double[] to;
        if (value.isJsonArray() && value.getAsJsonArray().size() == 2 && isScalar(value.getAsJsonArray().get(0))
                && isScalar(value.getAsJsonArray().get(1))) {
            from = parse(value.getAsJsonArray().get(0));
            to = parse(value.getAsJsonArray().get(1));
        } else if (value.isJsonArray() && value.getAsJsonArray().size() == 2 && value.getAsJsonArray().get(0).isJsonArray()) {
            from = parse(value.getAsJsonArray().get(0));
            to = parse(value.getAsJsonArray().get(1));
        } else {
            to = parse(value);
        }
        if (to == null) return;
        animate(key, from, to, start, ticks, ease);
    }

    private static boolean isScalar(JsonElement e) {
        return e.isJsonPrimitive();
    }

    private double[] value(String k, double t, double[] def) {
        double[] v = baseCache.computeIfAbsent(k, key -> {
            JsonElement e = base.get(key);
            return e == null ? null : parse(e);
        });
        if (v == null) v = def;
        List<Seg> segs = anim.get(k);
        if (segs == null || segs.isEmpty()) return v;
        double[] cur = v;
        for (int i = 0; i < segs.size(); i++) {
            Seg s = segs.get(i);
            if (s.start > t) break;
            double[] from = s.from != null ? s.from : cur;
            double p = s.ticks <= 0 ? 1 : s.ease.apply((t - s.start) / s.ticks);
            // 下一段开始前，这一段的值就是 cur；下一段若在本段结束前开始，以下一段开始时刻的值为起点
            double[] out = lerp(from, s.to, p);
            if (i + 1 < segs.size() && segs.get(i + 1).start <= t) {
                Seg n = segs.get(i + 1);
                double pn = s.ticks <= 0 ? 1 : s.ease.apply((n.start - s.start) / s.ticks);
                cur = lerp(from, s.to, pn);
            } else {
                cur = out;
            }
        }
        return cur;
    }

    private static double[] lerp(double[] a, double[] b, double p) {
        int n = Math.min(a.length, b.length);
        if (n == 0) return b;
        double[] r = new double[n];
        for (int i = 0; i < n; i++) r[i] = a[i] + (b[i] - a[i]) * p;
        return r;
    }

    /** 数字、#RRGGBB / #AARRGGBB 颜色、数字数组。 */
    public static double[] parse(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isNumber()) return new double[]{p.getAsDouble()};
            if (p.isBoolean()) return new double[]{p.getAsBoolean() ? 1 : 0};
            String s = p.getAsString().trim();
            if (s.startsWith("#")) {
                int argb = parseColor(s);
                return new double[]{argb >>> 24 & 255, argb >> 16 & 255, argb >> 8 & 255, argb & 255};
            }
            try {
                return new double[]{Double.parseDouble(s)};
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            double[] r = new double[a.size()];
            for (int i = 0; i < a.size(); i++) {
                if (!a.get(i).isJsonPrimitive()) return null;
                r[i] = a.get(i).getAsDouble();
            }
            return r;
        }
        return null;
    }

    public static int parseColor(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        long v = Long.parseLong(h, 16);
        if (h.length() <= 6) v |= 0xFF000000L;
        return (int) v;
    }
}
