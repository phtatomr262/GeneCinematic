package com.gene.cinematic.client;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.net.GcNetwork;
import com.gene.cinematic.render.CameraFx;
import com.gene.cinematic.render.CineCamera;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.Projector;
import com.gene.cinematic.render.RenderCtx;
import com.gene.cinematic.scene.SceneInstance;
import com.gene.cinematic.scene.SceneManager;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderHighlightEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Matrix4f;

import java.util.Set;

/** Forge 总线上的客户端事件。 */
public final class ClientEvents {
    private ClientEvents() {}

    private static final RenderCtx RC = new RenderCtx();
    private static int skipHold;
    private static int helloDelay = -1;
    private static boolean lastEnabled = true;

    /** 黑边期间不隐藏的原版 HUD：聊天、字幕、标题（其他 MOD 的覆盖层一律不动）。 */
    private static final Set<ResourceLocation> KEEP = Set.of(
            VanillaGuiOverlay.CHAT_PANEL.id(), VanillaGuiOverlay.SUBTITLES.id(), VanillaGuiOverlay.TITLE_TEXT.id(),
            VanillaGuiOverlay.DEBUG_TEXT.id());

    // ------------------------------------------------------------------ 连接

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        SceneManager.get().clearAll();
        GcNetwork.sendHello();
        helloDelay = 40; // 2 秒后再发一次，防止服务器插件还没准备好
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        SceneManager.get().clearAll();
        CameraFx.clear();
        CineCamera.reset();
    }

    @SubscribeEvent
    public static void onRespawn(ClientPlayerNetworkEvent.Clone e) {
        // 换维度 / 重生时客户端世界会重建：效果引用的实体失效，但场景时间继续（服务器会在换世界时发 STOP / SYNC）
    }

    // ------------------------------------------------------------------ 每刻

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean enabled = GcConfig.enabled();
        if (enabled != lastEnabled) {
            lastEnabled = enabled;
            if (!enabled) SceneManager.get().clearAll();
            if (mc.getConnection() != null) GcNetwork.sendHello();
        }
        if (helloDelay > 0 && --helloDelay == 0 && mc.getConnection() != null) GcNetwork.sendHello();
        if (!enabled) return;
        SceneManager.get().tick();
        CameraFx.tick();
        handleSkipKey(mc);
    }

    private static void handleSkipKey(Minecraft mc) {
        SceneInstance s = SceneManager.get().skippable();
        if (s == null || mc.screen != null) {
            skipHold = 0;
            return;
        }
        if (Keys.SKIP.isDown()) {
            skipHold++;
            if (skipHold == GcConfig.skipHoldTicks() && !s.skipRequested) {
                s.skipRequested = true;
                if (s.local()) s.skip(s.now());
                else GcNetwork.sendSkipRequest(s.def().id());
            }
        } else {
            skipHold = 0;
        }
    }

    public static int skipHold() {
        return skipHold;
    }

    // ------------------------------------------------------------------ 每帧

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        FrameState fs = FrameState.current;
        fs.reset();
        if (!GcConfig.enabled() || Minecraft.getInstance().level == null) return;
        SceneManager.get().frame(fs, e.renderTickTime);
        double kick = CameraFx.strength();
        if (kick > 0) {
            double t = SceneManager.clientTick() + e.renderTickTime;
            fs.shakeYaw += (float) (kick * Math.sin(t * 2.7));
            fs.shakePitch += (float) (kick * Math.cos(t * 3.3));
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (!GcConfig.enabled()) return;
        Matrix4f pose = e.getPoseStack().last().pose();
        Projector.capture(pose, e.getProjectionMatrix(), e.getCamera().getPosition());
        if (SceneManager.get().scenes().isEmpty() && PixelParticles.count() == 0 && !HudOverlay.debug) return;
        RC.begin(pose, e.getCamera(), e.getPartialTick());
        SceneManager.get().render(RC);
        PixelParticles.render(RC);
        if (HudOverlay.debug) HudOverlay.renderAnchors(RC);
        RC.flush();
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        FrameState fs = FrameState.current;
        // 先放演出镜头（一镜到底），再在上面叠加震屏
        CineCamera.apply(e, fs);
        if (!GcConfig.screenShake()) return;
        if (fs.shakeYaw == 0 && fs.shakePitch == 0 && fs.shakeRoll == 0) return;
        // 只做叠加偏移，ArcartX 镜头场景期间照样生效、不抢镜头控制
        e.setYaw(e.getYaw() + fs.shakeYaw);
        e.setPitch(e.getPitch() + fs.shakePitch);
        e.setRoll(e.getRoll() + fs.shakeRoll);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov e) {
        FrameState fs = FrameState.current;
        if (!e.usedConfiguredFov()) return;
        double fov = e.getFOV();
        if (fs.camFov > 0 && fs.camWeight > 0) fov += (fs.camFov - fov) * fs.camWeight;
        fov += fs.fovAdd;
        if (fov != e.getFOV()) e.setFOV(fov);
    }

    @SubscribeEvent
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre e) {
        ResourceLocation id = e.getOverlay().id();
        if (!"minecraft".equals(id.getNamespace())) return;
        if (FrameState.current.hideHud && !KEEP.contains(id)) e.setCanceled(true);
    }

    /** 演出镜头期间不画第一人称的手和方块选框。 */
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (CineCamera.active()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block e) {
        if (CineCamera.active()) e.setCanceled(true);
    }

    /** 演出镜头期间屏蔽移动按键（只是本地输入；服务器上的位置、碰撞、推开都照常）。 */
    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent e) {
        if (!CineCamera.lockMove()) return;
        var in = e.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    // ------------------------------------------------------------------ 命令

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent e) {
        GcCommands.register(e.getDispatcher());
    }
}
