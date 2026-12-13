package com.gene.cinematic.bridge.net;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * 保底方案的关键：MM 的粒子是对整个世界广播的（audience=world），没法只发给没装 MOD 的人。
 * 所以在每个玩家的 Netty 管道里插一个出站处理器：场景会话期间，对装了 MOD 的玩家，
 * 丢弃锚点 particle-filter-radius 格内的原版粒子包。声音包、实体包一律不动。
 *
 * 只用反射按「类型」找字段，不依赖 NMS 字段名，Paper 1.20.1（Spigot 映射）和 1.20.5+（Mojang 映射）都能用。
 */
public final class ParticleFilter {

    private static final String HANDLER = "gene_cinematic_particle_filter";

    private final GeneCinematicBridge plugin;
    private final Map<Class<?>, Field[]> coordFields = new ConcurrentHashMap<>();
    private volatile boolean broken;

    public ParticleFilter(GeneCinematicBridge plugin) {
        this.plugin = plugin;
    }

    public void inject(Player p) {
        if (broken) return;
        try {
            Channel ch = channelOf(p);
            if (ch == null) {
                plugin.getLogger().warning("找不到 " + p.getName() + " 的网络通道，粒子拦截不可用（不影响 MOD 效果，只是 MOD 玩家会同时看到 MM 粒子）");
                return;
            }
            UUID id = p.getUniqueId();
            ch.eventLoop().execute(() -> {
                if (ch.pipeline().get(HANDLER) != null) ch.pipeline().remove(HANDLER);
                if (ch.pipeline().get("packet_handler") != null) {
                    ch.pipeline().addBefore("packet_handler", HANDLER, new Handler(id));
                }
            });
        } catch (Throwable t) {
            broken = true;
            plugin.getLogger().warning("粒子拦截初始化失败，已关闭此功能：" + t);
        }
    }

    public void uninject(Player p) {
        try {
            Channel ch = channelOf(p);
            if (ch != null) {
                ch.eventLoop().execute(() -> {
                    if (ch.pipeline().get(HANDLER) != null) ch.pipeline().remove(HANDLER);
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private final class Handler extends ChannelDuplexHandler {
        private final UUID player;

        Handler(UUID player) {
            this.player = player;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (shouldDrop(msg)) {
                promise.setSuccess();
                return;
            }
            super.write(ctx, msg, promise);
        }

        private boolean shouldDrop(Object msg) {
            if (msg == null) return false;
            String name = msg.getClass().getSimpleName();
            if (!"ClientboundLevelParticlesPacket".equals(name) && !"PacketPlayOutWorldParticles".equals(name)) return false;
            if (!plugin.registry().active(player)) return false;
            double[][] zones = plugin.service().filterZones(plugin.worldOf(player));
            if (zones == null) return false;
            Field[] f = coordFields.computeIfAbsent(msg.getClass(), ParticleFilter::findCoordFields);
            if (f == null) return false;
            try {
                double x = f[0].getDouble(msg);
                double y = f[1].getDouble(msg);
                double z = f[2].getDouble(msg);
                for (double[] zn : zones) {
                    double dx = x - zn[0], dy = y - zn[1], dz = z - zn[2];
                    if (dx * dx + dy * dy + dz * dz <= zn[3]) return true;
                }
            } catch (IllegalAccessException e) {
                return false;
            }
            return false;
        }
    }

    /** 粒子包里前三个 double 字段就是 x、y、z（按声明顺序）。 */
    private static Field[] findCoordFields(Class<?> c) {
        List<Field> list = new ArrayList<>();
        for (Field f : c.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || f.getType() != double.class) continue;
            f.setAccessible(true);
            list.add(f);
            if (list.size() == 3) break;
        }
        return list.size() == 3 ? list.toArray(new Field[0]) : null;
    }

    // ------------------------------------------------------------------ 反射找 Netty Channel

    private static Channel channelOf(Player p) throws Exception {
        Object handle = p.getClass().getMethod("getHandle").invoke(p);
        Object listener = fieldValue(handle, f -> {
            String n = f.getType().getSimpleName();
            return n.equals("ServerGamePacketListenerImpl") || n.equals("PlayerConnection");
        });
        if (listener == null) return null;
        Object connection = fieldValue(listener, f -> {
            String n = f.getType().getSimpleName();
            return n.equals("Connection") || n.equals("NetworkManager");
        });
        if (connection == null) return null;
        Object ch = fieldValue(connection, f -> Channel.class.isAssignableFrom(f.getType()));
        return ch instanceof Channel c ? c : null;
    }

    private static Object fieldValue(Object obj, Predicate<Field> test) throws IllegalAccessException {
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || !test.test(f)) continue;
                f.setAccessible(true);
                Object v = f.get(obj);
                if (v != null) return v;
            }
        }
        return null;
    }
}
