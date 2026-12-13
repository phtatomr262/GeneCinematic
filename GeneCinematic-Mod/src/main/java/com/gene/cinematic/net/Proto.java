package com.gene.cinematic.net;

/** 与服务端插件 com.gene.cinematic.bridge.net.Proto 完全对应。改协议两边同时改，并把 PROTOCOL +1。 */
public final class Proto {
    private Proto() {}

    public static final int PROTOCOL = 1;

    public static final int C_HELLO = 0x01;
    public static final int C_SKIP_REQUEST = 0x02;
    public static final int C_SCENE_MISSING = 0x03;

    public static final int S_PLAY = 0x10;
    public static final int S_EVENT = 0x11;
    public static final int S_STOP = 0x12;
    public static final int S_SKIP = 0x13;
    public static final int S_SYNC = 0x14;
    public static final int S_SKIP_VOTE = 0x15;
    public static final int S_HELLO_REQUEST = 0x17;
}
