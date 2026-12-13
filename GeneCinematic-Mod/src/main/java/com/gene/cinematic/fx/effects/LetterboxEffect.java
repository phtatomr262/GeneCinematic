package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.scene.Easing;
import net.minecraft.client.gui.GuiGraphics;

/**
 * letterbox：电影黑边（上下黑条滑入 / 滑出），同时隐藏原版 HUD（快捷栏、血量、准星…），
 * 但不隐藏聊天、原版字幕和标题，也不碰其他 MOD（ArcartX 的 SendCaption 字幕照常显示）。
 * 只是画面效果，不限制玩家移动。
 * 参数：height(0.11 每条占屏幕高度比例)、in(20)、out(20)、hold(60，不写 until 时)、hide_hud(true)、color(#000000)
 */
public final class LetterboxEffect extends Effect {

    @Override
    public int naturalDuration() {
        return (int) (p.num("in", 20) + p.num("hold", 60) + p.num("out", 20));
    }

    private double amount(double t) {
        double in = p.num("in", 20, t), out = p.num("out", 20, t);
        double a = age(t);
        double kin = in <= 0 ? 1 : Math.min(1, a / in);
        int end = endTick();
        double kout = end == Integer.MAX_VALUE || out <= 0 ? 1 : Math.min(1, Math.max(0, (end - t) / out));
        return Easing.EASE_IN_OUT.apply(Math.min(kin, kout));
    }

    @Override
    public void frame(FrameState fs, double t) {
        if (p.bool("hide_hud", true) && amount(t) > 0.3) fs.hideHud = true;
    }

    @Override
    public void overlay(GuiGraphics g, int w, int h, double t) {
        double k = amount(t);
        if (k <= 0) return;
        int bar = (int) Math.round(h * p.num("height", 0.11, t) * k);
        int col = color("color", 0xFF000000, t);
        g.fill(0, 0, w, bar, col);
        g.fill(0, h - bar, w, h, col);
    }
}
