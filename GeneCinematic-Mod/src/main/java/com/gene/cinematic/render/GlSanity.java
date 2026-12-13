package com.gene.cinematic.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL33;

/**
 * 画效果之前把 OpenGL 状态「强制」设成我们要的样子。
 *
 * 原版 RenderSystem / GlStateManager 会缓存状态：缓存里写着「混合已开启」，就不会再真的调用 glEnable(GL_BLEND)。
 * 有些渲染类 MOD（或 ArcartX 模型渲染）直接调 OpenGL 改了状态却不更新这份缓存，
 * 之后我们再 enableBlend() 就什么都不发生——效果没有透明度、整片实色（演出镜头切到第三人称、开始画玩家自己时最容易出现）。
 *
 * 这里每个状态都「先设成别的值、再设回目标值」，保证两次里至少有一次真的发给显卡，缓存和显卡重新一致。
 */
public final class GlSanity {
    private GlSanity() {}

    // ------------------------------------------------------------------ 诊断：/gcinec gldump

    private static boolean dumpRequested, dumping;

    public static void requestDump() {
        dumpRequested = true;
    }

    public static void dumpDone() {
        if (dumping) {
            dumping = false;
            com.gene.cinematic.GeneCinematic.LOG.info("[GeneCinematic] GL ===== 本帧结束 =====");
        }
        if (dumpRequested) {
            dumpRequested = false;
            dumping = true; // 下一次 flush 开始记录（保证记录的是完整的一帧）
        }
    }

    /** 把当前真实的 OpenGL 状态写进日志（只在 /gcinec gldump 之后的一帧里写）。 */
    public static void dump(String where, int expectedTex) {
        if (!dumping) return;
        int[] mask = new int[4];
        java.nio.ByteBuffer cm = org.lwjgl.BufferUtils.createByteBuffer(16);
        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, cm);
        for (int i = 0; i < 4; i++) mask[i] = cm.get(i);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int tex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int sampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        GL13.glActiveTexture(active);
        com.gene.cinematic.GeneCinematic.LOG.info(
                "[GeneCinematic] GL {} | blend={} blend0={} src={} dst={} srcA={} dstA={} eq={} | program={} 应为={} | activeTex={} tex0={} (应为 {}) sampler0={} | colorMask={} depthTest={} depthMask={} cull={} | drawFbo={} drawBuf0={} drawBuf1={} | shaderColor={}",
                where,
                GL11.glIsEnabled(GL11.GL_BLEND), org.lwjgl.opengl.GL30.glIsEnabledi(GL11.GL_BLEND, 0),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB),
                GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), RenderSystem.getShader() == null ? -1 : RenderSystem.getShader().getId(),
                active - GL13.GL_TEXTURE0, tex0, expectedTex, sampler0,
                java.util.Arrays.toString(mask), GL11.glIsEnabled(GL11.GL_DEPTH_TEST), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), GL11.glIsEnabled(GL11.GL_CULL_FACE),
                GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING), GL11.glGetInteger(GL20.GL_DRAW_BUFFER0), GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + 1),
                java.util.Arrays.toString(RenderSystem.getShaderColor()));
    }

    /** 每批效果绘制前调用。 */
    public static void force(Blend blend, int textureId) {
        // 顶点数组：让 BufferUploader 下次一定重新绑定自己的 VAO
        BufferUploader.reset();
        // 着色器颜色（ColorModulator）：别人留下的染色（比如整屏红色）清掉
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        // 混合
        if (blend == Blend.SOLID) {
            GlStateManager._enableBlend();
            GlStateManager._disableBlend();
        } else {
            GlStateManager._disableBlend();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
            // 只混合颜色，不改画面的 alpha 通道（有的渲染 MOD 会把主画面的 alpha 当别的用途）
            if (blend == Blend.ADD) {
                GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            } else {
                GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            }
        }
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
        // 颜色写入、深度
        GlStateManager._colorMask(false, false, false, false);
        GlStateManager._colorMask(true, true, true, true);
        boolean writeDepth = blend == Blend.SOLID;
        GlStateManager._depthMask(!writeDepth);
        GlStateManager._depthMask(writeDepth);
        GlStateManager._disableDepthTest();
        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GL11.GL_ALWAYS);
        GlStateManager._depthFunc(GL11.GL_LEQUAL);
        GlStateManager._enableCull();
        GlStateManager._disableCull();
        GL11.glPolygonMode(GL11.GL_FRONT_AND_BACK, GL11.GL_FILL);
        // 贴图：0 号纹理单元绑定我们的贴图，并解除别人绑上的采样器对象
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GL33.glBindSampler(0, 0);
        if (textureId > 0) {
            GlStateManager._bindTexture(0);
            GlStateManager._bindTexture(textureId);
        }
    }
}
