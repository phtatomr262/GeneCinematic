package com.gene.cinematic.bridge;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /gcine play   <玩家|@a> <场景> [起始秒] [半径]
 * /gcine event  <玩家|@a> <场景> <事件> [键=值 ...] [r=半径]
 * /gcine stop   <玩家|@a> [场景]
 * /gcine skip   <玩家> [场景]            —— 管理员强制跳过（同玩家投票通过）
 * /gcine status <玩家>
 * /gcine sessions
 * /gcine reload
 *
 * 「@a」表示以执行者（或第一个在线玩家）为中心、半径内的所有玩家（默认 96）。
 * 客户端本地预览命令是 /gcinec（MOD 自带，不经过服务器）。
 */
public final class BridgeCommand implements TabExecutor {

    private final GeneCinematicBridge plugin;

    public BridgeCommand(GeneCinematicBridge plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("gcine.admin")) {
            sender.sendMessage("§c没有权限 gcine.admin");
            return true;
        }
        if (args.length == 0) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "play" -> {
                if (args.length < 3) { help(sender); return true; }
                List<Player> targets = targets(sender, args[1], radiusArg(args, 4));
                int startTicks = args.length >= 4 ? (int) Math.round(parseD(args[3], 0) * 20) : 0;
                Session s = null;
                for (Player p : targets) {
                    if (s == null) s = plugin.service().start(p, args[2], null, null, startTicks);
                    else plugin.service().catchUp(p);
                }
                sender.sendMessage("§a已对 " + targets.size() + " 名玩家播放 " + args[2] + "，从第 " + startTicks / 20.0 + " 秒开始"
                        + (s == null ? "" : "，锚点 " + CinematicService.fmt(s.anchor)));
            }
            case "event" -> {
                if (args.length < 4) { help(sender); return true; }
                Map<String, String> params = new LinkedHashMap<>();
                double radius = 96;
                for (int i = 4; i < args.length; i++) {
                    int eq = args[i].indexOf('=');
                    if (eq <= 0) continue;
                    String k = args[i].substring(0, eq);
                    String v = args[i].substring(eq + 1);
                    if (k.equals("r") && args[1].startsWith("@")) radius = parseD(v, 96);
                    else params.put(k, v);
                }
                if (!params.containsKey("pos") && sender instanceof Player sp && args[3].equals("strike")) {
                    params.put("pos", String.format(Locale.ROOT, "%.2f,%.2f,%.2f", sp.getLocation().getX(), sp.getLocation().getY(), sp.getLocation().getZ()));
                }
                List<Player> targets = targets(sender, args[1], radius);
                for (Player p : targets) plugin.service().event(p, args[2], args[3], params);
                sender.sendMessage("§a已发送事件 " + args[2] + " / " + args[3] + " 给 " + targets.size() + " 名玩家 " + params);
            }
            case "stop" -> {
                if (args.length < 2) { help(sender); return true; }
                String scene = args.length >= 3 ? args[2] : "";
                List<Player> targets = targets(sender, args[1], 96);
                for (Player p : targets) plugin.service().stop(p, scene);
                sender.sendMessage("§a已停止 " + (scene.isEmpty() ? "全部场景" : scene) + "（" + targets.size() + " 名玩家）");
            }
            case "skip" -> {
                if (args.length < 2) { help(sender); return true; }
                Player p = Bukkit.getPlayerExact(args[1]);
                if (p == null) { sender.sendMessage("§c玩家不在线"); return true; }
                int n = 0;
                for (Session s : plugin.service().inWorld(p.getWorld().getName())) {
                    if (args.length >= 3 && !s.scene.equals(args[2])) continue;
                    plugin.service().performSkip(s, plugin.service().leaderOf(s, p));
                    n++;
                }
                sender.sendMessage(n == 0 ? "§7这个玩家所在世界没有正在播放的场景" : "§a已跳过 " + n + " 个场景");
            }
            case "status" -> {
                Player p = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player sp ? sp : null);
                if (p == null) { sender.sendMessage("§c玩家不在线"); return true; }
                ModRegistry.ClientInfo info = plugin.registry().get(p.getUniqueId());
                sender.sendMessage("§6[GeneCinematic] §f" + p.getName() + " §7世界 §f" + p.getWorld().getName());
                if (info == null) {
                    sender.sendMessage(" §7MOD：§c未安装 §7（没收到 HELLO，走 MM 保底）");
                } else {
                    sender.sendMessage(" §7MOD：" + (plugin.registry().active(p.getUniqueId()) ? "§a生效" : "§e不生效")
                            + " §7版本 §f" + info.modVersion() + " §7协议 §f" + info.protocol()
                            + " §7画质 §f" + new String[]{"低", "中", "高"}[Math.max(0, Math.min(2, info.quality()))]
                            + (info.enabled() ? "" : " §c(玩家关闭了效果)"));
                }
                sender.sendMessage(" §7场景：" + plugin.service().describe(p));
            }
            case "sessions" -> {
                long now = CinematicService.now();
                sender.sendMessage("§6[GeneCinematic] §f正在播放的会话 " + plugin.service().sessions().size() + " 个，装了 MOD 的在线玩家 " + plugin.registry().count() + " 名");
                for (Session s : plugin.service().sessions()) {
                    sender.sendMessage(" §7- §f" + s.world + " §7/ §f" + s.scene + " §7第 §f" + String.format("%.1f", s.elapsed(now) / 20.0) + "§7 秒"
                            + (s.skipped ? " §e已跳过" : "") + (s.filtering(now) ? " §a拦截粒子" : ""));
                }
            }
            case "reload" -> {
                plugin.loadSettings();
                sender.sendMessage("§a已重载 config.yml（" + plugin.sceneConfigs().size() + " 个场景配置）");
            }
            default -> help(sender);
        }
        return true;
    }

    private static double radiusArg(String[] args, int idx) {
        return args.length > idx ? parseD(args[idx], 96) : 96;
    }

    private static double parseD(String s, double def) {
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static List<Player> targets(CommandSender sender, String arg, double radius) {
        List<Player> list = new ArrayList<>();
        if (arg.startsWith("@")) {
            Player center = sender instanceof Player sp ? sp : Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
            if (center == null) return list;
            double r2 = radius * radius;
            for (Player p : center.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(center.getLocation()) <= r2) list.add(p);
            }
        } else {
            Player p = Bukkit.getPlayerExact(arg);
            if (p != null) list.add(p);
        }
        return list;
    }

    private void help(CommandSender s) {
        s.sendMessage("§6[GeneCinematic] §f服务端命令（权限 gcine.admin）");
        s.sendMessage(" §e/gcine play <玩家|@a> <场景> [起始秒] [半径]");
        s.sendMessage(" §e/gcine event <玩家|@a> <场景> <事件> [键=值...]");
        s.sendMessage(" §e/gcine stop <玩家|@a> [场景]");
        s.sendMessage(" §e/gcine skip <玩家> [场景]");
        s.sendMessage(" §e/gcine status <玩家>  §7/gcine sessions  /gcine reload");
        s.sendMessage(" §7客户端本地预览用 §f/gcinec preview <场景> [起始秒]");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("play", "event", "stop", "skip", "status", "sessions", "reload")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2) {
            out.add("@a");
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args.length == 3) {
            out.addAll(plugin.sceneConfigs().keySet());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("event")) {
            out.addAll(List.of("strike", "beam_thick", "bind"));
        }
        return out;
    }
}
