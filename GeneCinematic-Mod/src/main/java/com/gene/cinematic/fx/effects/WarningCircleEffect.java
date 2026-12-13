package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

/**
 * warning_circle：贴地预警圈。外圈固定（警示斜纹），内圈从 radius 向里收缩到 0，收到 0 时正好爆炸；最后 10 刻闪烁加快。
 * 这是玩家要躲的机制：可读性优先，任何画质档位都完整显示，不降级。
 * 参数：pos、radius(6)、ticks(50)、color(#FF2A2A)、fill_alpha(0.16)
 */
public final class WarningCircleEffect extends Effect {

    private double groundY = Double.NaN;

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 50) + 1;
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        if (Double.isNaN(groundY)) groundY = Ground.top(c.x, c.y, c.z, 3, 6) + 0.04;
        double ticks = Math.max(1, p.num("ticks", 50, t));
        double radius = p.num("radius", 6, t);
        double a = age(t);
        double k = Math.min(1, a / ticks);
        int col = color("color", 0xFFFF2A2A, t);
        // 闪烁：最后 10 刻每 2 刻一闪，之前每 8 刻轻微呼吸
        double blink;
        if (ticks - a <= 10) blink = ((int) (a / 2)) % 2 == 0 ? 1 : 0.45;
        else blink = 0.85 + 0.15 * Math.sin(a * Math.PI / 4);
        double appear = Math.min(1, a / 3);
        int segs = Math.max(32, (int) (radius * 10));
        double y = groundY;

        // 底色
        rc.groundQuad(Sprite.GLOW, 0, Blend.ALPHA, c.x, y, c.z, radius * 1.05, 0, mulAlpha(col, p.num("fill_alpha", 0.16, t) * 2.4 * appear));
        // 外圈（固定）：警示斜纹，沿圆周慢慢转
        double thick = Math.max(0.3, radius * 0.06);
        rc.groundRing(Sprite.WARNING_SEG, Blend.ALPHA, c.x, y + 0.01, c.z, radius - thick, radius, segs, Math.round(radius * 2 * Math.PI / 1.2),
                -a * 0.05, 0, mulAlpha(col, appear * blink));
        // 内圈（收缩）：倒计时
        double rin = radius * (1 - k);
        if (rin > 0.05) {
            rc.groundRing(Sprite.BEAM_CORE, Blend.ALPHA, c.x, y + 0.02, c.z, Math.max(0, rin - 0.28), rin, segs, segs / 4.0, 0, 0,
                    mulAlpha(lerpColor(col, 0xFFFFFFFF, 0.35), appear * blink));
        }
        // 叠一层发光，暗处更醒目
        rc.groundRing(Sprite.BEAM_CORE, Blend.ADD, c.x, y + 0.03, c.z, radius - thick * 1.5, radius + thick * 0.5, segs, segs / 4.0, 0, 0,
                mulAlpha(col, 0.35 * appear * blink));
    }
}
