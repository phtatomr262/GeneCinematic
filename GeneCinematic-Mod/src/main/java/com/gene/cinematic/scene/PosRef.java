package com.gene.cinematic.scene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 坐标写法（全部相对场景锚点）：
 *   [dx, dy, dz]                 相对锚点的偏移
 *   "@boss_chest"                场景 anchors 里的命名点
 *   "@ctrl4+0,1.5,0"             命名点再加偏移
 *   "@event" / "@event+0,30,0"   服务器事件带来的世界坐标（轰炸落点），没有时退回锚点
 *   "@entity:axel+0,1.2,0"       服务器绑定的实体（跟随移动），实体不在时用 fallback
 *   "@player"                    本地玩家脚下
 *   "@anchor"                    锚点本身
 *   {"at": "@ctrl4", "offset": [0, 1, 0]}
 */
public final class PosRef {

    private final String name;      // 命名点 / event / entity:xx / player / anchor；null = 纯偏移
    private final Vec3 offset;

    private PosRef(String name, Vec3 offset) {
        this.name = name;
        this.offset = offset;
    }

    public static final PosRef ANCHOR = new PosRef("anchor", Vec3.ZERO);

    public static PosRef parse(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            if (a.size() < 3) throw new IllegalArgumentException("坐标数组需要 3 个数");
            return new PosRef(null, new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()));
        }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            PosRef at = parse(o.get("at"));
            Vec3 off = Vec3.ZERO;
            if (o.has("offset")) {
                JsonArray a = o.getAsJsonArray("offset");
                off = new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
            }
            if (at == null) return new PosRef(null, off);
            return new PosRef(at.name, at.offset.add(off));
        }
        String s = e.getAsString().trim();
        if (!s.startsWith("@")) {
            String[] p = s.split("[,\\s]+");
            if (p.length == 3) {
                return new PosRef(null, new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])));
            }
            throw new IllegalArgumentException("坐标格式错误：" + s);
        }
        String body = s.substring(1);
        Vec3 off = Vec3.ZERO;
        int plus = body.indexOf('+');
        if (plus >= 0) {
            String[] p = body.substring(plus + 1).split("[,\\s]+");
            if (p.length != 3) throw new IllegalArgumentException("偏移需要 3 个数：" + s);
            off = new Vec3(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
            body = body.substring(0, plus);
        }
        return new PosRef(body.trim(), off);
    }

    public boolean followsEntity() {
        return name != null && name.startsWith("entity:");
    }

    public String entityBinding() {
        return followsEntity() ? name.substring(7) : null;
    }

    /** 解析成世界坐标。partial 用于实体插值。找不到实体时返回 null。 */
    public Vec3 resolve(SceneInstance scene, EffectContext ctx, float partial) {
        Vec3 anchor = scene.anchor();
        if (name == null) return anchor.add(offset);
        switch (name) {
            case "anchor":
                return anchor.add(offset);
            case "event":
                return (ctx != null && ctx.eventPos() != null ? ctx.eventPos() : anchor).add(offset);
            case "player": {
                var p = Minecraft.getInstance().player;
                return p == null ? anchor.add(offset) : p.getPosition(partial).add(offset);
            }
            default:
                break;
        }
        if (followsEntity()) {
            Entity en = scene.boundEntity(entityBinding());
            return en == null ? null : en.getPosition(partial).add(offset);
        }
        Vec3 named = scene.def().anchors().get(name);
        if (named == null) return null;
        return anchor.add(named).add(offset);
    }

    /** 校验命名点是否存在（加载 JSON 时用）。 */
    public String check(SceneDef def) {
        if (name == null || name.equals("anchor") || name.equals("event") || name.equals("player") || followsEntity()) return null;
        return def.anchors().containsKey(name) ? null : "找不到命名点 @" + name;
    }

    @Override
    public String toString() {
        return name == null ? offset.toString() : "@" + name + "+" + offset;
    }
}
