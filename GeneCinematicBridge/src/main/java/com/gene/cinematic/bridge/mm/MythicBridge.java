package com.gene.cinematic.bridge.mm;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * MythicMobs 是软依赖：这个类不引用任何 MM 类，MM 不在时插件照样能用（只是没有 gcine 机制）。
 * 真正用到 MM API 的代码都在 MythicHook 里，只有 MM 存在时才加载。
 */
public class MythicBridge {

    public static MythicBridge create(GeneCinematicBridge plugin) {
        if (Bukkit.getPluginManager().getPlugin("MythicMobs") == null) {
            return new MythicBridge();
        }
        try {
            MythicHook hook = new MythicHook(plugin);
            Bukkit.getPluginManager().registerEvents(hook, plugin);
            return hook;
        } catch (Throwable t) {
            plugin.getLogger().warning("MythicMobs 对接失败（版本不兼容？）：" + t);
            return new MythicBridge();
        }
    }

    public boolean available() {
        return false;
    }

    /** 以玩家为施法者执行一个 MM 技能（跳过时用）。 */
    public boolean castSkill(Player caster, String skill) {
        return false;
    }
}
