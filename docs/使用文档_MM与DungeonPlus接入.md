# 使用文档：MM 和 DungeonPlus 怎么接入 GeneCinematic

> **2026-12-13 起 MOD 必装。** `server-config/` 里已经删掉所有给没装 MOD 的人准备的保底：MM 粒子、控制器逆流红线和落石实体、原版标题、ArcartX 全景镜头。插件的 `particle-filter-radius` 和 `hide-mobs-for-mod-players` 也默认关掉了。没装 MOD 的人进副本只能听到声音、看到 ArcartX 模型，看不到特效。下文提到「保底」「gcineall」「gcineinstalled false」的写法仍然可用，只是废弃地已经不用了。

## 0. 先说清楚：插件注册了什么、没做什么

GeneCinematicBridge 往 MythicMobs 里**只注册了 1 个机制和 2 个条件**：

| 名字 | 类型 | 作用 |
|---|---|---|
| `gcine` | 机制 | 给装了 MOD 的玩家发「开始播放 / 某个事件 / 停止 / 跳过」 |
| `gcineinstalled` | 条件 | 目标玩家装了 MOD（且没在设置里关掉） |
| `gcineall{r=96}` | 条件 | 半径内所有玩家都装了 MOD |

**插件不会启动副本、不会刷怪、不会唤醒 BOSS。** 整条链路是：

```
DungeonPlus（关满 4 个控制器 → wasteground_con_9）
   └─ 刷出 MM 怪物「废弃地_演出导演」
        └─ 导演的技能 废弃地演出_时间轴 第一行：gcine{event=start} ──► 插件 ──► 客户端 MOD 开始播
        └─ 第 112 秒：导演自己执行 克雷瑟斯唤醒（服务器逻辑，和 MOD 无关）
   └─ con9 第 120 秒：wasteground_boss_awake 开打
        └─ 开打 60 秒后刷出 MM「废弃地_轰炸器」
             └─ 每个落点：gcine{event=strike} ──► 客户端画预警圈、拖尾、焦痕
```

所以要让演出跑起来，**DungeonPlus 必须在 E 难度刷出「废弃地_演出导演」和「废弃地_轰炸器」**。你们发给我的 dungeonplus.zip 里还没有这两步，并且 `wasteground_con_9` 会在所有难度立刻唤醒 BOSS（E 难度会和导演第 112 秒的唤醒冲突）。`server-config/DungeonPlus/` 里是改好的三个文件，改动都标了 `[GCINE]`。

---

## 1. 要放到服务器上的文件

| 文件 | 改了什么 |
|---|---|
| `plugins/GeneCinematicBridge-1_0_1.jar` | 新增 |
| `MythicMobs/packs/机械战警/skills/废弃地演出-Skills.yml` | 时间轴开头加 `gcine start`；红线 / 红光 / 落石加 `?!gcineall`；名牌只发给没装 MOD 的人；轰炸落点加 `gcine strike`；新增技能 `废弃地演出_跳过` |
| `MythicMobs/packs/机械战警/mobs/废弃地演出-Mobs.yml` | 阿克塞尔刷出时 `gcine bind`（告诉 MOD 他的实体 ID） |
| `DungeonPlus/actionscript/wasteground.yml` | `wasteground_con_9` 拆成 E / N·H 两条路；新增 `wasteground_awake_now`、`wasteground_boss_awake`、`wasteground_bombard_start`、`wasteground_skip`；`wasteground_ending` 加演出清理 |
| `DungeonPlus/dungeon/wasteground/monster.yml` | 新增怪物组 `演出导演`、`轰炸器` |
| `DungeonPlus/dungeon/wasteground/task/wasteground.yml` | con9 第 120 秒调用 `wasteground_boss_awake` |
| `plugins/GeneCinematicBridge/config.yml` | 第一次启动自动生成，按需改（见第 5 节） |

> 如果你们手上的 DungeonPlus 配置比我拿到的新（例如已经有 con10、`wasteground_boss_awake`），不要直接覆盖，按 `[GCINE]` 注释把改动合并进去。

改完：`/mm reload`、`/dungeon reload`（或重启）。

---

## 2. 各难度的流程

**E 难度（剧情模式）**

| 时间 | 谁做 | 做什么 |
|---|---|---|
| 关满 4 个控制器 | DungeonPlus `wasteground_con_9` | 启动 con9 字幕；刷出 `演出导演` 怪物组 |
| 第 0 秒 | MM 导演 | `gcine{event=start}` → 装了 MOD 的人开始播 |
| 第 8 秒 | MM | 刷出阿克塞尔，`gcine{event=bind}` |
| 第 112 秒 | MM 导演 | `克雷瑟斯唤醒`（BOSS 播 born） |
| 第 113 秒 | MM 导演 | 推开玩家 |
| 第 120 秒 | DungeonPlus con9 | `wasteground_boss_awake`：标题、任务栏、场地光束，并在 60 秒后刷出轰炸器 |
| BOSS 战 | MM 轰炸器 | 每 25 秒一轮，每个落点 `gcine{event=strike}` |
| BOSS 死亡 | DungeonPlus `wasteground_ending` | `废弃地演出_清理` 删掉轰炸器 |

**N / H 难度**：`wasteground_con_9` → `wasteground_awake_now`：立刻唤醒、立刻开打，和原来一样，不刷导演、不刷轰炸器，不发任何 `gcine`。

**全员跳过（E）**：插件执行 MM 技能 `废弃地演出_跳过`（删导演和阿克塞尔、唤醒 BOSS），再执行控制台命令 `dungeon script wasteground_skip <队长>`（停掉 con9 字幕、开打）。

---

## 3. 机制 `gcine` 写法

```yaml
- gcine{scene=<场景ID>;event=<事件>;其他参数} @pir{r=96}
```

目标写「要看到效果的玩家」，一般是 `@pir{r=96}`。没装 MOD 的目标自动跳过；同一刻对多个玩家调用只算一次。

| 参数 | 说明 | 例子 |
|---|---|---|
| `scene` / `s` | 场景 ID（客户端 JSON 文件名） | `wasteground_awaken` |
| `event` / `e` | `start` 开始、`stop` 停止、`skip` 直接跳过，或场景 JSON 里 `events` 的名字 | `strike` |
| `anchor` / `a` | start 时的锚点（JSON 里所有坐标都相对它） | `-386,75,-165`、`@caster` |
| `pos` / `p` | 事件坐标 | `@caster`、`<caster.l.x>,<caster.l.y>,<caster.l.z>` |
| `delay` / `d` | 原样转发，JSON 里用 `$delay` | `50` |
| `radius` / `r` | 原样转发，JSON 里用 `$radius` | `6` |
| `entity` + `bind` | 把实体绑定成名字，JSON 里用 `@entity:名字` 跟随 | `entity=@caster;bind=axel` |
| `seed` | 随机种子（不写自动生成，同场景所有人相同） | |
| `args` | 其他参数 `键:值\|键:值` | `args=color:#FF0000` |

坐标 / 实体可以写 `@caster`、`@origin`、`@target`、`@trigger`。

本项目里用到的全部写法：

```yaml
# 苏醒演出开始（废弃地演出_时间轴 第一行）
- gcine{scene=wasteground_awaken;event=start;anchor=-386,75,-165} @pir{r=96}
# 阿克塞尔刷出 / 飞入时，把实体 ID 发给 MOD
- gcine{scene=wasteground_awaken;event=bind;bind=axel;entity=@caster} @pir{r=96} ~onspawn
- gcine{scene=wasteground_awaken;event=axel_fly;bind=axel;entity=@caster} @pir{r=96}
# 轰炸落点（废弃地轰炸_落点 第一行，施法者就是落点标记）
- gcine{scene=wasteground_bombard;event=strike;pos=@caster;delay=50;radius=6} @pir{r=96}
```

## 4. 条件写法

```yaml
# 只给没装 MOD 的人发原版标题
- sendtitle{title="§c克雷瑟斯";subtitle="§7「方舟」· 苏醒"} @pir{r=96;conditions=[ - gcineinstalled false ]}
# 有人没装 MOD 时才刷保底粒子 / 实体（全员都装了就一个粒子包都不发）
- summon{t=废弃地_控制器逆流} @location{l=-368.5,81,-147.5} ?!gcineall{r=96}
```

---

## 5. config.yml 要看的几项

```yaml
scenes:
  wasteground_awaken:
    skip-mode: all                   # all 全员同意 / leader 队长 / any 任何一人
    skip-permission: ""              # 只允许有这个权限的人跳过，例如通关过一次的玩家
    leader-placeholder: ""           # 队长的 PAPI 变量；留空 = 第一个触发演出的玩家
    on-skip-mm-skills: [废弃地演出_跳过]
    on-skip-commands:
      - "dungeon script wasteground_skip {leader}"   # 先在控制台手动试一次
    particle-filter-radius: 48       # 演出期间对 MOD 玩家丢弃这个半径内的原版粒子
    hide-mobs-for-mod-players: [克雷瑟斯-落石]
```

改完 `/gcine reload`。

---

## 6. 新副本怎么接（以后的序章、工厂）

1. 写场景 JSON：`assets/gene_cinematic/scenes/<新场景>.json`（字段见 `场景JSON字段说明.md`），先用 `/gcinec preview <新场景>` 在单人世界调好。
2. 在那个副本的 MM 演出技能第一行加 `- gcine{scene=<新场景>;event=start;anchor=x,y,z} @pir{r=96}`；需要服务器决定位置的效果（落点之类）用 `gcine{event=...;pos=...}`。
3. `config.yml` 的 `scenes:` 下加一节（`duration` 和 JSON 一致；要跳过就写 `skippable`、`on-skip-...`）。
4. 想让没装 MOD 的人看原来的粒子：原来的 MM 粒子保留，`particle-filter-radius` 写上；全员装了 MOD 时不想刷的东西加 `?!gcineall{r=96}`。

插件和 MOD 本身都不用改。

---

## 7. 常见问题

| 现象 | 原因 / 处理 |
|---|---|
| `/gcine status` 显示未安装 | 客户端没装 MOD、版本不一致，或在 MOD 设置里关了总开关 |
| 进了副本什么都不播 | 导演没刷出来：检查 `演出导演` 怪物组有没有被 `wasteground_story_con9` 启动；`/gcine sessions` 看有没有会话 |
| `/gcine play` 有特效，刷导演（`/mm m s 废弃地_演出导演`）只有黑边、`/gcine sessions` 是 0 个 | 插件 1.0.0 的问题：MM 的 `@pir` 默认不选中创造 / 旁观模式的玩家，管理员用创造模式测试时 `gcine` 一个人都选不到。1.0.1 起 `gcine` 会选中创造模式的玩家。黑边是 ArcartX 镜头，和 MOD 无关 |
| E 难度 BOSS 一开始就醒了 | `wasteground_con_9` 还是旧的（所有难度都立刻 `克雷瑟斯唤醒`），换成第 1 节的版本 |
| 装了 MOD 还看到红色粒子线 | 粒子拦截没生效：看后台有没有「粒子拦截初始化失败」；或者 `particle-filter-radius` 是 0 |
| 跳过后字幕还在播 / 120 秒又开打一次 | `on-skip-commands` 没执行成功，控制台手动执行一次那条命令看报错 |
| 演出到第 19 秒左右画面变黑 | MOD 1.0.2 及之前的全屏扭曲（热浪）造成的。1.0.3 已经去掉全屏后处理，换成 `gene_cinematic-1.0.6.jar` 即可 |
| 光束、阿克塞尔的烟时不时变成纯红色、没有透明度 | 1.0.6 起默认用原版粒子着色器画特效、演出镜头期间默认不画自己的身体。还有问题时依次试 `/gcinec render vanilla`、`/gcinec render own`、`/gcinec render stage level`（都是即时生效，不用重进），记下哪一种正常；都不行就在出现纯红色时输入 `/gcinec gldump`，把 latest.log 发给开发 |
| 不想被接管镜头 / 晕镜头 | MOD 设置里关掉「演出镜头」，或输入 `/gcinec camera off`，特效照常 |
| 日志「客户端没有场景 xxx」 | 资源包里缺 JSON 或 JSON 写错，`/gcinec list` 看错误，这名玩家会自动走保底 |
