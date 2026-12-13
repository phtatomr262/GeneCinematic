package com.gene.cinematic.bridge.net;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/**
 * gene:cinematic 通道的包格式（与客户端 MOD 的 FriendlyByteBuf 编码一致）：
 * 1 字节包类型 + 内容。VarInt、UTF（VarInt 字节长度 + UTF-8）、double / long 大端。
 *
 * 协议版本 PROTOCOL 任何不兼容改动都要 +1，客户端 MOD 的 Proto.PROTOCOL 同步修改。
 */
public final class Proto {
    private Proto() {}

    public static final String CHANNEL = "gene:cinematic";
    public static final int PROTOCOL = 1;

    // 客户端 -> 服务器
    public static final int C_HELLO = 0x01;
    public static final int C_SKIP_REQUEST = 0x02;
    public static final int C_SCENE_MISSING = 0x03;

    // 服务器 -> 客户端
    public static final int S_PLAY = 0x10;
    public static final int S_EVENT = 0x11;
    public static final int S_STOP = 0x12;
    public static final int S_SKIP = 0x13;
    public static final int S_SYNC = 0x14;
    public static final int S_SKIP_VOTE = 0x15;
    public static final int S_HELLO_REQUEST = 0x17;

    /** 写包。 */
    public static final class Out {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream(64);
        private final DataOutputStream out = new DataOutputStream(bytes);

        public Out(int type) {
            u8(type);
        }

        public Out u8(int v) {
            try { out.writeByte(v); } catch (IOException e) { throw new IllegalStateException(e); }
            return this;
        }

        public Out bool(boolean v) {
            return u8(v ? 1 : 0);
        }

        public Out varInt(int value) {
            int v = value;
            while ((v & ~0x7F) != 0) {
                u8((v & 0x7F) | 0x80);
                v >>>= 7;
            }
            return u8(v);
        }

        public Out utf(String s) {
            byte[] b = (s == null ? "" : s).getBytes(StandardCharsets.UTF_8);
            varInt(b.length);
            try { out.write(b); } catch (IOException e) { throw new IllegalStateException(e); }
            return this;
        }

        public Out f64(double v) {
            try { out.writeDouble(v); } catch (IOException e) { throw new IllegalStateException(e); }
            return this;
        }

        public Out i64(long v) {
            try { out.writeLong(v); } catch (IOException e) { throw new IllegalStateException(e); }
            return this;
        }

        public byte[] bytes() {
            return bytes.toByteArray();
        }
    }

    /** 读包。 */
    public static final class In {
        private final DataInputStream in;

        public In(byte[] data) {
            this.in = new DataInputStream(new ByteArrayInputStream(data));
        }

        public int u8() throws IOException {
            return in.readUnsignedByte();
        }

        public boolean bool() throws IOException {
            return in.readUnsignedByte() != 0;
        }

        public int varInt() throws IOException {
            int value = 0;
            int pos = 0;
            while (true) {
                int b = in.readUnsignedByte();
                value |= (b & 0x7F) << pos;
                if ((b & 0x80) == 0) return value;
                pos += 7;
                if (pos >= 35) throw new IOException("VarInt too big");
            }
        }

        public String utf() throws IOException {
            int len = varInt();
            if (len < 0 || len > 32767 * 3) throw new IOException("string too long: " + len);
            byte[] b = new byte[len];
            in.readFully(b);
            return new String(b, StandardCharsets.UTF_8);
        }
    }
}
