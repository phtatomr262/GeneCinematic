package com.gene.cinematic.render;

import com.gene.cinematic.GeneCinematic;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * 自己的世界效果着色器 gcine_fx（内容和原版 position_tex_color 一样，只是名字不同）。
 * Aperture 等渲染 MOD 会按名字改写原版着色器（加光照、法线、材质输出），用自己的着色器，
 * 32px 像素效果就始终按我们设计的样子发光，不被别人的管线二次处理。
 */
public final class Shaders {
    private Shaders() {}

    private static ShaderInstance fx;

    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GeneCinematic.MODID, "gcine_fx"), DefaultVertexFormat.POSITION_TEX_COLOR), s -> fx = s);
        } catch (IOException e) {
            GeneCinematic.LOG.error("[GeneCinematic] 世界效果着色器加载失败，改用原版 position_tex_color", e);
        }
    }

    public static ShaderInstance fx() {
        return fx != null ? fx : GameRenderer.getPositionTexColorShader();
    }
}
