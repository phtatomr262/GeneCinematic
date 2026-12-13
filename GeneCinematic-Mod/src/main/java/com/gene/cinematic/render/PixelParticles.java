package com.gene.cinematic.render;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;

import java.util.ArrayDeque;
import java.util.Iterator;

/** 全局像素粒子池。上限按画质缩放，超出时丢弃最老的。 */
public final class PixelParticles {
    private PixelParticles() {}

    private static final ArrayDeque<Particle> LIST = new ArrayDeque<>(4096);
    private static final int MAX = 8000;

    public static void add(Particle p, Object owner) {
        p.owner = owner;
        int cap = (int) (MAX * Math.max(0.35, Quality.particleMul()));
        while (LIST.size() >= cap) LIST.pollFirst();
        LIST.add(p);
    }

    /** 按画质缩放后的数量（小数部分按概率取整，保证低档也偶尔有粒子）。 */
    public static int scaled(double n, java.util.Random r) {
        double v = n * Quality.particleMul();
        int base = (int) v;
        return base + (r.nextDouble() < v - base ? 1 : 0);
    }

    public static void tick() {
        Iterator<Particle> it = LIST.iterator();
        while (it.hasNext()) {
            if (!it.next().tick()) it.remove();
        }
    }

    public static void render(RenderCtx rc) {
        float pt = rc.partial();
        for (Particle p : LIST) {
            double k = Math.min(1, (p.age + pt) / p.life);
            double x = p.px + (p.x - p.px) * pt;
            double y = p.py + (p.y - p.py) * pt;
            double z = p.pz + (p.z - p.pz) * pt;
            float size = (float) (p.size0 + (p.size1 - p.size0) * k);
            int col = Effect.lerpColor(p.c0, p.c1, k);
            int frame = p.frame >= 0 ? p.frame : (int) Math.min(p.sprite.frames() - 1, k * p.sprite.frames());
            rc.billboard(p.sprite, frame, p.blend, x, y, z, size, p.roll + p.rollSpeed * pt, col);
        }
    }

    public static void clearOwner(Object owner) {
        LIST.removeIf(p -> p.owner == owner);
    }

    public static void clear() {
        LIST.clear();
    }

    public static int count() {
        return LIST.size();
    }
}
