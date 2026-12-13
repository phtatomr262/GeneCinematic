package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.scene.Easing;

/** fov_kick：FOV 瞬间变化后回弹。参数：amount(10 度)、ticks(10)。 */
public final class FovKickEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 10);
    }

    @Override
    public void frame(FrameState fs, double t) {
        double k = Math.min(1, Math.max(0, age(t) / Math.max(1, p.num("ticks", 10, t))));
        fs.fovAdd += p.num("amount", 10, t) * (1 - Easing.EASE_OUT.apply(k));
    }
}
