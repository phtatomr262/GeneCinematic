package com.gene.cinematic.client;

import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.config.Quality;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** MOD 列表里「配置」按钮打开的设置界面。 */
public final class GcConfigScreen extends Screen {

    private final Screen parent;

    public GcConfigScreen(Screen parent) {
        super(Component.literal("GeneCinematic 设置"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2 - 100;
        int y = height / 4 - 12;
        addRenderableWidget(CycleButton.onOffBuilder(GcConfig.enabled())
                .create(cx, y, 200, 20, Component.literal("演出效果总开关"), (b, v) -> GcConfig.setEnabled(v)));
        y += 24;
        addRenderableWidget(CycleButton.<Quality>builder(q -> Component.literal(q.label))
                .withValues(Quality.values()).withInitialValue(GcConfig.quality())
                .create(cx, y, 200, 20, Component.literal("画质"), (b, v) -> GcConfig.setQuality(v)));
        y += 24;
        addRenderableWidget(CycleButton.onOffBuilder(GcConfig.screenShake())
                .create(cx, y, 200, 20, Component.literal("屏幕震动"), (b, v) -> GcConfig.setScreenShake(v)));
        y += 24;
        addRenderableWidget(CycleButton.onOffBuilder(GcConfig.cinematicCamera())
                .create(cx, y, 200, 20, Component.literal("演出镜头（一镜到底）"), (b, v) -> GcConfig.setCinematicCamera(v)));
        y += 24;
        addRenderableWidget(new AbstractSliderButton(cx, y, 200, 20, Component.empty(), GcConfig.flashStrength()) {
            {
                updateMessage();
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal("闪光强度：" + Math.round(value * 100) + "%"));
            }

            @Override
            protected void applyValue() {
                GcConfig.setFlashStrength((int) Math.round(value * 100));
            }
        });
        y += 32;
        addRenderableWidget(Button.builder(Component.literal("完成"), b -> onClose()).bounds(cx, y, 200, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, height / 4 - 24, 0xFFFFFF);
        g.drawCenteredString(font, Component.literal("§7跳过键在「选项 - 控制 - 按键绑定 - GeneCinematic」里修改"), width / 2, height / 4 - 12, 0xA0A0A0);
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public void onClose() {
        GcConfig.save();
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
