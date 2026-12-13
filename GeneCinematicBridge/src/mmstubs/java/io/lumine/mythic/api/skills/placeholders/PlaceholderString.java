// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.api.skills.placeholders;
public interface PlaceholderString {
    String get();
    String get(io.lumine.mythic.core.skills.placeholders.PlaceholderMeta meta, io.lumine.mythic.api.adapters.AbstractEntity target);
}
