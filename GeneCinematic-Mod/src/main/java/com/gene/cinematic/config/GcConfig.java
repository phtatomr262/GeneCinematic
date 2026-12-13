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
    private static final ForgeConfigSpec.BooleanValue CINE_CAMERA;
    private static final ForgeConfigSpec.BooleanValue CAMERA_SELF;
    private static final ForgeConfigSpec.EnumValue<RenderPath> RENDER_PATH;
    private static final ForgeConfigSpec.EnumValue<RenderStage> RENDER_STAGE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("general");
        ENABLED = b.comment("总开关。关闭后视为未安装，服务器会给你发 MM 保底粒子").define("enabled", true);
        QUALITY = b.comment("画质：AUTO 跟随原版粒子设置 / LOW / MEDIUM / HIGH").defineEnum("quality", Quality.AUTO);
        SCREEN_SHAKE = b.comment("屏幕震动（晕动症可以关闭）").define("screenShake", true);
        FLASH_STRENGTH = b.comment("闪光强度 0~100（光敏保护，0 = 不闪）").defineInRange("flashStrength", 100, 0, 100);
        SKIP_HOLD_TICKS = b.comment("跳过键需要长按多少刻（20 刻 = 1 秒）").defineInRange("skipHoldTicks", 20, 5, 100);
        CINE_CAMERA = b.comment("演出镜头：演出期间由 MOD 接管镜头（一镜到底）。关闭后保持自己的第一人称视角，特效照常").define("cinematicCamera", true);
        CAMERA_SELF = b.comment("演出镜头期间画出自己的身体（第三人称）。默认关闭：画自己的身体会经过其他 MOD 的玩家渲染，可能干扰特效").define("cameraShowSelfV2", false);
        RENDER_PATH = b.comment("世界内效果的绘制方式：PARTICLE 原版粒子着色器（默认，渲染 MOD 兼容最好）/ VANILLA 原版 position_tex_color / OWN 自带着色器").defineEnum("renderPath", RenderPath.PARTICLE);
        RENDER_STAGE = b.comment("世界内效果在哪个阶段画：PARTICLES 原版粒子之后（默认）/ WEATHER 天气之后 / LEVEL 整个世界画完之后").defineEnum("renderStage", RenderStage.PARTICLES);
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
    public static boolean cinematicCamera() { return !loaded() || CINE_CAMERA.get(); }
    public static boolean cameraShowSelf() { return loaded() && CAMERA_SELF.get(); }
    public static RenderPath renderPath() { return loaded() ? RENDER_PATH.get() : RenderPath.PARTICLE; }
    public static RenderStage renderStage() { return loaded() ? RENDER_STAGE.get() : RenderStage.PARTICLES; }
    public static void setRenderPath(RenderPath v) { RENDER_PATH.set(v); }
    public static void setRenderStage(RenderStage v) { RENDER_STAGE.set(v); }
    public static void setCameraShowSelf(boolean v) { CAMERA_SELF.set(v); }

    public static void setCinematicCamera(boolean v) { CINE_CAMERA.set(v); }

    public static void setEnabled(boolean v) { ENABLED.set(v); }
    public static void setQuality(Quality v) { QUALITY.set(v); }
    public static void setScreenShake(boolean v) { SCREEN_SHAKE.set(v); }
    public static void setFlashStrength(int v) { FLASH_STRENGTH.set(Math.max(0, Math.min(100, v))); }

    public static void save() {
        if (loaded()) SPEC.save();
    }
}
