package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.fx.Effect;
import net.minecraft.client.gui.GuiGraphics;

/**
 * chromatic：色差闪烁。屏幕左右边缘出现错开的红 / 青像素条，强度随时间衰减。
 * 直接画在 GUI 层，不读取屏幕画面（1.0.3 起，旧版的整屏 RGB 错位在部分渲染 MOD 下会黑屏）。
 * 受「闪光强度」设置控制。参数：strength(0.5)、ticks(10)
 */
public final class ChromaticEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 10);
    }

    @Override
    public void overlay(GuiGraphics g, int w, int h, double t) {
        double k = Math.min(1, Math.max(0, age(t) / Math.max(1, p.num("ticks", 10, t))));
        double s = Math.min(1, p.num("strength", 0.5, t) * (1 - k) * (1 - k) * 2) * GcConfig.flashStrength();
        if (s <= 0.01) return;
        int band = Math.max(2, (int) (w * 0.035 * s));
        int px = Math.max(2, h / 90);
        // 像素台阶：每一行错开一点，像 RGB 通道没对齐
        for (int y = 0, row = 0; y < h; y += px, row++) {
            int jitter = (int) (band * 0.5 * Math.abs(Math.sin(row * 1.7 + t * 0.9)));
            int ar = (int) (90 * s), ac = (int) (80 * s);
            g.fill(0, y, band + jitter, Math.min(h, y + px), ar << 24 | 0xFF2030);
            g.fill(w - band - jitter, y, w, Math.min(h, y + px), ac << 24 | 0x20E0FF);
        }
    }
}
