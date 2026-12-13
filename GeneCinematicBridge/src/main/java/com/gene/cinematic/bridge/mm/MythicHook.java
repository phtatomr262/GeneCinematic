package com.gene.cinematic.bridge.mm;

import com.gene.cinematic.bridge.GeneCinematicBridge;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * 注册：
 *   机制 gcine{scene=..;event=..;anchor=..;pos=..;delay=..;radius=..;seed=..;entity=..;bind=..}
 *   条件 gcineinstalled            —— 目标玩家装了 MOD（且没关）
 *   条件 gcineall{r=96}            —— 半径内所有玩家都装了 MOD（用来决定要不要刷保底实体）
 *
 * MM 重载（/mm reload）时会重新触发 Load 事件，所以 reload 后照样可用。
 */
final class MythicHook extends MythicBridge implements Listener {

    private final GeneCinematicBridge plugin;
    private int mechanics;
    private int conditions;
    private boolean reportScheduled;

    MythicHook(GeneCinematicBridge plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public boolean castSkill(Player caster, String skill) {
        try {
            return MythicBukkit.inst().getAPIHelper().castSkill(caster, skill);
        } catch (Throwable t) {
            plugin.getLogger().warning("执行 MM 技能 " + skill + " 失败：" + t);
            return false;
        }
    }

    @EventHandler
    public void onMechanicLoad(MythicMechanicLoadEvent e) {
        String n = e.getMechanicName();
        if (n != null && (n.equalsIgnoreCase("gcine") || n.equalsIgnoreCase("genecinematic"))) {
            e.register(new GcineMechanic(plugin, e.getConfig()));
            mechanics++;
            plugin.debug("MM 机制 gcine 已注册：" + e.getConfig().getLine());
            scheduleReport();
        }
    }

    @EventHandler
    public void onConditionLoad(MythicConditionLoadEvent e) {
        String n = e.getConditionName();
        if (n == null) return;
        if (n.equalsIgnoreCase("gcineinstalled")) {
            e.register(new InstalledCondition(plugin));
            conditions++;
            scheduleReport();
        } else if (n.equalsIgnoreCase("gcineall")) {
            e.register(new AllInstalledCondition(plugin, e.getConfig()));
            conditions++;
            scheduleReport();
        }
    }

    /** MM 加载 / 重载技能结束后在后台报一次：这次 MM 认到了几处 gcine。0 处说明 MM 文件没换或没重载。 */
    private void scheduleReport() {
        if (reportScheduled) return;
        reportScheduled = true;
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            plugin.getLogger().info("MythicMobs 已加载 gcine 机制 " + mechanics + " 处、gcine 条件 " + conditions + " 处"
                    + "（换上改好的废弃地配置后，机制应该至少 4 处；0 处说明 MM 用的还是旧文件或没重载）");
            mechanics = 0;
            conditions = 0;
            reportScheduled = false;
        }, 40L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobSpawn(MythicMobSpawnEvent e) {
        try {
            if (e.getMobType() == null || e.getEntity() == null) return;
            plugin.service().onMythicSpawn(e.getEntity(), e.getMobType().getInternalName());
        } catch (Throwable ignored) {
        }
    }
}
