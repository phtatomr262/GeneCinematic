package com.gene.cinematic.scene;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.net.GcNetwork;
import com.gene.cinematic.render.FrameState;
import com.gene.cinematic.render.PixelParticles;
import com.gene.cinematic.render.RenderCtx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 所有正在播放的场景（同时可以播多个：苏醒演出、轰炸……）。只在客户端主线程使用。 */
public final class SceneManager {

    public record SyncEvent(String name, int at, Map<String, String> params) {}

    private static final SceneManager INSTANCE = new SceneManager();
    private static long clientTick;

    private final Map<String, SceneInstance> scenes = new LinkedHashMap<>();

    public static SceneManager get() {
        return INSTANCE;
    }

    public static long clientTick() {
        return clientTick;
    }

    public Map<String, SceneInstance> scenes() {
        return scenes;
    }

    // ------------------------------------------------------------------ 服务器指令

    public void play(String id, Vec3 anchor, long seed, int elapsed, boolean local) {
        SceneDef def = SceneLoader.get(id);
        if (def == null) {
            missing(id, local);
            return;
        }
        SceneInstance cur = scenes.get(id);
        if (!local && cur != null && !cur.finished() && cur.anchor().distanceToSqr(anchor) < 0.01 && Math.abs(cur.now() - elapsed) <= 10) {
            return; // 重复的 PLAY（同一刻多个机制调用）
        }
        if (cur != null) cur.dispose();
        scenes.put(id, new SceneInstance(def, anchor, seed, clientTick - elapsed, local));
        GeneCinematic.LOG.debug("播放场景 {} 锚点 {} 从第 {} 刻开始", id, anchor, elapsed);
    }

    public void event(String id, String name, Map<String, String> params) {
        SceneInstance inst = scenes.get(id);
        if (inst == null || inst.finished()) {
            SceneDef def = SceneLoader.get(id);
            if (def == null) {
                missing(id, false);
                return;
            }
            // 事件型场景（轰炸）不需要 PLAY：第一次收到事件时建一个，锚点在原点（事件自带世界坐标）
            inst = new SceneInstance(def, Vec3.ZERO, params.hashCode(), clientTick, false);
            scenes.put(id, inst);
        }
        inst.event(name, params, inst.now());
    }

    /** 本地预览发事件（/gcinec event）。 */
    public void eventLocal(String id, String name, Map<String, String> params) {
        SceneInstance inst = scenes.get(id);
        if (inst == null || inst.finished()) {
            SceneDef def = SceneLoader.get(id);
            if (def == null) {
                missing(id, true);
                return;
            }
            inst = new SceneInstance(def, Vec3.ZERO, 1L, clientTick, true);
            scenes.put(id, inst);
        }
        inst.event(name, params, inst.now());
    }

    public void stop(String id) {
        Iterator<Map.Entry<String, SceneInstance>> it = scenes.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, SceneInstance> e = it.next();
            if (id == null || id.isEmpty() || e.getKey().equals(id)) {
                e.getValue().dispose();
                it.remove();
            }
        }
    }

    public void skip(String id) {
        SceneInstance inst = scenes.get(id);
        if (inst != null) inst.skip(inst.now());
    }

    public void syncTime(String id, int elapsed) {
        SceneInstance inst = scenes.get(id);
        if (inst != null && !inst.local() && inst.resync(elapsed, 10)) {
            GeneCinematic.LOG.debug("场景 {} 校时到第 {} 刻", id, elapsed);
        }
    }

    /** 中途加入 / 重连：按服务器的进度重建场景，并补发还没结束的事件。 */
    public void syncFull(String id, Vec3 anchor, long seed, int elapsed, boolean skipped, int skipTick, List<SyncEvent> events) {
        SceneDef def = SceneLoader.get(id);
        if (def == null) {
            missing(id, false);
            return;
        }
        SceneInstance cur = scenes.remove(id);
        if (cur != null) cur.dispose();
        SceneInstance inst = new SceneInstance(def, anchor, seed, clientTick - elapsed, false);
        for (SyncEvent ev : events) inst.event(ev.name(), ev.params(), ev.at());
        if (skipped) inst.skip(skipTick);
        scenes.put(id, inst);
    }

    public void skipVote(String id, int agreed, int total) {
        SceneInstance inst = scenes.get(id);
        if (inst != null) {
            inst.votesAgreed = agreed;
            inst.votesTotal = total;
        }
    }

    private void missing(String id, boolean local) {
        if (local) {
            var p = Minecraft.getInstance().player;
            if (p != null) p.displayClientMessage(Component.literal("§c[GeneCinematic] 没有场景 " + id + "（检查资源包或日志里的 JSON 错误）"), false);
        } else {
            GeneCinematic.LOG.warn("[GeneCinematic] 服务器要求播放 {}，但资源包里没有这个场景（或 JSON 有错），已通知服务器走保底", id);
            GcNetwork.sendSceneMissing(id);
        }
    }

    // ------------------------------------------------------------------ 每刻 / 每帧

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            clearAll();
            return;
        }
        if (mc.isPaused()) return;
        clientTick++;
        Iterator<Map.Entry<String, SceneInstance>> it = scenes.entrySet().iterator();
        while (it.hasNext()) {
            SceneInstance s = it.next().getValue();
            s.tick();
            if (s.finished()) {
                s.dispose();
                it.remove();
            }
        }
        PixelParticles.tick();
    }

    public void frame(FrameState fs, float partial) {
        for (SceneInstance s : scenes.values()) s.frame(fs, partial);
    }

    public void render(RenderCtx rc) {
        for (SceneInstance s : scenes.values()) s.render(rc);
    }

    public void overlay(GuiGraphics g, int w, int h, float partial) {
        for (SceneInstance s : scenes.values()) s.overlay(g, w, h, partial);
    }

    public SceneInstance skippable() {
        for (SceneInstance s : scenes.values()) if (s.canSkip()) return s;
        return null;
    }

    public void clearAll() {
        for (SceneInstance s : scenes.values()) s.dispose();
        scenes.clear();
        PixelParticles.clear();
    }

    public int effectCount() {
        int n = 0;
        for (SceneInstance s : scenes.values()) n += s.effects().size();
        return n;
    }

    public List<SceneInstance> list() {
        return new ArrayList<>(scenes.values());
    }
}
