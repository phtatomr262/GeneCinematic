package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.world.phys.Vec3;

/**
 * scorch_decal：焦痕印记，停留后淡出（随机朝向，像素贴图）。
 * 参数：pos、radius(5)、texture(decal/scorch)、lifetime(100)、fade(20)、color(#FFFFFF 乘色)、ember(true 开头几秒带余烬红光)
 */
public final class ScorchDecalEffect extends Effect {

    private Sprite tex;
    private double groundY = Double.NaN;
    private double angle;

    @Override
    public int naturalDuration() {
        return (int) p.num("lifetime", 100);
    }

    @Override
    public void init() {
        tex = Sprite.of(p.str("texture", null), Sprite.SCORCH, p.integer("texture_frames", 1));
        angle = hash01(seed, 3) * Math.PI * 2;
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        if (Double.isNaN(groundY)) groundY = Ground.top(c.x, c.y, c.z, 3, 6) + 0.015;
        double a = envelope(t, 2, p.num("fade", 20, t));
        double radius = p.num("radius", 5, t);
        rc.groundQuad(tex, 0, Blend.ALPHA, c.x, groundY, c.z, radius, angle, mulAlpha(color("color", 0xFFFFFFFF, t), a));
        if (p.bool("ember", true)) {
            double e = Math.max(0, 1 - age(t) / 60.0);
            if (e > 0) rc.groundQuad(Sprite.GLOW, 0, Blend.ADD, c.x, groundY + 0.01, c.z, radius * 0.6, 0, mulAlpha(0xFFFF6020, e * 0.5 * a));
        }
    }
}
