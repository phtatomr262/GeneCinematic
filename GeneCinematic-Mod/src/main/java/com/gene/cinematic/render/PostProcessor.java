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
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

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
        try {
            if (copy == null || copy.width != w || copy.height != h) {
                if (copy != null) copy.destroyBuffers();
                copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                copy.setFilterMode(GL11.GL_NEAREST);
            }
            g.flush();
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(true);

            double fov = mc.options.fov().get();
            shader.safeGetUniform("ScreenSize").set((float) w, (float) h);
            shader.safeGetUniform("Chroma").set(Math.min(2f, fs.chroma));
            shader.safeGetUniform("Time").set((float) ((System.currentTimeMillis() % 100000L) / 50.0));
            for (int i = 0; i < 4; i++) {
                float[] v = {0, 0, 0, 0};
                if (i < fs.hazes.size()) {
                    FrameState.Distort d = fs.hazes.get(i);
                    float[] sp = Projector.project(d.pos(), w, h);
                    if (sp != null) {
                        v = new float[]{sp[0], sp[1], Projector.pixelRadius(d.pos(), d.radius(), h, fov), (float) d.strength()};
                    }
                }
                shader.safeGetUniform("Haze" + i).set(v[0], v[1], v[2], v[3]);
            }
            float[] sh = {0, 0, 0, 0};
            if (!fs.shocks.isEmpty()) {
                FrameState.Distort d = fs.shocks.get(0);
                float[] sp = Projector.project(d.pos(), w, h);
                if (sp != null) sh = new float[]{sp[0], sp[1], Projector.pixelRadius(d.pos(), d.radius(), h, fov), (float) d.strength()};
            }
            shader.safeGetUniform("Shock").set(sh[0], sh[1], sh[2], sh[3]);

            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            BufferBuilder bb = Tesselator.getInstance().getBuilder();
            bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            bb.vertex(-1, -1, 0).uv(0, 0).endVertex();
            bb.vertex(1, -1, 0).uv(1, 0).endVertex();
            bb.vertex(1, 1, 0).uv(1, 1).endVertex();
            bb.vertex(-1, 1, 0).uv(0, 1).endVertex();
            BufferUploader.drawWithShader(bb.end());
        } catch (Throwable t) {
            failed = true;
            GeneCinematic.LOG.error("[GeneCinematic] 后处理出错，本次游戏内已关闭扭曲 / 色差", t);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }
}
