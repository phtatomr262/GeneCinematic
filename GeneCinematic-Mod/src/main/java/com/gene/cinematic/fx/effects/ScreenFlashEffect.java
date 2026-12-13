package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.fx.Effect;
import net.minecraft.client.gui.GuiGraphics;

/**
 * screen_flash：全屏闪光。受玩家「闪光强度」设置控制（光敏保护，0 = 不闪）。
 * 参数：color(#FFFFFF)、in(2)、hold(4)、out(20)、strength(1)
 */
public final class ScreenFlashEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) (p.num("in", 2) + p.num("hold", 4) + p.num("out", 20));
    }

    @Override
    public void overlay(GuiGraphics g, int w, int h, double t) {
        double in = p.num("in", 2, t), hold = p.num("hold", 4, t), out = p.num("out", 20, t);
        double a = age(t);
        double k;
        if (a < in) k = in <= 0 ? 1 : a / in;
        else if (a < in + hold) k = 1;
        else k = 1 - (a - in - hold) / Math.max(1, out);
        k = Math.max(0, Math.min(1, k)) * p.num("strength", 1, t) * GcConfig.flashStrength();
        if (k <= 0.003) return;
        g.fill(0, 0, w, h, mulAlpha(color("color", 0xFFFFFFFF, t), k));
    }
}
