// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.api.skills;
public interface SkillMetadata extends io.lumine.mythic.core.skills.placeholders.PlaceholderMeta {
    SkillCaster getCaster();
    io.lumine.mythic.api.adapters.AbstractEntity getTrigger();
    io.lumine.mythic.api.adapters.AbstractLocation getOrigin();
}
