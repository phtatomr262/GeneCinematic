package com.gene.cinematic.render;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.config.Quality;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * 全屏后处理：色差（RGB 错位）、热浪扭曲（最多 4 处）、冲击波空气扭曲。
 *
 * 不用原版的 GameRenderer#postEffect（ArcartX 的 shader 功能会用它，互相覆盖会出问题），
 * 而是在 GUI 绘制之前：把主帧缓冲拷到自己的纹理，再用自己的着色器画回去。
 * 光影（Oculus / Iris）开启或低画质时整段跳过。
 */
public final class PostProcessor {
    private PostProcessor() {}

    private static ShaderInstance shader;
    private static TextureTarget copy;
    private static boolean failed;
    /** 前几次输出要自检：某些显卡驱动 / 渲染类 MOD 下拷贝帧缓冲会得到全黑，检测到就自动关闭后处理。 */
    private static int selfChecks = 4;
    private static final ByteBuffer PIXEL = BufferUtils.createByteBuffer(16);

    public static boolean disabledBySelfCheck() {
        return failed;
    }

    /** 读主帧缓冲正中间几个像素的亮度总和。 */
    private static int probe(RenderTarget main) {
        int sum = 0;
        int[][] pts = {{main.width / 2, main.height / 2}, {main.width / 3, main.height / 2}, {main.width * 2 / 3, main.height / 3}};
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId); // main 也可以是 copy
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        for (int[] pt : pts) {
            PIXEL.clear();
            GL11.glReadPixels(pt[0], pt[1], 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, PIXEL);
            sum += (PIXEL.get(0) & 255) + (PIXEL.get(1) & 255) + (PIXEL.get(2) & 255);
        }
        return sum;
    }

    private static boolean finite(float... v) {
        for (float f : v) if (!Float.isFinite(f)) return false;
        return true;
    }

    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GeneCinematic.MODID, "gcine_post"), DefaultVertexFormat.POSITION_TEX), s -> shader = s);
        } catch (IOException e) {
            GeneCinematic.LOG.error("[GeneCinematic] 后处理着色器加载失败，扭曲 / 色差效果不可用", e);
        }
    }

    /** 注册为「最底层」GUI 覆盖层：世界和手都画完了，GUI 还没画。 */
    public static void render(GuiGraphics g, float partial) {
        FrameState fs = FrameState.current;
        if (failed || shader == null || !fs.needsPost() || !Quality.postFx()) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        GlBuffers.Saved saved = GlBuffers.save();
        try {
            if (copy == null || copy.width != w || copy.height != h) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                copy.setFilterMode(GL11.GL_NEAREST);
                main.bindWrite(true); // 新建帧缓冲时原版会把当前绑定切到 0，切回主帧缓冲
            }
            g.flush();
            int before = selfChecks > 0 ? probe(main) : -1;
            // 只拷贝真正的画面（颜色附件 0）：Aperture 会给主帧缓冲挂法线 / 材质等附件，并改读写目标
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(true);
            GlBuffers.onlyColor0();
            // 自检第一步：拷贝出来的画面是不是黑的（拷贝失败就直接放弃，这一帧不画，不会出现黑屏）
            if (before > 30 && probe(copy) < 3) {
                failed = true;
                main.bindWrite(true);
                GeneCinematic.LOG.warn("[GeneCinematic] 拷贝主帧缓冲得到全黑（显卡驱动或其他渲染类 MOD 不支持），已自动关闭扭曲 / 色差，其他效果不受影响。");
                return;
            }

            double fov = mc.options.fov().get();
            shader.safeGetUniform("ScreenSize").set((float) w, (float) h);
            shader.safeGetUniform("Chroma").set(Float.isFinite(fs.chroma) ? Math.min(2f, fs.chroma) : 0f);
            shader.safeGetUniform("Time").set((float) ((System.currentTimeMillis() % 100000L) / 50.0));
            for (int i = 0; i < 4; i++) {
                float[] v = {0, 0, 0, 0};
                if (i < fs.hazes.size()) {
                    FrameState.Distort d = fs.hazes.get(i);
                    float[] sp = Projector.project(d.pos(), w, h);
                    if (sp != null) {
                        v = new float[]{sp[0], sp[1], Projector.pixelRadius(d.pos(), d.radius(), h, fov), (float) d.strength()};
                        if (!finite(v)) v = new float[]{0, 0, 0, 0};
                    }
                }
                shader.safeGetUniform("Haze" + i).set(v[0], v[1], v[2], v[3]);
            }
            float[] sh = {0, 0, 0, 0};
            if (!fs.shocks.isEmpty()) {
                FrameState.Distort d = fs.shocks.get(0);
                float[] sp = Projector.project(d.pos(), w, h);
                if (sp != null) sh = new float[]{sp[0], sp[1], Projector.pixelRadius(d.pos(), d.radius(), h, fov), (float) d.strength()};
                if (!finite(sh)) sh = new float[]{0, 0, 0, 0};
            }
            shader.safeGetUniform("Shock").set(sh[0], sh[1], sh[2], sh[3]);

            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            main.bindWrite(true);
            GlBuffers.onlyColor0();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.vertex(-1, -1, 0).uv(0, 0).endVertex();
            bb.vertex(1, -1, 0).uv(1, 0).endVertex();
            bb.vertex(1, 1, 0).uv(1, 1).endVertex();
            bb.vertex(-1, 1, 0).uv(0, 1).endVertex();
            BufferUploader.drawWithShader(bb.end());
            main.bindWrite(true);

            // 自检：处理前画面不是黑的，处理后变成全黑 → 这台电脑上后处理不可用，立刻关闭并把这一帧画回去
            if (before >= 0) {
                selfChecks--;
                int after = probe(main);
                main.bindWrite(true);
                if (before > 30 && after < 3) {
                    failed = true;
                    GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, copy.frameBufferId);
                    GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
                    GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
                    main.bindWrite(true);
                    GeneCinematic.LOG.warn("[GeneCinematic] 后处理在这台电脑上输出黑屏（处理前亮度 {}，处理后 {}），已自动关闭扭曲 / 色差，其他效果不受影响。"
                            + "可能和显卡驱动或其他渲染类 MOD（OptiFine、Oculus 等）冲突，请把 latest.log 发给开发。", before, after);
                }
            }
        } catch (Throwable t) {
            failed = true;
            GeneCinematic.LOG.error("[GeneCinematic] 后处理出错，本次游戏内已关闭扭曲 / 色差", t);
        } finally {
            GlBuffers.restore(saved);
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }
}
