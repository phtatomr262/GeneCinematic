package com.gene.cinematic.config;

/**
 * 世界内效果用哪种方式画（/gcinec render ... 切换，即时生效，用来排查和其他渲染 MOD 的冲突）。
 */
public enum RenderPath {
    /** 原版粒子着色器 particle（带光照贴图）。Aperture 等渲染 MOD 都会专门适配原版粒子，兼容性最好。默认。 */
    PARTICLE("原版粒子着色器"),
    /** 原版 position_tex_color 着色器（1.0.0 ~ 1.0.1 的做法）。 */
    VANILLA("原版 position_tex_color"),
    /** 自己的 gcine_fx 着色器（1.0.2 ~ 1.0.5 的做法）。 */
    OWN("自带 gcine_fx");

    public final String label;

    RenderPath(String label) {
        this.label = label;
    }
}
