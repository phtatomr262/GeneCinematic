package com.gene.cinematic.fx.effects;

import com.gene.cinematic.fx.Effect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * sound：客户端播放声音（MOD 自带或原版音效）。服务器已经发的音效不要在这里重复。
 * 参数：id（如 "minecraft:block.beacon.ambient"）、pos（不写 = 在玩家耳边）、volume(1)、pitch(1)
 */
public final class SoundEffect extends Effect {

    @Override
    public boolean lateJoinable() {
        return false;
    }

    @Override
    public int naturalDuration() {
        return 1;
    }

    @Override
    public void init() {
        String id = p.str("id", "");
        if (id.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        SoundEvent ev = SoundEvent.createVariableRangeEvent(new ResourceLocation(id));
        float vol = (float) p.num("volume", 1), pitch = (float) p.num("pitch", 1);
        if (posRef("pos") != null && mc.level != null) {
            Vec3 c = pos("pos", 0);
            if (c != null) {
                mc.level.playLocalSound(c.x, c.y, c.z, ev, SoundSource.AMBIENT, vol, pitch, false);
                return;
            }
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, vol));
    }
}
