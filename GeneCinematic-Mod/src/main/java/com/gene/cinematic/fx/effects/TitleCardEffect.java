package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.scene.Easing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * title_card：定制 BOSS 名牌：像素大字（原版字体放大，正好是像素风）+ 副标题 + 从左到右的扫光，停留后上滑淡出。
 * 参数：title、subtitle、color(#FF3030)、sub_color(#A0A0A0)、scale(4)、sub_scale(1.5)、y(0.42 屏幕高度比例)、
 *      in(10)、hold(50)、out(12)、sweep(true)、line(true 标题下的装饰线)
 */
public final class TitleCardEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return true;
    }

    @Override
    public int naturalDuration() {
        return (int) (p.num("in", 10) + p.num("hold", 50) + p.num("out", 12));
    }

    @Override
    public void overlay(GuiGraphics g, int w, int h, double t) {
        Font font = Minecraft.getInstance().font;
        double in = p.num("in", 10, t), hold = p.num("hold", 50, t), out = p.num("out", 12, t);
        double a = age(t);
        double alpha, slide = 0;
        if (a < in) alpha = Easing.EASE_OUT.apply(a / Math.max(1, in));
        else if (a < in + hold) alpha = 1;
        else {
            double k = Math.min(1, (a - in - hold) / Math.max(1, out));
            alpha = 1 - k;
            slide = Easing.EASE_IN.apply(k) * h * 0.06;
        }
        if (alpha <= 0.02) return;
        String title = p.str("title", "");
        String sub = p.str("subtitle", "");
        float scale = (float) p.num("scale", 4, t);
        float subScale = (float) p.num("sub_scale", 1.5, t);
        // 屏幕太小时缩小，避免超出
        float maxW = w * 0.9f;
        if (font.width(title) * scale > maxW) scale = maxW / Math.max(1, font.width(title));
        int cx = w / 2;
        int cy = (int) (h * p.num("y", 0.42, t) - slide);
        int titleCol = mulAlpha(color("color", 0xFFFF3030, t), alpha);
        int subCol = mulAlpha(color("sub_color", 0xFFA0A0A0, t), alpha);

        // 主标题
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1);
        int tw = font.width(title);
        g.drawString(font, title, -tw / 2, -font.lineHeight, titleCol, true);
        g.pose().popPose();

        int halfW = (int) (tw * scale / 2);
        // 扫光：一条斜的亮带从左扫到右（只在出现阶段）
        if (p.bool("sweep", true) && a < in + 16) {
            double k = Math.min(1, a / (in + 16));
            int sx = (int) (cx - halfW - 30 + (halfW * 2 + 60) * k);
            int top = (int) (cy - font.lineHeight * scale - 2), bottom = cy + 2;
            for (int i = 0; i < 6; i++) {
                int x0 = sx + i * 3;
                g.fill(x0, top, x0 + 3, bottom, mulAlpha(0xFFFFFFFF, alpha * (0.5 - Math.abs(i - 2.5) * 0.15)));
            }
        }
        // 装饰线（像素点线）
        if (p.bool("line", true)) {
            int ly = cy + 4;
            int lw = (int) (halfW * Math.min(1, a / Math.max(1, in)) * 1.1);
            for (int x = -lw; x < lw; x += 4) g.fill(cx + x, ly, cx + x + 2, ly + 2, mulAlpha(titleCol, alpha * 0.8));
        }
        // 副标题
        if (!sub.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(cx, cy + 10, 0);
            g.pose().scale(subScale, subScale, 1);
            g.drawString(font, sub, -font.width(sub) / 2, 0, subCol, true);
            g.pose().popPose();
        }
    }
}
