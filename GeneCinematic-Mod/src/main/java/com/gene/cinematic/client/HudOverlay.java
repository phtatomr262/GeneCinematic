package com.gene.cinematic.client;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.config.Quality;
import com.gene.cinematic.render.Blend;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.render.Sprite;
import com.gene.cinematic.scene.SceneInstance;
import com.gene.cinematic.scene.SceneManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/** GUI 最上层：场景的屏幕效果（黑边、名牌、闪光、暗角）+ 跳过提示 + 调试信息。 */
public final class HudOverlay {
    private HudOverlay() {}

    public static boolean debug;

    public static void render(GuiGraphics g, float partial, int w, int h) {
        if (!GcConfig.enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        SceneManager.get().overlay(g, w, h, partial);
        renderSkipHint(g, mc.font, w, h);
        if (debug) renderDebug(g, mc.font, partial);
    }

    private static void renderSkipHint(GuiGraphics g, Font font, int w, int h) {
        SceneInstance s = SceneManager.get().skippable();
        if (s == null) return;
        String key = Keys.SKIP.getTranslatedKeyMessage().getString();
        String text;
        if (s.skipRequested && !s.local()) {
            text = s.votesTotal > 0 ? "已请求跳过，等待其他玩家（" + s.votesAgreed + "/" + s.votesTotal + " 已同意）" : "已请求跳过……";
        } else {
            text = "长按 " + key + " 跳过演出" + (s.votesTotal > 0 ? "（" + s.votesAgreed + "/" + s.votesTotal + " 已同意）" : "");
        }
        int tw = font.width(text);
        int x = w - tw - 10, y = h - 22;
        g.fill(x - 4, y - 4, w - 6, y + 12, 0x80000000);
        g.drawString(font, text, x, y, 0xFFE0E0E0, false);
        int hold = ClientEvents.skipHold();
        if (hold > 0 && !s.skipRequested) {
            double k = Math.min(1, hold / (double) GcConfig.skipHoldTicks());
            int bw = (int) ((tw + 4) * k);
            g.fill(x - 4, y + 10, x - 4 + bw, y + 12, 0xFFFF4040);
        }
    }

    private static void renderDebug(GuiGraphics g, Font font, float partial) {
        int y = 4;
        g.drawString(font, "§6[GeneCinematic] §f画质 " + Quality.effective().label + (Quality.shaderPackActive() ? " §e(光影：后处理关闭)" : "")
                + (com.gene.cinematic.render.PostProcessor.disabledBySelfCheck() ? " §c(后处理自检失败已关闭)" : Quality.postFx() ? " §a后处理开" : " §7后处理关")
                + (com.gene.cinematic.compat.ApertureCompat.present() ? " §bAperture 兼容" : "")
                + " §7粒子 " + PixelParticles.count() + " 效果 " + SceneManager.get().effectCount(), 4, y, 0xFFFFFFFF, true);
        y += 10;
        for (Map.Entry<String, SceneInstance> e : SceneManager.get().scenes().entrySet()) {
            SceneInstance s = e.getValue();
            g.drawString(font, String.format("§f%s §7刻 §f%d §7(%.1f 秒)%s%s §7效果 %d", e.getKey(), s.now(), s.time(partial) / 20.0,
                    s.skipped() ? " §e已跳过" : "", s.local() ? " §b本地预览" : "", s.effects().size()), 4, y, 0xFFFFFFFF, true);
            y += 10;
        }
    }

    /** 调试模式下在世界里标出场景锚点和所有命名点（像素十字 + 光点）。 */
    static void renderAnchors(RenderCtx rc) {
        for (SceneInstance s : SceneManager.get().scenes().values()) {
            Vec3 a = s.anchor();
            mark(rc, a, 0xFFFFFF00);
            for (Vec3 off : s.def().anchors().values()) mark(rc, a.add(off), 0xFF40E0FF);
        }
    }

    private static void mark(RenderCtx rc, Vec3 p, int col) {
        rc.billboard(Sprite.STAR, 2, Blend.ADD, p.x, p.y, p.z, 0.5f, 0, col);
        rc.billboard(Sprite.GLOW, 0, Blend.ADD, p.x, p.y, p.z, 0.3f, 0, col);
    }
}
