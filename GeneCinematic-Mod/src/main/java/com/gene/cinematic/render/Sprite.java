package com.gene.cinematic.render;

import com.gene.cinematic.GeneCinematic;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * 32x32 像素贴图（横向图集，帧数 = 宽 / 32）。
 * 场景 JSON 里可以写短名（"particle/smoke"、"beam/energy_flow"）或完整路径
 * （"gene_cinematic:textures/beam/energy_flow.png"），自定义贴图用 texture_frames 指定帧数。
 */
public record Sprite(ResourceLocation tex, int frames) {

    private static ResourceLocation rl(String path) {
        return new ResourceLocation(GeneCinematic.MODID, "textures/" + path + ".png");
    }

    public static final Sprite GLOW = new Sprite(rl("particle/glow"), 1);
    public static final Sprite EMBER = new Sprite(rl("particle/ember"), 4);
    public static final Sprite SPARK = new Sprite(rl("particle/spark"), 4);
    public static final Sprite STAR = new Sprite(rl("particle/star"), 4);
    public static final Sprite SMOKE = new Sprite(rl("particle/smoke"), 8);
    public static final Sprite DUST = new Sprite(rl("particle/dust"), 4);
    public static final Sprite SHARD = new Sprite(rl("particle/shard"), 4);
    public static final Sprite BOLT = new Sprite(rl("particle/bolt"), 1);
    public static final Sprite BEAM_FLOW = new Sprite(rl("beam/energy_flow"), 1);
    public static final Sprite BEAM_CORE = new Sprite(rl("beam/energy_core"), 1);
    public static final Sprite RUNE_RING = new Sprite(rl("decal/rune_ring"), 1);
    public static final Sprite RING = new Sprite(rl("decal/ring"), 1);
    public static final Sprite WARNING_SEG = new Sprite(rl("decal/warning_seg"), 1);
    public static final Sprite SCORCH = new Sprite(rl("decal/scorch"), 1);
    public static final Sprite SHOCKWAVE = new Sprite(rl("decal/shockwave"), 1);
    public static final Sprite SCRAP = new Sprite(rl("model/scrap"), 4);

    private static final Map<String, Sprite> BY_NAME = new HashMap<>();

    static {
        BY_NAME.put("glow", GLOW);
        BY_NAME.put("ember", EMBER);
        BY_NAME.put("spark", SPARK);
        BY_NAME.put("star", STAR);
        BY_NAME.put("smoke", SMOKE);
        BY_NAME.put("dust", DUST);
        BY_NAME.put("shard", SHARD);
        BY_NAME.put("bolt", BOLT);
        String[][] full = {
                {"particle/glow", "glow"}, {"particle/ember", "ember"}, {"particle/spark", "spark"}, {"particle/star", "star"},
                {"particle/smoke", "smoke"}, {"particle/dust", "dust"}, {"particle/shard", "shard"}, {"particle/bolt", "bolt"},
        };
        for (String[] f : full) BY_NAME.put(f[0], BY_NAME.get(f[1]));
        BY_NAME.put("beam/energy_flow", BEAM_FLOW);
        BY_NAME.put("beam/energy_core", BEAM_CORE);
        BY_NAME.put("decal/rune_ring", RUNE_RING);
        BY_NAME.put("decal/ring", RING);
        BY_NAME.put("decal/warning_seg", WARNING_SEG);
        BY_NAME.put("decal/scorch", SCORCH);
        BY_NAME.put("decal/shockwave", SHOCKWAVE);
        BY_NAME.put("model/scrap", SCRAP);
    }

    public static Sprite of(String name, Sprite def, int frames) {
        if (name == null || name.isBlank()) return def;
        Sprite s = BY_NAME.get(name);
        if (s != null) return s;
        try {
            if (name.contains(":")) return new Sprite(new ResourceLocation(name), Math.max(1, frames));
            return new Sprite(rl(name), Math.max(1, frames));
        } catch (RuntimeException e) {
            return def;
        }
    }

    public float u0(int frame) {
        int f = Math.floorMod(frame, frames);
        return f / (float) frames;
    }

    public float u1(int frame) {
        int f = Math.floorMod(frame, frames);
        return (f + 1) / (float) frames;
    }
}
