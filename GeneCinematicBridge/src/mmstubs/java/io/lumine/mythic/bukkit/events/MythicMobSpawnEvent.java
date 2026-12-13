// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.bukkit.events;
public class MythicMobSpawnEvent extends org.bukkit.event.Event {
    public io.lumine.mythic.api.mobs.MythicMob getMobType() { return null; }
    public org.bukkit.entity.Entity getEntity() { return null; }
    @Override public org.bukkit.event.HandlerList getHandlers() { return null; }
    public static org.bukkit.event.HandlerList getHandlerList() { return null; }
}
