package com.gene.cinematic.client;

import com.gene.cinematic.scene.SceneLoader;
import com.gene.cinematic.scene.SceneManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 客户端本地命令（不需要服务器，单人世界也能用）。
 * 服务器插件已经占用了 /gcine，客户端命令用 /gcinec，避免两边同名冲突。
 *
 *   /gcinec preview <场景> [起始秒] [at x y z]   本地预览，锚点取玩家脚下
 *   /gcinec preview stop                         停止预览
 *   /gcinec event <场景> <事件> [半径] [刻]       在脚下本地触发事件（测试轰炸：/gcinec event wasteground_bombard strike）
 *   /gcinec skip                                 本地跳过
 *   /gcinec reload                               重载资源包里的场景 JSON（等于 F3+T 只重载场景）
 *   /gcinec post on|off                          全屏后处理（扭曲 / 色差）开关，遇到黑屏先关掉
 *   /gcinec debug                                调试显示开关
 *   /gcinec list                                 列出已加载的场景和 JSON 错误
 */
public final class GcCommands {
    private GcCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("gcinec")
                .then(Commands.literal("preview")
                        .then(Commands.literal("stop").executes(c -> {
                            SceneManager.get().stop("");
                            msg("§7已停止所有场景");
                            return 1;
                        }))
                        .then(Commands.argument("scene", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(SceneLoader.all().keySet(), b))
                                .executes(c -> preview(c, 0, null))
                                .then(Commands.argument("sec", DoubleArgumentType.doubleArg(0))
                                        .executes(c -> preview(c, DoubleArgumentType.getDouble(c, "sec"), null))
                                        .then(Commands.literal("at")
                                                .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                                        .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                                                .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                                        .executes(c -> preview(c, DoubleArgumentType.getDouble(c, "sec"),
                                                                                new Vec3(DoubleArgumentType.getDouble(c, "x"),
                                                                                        DoubleArgumentType.getDouble(c, "y"),
                                                                                        DoubleArgumentType.getDouble(c, "z")))))))))))
                .then(Commands.literal("event")
                        .then(Commands.argument("scene", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(SceneLoader.all().keySet(), b))
                                .then(Commands.argument("event", StringArgumentType.word())
                                        .suggests((c, b) -> {
                                            var def = SceneLoader.get(StringArgumentType.getString(c, "scene"));
                                            java.util.Collection<String> keys = def == null ? java.util.List.<String>of() : def.events().keySet();
                                            return SharedSuggestionProvider.suggest(keys, b);
                                        })
                                        .executes(c -> event(c, 6, 50))
                                        .then(Commands.argument("radius", DoubleArgumentType.doubleArg(0))
                                                .executes(c -> event(c, DoubleArgumentType.getDouble(c, "radius"), 50))
                                                .then(Commands.argument("delay", DoubleArgumentType.doubleArg(0))
                                                        .executes(c -> event(c, DoubleArgumentType.getDouble(c, "radius"),
                                                                DoubleArgumentType.getDouble(c, "delay"))))))))
                .then(Commands.literal("skip").executes(c -> {
                    var s = SceneManager.get().skippable();
                    if (s != null) s.skip(s.now());
                    msg(s == null ? "§7没有可以跳过的场景" : "§7已跳过 " + s.def().id());
                    return 1;
                }))
                .then(Commands.literal("reload").executes(c -> {
                    SceneLoader.reload(Minecraft.getInstance().getResourceManager());
                    msg("§a已重载场景：" + SceneLoader.all().keySet());
                    for (String err : SceneLoader.errors()) msg("§c" + err);
                    return 1;
                }))
                .then(Commands.literal("camera")
                        .then(Commands.literal("on").executes(c -> {
                            com.gene.cinematic.config.GcConfig.setCinematicCamera(true);
                            com.gene.cinematic.config.GcConfig.save();
                            msg("§a演出镜头已开启（演出期间由 MOD 接管镜头）");
                            return 1;
                        }))
                        .then(Commands.literal("off").executes(c -> {
                            com.gene.cinematic.config.GcConfig.setCinematicCamera(false);
                            com.gene.cinematic.config.GcConfig.save();
                            msg("§7演出镜头已关闭（保持自己的视角，特效照常）");
                            return 1;
                        }))
                        .then(Commands.literal("self")
                                .then(Commands.literal("on").executes(c -> {
                                    com.gene.cinematic.config.GcConfig.setCameraShowSelf(true);
                                    com.gene.cinematic.config.GcConfig.save();
                                    msg("§a演出镜头期间画出自己的身体");
                                    return 1;
                                }))
                                .then(Commands.literal("off").executes(c -> {
                                    com.gene.cinematic.config.GcConfig.setCameraShowSelf(false);
                                    com.gene.cinematic.config.GcConfig.save();
                                    msg("§7演出镜头期间不画自己的身体");
                                    return 1;
                                }))))
                .then(Commands.literal("render")
                        .then(Commands.literal("particle").executes(c -> renderPath(com.gene.cinematic.config.RenderPath.PARTICLE)))
                        .then(Commands.literal("vanilla").executes(c -> renderPath(com.gene.cinematic.config.RenderPath.VANILLA)))
                        .then(Commands.literal("own").executes(c -> renderPath(com.gene.cinematic.config.RenderPath.OWN)))
                        .then(Commands.literal("stage")
                                .then(Commands.literal("particles").executes(c -> renderStage(com.gene.cinematic.config.RenderStage.PARTICLES)))
                                .then(Commands.literal("weather").executes(c -> renderStage(com.gene.cinematic.config.RenderStage.WEATHER)))
                                .then(Commands.literal("level").executes(c -> renderStage(com.gene.cinematic.config.RenderStage.LEVEL)))))
                .then(Commands.literal("gldump").executes(c -> {
                    com.gene.cinematic.render.GlSanity.requestDump();
                    msg("§7下一帧把特效绘制时的 OpenGL 状态写进 latest.log（搜索 [GeneCinematic] GL），出现纯红色的时候执行");
                    return 1;
                }))
                .then(Commands.literal("debug").executes(c -> {
                    HudOverlay.debug = !HudOverlay.debug;
                    msg("§7调试显示 " + (HudOverlay.debug ? "§a开" : "§c关"));
                    return 1;
                }))
                .then(Commands.literal("list").executes(c -> {
                    msg("§6[GeneCinematic] §f已加载场景：" + SceneLoader.all().keySet());
                    for (String err : SceneLoader.errors()) msg("§c" + err);
                    return 1;
                })));
    }

    private static int preview(CommandContext<CommandSourceStack> c, double sec, Vec3 at) {
        String scene = StringArgumentType.getString(c, "scene");
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        Vec3 anchor = at != null ? at : player.position();
        if (SceneLoader.get(scene) == null) {
            msg("§c没有场景 " + scene + "，/gcinec list 查看已加载的场景");
            return 0;
        }
        SceneManager.get().play(scene, anchor, System.nanoTime(), (int) Math.round(sec * 20), true);
        msg(String.format(Locale.ROOT, "§a本地预览 %s，从第 %.1f 秒开始，锚点 %.1f %.1f %.1f", scene, sec, anchor.x, anchor.y, anchor.z));
        return 1;
    }

    private static int event(CommandContext<CommandSourceStack> c, double radius, double delay) {
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        String scene = StringArgumentType.getString(c, "scene");
        String ev = StringArgumentType.getString(c, "event");
        Map<String, String> params = new LinkedHashMap<>();
        params.put("pos", String.format(Locale.ROOT, "%.3f,%.3f,%.3f", player.getX(), player.getY(), player.getZ()));
        params.put("radius", String.valueOf(radius));
        params.put("delay", String.valueOf((int) delay));
        SceneManager.get().eventLocal(scene, ev, params);
        msg("§7本地事件 " + scene + " / " + ev + " " + params);
        return 1;
    }

    private static void msg(String s) {
        var p = Minecraft.getInstance().player;
        if (p != null) p.displayClientMessage(Component.literal(s), false);
    }

    private static int renderPath(com.gene.cinematic.config.RenderPath v) {
        com.gene.cinematic.config.GcConfig.setRenderPath(v);
        com.gene.cinematic.config.GcConfig.save();
        msg("§a特效绘制方式：" + v.label + "（立即生效）");
        return 1;
    }

    private static int renderStage(com.gene.cinematic.config.RenderStage v) {
        com.gene.cinematic.config.GcConfig.setRenderStage(v);
        com.gene.cinematic.config.GcConfig.save();
        msg("§a特效绘制阶段：" + v.label + "（立即生效）");
        return 1;
    }
}
