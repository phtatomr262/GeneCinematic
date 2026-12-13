package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.FrameState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * screen_shake：屏幕震动，强度按与 pos 的距离衰减（near 格内全强度，radius 格外为 0）。
 * 不写 pos 时不衰减。玩家可以在设置里关闭。参数：pos、strength(1 度)、near(20)、radius(40)、ticks(16)、freq(1)
 */
public final class ScreenShakeEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 16);
    }

    @Override
    public void frame(FrameState fs, double t) {
        double k = Math.min(1, Math.max(0, age(t) / Math.max(1, p.num("ticks", 16, t))));
        double s = p.num("strength", 1, t) * (1 - k);
        if (posRef("pos") != null) {
            Vec3 c = pos("pos", 0);
            var pl = Minecraft.getInstance().player;
            if (c != null && pl != null) {
                double d = pl.position().distanceTo(c);
                double near = p.num("near", 20, t), far = p.num("radius", 40, t);
                double att = d <= near ? 1 : d >= far ? 0 : 1 - (d - near) / Math.max(1, far - near);
                s *= att;
            }
        }
        if (s <= 0.001) return;
        double f = p.num("freq", 1, t);
        fs.shakeYaw += (float) (s * (Math.sin(t * 2.1 * f + seed % 7) * 0.6 + (hash01(seed, (long) (t * 2)) - 0.5)));
        fs.shakePitch += (float) (s * (Math.sin(t * 2.9 * f + 1.3) * 0.6 + (hash01(seed + 1, (long) (t * 2)) - 0.5)));
        fs.shakeRoll += (float) (s * 0.4 * Math.sin(t * 1.7 * f + 0.7));
    }
}
