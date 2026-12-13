package com.gene.cinematic.config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraftforge.fml.ModList;

/**
 * 画质档位。默认跟随原版「粒子」设置（全部 -> 高，减少 -> 中，最少 -> 低）。
 *
 * 低：关闭扭曲、色差、动态光；粒子 30%；废铁每 2 秒一块；光束无泛光
 * 中：全部效果，粒子 60%
 * 高：全部效果，粒子 100%
 * 预警圈、BOSS 名牌、黑边在任何档位都不降级。
 * 检测到 Oculus / Iris 光影开启时：关闭全屏扭曲和色差，其余保留。
 */
public enum Quality {
    AUTO("跟随原版粒子设置"), LOW("低"), MEDIUM("中"), HIGH("高");

    public final String label;

    Quality(String label) {
        this.label = label;
    }

    private static long shaderCheckAt;
    private static boolean shaderCache;

    public static Quality effective() {
        Quality q = GcConfig.quality();
        if (q != AUTO) return q;
        Minecraft mc = Minecraft.getInstance();
        ParticleStatus ps = mc.options == null ? ParticleStatus.ALL : mc.options.particles().get();
        return switch (ps) {
            case ALL -> HIGH;
            case DECREASED -> MEDIUM;
            case MINIMAL -> LOW;
        };
    }

    /** 0 低 / 1 中 / 2 高（发给服务器显示用）。 */
    public static int id() {
        return switch (effective()) {
            case LOW -> 0;
            case MEDIUM -> 1;
            default -> 2;
        };
    }

    public static double particleMul() {
        return switch (effective()) {
            case LOW -> 0.3;
            case MEDIUM -> 0.6;
            default -> 1.0;
        };
    }

    public static boolean bloom() {
        return effective() != LOW;
    }

    public static boolean dynamicLight() {
        return effective() != LOW;
    }

    /** 全屏后处理（扭曲、色差）：低档关闭；光影开启时关闭。 */
    public static boolean postFx() {
        return GcConfig.postEffects() && effective() != LOW && !shaderPackActive()
                && !com.gene.cinematic.render.PostProcessor.disabledBySelfCheck();
    }

    /** Oculus / Iris 光影包是否在用（软依赖，反射调用公开 API，拿不到就当作开启，宁可少做后处理）。 */
    public static boolean shaderPackActive() {
        long now = System.currentTimeMillis();
        if (now - shaderCheckAt < 2000) return shaderCache;
        shaderCheckAt = now;
        ModList ml = ModList.get();
        if (ml == null || (!ml.isLoaded("oculus") && !ml.isLoaded("iris"))) {
            shaderCache = false;
            return false;
        }
        try {
            Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object api = c.getMethod("getInstance").invoke(null);
            shaderCache = (Boolean) c.getMethod("isShaderPackInUse").invoke(api);
        } catch (Throwable t) {
            shaderCache = true;
        }
        return shaderCache;
    }
}
