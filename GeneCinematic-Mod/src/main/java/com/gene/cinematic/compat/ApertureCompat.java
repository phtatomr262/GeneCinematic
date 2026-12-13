package com.gene.cinematic.compat;

import com.gene.cinematic.GeneCinematic;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/**
 * Aperture（17Artist 的渲染 MOD）兼容。全部用反射调用它公开的 API（MIT 许可），不装 Aperture 时什么都不做。
 *
 *   ApertureBloomApi.drawExternalEmission(Runnable)：把一段绘制同时写进 Aperture 的发光缓冲，
 *   我们的光束、火花、光环（叠加发光的部分）就会带上 Aperture 的泛光。
 */
public final class ApertureCompat {
    private ApertureCompat() {}

    private static Boolean present;
    private static Method drawExternalEmission;
    private static boolean failed;

    public static boolean present() {
        if (present == null) {
            ModList ml = ModList.get();
            present = ml != null && ml.isLoaded("aperture");
            if (present) {
                try {
                    Class<?> api = Class.forName("priv.seventeen.artist.aperture.api.ApertureBloomApi");
                    drawExternalEmission = api.getMethod("drawExternalEmission", Runnable.class);
                    GeneCinematic.LOG.info("[GeneCinematic] 检测到 Aperture，发光效果会接入它的泛光");
                } catch (Throwable t) {
                    GeneCinematic.LOG.warn("[GeneCinematic] 检测到 Aperture，但找不到 ApertureBloomApi（版本不同？），只做基础兼容：{}", t.toString());
                }
            }
        }
        return present;
    }

    /** 把 draw 再画一遍进 Aperture 的发光缓冲。失败一次就不再尝试。 */
    public static void emission(Runnable draw) {
        if (failed || !present() || drawExternalEmission == null) return;
        try {
            drawExternalEmission.invoke(null, draw);
        } catch (Throwable t) {
            failed = true;
            GeneCinematic.LOG.warn("[GeneCinematic] 接入 Aperture 泛光失败，已停用这一项（其他效果不受影响）：{}", t.toString());
        }
    }
}
