# GeneCinematic —— 副本大场景演出（服务器管逻辑，MOD 管画面）

废弃地 · 克雷瑟斯苏醒（约 120 秒）和 BOSS 战电磁炮轰炸的客户端演出。所有世界内效果都由 **32×32 像素贴图** 的粒子 / 面片组成（光束、电弧、符文印记、黑雾、废铁、冲击波、预警圈、焦痕），屏幕效果（白闪、色差、黑边、名牌）按同样的像素风格做。整场演出由 MOD 的演出镜头一镜到底。

**原则：** 影响玩法结果的东西都留在服务器（MM / DungeonPlus），MOD 只负责「看起来怎样」。改 MOD 不能作弊；MOD 出错或玩家没装，副本照常推进，没装的玩家自动看原来的 MM 粒子版本。

## 仓库结构

```
GeneCinematic/
├─ .github/workflows/build.yml        GitHub Actions：同时编译插件、MOD，打包服务器配置
├─ upload_to_GeneCinematic.bat        Windows 一键上传（同 GeneDungeonInspector 的做法）
├─ BUILD_ON_GITHUB.md                 上传和下载成品的步骤
├─ GeneCinematicBridge/               服务端桥接插件（Paper 1.20.1，Java 17）
├─ GeneCinematic-Mod/                 客户端 MOD（Forge 1.20.1 / 47.3.0，Java 17，官方映射）
│   └─ src/main/resources/assets/gene_cinematic/
│       ├─ scenes/wasteground_awaken.json    苏醒演出时间轴（58 条）
│       ├─ scenes/wasteground_bombard.json   轰炸（事件型场景）
│       ├─ textures/{particle,beam,decal,model}/  32px 像素贴图
│       └─ shaders/core/gcine_fx.*           世界效果用的着色器（不做全屏后处理）
├─ server-config/                     要放到服务器上的 MM / DungeonPlus 改动
├─ docs/使用文档_MM与DungeonPlus接入.md  服务器怎么接：gcine 机制、条件、DungeonPlus 流程
├─ docs/场景JSON字段说明.md            策划改时间、颜色、大小看这个
├─ docs/对接与兼容说明.md              协议、MM 机制、跳过流程、ArcartX 兼容、验收对照
└─ tools/gen_textures.py              像素贴图生成器（美术可以直接覆盖 PNG）
```

## 安装

**服务器**
1. `GeneCinematicBridge-1_0_1.jar` 放进 `plugins/`（软依赖 MythicMobs、PlaceholderAPI）。
2. 用 `server-config/MythicMobs/packs/机械战警/` 下的两个文件覆盖同名文件（改动都标了 `[GCINE]`，可以对照合并），然后 `/mm reload`。
3. 用 `server-config/DungeonPlus/` 下的三个文件覆盖（或按 `[GCINE]` 合并）：E 难度刷出演出导演和轰炸器、第 120 秒开打、跳过、结束清理。详细见 **docs/使用文档_MM与DungeonPlus接入.md**。
4. 按需改 `plugins/GeneCinematicBridge/config.yml`（跳过规则、跳过后执行的命令、粒子拦截半径）。

**客户端**：`gene_cinematic-1.0.5.jar` 放进整合包 `mods/`。纯客户端 MOD，服务器不用装；进没有桥接插件的服务器也不会报错。

## 和 ArcartX 的兼容（2.16.1953 及之后版本）

- 独立通道 `gene:cinematic`，不碰 `arcartx:main`；不调用、不反射 ArcartX 的任何类；不用 Mixin。
- 不做全屏后处理，**不碰原版 `postEffect`**（ArcartX 的 shader 功能用的就是它）。
- 演出镜头、震动、FOV 都在 Forge `ViewportEvent` 上做。装了 MOD 的人整场由 MOD 镜头接管，服务器不再给他们播 ArcartX `a camera scene`（MM 里加了 `gcineinstalled false` 条件），两个镜头不会互抢；没装 MOD 的人照旧看 ArcartX 镜头。
- 黑边只隐藏 `minecraft:` 命名空间的原版 HUD，ArcartX 的界面、SendCaption 字幕不受影响。
- 跟随实体只用原版实体网络 ID（服务器在事件里发），不读 ArcartX 模型数据。
- 阿克塞尔、炮弹、爆炸的模型和动画、字幕语音继续由 ArcartX / DungeonPlus 负责，本 MOD 不做。
- 渲染 MOD：已按 Embeddium Gene Fork 0.3.31、Aperture 3.5.3、Aperture Embeddium Bridge 3.4.2 适配，装了 Aperture 时发光效果接入它的泛光（见 docs/对接与兼容说明.md 第 9 节）。

## 常用命令

| 服务器（权限 gcine.admin） | 客户端（本地，不需要服务器） |
|---|---|
| `/gcine play <玩家\|@a> <场景> [起始秒]` | `/gcinec preview <场景> [起始秒] [at x y z]` |
| `/gcine event <玩家\|@a> <场景> <事件> [键=值...]` | `/gcinec event <场景> <事件>` |
| `/gcine stop <玩家\|@a> [场景]` / `/gcine skip <玩家>` | `/gcinec preview stop` / `/gcinec skip` |
| `/gcine status <玩家>` / `/gcine sessions` / `/gcine reload` | `/gcinec reload` / `/gcinec debug` / `/gcinec list` |

客户端命令叫 `/gcinec`：服务器插件已经占用了 `/gcine`，同名会冲突。
