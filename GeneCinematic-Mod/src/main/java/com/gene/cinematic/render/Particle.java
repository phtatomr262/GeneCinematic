package com.gene.cinematic.render;

/**
 * 一个 32px 像素粒子。所有效果的火花、烟、火星、灰尘、碎片都用它，由 PixelParticles 统一更新和合批绘制。
 * 用法：new Particle(sprite, x, y, z).vel(..).life(..).size(..).color(..) 然后 PixelParticles.add(p, owner)。
 */
public final class Particle {
    public Sprite sprite;
    public Blend blend = Blend.ADD;
    public double x, y, z, px, py, pz;
    public double vx, vy, vz;
    public double gravity;
    public double drag = 0.98;
    public int age;
    public int life = 20;
    public float size0 = 0.15f, size1 = 0.15f;
    public int c0 = 0xFFFFFFFF, c1 = 0x00FFFFFF;
    /** -1 = 按寿命播放全部帧；>=0 = 固定帧。 */
    public int frame = -1;
    public float roll, rollSpeed;
    /** 碰到地面（groundY）后停下并贴地。 */
    public double groundY = Double.NEGATIVE_INFINITY;
    public Object owner;

    public Particle(Sprite sprite, double x, double y, double z) {
        this.sprite = sprite;
        this.x = this.px = x;
        this.y = this.py = y;
        this.z = this.pz = z;
    }

    public Particle vel(double vx, double vy, double vz) { this.vx = vx; this.vy = vy; this.vz = vz; return this; }
    public Particle life(int life) { this.life = Math.max(1, life); return this; }
    public Particle size(float a, float b) { this.size0 = a; this.size1 = b; return this; }
    public Particle color(int a, int b) { this.c0 = a; this.c1 = b; return this; }
    public Particle gravity(double g) { this.gravity = g; return this; }
    public Particle drag(double d) { this.drag = d; return this; }
    public Particle blend(Blend b) { this.blend = b; return this; }
    public Particle frame(int f) { this.frame = f; return this; }
    public Particle roll(float r, float speed) { this.roll = r; this.rollSpeed = speed; return this; }
    public Particle ground(double gy) { this.groundY = gy; return this; }

    boolean tick() {
        px = x;
        py = y;
        pz = z;
        vy -= gravity;
        vx *= drag;
        vy *= drag;
        vz *= drag;
        x += vx;
        y += vy;
        z += vz;
        if (y < groundY) {
            y = groundY;
            vy = 0;
            vx *= 0.6;
            vz *= 0.6;
        }
        roll += rollSpeed;
        return ++age < life;
    }
}
