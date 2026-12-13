package com.gene.cinematic.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class Keys {
    private Keys() {}

    /** 跳过演出：默认长按 Enter（回车）1 秒（可在「按键设置 - GeneCinematic」里改）。 */
    public static final KeyMapping SKIP = new KeyMapping("key.gene_cinematic.skip", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_ENTER, "key.categories.gene_cinematic");
}
