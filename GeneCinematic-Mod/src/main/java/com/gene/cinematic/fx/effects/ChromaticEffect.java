package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.FrameState;

/** chromatic：色差（RGB 错位），强度随时间衰减。参数：strength(0.5)、ticks(10)。低画质 / 光影时自动关闭。 */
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
    public void frame(FrameState fs, double t) {
        double k = Math.min(1, Math.max(0, age(t) / Math.max(1, p.num("ticks", 10, t))));
        fs.chroma += (float) (p.num("strength", 0.5, t) * (1 - k) * (1 - k) * 2);
    }
}
