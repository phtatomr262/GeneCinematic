// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.bukkit.events;
public class MythicConditionLoadEvent extends org.bukkit.event.Event {
    public String getConditionName() { return null; }
    public io.lumine.mythic.api.config.MythicLineConfig getConfig() { return null; }
    public void register(io.lumine.mythic.api.skills.conditions.ISkillCondition c) { }
    @Override public org.bukkit.event.HandlerList getHandlers() { return null; }
    public static org.bukkit.event.HandlerList getHandlerList() { return null; }
}
