package com.gene.cinematic.fx.effects;

import com.gene.cinematic.config.Quality;
import com.gene.cinematic.fx.Effect;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.Ground;
import com.gene.cinematic.render.Particle;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * falling_debris：从高空落下的废铁（纯客户端物理，一块服务器实体都不需要）。
 * 落点用「场景种子 + 序号」生成：服务器给所有人发同一个种子，所以大家看到的落点完全一样。
 * 低画质时只生成偶数序号（每 2 秒一块），落点仍和别人一致。
 *
 * 参数：pos（中心，默认锚点）、min_radius(8)、max_radius(22)、height(24)、interval(20 刻一块)、
 *      spawn_until（最后一块的生成刻，默认 until）、lifetime(100 落地后停留)、sink(20 下沉淡出)、
 *      size([0.5, 1.2])、color(#8A7A6C)、sound(minecraft:block.anvil.land)、volume(0.6)、pitch(0.5)
 */
public final class FallingDebrisEffect extends Effect {

    private final Map<Integer, DebrisBody> bodies = new LinkedHashMap<>();
    private final Random fx = new Random();
    private int nextIndex;

    @Override
    public void init() {
        fx.setSeed(seed);
        // 中途开始：把还应该存在的废铁直接模拟到现在（不放声音和尘土）
        int now = scene.now();
        int interval = Math.max(1, (int) p.num("interval", 20));
        int lifeAll = 40 + (int) p.num("lifetime", 100) + (int) p.num("sink", 20);
        int lastSpawn = spawnUntil();
        for (int i = 0; ; i++) {
            int at = start + i * interval;
            if (at > now || at > lastSpawn) {
                nextIndex = i;
                break;
            }
            if (now - at > lifeAll) continue;
            DebrisBody b = make(i, at);
            if (b == null) continue;
            for (int k = at; k < now; k++) b.tick();
            bodies.put(i, b);
        }
    }

    private int spawnUntil() {
        return p.has("spawn_until") ? ctx.offsetTick() + p.integer("spawn_until", 0) : endTick();
    }

    private DebrisBody make(int index, int at) {
        if (Quality.effective() == Quality.LOW && index % 2 == 1) return null;
        Random r = new Random(scene.seed() * 31L + index * 7919L);
        Vec3 c = pos("pos", 0);
        if (c == null) c = scene.anchor();
        double minR = p.num("min_radius", 8, at), maxR = p.num("max_radius", 22, at);
        double ang = r.nextDouble() * Math.PI * 2;
        double rad = minR + r.nextDouble() * (maxR - minR);
        double x = c.x + Math.cos(ang) * rad, z = c.z + Math.sin(ang) * rad;
        double[] sz = p.range("size", 0.5, 1.2);
        float s = (float) (sz[0] + r.nextDouble() * (sz[1] - sz[0])) * 0.5f;
        int shape = r.nextInt(4);
        float hx = s, hy = s, hz = s;
        switch (shape) {
            case 1 -> hy = s * 0.35f;                    // 平板
            case 2 -> { hx = s * 1.8f; hy = s * 0.4f; hz = s * 0.4f; } // 长梁
            case 3 -> { hx = s * 1.2f; hz = s * 0.8f; hy = s * 0.7f; } // 扁块
            default -> { }
        }
        int col = color("color", 0xFF8A7A6C, at);
        double ground = Ground.topOr(x, c.y + 8, z, 2, 40, c.y);
        // 每块的锈色略有差别
        col = lerpColor(col, 0xFF6A4A3A, r.nextDouble() * 0.5);
        DebrisBody b = new DebrisBody(x, 0, z, hx, hy, hz, r.nextInt(4), col,
                new Vector3f(r.nextFloat() - 0.5f, r.nextFloat() - 0.5f, r.nextFloat() - 0.5f), 0.15f + r.nextFloat() * 0.25f,
                // 24 格约 1 秒落地：h = g t² / 2 -> g = 2h / 400
                2 * p.num("height", 24, at) / 400.0, 1 + r.nextInt(2), ground);
        double top = ground + p.num("height", 24, at);
        b.x = b.px = x;
        b.y = b.py = top;
        b.z = b.pz = z;
        b.vx = (r.nextDouble() - 0.5) * 0.05;
        b.vz = (r.nextDouble() - 0.5) * 0.05;
        return b;
    }

    @Override
    public void tick(int now) {
        int interval = Math.max(1, (int) p.num("interval", 20, now));
        while (start + nextIndex * interval <= now && start + nextIndex * interval <= spawnUntil()) {
            DebrisBody b = make(nextIndex, start + nextIndex * interval);
            if (b != null) bodies.put(nextIndex, b);
            nextIndex++;
        }
        int lifetime = (int) p.num("lifetime", 100, now), sink = (int) p.num("sink", 20, now);
        Iterator<DebrisBody> it = bodies.values().iterator();
        while (it.hasNext()) {
            DebrisBody b = it.next();
            b.tick();
            if (b.landedEvent) land(b);
            if (b.resting && b.restAge > lifetime + sink) it.remove();
        }
    }

    private void land(DebrisBody b) {
        int n = PixelParticles.scaled(12, fx);
        for (int i = 0; i < n; i++) {
            double a = fx.nextDouble() * Math.PI * 2;
            double sp = 0.05 + fx.nextDouble() * 0.08;
            PixelParticles.add(new Particle(Sprite.DUST, b.x, b.groundY + 0.15, b.z).vel(Math.cos(a) * sp, 0.03 + fx.nextDouble() * 0.05, Math.sin(a) * sp)
                    .gravity(0.004).drag(0.9).life(25 + fx.nextInt(15)).size(0.35f, 0.8f).frame(fx.nextInt(4))
                    .color(0xC0807060, 0x00807060).blend(Blend.ALPHA), scene);
        }
        for (int i = 0; i < 4; i++) {
            PixelParticles.add(new Particle(Sprite.SPARK, b.x, b.groundY + 0.2, b.z).vel(fx.nextGaussian() * 0.1, 0.1 + fx.nextDouble() * 0.1, fx.nextGaussian() * 0.1)
                    .gravity(0.03).life(8).size(0.15f, 0.04f).frame(fx.nextInt(4)).color(0xFFFFE0A0, 0x00FF8030), scene);
        }
        String snd = p.str("sound", "minecraft:block.anvil.land");
        if (!snd.isEmpty()) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                level.playLocalSound(b.x, b.groundY, b.z, SoundEvent.createVariableRangeEvent(new ResourceLocation(snd)), SoundSource.BLOCKS,
                        (float) p.num("volume", 0.6), (float) (p.num("pitch", 0.5) * (0.9 + fx.nextDouble() * 0.2)), false);
            }
        }
    }

    @Override
    public void render(RenderCtx rc, double t) {
        int lifetime = (int) p.num("lifetime", 100, t), sink = Math.max(1, (int) p.num("sink", 20, t));
        for (DebrisBody b : bodies.values()) {
            double s = 0, alpha = 1;
            if (b.resting && b.restAge > lifetime) {
                double k = (b.restAge - lifetime + rc.partial()) / sink;
                s = k * 0.6;
                alpha = 1 - k;
            }
            b.render(rc, rc.partial(), s, alpha, Sprite.SCRAP);
        }
    }
}
