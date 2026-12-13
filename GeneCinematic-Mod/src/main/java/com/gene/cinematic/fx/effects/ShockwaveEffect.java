package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.CameraFx;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import com.gene.cinematic.scene.Easing;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/**
 * shockwave：地面冲击波环 + 空气扭曲，波前跟着扬尘；扫过本地玩家时轻震 0.3 秒。
 * （服务器同一时刻用 MM throw 把玩家推开，这里只负责画面。）
 * 参数：pos、radius_to(24)、ticks(20)、color(#FFFFFF)、alpha(0.8)、distortion(0.6)、shake(0.6)、dust(true)
 */
public final class ShockwaveEffect extends Effect {

    private final Random r = new Random();
    private boolean shaken;
    private double groundY = Double.NaN;

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return (int) p.num("ticks", 20) + 2;
    }

    @Override
    public void init() {
        r.setSeed(seed);
    }

    private double radiusAt(double t) {
        double k = Math.min(1, Math.max(0, age(t) / Math.max(1, p.num("ticks", 20, t))));
        return p.num("radius_to", 24, t) * Easing.EASE_OUT.apply(k);
    }

    private double gy(Vec3 c) {
        if (Double.isNaN(groundY)) groundY = Ground.top(c.x, c.y, c.z) + 0.05;
        return groundY;
    }

    @Override
    public void tick(int now) {
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double rad = radiusAt(now);
        if (p.bool("dust", true) && rad > 0.5) {
            int n = PixelParticles.scaled(Math.min(48, rad * 2.2), r);
            for (int i = 0; i < n; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                PixelParticles.add(new Particle(Sprite.DUST, c.x + Math.cos(a) * rad, gy(c) + 0.2, c.z + Math.sin(a) * rad)
                        .vel(Math.cos(a) * 0.15, 0.05 + r.nextDouble() * 0.05, Math.sin(a) * 0.15).drag(0.86).gravity(0.004)
                        .life(16 + r.nextInt(10)).size(0.45f, 0.9f).frame(r.nextInt(4)).color(0xB0A09080, 0x00A09080).blend(Blend.ALPHA), scene);
            }
        }
        var pl = Minecraft.getInstance().player;
        if (pl != null && !shaken) {
            double d = Math.hypot(pl.getX() - c.x, pl.getZ() - c.z);
            if (Math.abs(d - rad) < 1.8 || (d < rad && radiusAt(now - 1) <= d)) {
                shaken = true;
                CameraFx.kick(p.num("shake", 0.6, now), 6);
            }
        }
    }

    @Override
    public void frame(FrameState fs, double t) {
        if (!Quality.postFx()) return;
        Vec3 c = pos("pos", 0);
        if (c == null) return;
        double k = Math.min(1, age(t) / Math.max(1, p.num("ticks", 20, t)));
        fs.shocks.add(new FrameState.Distort(new Vec3(c.x, gy(c) + 1, c.z), radiusAt(t), p.num("distortion", 0.6, t) * (1 - k)));
    }

    @Override
    public void render(RenderCtx rc, double t) {
        Vec3 c = pos("pos", rc.partial());
        if (c == null) return;
        double rad = radiusAt(t);
        double k = Math.min(1, age(t) / Math.max(1, p.num("ticks", 20, t)));
        int col = mulAlpha(color("color", 0xFFFFFFFF, t), p.num("alpha", 0.8, t) * (1 - k));
        double y = gy(c);
        rc.groundQuad(Sprite.SHOCKWAVE, 0, Blend.ADD, c.x, y, c.z, rad, 0, col);
        // 波前再加一圈细像素环，远处也看得清
        int segs = Math.max(24, (int) (rad * 6));
        rc.groundRing(Sprite.BEAM_CORE, Blend.ADD, c.x, y + 0.02, c.z, Math.max(0, rad - 0.35), rad + 0.35, segs, segs / 4.0, 0, 0, mulAlpha(col, 0.7));
    }
}
