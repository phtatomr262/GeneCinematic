package com.gene.cinematic.fx;

import com.gene.cinematic.fx.effects.*;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/** 效果 ID -> 实现类。新增效果在这里注册一行，场景 JSON 里就能用。 */
public final class EffectRegistry {
    private EffectRegistry() {}

    /** 这些字段会按坐标解析（加载 JSON 时校验命名点）。 */
    public static final String[] POSITION_KEYS = {"pos", "from", "to", "follow", "center", "pos_fallback", "follow_fallback"};

    private static final Map<String, Supplier<Effect>> TYPES = new TreeMap<>();

    static {
        reg("beam", BeamEffect::new);
        reg("ring_decal", RingDecalEffect::new);
        reg("heat_haze", HeatHazeEffect::new);
        reg("fog_spread", FogSpreadEffect::new);
        reg("fade_entity", FadeEntityEffect::new);
        reg("sparks", SparksEffect::new);
        reg("debris_burst", DebrisBurstEffect::new);
        reg("falling_debris", FallingDebrisEffect::new);
        reg("glow_cracks", GlowCracksEffect::new);
        reg("trail", TrailEffect::new);
        reg("burst_ring", BurstRingEffect::new);
        reg("shockwave", ShockwaveEffect::new);
        reg("screen_flash", ScreenFlashEffect::new);
        reg("chromatic", ChromaticEffect::new);
        reg("fov_kick", FovKickEffect::new);
        reg("screen_shake", ScreenShakeEffect::new);
        reg("letterbox", LetterboxEffect::new);
        reg("title_card", TitleCardEffect::new);
        reg("edge_vignette", EdgeVignetteEffect::new);
        reg("warning_circle", WarningCircleEffect::new);
        reg("projectile_trail", ProjectileTrailEffect::new);
        reg("impact_flash", ImpactFlashEffect::new);
        reg("scorch_decal", ScorchDecalEffect::new);
        reg("sound", SoundEffect::new);
        reg("emitter", EmitterEffect::new);
        reg("camera", CameraEffect::new);
    }

    private static void reg(String id, Supplier<Effect> s) {
        TYPES.put(id, s);
    }

    public static boolean exists(String id) {
        return TYPES.containsKey(id);
    }

    public static String names() {
        return String.join(", ", TYPES.keySet());
    }

    public static Effect create(String id) {
        Supplier<Effect> s = TYPES.get(id);
        return s == null ? null : s.get();
    }
}
