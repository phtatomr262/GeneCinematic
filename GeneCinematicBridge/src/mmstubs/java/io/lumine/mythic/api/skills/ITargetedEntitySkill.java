// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.api.skills;
public interface ITargetedEntitySkill extends ISkillMechanic {
    SkillResult castAtEntity(SkillMetadata data, io.lumine.mythic.api.adapters.AbstractEntity target);
}
