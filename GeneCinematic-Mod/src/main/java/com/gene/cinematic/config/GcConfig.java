package com.gene.cinematic.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** 客户端设置（config/gene_cinematic-client.toml），也可以在 MOD 列表的「配置」按钮里改。 */
public final class GcConfig {
    private GcConfig() {}

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.BooleanValue ENABLED;
    private static final ForgeConfigSpec.EnumValue<Quality> QUALITY;
    private static final ForgeConfigSpec.BooleanValue SCREEN_SHAKE;
    private static final ForgeConfigSpec.IntValue FLASH_STRENGTH;
    private static final ForgeConfigSpec.IntValue SKIP_HOLD_TICKS;
    private static final ForgeConfigSpec.BooleanValue POST_EFFECTS;
    private static final ForgeConfigSpec.BooleanValue APERTURE_BLOOM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("general");
        ENABLED = b.comment("总开关。关闭后视为未安装，服务器会给你发 MM 保底粒子").define("enabled", true);
        QUALITY = b.comment("画质：AUTO 跟随原版粒子设置 / LOW / MEDIUM / HIGH").defineEnum("quality", Quality.AUTO);
        SCREEN_SHAKE = b.comment("屏幕震动（晕动症可以关闭）").define("screenShake", true);
        FLASH_STRENGTH = b.comment("闪光强度 0~100（光敏保护，0 = 不闪）").defineInRange("flashStrength", 100, 0, 100);
        SKIP_HOLD_TICKS = b.comment("跳过键需要长按多少刻（20 刻 = 1 秒）").defineInRange("skipHoldTicks", 20, 5, 100);
        POST_EFFECTS = b.comment("全屏后处理（热浪扭曲、冲击波扭曲、色差）。遇到黑屏可以关掉").define("postEffects", true);
        APERTURE_BLOOM = b.comment("装了 Aperture 时，光束、火花等发光效果接入 Aperture 的泛光").define("apertureBloom", true);
        b.pop();
        SPEC = b.build();
    }

    private static boolean loaded() {
        return SPEC.isLoaded();
    }

    public static boolean enabled() { return !loaded() || ENABLED.get(); }
    public static Quality quality() { return loaded() ? QUALITY.get() : Quality.AUTO; }
    public static boolean screenShake() { return !loaded() || SCREEN_SHAKE.get(); }
    public static float flashStrength() { return loaded() ? FLASH_STRENGTH.get() / 100f : 1f; }
    public static int skipHoldTicks() { return loaded() ? SKIP_HOLD_TICKS.get() : 20; }
    public static boolean postEffects() { return !loaded() || POST_EFFECTS.get(); }
    public static boolean apertureBloom() { return !loaded() || APERTURE_BLOOM.get(); }
    public static void setPostEffects(boolean v) { POST_EFFECTS.set(v); }

    public static void setEnabled(boolean v) { ENABLED.set(v); }
    public static void setQuality(Quality v) { QUALITY.set(v); }
    public static void setScreenShake(boolean v) { SCREEN_SHAKE.set(v); }
    public static void setFlashStrength(int v) { FLASH_STRENGTH.set(Math.max(0, Math.min(100, v))); }

    public static void save() {
        if (loaded()) SPEC.save();
    }
}
