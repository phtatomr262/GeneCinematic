package com.gene.cinematic.bridge;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 记录哪些玩家装了客户端 MOD（收到过 HELLO，协议一致，且没在设置里关掉）。
 * 线程安全：粒子过滤器在 Netty 线程里读。
 */
public final class ModRegistry {

    public record ClientInfo(int protocol, String modVersion, int quality, boolean enabled, long helloTick) {}

    private final Map<UUID, ClientInfo> clients = new ConcurrentHashMap<>();
    /** 某个玩家回报缺失的场景（资源包里没有，对他走保底）。 */
    private final Map<UUID, java.util.Set<String>> missingScenes = new ConcurrentHashMap<>();

    public void put(UUID id, ClientInfo info) {
        clients.put(id, info);
    }

    public ClientInfo get(UUID id) {
        return clients.get(id);
    }

    public void remove(UUID id) {
        clients.remove(id);
        missingScenes.remove(id);
    }

    /** 装了 MOD、协议一致、没关总开关。 */
    public boolean active(UUID id) {
        ClientInfo c = clients.get(id);
        return c != null && c.enabled() && c.protocol() == com.gene.cinematic.bridge.net.Proto.PROTOCOL;
    }

    /** 装了 MOD 且这个场景在他的资源包里存在。 */
    public boolean activeFor(UUID id, String scene) {
        if (!active(id)) return false;
        java.util.Set<String> miss = missingScenes.get(id);
        return miss == null || !miss.contains(scene);
    }

    public void markMissing(UUID id, String scene) {
        missingScenes.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(scene);
    }

    public int count() {
        return (int) clients.values().stream().filter(ClientInfo::enabled).count();
    }
}
