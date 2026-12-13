package com.gene.cinematic.client;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.net.GcNetwork;
import com.gene.cinematic.scene.SceneLoader;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 客户端初始化：配置、网络、按键、着色器、GUI 覆盖层、资源重载、Forge 事件。
 * 1.0.3 起不再做任何「拷贝整屏画面再画回去」的全屏后处理（在部分渲染 MOD 组合下会整屏黑），
 * 所有屏幕效果都是直接画在 GUI 层的像素色块。
 */
public final class ClientBootstrap {
    private ClientBootstrap() {}

    public static void init(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, GcConfig.SPEC);
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new GcConfigScreen(parent)));

        GcNetwork.init();

        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(Keys.SKIP));
        modBus.addListener((RegisterShadersEvent e) -> com.gene.cinematic.render.Shaders.register(e));
        modBus.addListener((RegisterGuiOverlaysEvent e) -> {
            // 最上层：黑边、名牌、闪光、跳过提示、调试信息
            e.registerAboveAll("cinematic", (gui, g, partial, w, h) -> HudOverlay.render(g, partial, w, h));
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener((ResourceManagerReloadListener) SceneLoader::reload));

        MinecraftForge.EVENT_BUS.register(ClientEvents.class);
        GeneCinematic.LOG.info("[GeneCinematic] 客户端已初始化（通道 {}）", GcNetwork.CHANNEL);
    }
}
