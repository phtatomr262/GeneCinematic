// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.bukkit;
public class BukkitAPIHelper {
    public boolean castSkill(org.bukkit.entity.Entity caster, String skill) { return false; }
    public boolean isMythicMob(org.bukkit.entity.Entity e) { return false; }
    public io.lumine.mythic.core.mobs.ActiveMob getMythicMobInstance(org.bukkit.entity.Entity e) { return null; }
}
