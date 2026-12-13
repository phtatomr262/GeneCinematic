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
            if (blend == Blend.ADD) {
                GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO);
            } else {
                GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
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
