package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import net.minecraft.client.gui.GuiGraphics;

/**
 * edge_vignette：屏幕边缘闪色（像素台阶式暗角，6 档）。参数：color(#FF2020)、ticks(12)、in(3)、alpha(0.6)、size(0.12)
 */
public final class EdgeVignetteEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 12);
    }

    @Override
    public void overlay(GuiGraphics g, int w, int h, double t) {
        double ticks = Math.max(1, p.num("ticks", 12, t)), in = p.num("in", 3, t);
        double a = age(t);
        double k = a < in ? a / Math.max(1, in) : 1 - (a - in) / Math.max(1, ticks - in);
        k = Math.max(0, Math.min(1, k)) * p.num("alpha", 0.6, t);
        if (k <= 0.01) return;
        int col = color("color", 0xFFFF2020, t);
        int size = (int) (Math.min(w, h) * p.num("size", 0.12, t));
        int steps = 6;
        int band = Math.max(2, size / steps);
        for (int i = 0; i < steps; i++) {
            double al = k * (1 - (double) i / steps);
            int c = mulAlpha(col, al * 0.55);
            int o = i * band;
            g.fill(o, o, w - o, o + band, c);                 // 上
            g.fill(o, h - o - band, w - o, h - o, c);         // 下
            g.fill(o, o + band, o + band, h - o - band, c);   // 左
            g.fill(w - o - band, o + band, w - o, h - o - band, c); // 右
        }
    }
}
