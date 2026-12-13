package com.gene.cinematic.render;

import com.gene.cinematic.GeneCinematic;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.ViewportEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 把 camera 效果算出来的镜头应用到原版 Camera 上（在 ViewportEvent.ComputeCameraAngles 里调用：
 * 这时原版已经按玩家算好了位置，世界还没开始画）。
 *
 * 原版 Camera#setPosition 和 detached 字段不是公开的。为了不依赖 Mixin / 混淆名，这里按「类型」反射查找：
 *   - setPosition：Camera 里唯一一个「参数是 Vec3、返回 void」的实例方法
 *   - detached：  逐个试 Camera 的 boolean 字段，改了以后 isDetached() 跟着变的那个
 * 找不到时只改朝向不改位置（等于原地转镜头），并在日志里提示一次，不会崩。
 */
public final class CineCamera {
    private CineCamera() {}

    private static boolean looked, warned;
    private static Method setPosition;
    private static Field positionField;
    private static Field detachedField;
    private static boolean active, lockMove;

    /** 上一帧演出镜头是否接管着画面。 */
    public static boolean active() {
        return active;
    }

    /** 上一帧是否要屏蔽移动输入。 */
    public static boolean lockMove() {
        return active && lockMove;
    }

    private static void lookup(Camera cam) {
        looked = true;
        for (Method m : Camera.class.getDeclaredMethods()) {
            if (Modifier.isStatic(m.getModifiers()) || m.getReturnType() != void.class) continue;
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length == 1 && ps[0] == Vec3.class) {
                try {
                    m.setAccessible(true);
                    setPosition = m;
                } catch (RuntimeException ignored) {
                }
                break;
            }
        }
        if (setPosition == null) {
            for (Field f : Camera.class.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && f.getType() == Vec3.class) {
                    try {
                        f.setAccessible(true);
                        positionField = f;
                    } catch (RuntimeException ignored) {
                    }
                    break;
                }
            }
        }
        boolean before = cam.isDetached();
        for (Field f : Camera.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType() != boolean.class) continue;
            try {
                f.setAccessible(true);
                boolean orig = f.getBoolean(cam);
                f.setBoolean(cam, !orig);
                boolean changed = cam.isDetached() != before;
                f.setBoolean(cam, orig);
                if (changed) {
                    detachedField = f;
                    break;
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        if (setPosition == null && positionField == null) {
            GeneCinematic.LOG.warn("[GeneCinematic] 找不到 Camera 的位置方法，演出镜头只能转向、不能移动");
        }
    }

    private static void setPos(Camera cam, Vec3 v) {
        try {
            if (setPosition != null) setPosition.invoke(cam, v);
            else if (positionField != null) positionField.set(cam, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                GeneCinematic.LOG.warn("[GeneCinematic] 设置镜头位置失败：{}", e.toString());
            }
            setPosition = null;
            positionField = null;
        }
    }

    private static void setDetached(Camera cam, boolean v) {
        if (detachedField == null) return;
        try {
            detachedField.setBoolean(cam, v);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            detachedField = null;
        }
    }

    private static boolean solid(Level level, Vec3 p) {
        BlockPos bp = BlockPos.containing(p);
        return !level.getBlockState(bp).getCollisionShape(level, bp).isEmpty();
    }

    /** 镜头不能卡在墙里：look 点在空气里时从 look 点往镜头方向打一条射线，碰到方块就停在方块前面。 */
    private static Vec3 avoidWalls(Level level, Vec3 look, Vec3 pos) {
        if (level == null || look == null) return pos;
        Minecraft mc = Minecraft.getInstance();
        if (!solid(level, look)) {
            BlockHitResult hit = level.clip(new ClipContext(look, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Vec3 dir = look.subtract(pos);
                double len = dir.length();
                if (len > 1e-6) return hit.getLocation().add(dir.scale(0.3 / len));
            }
            return pos;
        }
        // look 点本身在方块里：只保证镜头自己不在方块里
        Vec3 dir = look.subtract(pos);
        double len = dir.length();
        if (len < 1e-6) return pos;
        Vec3 step = dir.scale(0.5 / len);
        Vec3 p = pos;
        for (int i = 0; i < 40 && solid(level, p); i++) p = p.add(step);
        return p;
    }

    /** 在镜头事件里调用：按 FrameState 里的演出镜头改位置和朝向（权重 < 1 时和玩家视角混合）。 */
    public static void apply(ViewportEvent.ComputeCameraAngles e, FrameState fs) {
        Camera cam = e.getCamera();
        double w = fs.camWeight;
        active = w > 0.001 && fs.camPos != null;
        lockMove = fs.camLockMove;
        if (!active) return;
        if (!looked) lookup(cam);

        Vec3 eye = cam.getPosition();
        Vec3 target = fs.camPos;
        Minecraft mc = Minecraft.getInstance();
        if (fs.camAvoidWalls) target = avoidWalls(mc.level, fs.camLook, target);
        Vec3 pos = eye.add(target.subtract(eye).scale(w));
        if (setPosition != null || positionField != null) {
            setPos(cam, pos);
            // 镜头离开玩家头部后把 Camera 标成「第三人称」，原版才会画出玩家自己的身体
            if (pos.distanceToSqr(eye) > 2.25 && com.gene.cinematic.config.GcConfig.cameraShowSelf()) setDetached(cam, true);
        }

        float yaw = e.getYaw() + Mth.wrapDegrees(fs.camYaw - e.getYaw()) * (float) w;
        float pitch = e.getPitch() + (fs.camPitch - e.getPitch()) * (float) w;
        e.setYaw(yaw);
        e.setPitch(Mth.clamp(pitch, -90f, 90f));
        e.setRoll(e.getRoll() + fs.camRoll * (float) w);
    }

    public static void reset() {
        active = false;
        lockMove = false;
    }
}
