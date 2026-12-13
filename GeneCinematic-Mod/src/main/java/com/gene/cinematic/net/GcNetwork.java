package com.gene.cinematic.net;

import com.gene.cinematic.GeneCinematic;
import com.gene.cinematic.config.GcConfig;
import com.gene.cinematic.config.Quality;
import com.gene.cinematic.scene.SceneManager;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.event.EventNetworkChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 自定义载荷通道 gene:cinematic（与 ArcartX 的 arcartx:main 完全独立）。
 * 用 EventNetworkChannel 收发原始字节：1 字节包类型 + 内容，和 Paper 插件那边的 Proto 编码一致。
 * 版本判断永远返回 true：没有桥接插件的服务器也能正常进入，只是收不到任何演出。
 */
public final class GcNetwork {
    private GcNetwork() {}

    public static final ResourceLocation CHANNEL = new ResourceLocation("gene", "cinematic");
    private static EventNetworkChannel channel;

    public static void init() {
        channel = NetworkRegistry.ChannelBuilder.named(CHANNEL)
                .networkProtocolVersion(() -> String.valueOf(Proto.PROTOCOL))
                .clientAcceptedVersions(v -> true)
                .serverAcceptedVersions(v -> true)
                .eventNetworkChannel();
        channel.addListener(GcNetwork::onPayload);
    }

    // ------------------------------------------------------------------ 发送

    private static void send(FriendlyByteBuf buf) {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener conn = mc.getConnection();
        if (conn == null) return;
        conn.send(new ServerboundCustomPayloadPacket(CHANNEL, buf));
    }

    private static FriendlyByteBuf buf(int type) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeByte(type);
        return b;
    }

    public static void sendHello() {
        FriendlyByteBuf b = buf(Proto.C_HELLO);
        b.writeVarInt(Proto.PROTOCOL);
        b.writeUtf(GeneCinematic.VERSION);
        b.writeByte(Quality.id());
        b.writeBoolean(GcConfig.enabled());
        send(b);
    }

    public static void sendSkipRequest(String scene) {
        FriendlyByteBuf b = buf(Proto.C_SKIP_REQUEST);
        b.writeUtf(scene);
        send(b);
    }

    public static void sendSceneMissing(String scene) {
        FriendlyByteBuf b = buf(Proto.C_SCENE_MISSING);
        b.writeUtf(scene);
        send(b);
    }

    // ------------------------------------------------------------------ 接收

    private static void onPayload(NetworkEvent event) {
        FriendlyByteBuf payload = event.getPayload();
        if (payload == null) return;
        NetworkEvent.Context ctx = event.getSource().get();
        if (ctx.getDirection() != NetworkDirection.PLAY_TO_CLIENT) return;
        // 先在网络线程里把字节读出来，缓冲区在回调结束后会被释放
        byte[] data = new byte[payload.readableBytes()];
        payload.readBytes(data);
        ctx.enqueueWork(() -> handle(data));
        ctx.setPacketHandled(true);
    }

    private static void handle(byte[] data) {
        if (!GcConfig.enabled() || data.length == 0) return;
        FriendlyByteBuf in = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        try {
            int type = in.readUnsignedByte();
            SceneManager sm = SceneManager.get();
            switch (type) {
                case Proto.S_PLAY -> {
                    String scene = in.readUtf();
                    Vec3 anchor = new Vec3(in.readDouble(), in.readDouble(), in.readDouble());
                    long seed = in.readLong();
                    int elapsed = in.readVarInt();
                    sm.play(scene, anchor, seed, elapsed, false);
                }
                case Proto.S_EVENT -> {
                    String scene = in.readUtf();
                    String name = in.readUtf();
                    Map<String, String> params = readParams(in);
                    sm.event(scene, name, params);
                }
                case Proto.S_STOP -> sm.stop(in.readUtf());
                case Proto.S_SKIP -> sm.skip(in.readUtf());
                case Proto.S_SYNC -> {
                    String scene = in.readUtf();
                    int elapsed = in.readVarInt();
                    boolean full = in.readBoolean();
                    if (!full) {
                        sm.syncTime(scene, elapsed);
                        return;
                    }
                    Vec3 anchor = new Vec3(in.readDouble(), in.readDouble(), in.readDouble());
                    long seed = in.readLong();
                    boolean skipped = in.readBoolean();
                    int skipTick = in.readVarInt();
                    int n = in.readVarInt();
                    List<SceneManager.SyncEvent> events = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        String name = in.readUtf();
                        int at = in.readVarInt();
                        events.add(new SceneManager.SyncEvent(name, at, readParams(in)));
                    }
                    sm.syncFull(scene, anchor, seed, elapsed, skipped, skipTick, events);
                }
                case Proto.S_SKIP_VOTE -> {
                    String scene = in.readUtf();
                    int agreed = in.readVarInt();
                    int total = in.readVarInt();
                    sm.skipVote(scene, agreed, total);
                }
                case Proto.S_HELLO_REQUEST -> sendHello();
                default -> GeneCinematic.LOG.debug("未知包类型 0x{}", Integer.toHexString(type));
            }
        } catch (Exception e) {
            GeneCinematic.LOG.warn("解析 gene:cinematic 包失败", e);
        } finally {
            in.release();
        }
    }

    private static Map<String, String> readParams(FriendlyByteBuf in) {
        int n = in.readVarInt();
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) m.put(in.readUtf(), in.readUtf());
        return m;
    }
}
