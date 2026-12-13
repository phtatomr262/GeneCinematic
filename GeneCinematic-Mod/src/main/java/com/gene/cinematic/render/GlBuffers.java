package com.gene.cinematic.render;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Arrays;

/**
 * 帧缓冲读写目标的保存 / 恢复。
 *
 * Aperture（以及部分光影 MOD）会给原版主帧缓冲挂额外的颜色附件（法线、材质、发光等），并改 glDrawBuffers / glReadBuffer。
 * 我们只想读写真正的画面（颜色附件 0）：画之前切到附件 0，画完原样恢复，不影响对方后续的合成。
 */
public final class GlBuffers {
    private GlBuffers() {}

    public record Saved(int drawFbo, int[] draw, int readFbo, int read) {}

    public static Saved save() {
        int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int n = Math.max(1, Math.min(8, GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS)));
        int[] draw = new int[n];
        for (int i = 0; i < n; i++) draw[i] = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + i);
        int read = GL11.glGetInteger(GL11.GL_READ_BUFFER);
        return new Saved(drawFbo, draw, readFbo, read);
    }

    /** 当前绑定的是自建帧缓冲（不是窗口默认帧缓冲 0）时，只往颜色附件 0 写、从颜色附件 0 读。 */
    public static void onlyColor0() {
        if (GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) != 0) GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        if (GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) != 0) GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
    }

    public static void restore(Saved s) {
        if (s == null) return;
        // 先绑回原来的帧缓冲，再恢复它们各自的读写目标（这两个状态是跟着帧缓冲走的）
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, s.drawFbo());
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, s.readFbo());
        int[] d = s.draw();
        int len = d.length;
        while (len > 1 && d[len - 1] == GL11.GL_NONE) len--;
        if (len == 1) GL11.glDrawBuffer(d[0]);
        else GL20.glDrawBuffers(Arrays.copyOf(d, len));
        GL11.glReadBuffer(s.read());
    }
}
