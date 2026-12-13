// 编译用空壳：签名照抄 MythicMobsPremium-5.7.2.jar（javap），不打进插件 jar。
package io.lumine.mythic.api.config;
public interface MythicLineConfig {
    String getString(String[] keys, String def, String... aliases);
    double getDouble(String[] keys, double def);
    int getInteger(String[] keys, int def);
    io.lumine.mythic.api.skills.placeholders.PlaceholderString getPlaceholderString(String[] keys, String def, String... aliases);
    String getLine();
}
