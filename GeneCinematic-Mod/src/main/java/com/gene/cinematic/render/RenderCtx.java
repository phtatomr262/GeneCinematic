package com.gene.cinematic.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一帧的世界内绘制：所有效果把像素面片丢进来，按（贴图, 混合方式）合批，最后一次性画出。
 * 坐标一律传世界坐标，这里换算成相对相机的坐标（避免远离原点时的浮点抖动）。
 */
public final class RenderCtx {

    private record Key(ResourceLocation tex, Blend blend) {}

    /** 一个批次的顶点：x y z u v r g b a。 */
    private static final class Buf {
        float[] d = new float[9 * 64];
        int n;

        void add(float x, float y, float z, float u, float v, int argb) {
            if (n + 9 > d.length) d = Arrays.copyOf(d, d.length * 2);
            d[n++] = x;
            d[n++] = y;
            d[n++] = z;
            d[n++] = u;
            d[n++] = v;
            d[n++] = (argb >> 16 & 255) / 255f;
            d[n++] = (argb >> 8 & 255) / 255f;
            d[n++] = (argb & 255) / 255f;
            d[n++] = (argb >>> 24) / 255f;
        }
    }

    private final Map<Key, Buf> batches = new LinkedHashMap<>();
    private Matrix4f pose;
    private Camera camera;
    private double cx, cy, cz;
    private float partial;
    private final Vector3f tmp = new Vector3f();

    public void begin(Matrix4f pose, Camera camera, float partial) {
        this.pose = pose;
        this.camera = camera;
        Vec3 c = camera.getPosition();
        this.cx = c.x;
        this.cy = c.y;
        this.cz = c.z;
        this.partial = partial;
        for (Buf b : batches.values()) b.n = 0;
    }

    public float partial() { return partial; }
    public Camera camera() { return camera; }
    public Vec3 cameraPos() { return new Vec3(cx, cy, cz); }

    private Buf buf(Sprite s, Blend b) {
        return batches.computeIfAbsent(new Key(s.tex(), b), k -> new Buf());
    }

    // ------------------------------------------------------------------ 基本面片

    /** 面向相机的像素粒子。half = 半边长（格），roll = 屏幕内旋转（弧度）。 */
    public void billboard(Sprite s, int frame, Blend b, double x, double y, double z, float half, float roll, int argb) {
        if ((argb >>> 24) == 0 || half <= 0) return;
        Quaternionf q = roll == 0 ? camera.rotation() : new Quaternionf(camera.rotation()).rotateZ(roll);
        float rx = (float) (x - cx), ry = (float) (y - cy), rz = (float) (z - cz);
        float u0 = s.u0(frame), u1 = s.u1(frame);
        Buf bf = buf(s, b);
        corner(bf, q, -1, -1, half, rx, ry, rz, u1, 1, argb);
        corner(bf, q, -1, 1, half, rx, ry, rz, u1, 0, argb);
        corner(bf, q, 1, 1, half, rx, ry, rz, u0, 0, argb);
        corner(bf, q, 1, -1, half, rx, ry, rz, u0, 1, argb);
    }

    private void corner(Buf bf, Quaternionf q, float a, float c, float half, float rx, float ry, float rz, float u, float v, int argb) {
        tmp.set(a, c, 0).rotate(q).mul(half);
        bf.add(tmp.x + rx, tmp.y + ry, tmp.z + rz, u, v, argb);
    }

    /** 贴地水平面片（印记、焦痕、预警圈底色）。angle = 绕 Y 轴旋转（弧度）。 */
    public void groundQuad(Sprite s, int frame, Blend b, double x, double y, double z, double half, double angle, int argb) {
        if ((argb >>> 24) == 0 || half <= 0) return;
        double c = Math.cos(angle) * half, sn = Math.sin(angle) * half;
        float u0 = s.u0(frame), u1 = s.u1(frame);
        Buf bf = buf(s, b);
        float ry = (float) (y - cy);
        // 四个角：(-1,-1) (1,-1) (1,1) (-1,1)，旋转后
        double[][] k = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        float[][] uv = {{u0, 0}, {u1, 0}, {u1, 1}, {u0, 1}};
        for (int i = 0; i < 4; i++) {
            double lx = k[i][0] * c - k[i][1] * sn;
            double lz = k[i][0] * sn + k[i][1] * c;
            bf.add((float) (x + lx - cx), ry, (float) (z + lz - cz), uv[i][0], uv[i][1], argb);
        }
    }

    /**
     * 贴地圆环，由 segments 段小面片组成（预警圈、冲击波环用，任何半径都保持像素清晰）。
     * U 沿圆周方向重复 uRepeat 次，V 是圈的宽度方向。
     */
    public void groundRing(Sprite s, Blend b, double x, double y, double z, double rIn, double rOut, int segments,
                           double uRepeat, double uOffset, double angleOffset, int argb) {
        if ((argb >>> 24) == 0 || rOut <= 0) return;
        rIn = Math.max(0, rIn);
        Buf bf = buf(s, b);
        float ry = (float) (y - cy);
        for (int i = 0; i < segments; i++) {
            double a0 = angleOffset + i * Math.PI * 2 / segments;
            double a1 = angleOffset + (i + 1) * Math.PI * 2 / segments;
            float uA = (float) (uOffset + i * uRepeat / segments);
            float uB = (float) (uOffset + (i + 1) * uRepeat / segments);
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            bf.add((float) (x + c0 * rIn - cx), ry, (float) (z + s0 * rIn - cz), uA, 1, argb);
            bf.add((float) (x + c0 * rOut - cx), ry, (float) (z + s0 * rOut - cz), uA, 0, argb);
            bf.add((float) (x + c1 * rOut - cx), ry, (float) (z + s1 * rOut - cz), uB, 0, argb);
            bf.add((float) (x + c1 * rIn - cx), ry, (float) (z + s1 * rIn - cz), uB, 1, argb);
        }
    }

    /**
     * 面向相机的带状网格（光束、拖尾、电弧）。pts = 世界坐标折线，widths / colors 每个点一个。
     * U 沿长度方向：每 uPerBlock 格重复一次贴图，从 uStart 开始（滚动 = 能量流向）。V 是宽度方向。
     */
    public void ribbon(Sprite s, Blend b, List<Vec3> pts, float[] widths, int[] colors, double uStart, double blocksPerTile) {
        int n = pts.size();
        if (n < 2) return;
        Buf bf = buf(s, b);
        float[] lx = new float[n], ly = new float[n], lz = new float[n], rx = new float[n], ry = new float[n], rz = new float[n];
        double[] u = new double[n];
        double acc = 0;
        for (int i = 0; i < n; i++) {
            Vec3 p = pts.get(i);
            if (i > 0) acc += p.distanceTo(pts.get(i - 1));
            u[i] = uStart + acc / Math.max(0.01, blocksPerTile);
            Vec3 prev = pts.get(Math.max(0, i - 1));
            Vec3 next = pts.get(Math.min(n - 1, i + 1));
            double tx = next.x - prev.x, ty = next.y - prev.y, tz = next.z - prev.z;
            double vx = cx - p.x, vy = cy - p.y, vz = cz - p.z;
            double sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (len < 1e-6) {
                sx = 0;
                sy = 1;
                sz = 0;
                len = 1;
            }
            double h = widths[i] * 0.5 / len;
            lx[i] = (float) (p.x + sx * h - cx);
            ly[i] = (float) (p.y + sy * h - cy);
            lz[i] = (float) (p.z + sz * h - cz);
            rx[i] = (float) (p.x - sx * h - cx);
            ry[i] = (float) (p.y - sy * h - cy);
            rz[i] = (float) (p.z - sz * h - cz);
        }
        for (int i = 0; i < n - 1; i++) {
            if ((colors[i] >>> 24) == 0 && (colors[i + 1] >>> 24) == 0) continue;
            float ua = (float) u[i], ub = (float) u[i + 1];
            bf.add(lx[i], ly[i], lz[i], ua, 0, colors[i]);
            bf.add(rx[i], ry[i], rz[i], ua, 1, colors[i]);
            bf.add(rx[i + 1], ry[i + 1], rz[i + 1], ub, 1, colors[i + 1]);
            bf.add(lx[i + 1], ly[i + 1], lz[i + 1], ub, 0, colors[i + 1]);
        }
    }

    /** 直线带状网格的简便写法。 */
    public void line(Sprite s, Blend b, Vec3 a, Vec3 c, float width, int argb, double uStart, double blocksPerTile) {
        List<Vec3> pts = new ArrayList<>(2);
        pts.add(a);
        pts.add(c);
        ribbon(s, b, pts, new float[]{width, width}, new int[]{argb, argb}, uStart, blocksPerTile);
    }

    /** 旋转的贴图方块（废铁）。sx/sy/sz = 半尺寸，各面按朝向做简单明暗。 */
    public void box(Sprite s, int frame, double x, double y, double z, Quaternionf rot, float sx, float sy, float sz, int argb, float light) {
        Buf bf = buf(s, Blend.SOLID);
        float u0 = s.u0(frame), u1 = s.u1(frame);
        float px = (float) (x - cx), py = (float) (y - cy), pz = (float) (z - cz);
        Vector3f[] c = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            c[i] = new Vector3f((i & 1) == 0 ? -sx : sx, (i & 2) == 0 ? -sy : sy, (i & 4) == 0 ? -sz : sz).rotate(rot).add(px, py, pz);
        }
        int[][] faces = {{2, 3, 7, 6}, {0, 4, 5, 1}, {0, 1, 3, 2}, {4, 6, 7, 5}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        float[] shade = {1.0f, 0.5f, 0.8f, 0.8f, 0.65f, 0.65f};
        float[][] uv = {{u0, 0}, {u1, 0}, {u1, 1}, {u0, 1}};
        for (int f = 0; f < 6; f++) {
            int col = shadeColor(argb, shade[f] * light);
            for (int k = 0; k < 4; k++) {
                Vector3f v = c[faces[f][k]];
                bf.add(v.x, v.y, v.z, uv[k][0], uv[k][1], col);
            }
        }
    }

    private static int shadeColor(int argb, float k) {
        int r = (int) Math.min(255, (argb >> 16 & 255) * k);
        int g = (int) Math.min(255, (argb >> 8 & 255) * k);
        int b = (int) Math.min(255, (argb & 255) * k);
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ 输出

    public void flush() {
        boolean any = false;
        for (Map.Entry<Key, Buf> e : batches.entrySet()) any |= e.getValue().n > 0;
        if (!any) return;
        // Aperture 等会给主帧缓冲挂额外的颜色附件：只写颜色附件 0，画完原样恢复
        GlBuffers.Saved saved = GlBuffers.save();
        try {
            GlBuffers.onlyColor0();
            // 1.0.5 起不再把发光效果送进 Aperture 的泛光缓冲（会让光束、火星时不时变成整片纯红色）
            drawPasses(Blend.values());
        } finally {
            GlSanity.dumpDone();
            for (Buf b : batches.values()) b.n = 0;
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            GlBuffers.restore(saved);
        }
    }

    private void drawPasses(Blend[] order) {
        com.gene.cinematic.config.RenderPath path = com.gene.cinematic.config.GcConfig.renderPath();
        boolean particle = path == com.gene.cinematic.config.RenderPath.PARTICLE;
        java.util.function.Supplier<net.minecraft.client.renderer.ShaderInstance> shader = switch (path) {
            case PARTICLE -> net.minecraft.client.renderer.GameRenderer::getParticleShader;
            case VANILLA -> net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader;
            case OWN -> Shaders::fx;
        };
        net.minecraft.client.renderer.LightTexture light = net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture();
        // 原版粒子着色器要光照贴图（2 号纹理）：我们统一用满亮度（15,15），效果不受明暗影响
        if (particle) light.turnOnLightLayer();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        try {
            drawBatches(order, shader, particle);
        } finally {
            if (particle) light.turnOffLightLayer();
        }
    }

    private void drawBatches(Blend[] order, java.util.function.Supplier<net.minecraft.client.renderer.ShaderInstance> shader, boolean particle) {
        for (Blend blend : order) {
            for (Map.Entry<Key, Buf> e : batches.entrySet()) {
                if (e.getKey().blend() != blend || e.getValue().n == 0) continue;
                RenderSystem.setShader(shader);
                RenderSystem.setShaderTexture(0, e.getKey().tex());
                // 混合、深度、贴图、着色器颜色全部强制重设（别的 MOD 改了状态却没更新原版缓存时，效果会变成没有透明度的实色）
                int texId = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(e.getKey().tex()).getId();
                GlSanity.dump("绘制前（重设前）" + blend + " " + e.getKey().tex(), texId);
                GlSanity.force(blend, texId);
                GlSanity.dump("绘制前（重设后）" + blend + " " + e.getKey().tex(), texId);
                Buf b = e.getValue();
                BufferBuilder bb = Tesselator.getInstance().getBuilder();
                float[] d = b.d;
                if (particle) {
                    // 原版粒子格式：位置、贴图坐标、颜色、光照（0xF000F0 = 满亮度）
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    for (int i = 0; i < b.n; i += 9) {
                        bb.vertex(pose, d[i], d[i + 1], d[i + 2]).uv(d[i + 3], d[i + 4]).color(d[i + 5], d[i + 6], d[i + 7], d[i + 8]).uv2(0xF000F0).endVertex();
                    }
                } else {
                    bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    for (int i = 0; i < b.n; i += 9) {
                        bb.vertex(pose, d[i], d[i + 1], d[i + 2]).uv(d[i + 3], d[i + 4]).color(d[i + 5], d[i + 6], d[i + 7], d[i + 8]).endVertex();
                    }
                }
                BufferUploader.drawWithShader(bb.end());
            }
        }
    }
}
