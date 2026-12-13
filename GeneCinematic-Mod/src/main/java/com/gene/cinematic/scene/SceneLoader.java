package com.gene.cinematic.scene;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.fx.EffectRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 从资源包读取 assets/<任意命名空间>/scenes/*.json。资源包重载（F3+T）时自动重新加载。
 * MOD 自带 gene_cinematic 命名空间下的默认场景；服务器资源包里放同名文件即可覆盖，改时间、颜色不用重新发 MOD。
 *
 * JSON 有错时：日志写明文件名、行号、字段，跳过这个场景（服务器开始播放时回报 SCENE_MISSING，对这名玩家走 MM 保底）。
 * 允许 // 注释（宽松模式）。
 */
public final class SceneLoader {
    private SceneLoader() {}

    private static volatile Map<String, SceneDef> scenes = Map.of();
    private static volatile List<String> errors = List.of();

    public static SceneDef get(String id) {
        return scenes.get(id);
    }

    public static Map<String, SceneDef> all() {
        return scenes;
    }

    public static List<String> errors() {
        return errors;
    }

    public static void reload(ResourceManager rm) {
        Map<String, SceneDef> out = new LinkedHashMap<>();
        List<String> errs = new ArrayList<>();
        Map<ResourceLocation, Resource> found = rm.listResources("scenes", rl -> rl.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> e : found.entrySet()) {
            ResourceLocation rl = e.getKey();
            String text;
            try (BufferedReader r = e.getValue().openAsReader()) {
                text = r.lines().collect(Collectors.joining("\n"));
            } catch (Exception ex) {
                errs.add(rl + "：读取失败 " + ex.getMessage());
                continue;
            }
            try {
                SceneDef def = parse(rl.toString(), text);
                SceneDef old = out.put(def.id(), def);
                if (old != null) GeneCinematic.LOG.info("场景 {} 被 {} 覆盖（原 {}）", def.id(), rl, old.source());
            } catch (SceneError ex) {
                errs.add(rl + "：" + ex.getMessage());
            } catch (Exception ex) {
                // Gson 语法错误的消息里带有 line X column Y
                errs.add(rl + "：JSON 语法错误 " + ex.getMessage());
            }
        }
        scenes = Collections.unmodifiableMap(out);
        errors = Collections.unmodifiableList(errs);
        for (String s : errs) GeneCinematic.LOG.error("[GeneCinematic] 场景 JSON 错误，已跳过该场景：{}", s);
        GeneCinematic.LOG.info("[GeneCinematic] 已加载 {} 个场景：{}", out.size(), out.keySet());
    }

    static final class SceneError extends Exception {
        SceneError(String m) {
            super(m);
        }
    }

    public static SceneDef parse(String source, String text) throws SceneError {
        JsonElement rootEl = JsonParser.parseReader(new StringReader(text));
        if (!rootEl.isJsonObject()) throw new SceneError("根节点必须是 {...}");
        JsonObject root = rootEl.getAsJsonObject();
        String id = req(root, "id", text).getAsString();
        int duration = root.has("duration") ? root.get("duration").getAsInt() : 0;
        boolean skippable = root.has("skippable") && root.get("skippable").getAsBoolean();

        Map<String, Vec3> anchors = new LinkedHashMap<>();
        if (root.has("anchors")) {
            for (Map.Entry<String, JsonElement> a : root.getAsJsonObject("anchors").entrySet()) {
                if (!a.getValue().isJsonArray() || a.getValue().getAsJsonArray().size() != 3) {
                    throw new SceneError(where(text, "\"" + a.getKey() + "\"") + "anchors." + a.getKey() + " 必须是 [x, y, z]");
                }
                JsonArray v = a.getValue().getAsJsonArray();
                anchors.put(a.getKey(), new Vec3(v.get(0).getAsDouble(), v.get(1).getAsDouble(), v.get(2).getAsDouble()));
            }
        }

        List<JsonObject> timeline = new ArrayList<>();
        if (root.has("timeline")) {
            JsonArray arr = root.getAsJsonArray("timeline");
            for (int i = 0; i < arr.size(); i++) {
                if (!arr.get(i).isJsonObject()) throw new SceneError("timeline[" + i + "] 必须是 {...}");
                timeline.add(arr.get(i).getAsJsonObject());
            }
        }
        Map<String, JsonArray> events = new LinkedHashMap<>();
        if (root.has("events")) {
            for (Map.Entry<String, JsonElement> ev : root.getAsJsonObject("events").entrySet()) {
                if (!ev.getValue().isJsonArray()) throw new SceneError(where(text, "\"" + ev.getKey() + "\"") + "events." + ev.getKey() + " 必须是数组");
                events.put(ev.getKey().toLowerCase(), ev.getValue().getAsJsonArray());
            }
        }
        JsonArray onSkip = root.has("on_skip") ? root.getAsJsonArray("on_skip") : new JsonArray();

        SceneDef def = new SceneDef(id, source, duration, skippable, anchors, timeline, events, onSkip);

        // 校验：每条要么 effect（新建，类型存在），要么 target（修改），坐标里的命名点存在
        check(def, text, "timeline", timeline, false);
        for (Map.Entry<String, JsonArray> ev : events.entrySet()) {
            List<JsonObject> l = new ArrayList<>();
            ev.getValue().forEach(x -> l.add(x.getAsJsonObject()));
            check(def, text, "events." + ev.getKey(), l, true);
        }
        List<JsonObject> sk = new ArrayList<>();
        onSkip.forEach(x -> sk.add(x.getAsJsonObject()));
        check(def, text, "on_skip", sk, false);

        timeline.sort((a, b) -> Integer.compare(tOf(a), tOf(b)));
        return def;
    }

    private static int tOf(JsonObject o) {
        JsonElement t = o.get("t");
        if (t == null) return 0;
        try {
            return t.getAsInt();
        } catch (Exception e) {
            return 0;
        }
    }

    private static void check(SceneDef def, String text, String path, List<JsonObject> list, boolean allowPlaceholders) throws SceneError {
        for (int i = 0; i < list.size(); i++) {
            JsonObject o = list.get(i);
            String idHint = o.has("id") ? o.get("id").getAsString() : (o.has("target") ? o.get("target").getAsString() : null);
            String loc = (idHint != null ? where(text, "\"" + idHint + "\"") : "") + path + "[" + i + "]" + (idHint != null ? "（" + idHint + "）" : "");
            JsonElement t = o.get("t");
            if (t != null && !(t.isJsonPrimitive() && (t.getAsJsonPrimitive().isNumber() || allowPlaceholders && t.getAsString().startsWith("$")))) {
                throw new SceneError(loc + " 字段 t 必须是数字（刻）");
            }
            boolean create = o.has("effect");
            boolean modify = o.has("target");
            if (create == modify) throw new SceneError(loc + " 必须且只能有 effect（新建效果）或 target（修改已有效果）其中一个");
            if (create) {
                String type = o.get("effect").getAsString();
                if (!EffectRegistry.exists(type)) {
                    throw new SceneError(loc + " 字段 effect：未知效果 \"" + type + "\"，可用：" + EffectRegistry.names());
                }
            } else if (!o.has("animate") && !o.has("set") && !o.has("remove")) {
                throw new SceneError(loc + " 修改条目需要 animate / set / remove 之一");
            }
            for (String k : EffectRegistry.POSITION_KEYS) {
                JsonElement v = o.get(k);
                if (v == null || (allowPlaceholders && v.isJsonPrimitive() && v.getAsString().startsWith("$"))) continue;
                try {
                    PosRef ref = PosRef.parse(v);
                    String err = ref == null ? null : ref.check(def);
                    if (err != null) throw new SceneError(loc + " 字段 " + k + "：" + err);
                } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException ex) {
                    throw new SceneError(loc + " 字段 " + k + "：" + ex.getMessage());
                }
            }
            // camera 效果的关键帧：每帧的 pos / look 也要校验命名点
            if (o.has("keys") && o.get("keys").isJsonArray()) {
                com.google.gson.JsonArray keys = o.getAsJsonArray("keys");
                for (int j = 0; j < keys.size(); j++) {
                    if (!keys.get(j).isJsonObject()) throw new SceneError(loc + " keys[" + j + "] 必须是对象");
                    JsonObject kf = keys.get(j).getAsJsonObject();
                    if (!kf.has("t") || !kf.get("t").isJsonPrimitive() || !kf.get("t").getAsJsonPrimitive().isNumber()) {
                        throw new SceneError(loc + " keys[" + j + "] 缺少数字字段 t");
                    }
                    for (String k : new String[]{"pos", "look", "pos_fallback", "look_fallback"}) {
                        JsonElement v = kf.get(k);
                        if (v == null) {
                            if (k.equals("pos") || k.equals("look")) throw new SceneError(loc + " keys[" + j + "] 缺少字段 " + k);
                            continue;
                        }
                        try {
                            PosRef ref = PosRef.parse(v);
                            String err = ref == null ? null : ref.check(def);
                            if (err != null) throw new SceneError(loc + " keys[" + j + "] 字段 " + k + "：" + err);
                        } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException ex) {
                            throw new SceneError(loc + " keys[" + j + "] 字段 " + k + "：" + ex.getMessage());
                        }
                    }
                }
            }
            for (String k : new String[]{"color", "core_color", "color_to", "sub_color"}) {
                JsonElement v = o.get(k);
                if (v != null && v.isJsonPrimitive() && v.getAsString().startsWith("#")) {
                    try {
                        ParamSet.parseColor(v.getAsString());
                    } catch (NumberFormatException ex) {
                        throw new SceneError(loc + " 字段 " + k + "：颜色要写 #RRGGBB 或 #AARRGGBB");
                    }
                }
            }
        }
    }

    private static JsonElement req(JsonObject o, String k, String text) throws SceneError {
        JsonElement e = o.get(k);
        if (e == null) throw new SceneError("缺少字段 " + k);
        return e;
    }

    /** 在原文里找第一次出现 needle 的行号，用于报错定位。 */
    private static String where(String text, String needle) {
        int idx = text.indexOf(needle);
        if (idx < 0) return "";
        int line = 1;
        for (int i = 0; i < idx; i++) if (text.charAt(i) == '\n') line++;
        return "第 " + line + " 行 ";
    }
}
