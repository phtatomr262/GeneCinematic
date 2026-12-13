package com.gene.cinematic.scene;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.fx.EffectRegistry;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一个正在播放的场景：时间轴播放器。
 *
 * 场景零点 zero = 「收到 PLAY 时的本地客户端刻 − elapsed」，之后按本地刻推进，不再等服务器逐个发事件。
 * 所有效果参数只依赖场景时间，所以从任意时刻开始（中途加入、重连、/gcinec preview 60）都是对的：
 *   - 已经过去的时间轴条目会一次性补处理；
 *   - 持续效果（光束、印记）如果还没结束就创建出来，参数直接是那一刻该有的样子；
 *   - 一次性效果（闪光、震屏、声音）迟到超过 5 刻就不补播。
 */
public final class SceneInstance {

    private record Pending(int at, JsonObject entry, EffectContext ctx) {}

    private static final java.util.regex.Pattern PLACEHOLDER = java.util.regex.Pattern.compile("^\\$([A-Za-z_][A-Za-z0-9_]*)([+-][0-9.]+)?$");

    private final SceneDef def;
    private final Vec3 anchor;
    private final long seed;
    private long zero;
    private final boolean local;

    private final List<Effect> active = new ArrayList<>();
    private final Map<String, Effect> named = new HashMap<>();
    private final List<Pending> pending = new ArrayList<>();
    private final Map<String, Integer> bindings = new HashMap<>();
    private final Set<String> warned = new HashSet<>();
    private int timelineIdx;
    private int autoId;
    private boolean skipped;
    private boolean finished;
    private int lastActivity;

    // 跳过投票（服务器发来）
    public boolean skipRequested;
    public int votesAgreed;
    public int votesTotal;

    public SceneInstance(SceneDef def, Vec3 anchor, long seed, long zero, boolean local) {
        this.def = def;
        this.anchor = anchor;
        this.seed = seed;
        this.zero = zero;
        this.local = local;
    }

    public SceneDef def() { return def; }
    public Vec3 anchor() { return anchor; }
    public long seed() { return seed; }
    public boolean local() { return local; }
    public boolean skipped() { return skipped; }
    public boolean finished() { return finished; }
    public List<Effect> effects() { return active; }

    public int now() {
        return (int) (SceneManager.clientTick() - zero);
    }

    public double time(float partial) {
        return now() + partial;
    }

    /** 服务器校时：偏差超过 maxDrift 刻就直接跳（不倒放）。 */
    public boolean resync(int elapsed, int maxDrift) {
        int drift = now() - elapsed;
        if (Math.abs(drift) <= maxDrift) return false;
        zero = SceneManager.clientTick() - elapsed;
        return true;
    }

    public boolean canSkip() {
        return def.skippable() && !def.eventOnly() && !skipped && !finished;
    }

    // ------------------------------------------------------------------ 绑定实体

    public void bind(String name, int entityId) {
        bindings.put(name, entityId);
    }

    public Entity boundEntity(String name) {
        Integer id = bindings.get(name);
        var level = Minecraft.getInstance().level;
        if (id == null || level == null) return null;
        Entity e = level.getEntity(id);
        return e != null && e.isAlive() ? e : null;
    }

    // ------------------------------------------------------------------ 每刻

    public void tick() {
        int now = now();
        if (!skipped && !def.eventOnly()) {
            List<JsonObject> tl = def.timeline();
            while (timelineIdx < tl.size()) {
                JsonObject e = tl.get(timelineIdx);
                int t = intOf(e.get("t"), 0);
                if (t > now) break;
                apply(e, EffectContext.TIMELINE, now);
                timelineIdx++;
            }
        }
        if (!pending.isEmpty()) {
            pending.sort((a, b) -> Integer.compare(a.at, b.at));
            while (!pending.isEmpty() && pending.get(0).at <= now) {
                Pending pd = pending.remove(0);
                apply(pd.entry, pd.ctx, now);
            }
        }
        for (int i = active.size() - 1; i >= 0; i--) {
            Effect e = active.get(i);
            if (now >= e.endTick()) {
                active.remove(i);
                if (e.id() != null && named.get(e.id()) == e) named.remove(e.id());
                e.dispose();
                continue;
            }
            if (now >= e.start()) {
                try {
                    e.tick(now);
                } catch (RuntimeException ex) {
                    warnOnce("tick:" + e.id(), "效果 " + e.type() + "(" + e.id() + ") 更新出错：" + ex);
                    active.remove(i);
                    e.dispose();
                }
            }
        }
        if (!active.isEmpty() || !pending.isEmpty()) lastActivity = now;
        if (!skipped && !def.eventOnly() && now >= def.duration()) finished = true;
        if (skipped && active.isEmpty() && pending.isEmpty()) finished = true;
        if (def.eventOnly() && active.isEmpty() && pending.isEmpty() && now - lastActivity > 200) finished = true;
    }

    private void apply(JsonObject entry, EffectContext ctx, int now) {
        int off = ctx.offsetTick();
        int at = off + intOf(entry.get("t"), 0);
        try {
            if (entry.has("effect")) {
                String type = entry.get("effect").getAsString();
                Effect fx = EffectRegistry.create(type);
                if (fx == null) return;
                String id = entry.has("id") ? entry.get("id").getAsString() : type + "#" + (autoId++);
                int until = entry.has("until") ? off + intOf(entry.get("until"), 0) : -1;
                long fxSeed = seed ^ (id.hashCode() * 0x9E3779B97F4A7C15L) ^ ((long) at << 20);
                fx.setup(type, id, this, ctx, new ParamSet(entry), at, until, fxSeed);
                if (fx.endTick() <= now) return;                       // 已经结束
                if (now - at > 5 && !fx.lateJoinable()) return;         // 一次性效果迟到，不补播
                fx.init();
                Effect old = entry.has("id") ? named.put(id, fx) : null;
                if (old != null) {
                    active.remove(old);
                    old.dispose();
                }
                active.add(fx);
            } else if (entry.has("target")) {
                Effect fx = named.get(entry.get("target").getAsString());
                if (fx == null) return;
                if (entry.has("remove") && entry.get("remove").getAsBoolean()) {
                    fx.forceEnd(at);
                    return;
                }
                if (entry.has("until")) fx.forceEnd(off + intOf(entry.get("until"), 0));
                if (entry.has("animate")) animate(fx, entry.getAsJsonObject("animate"), at, false);
                if (entry.has("set")) animate(fx, entry.getAsJsonObject("set"), at, true);
            }
        } catch (RuntimeException ex) {
            warnOnce("apply:" + entry, "场景 " + def.id() + " 条目执行出错（已跳过）：" + entry + " -> " + ex);
        }
    }

    private static void animate(Effect fx, JsonObject a, int at, boolean instant) {
        int ticks = instant ? 0 : intOf(a.get("ticks"), 20);
        Easing ease = Easing.of(a.has("ease") ? a.get("ease").getAsString() : "linear");
        for (Map.Entry<String, JsonElement> kv : a.entrySet()) {
            String k = kv.getKey();
            if (k.equals("ticks") || k.equals("ease")) continue;
            fx.params().animateJson(k, kv.getValue(), at, ticks, ease);
        }
    }

    // ------------------------------------------------------------------ 事件 / 跳过

    /** 服务器事件（或 SYNC 补发的事件）。atTick = 事件发生时的场景刻。 */
    public void event(String name, Map<String, String> params, int atTick) {
        String bind = params.get("bind");
        String ent = params.get("entity");
        if (bind != null && ent != null) {
            try {
                bind(bind, Integer.parseInt(ent.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        JsonArray group = def.events().get(name.toLowerCase());
        if (group == null) return;
        Vec3 pos = null;
        String ps = params.get("pos");
        if (ps != null) {
            String[] p = ps.split("[,\\s]+");
            if (p.length == 3) {
                try {
                    pos = new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        EffectContext ctx = new EffectContext(name, pos, params, atTick);
        for (JsonElement el : group) {
            JsonObject entry = substitute(el.getAsJsonObject().deepCopy(), params).getAsJsonObject();
            pending.add(new Pending(atTick + intOf(entry.get("t"), 0), entry, ctx));
        }
        lastActivity = Math.max(lastActivity, atTick);
    }

    /** 跳过：清掉所有效果，从 atTick 起只播 on_skip（白闪 + BOSS 名牌）。 */
    public void skip(int atTick) {
        if (skipped) return;
        skipped = true;
        for (Effect e : active) e.dispose();
        active.clear();
        named.clear();
        pending.clear();
        PixelParticles.clearOwner(this);
        timelineIdx = def.timeline().size();
        EffectContext ctx = new EffectContext("skip", null, Map.of(), atTick);
        for (JsonElement el : def.onSkip()) {
            JsonObject entry = el.getAsJsonObject();
            pending.add(new Pending(atTick + intOf(entry.get("t"), 0), entry, ctx));
        }
    }

    /** 把字符串值 "$键" 换成事件参数（数字会转成数字）。 */
    private static JsonElement substitute(JsonElement e, Map<String, String> params) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            for (Map.Entry<String, JsonElement> kv : o.entrySet()) kv.setValue(substitute(kv.getValue(), params));
            return o;
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < a.size(); i++) a.set(i, substitute(a.get(i), params));
            return a;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            // "$键" 或 "$键-10" / "$键+5"（数值参数可以加减一个常数）
            java.util.regex.Matcher m = PLACEHOLDER.matcher(e.getAsString().trim());
            if (m.matches() && params.containsKey(m.group(1))) {
                String v = params.get(m.group(1));
                try {
                    double d = Double.parseDouble(v);
                    if (m.group(2) != null) d += Double.parseDouble(m.group(2));
                    return new JsonPrimitive(d);
                } catch (NumberFormatException ex) {
                    return new JsonPrimitive(v);
                }
            }
        }
        return e;
    }

    // ------------------------------------------------------------------ 渲染

    public void frame(FrameState fs, float partial) {
        double t = time(partial);
        for (Effect e : active) {
            if (t >= e.start()) {
                try {
                    e.frame(fs, t);
                } catch (RuntimeException ex) {
                    warnOnce("frame:" + e.id(), "效果 " + e.type() + " frame 出错：" + ex);
                }
            }
        }
    }

    public void render(RenderCtx rc) {
        double t = time(rc.partial());
        for (Effect e : active) {
            if (t >= e.start()) {
                try {
                    e.render(rc, t);
                } catch (RuntimeException ex) {
                    warnOnce("render:" + e.id(), "效果 " + e.type() + " 渲染出错：" + ex);
                }
            }
        }
    }

    public void overlay(GuiGraphics g, int w, int h, float partial) {
        double t = time(partial);
        for (Effect e : active) {
            if (t >= e.start()) {
                try {
                    e.overlay(g, w, h, t);
                } catch (RuntimeException ex) {
                    warnOnce("overlay:" + e.id(), "效果 " + e.type() + " 覆盖层出错：" + ex);
                }
            }
        }
    }

    public void dispose() {
        for (Effect e : active) e.dispose();
        active.clear();
        named.clear();
        pending.clear();
        PixelParticles.clearOwner(this);
        finished = true;
    }

    private void warnOnce(String key, String msg) {
        if (warned.add(key)) GeneCinematic.LOG.warn("[GeneCinematic] {}", msg);
    }

    public static int intOf(JsonElement e, int def) {
        if (e == null || e.isJsonNull()) return def;
        try {
            return (int) Math.round(e.getAsDouble());
        } catch (RuntimeException ex) {
            return def;
        }
    }
}
