# 场景 JSON 字段说明（策划用）

场景文件放在资源包里：`assets/<命名空间>/scenes/<场景ID>.json`。MOD 自带 `gene_cinematic` 命名空间下的默认场景；服务器资源包里放同名文件就会覆盖，改时间、颜色、大小**不用重新发 MOD**。

改完后在游戏里按 `F3+T`，或输入 `/gcinec reload` 只重载场景。JSON 写错时不会崩：日志和 `/gcinec reload` 会提示「文件 + 第几行 + 哪个字段」，这个场景对你走 MM 保底。

允许写 `//` 注释；任意条目里写 `"_note": "..."` 也会被忽略，可以当备注用。

---

## 1. 基本规则

| 项目 | 说明 |
|---|---|
| 时间单位 | 刻，20 刻 = 1 秒 |
| 坐标 | 全部相对**锚点**。锚点由服务器在 `gcine{event=start;anchor=x,y,z}` 里给出，换副本、换位置只改锚点 |
| 颜色 | `#RRGGBB` 或 `#AARRGGBB`（AA 是透明度） |
| 贴图 | 全部是 32×32 一帧的像素图，横向排成图集。写短名即可，如 `particle/smoke`、`beam/energy_flow`、`decal/rune_ring`；自定义贴图写完整路径 `命名空间:textures/xxx.png`，多帧时加 `texture_frames` |

### 顶层字段

```json
{
  "id": "wasteground_awaken",      // 场景 ID，服务器用它找场景
  "duration": 2400,                // 总时长（刻）。0 = 事件型场景（没有时间轴，只按服务器事件播放，如轰炸）
  "skippable": true,               // 是否显示「长按 Enter 跳过」
  "anchors": { "boss_chest": [0, 11, 0] },   // 命名点，相对锚点
  "timeline": [ ... ],             // 时间轴
  "events": { "strike": [ ... ] }, // 服务器事件触发的效果组
  "on_skip": [ ... ]               // 跳过时播放的结尾（白闪 + 名牌）
}
```

### 坐标写法

| 写法 | 含义 |
|---|---|
| `[dx, dy, dz]` | 相对锚点偏移 |
| `"@boss_chest"` | anchors 里的命名点 |
| `"@ctrl4+0,1.5,0"` | 命名点再加偏移 |
| `"@anchor"` | 锚点本身 |
| `"@event"` / `"@event+0,30,0"` | 服务器事件带来的世界坐标（轰炸落点） |
| `"@entity:axel+0,1.2,0"` | 服务器 `bind` 绑定的实体，跟着实体移动。实体不在时用 `<字段>_fallback`（如 `follow_fallback`） |
| `"@player"` | 本地玩家脚下 |

---

## 2. 时间轴条目

每条要么**新建效果**（有 `effect`），要么**修改已有效果**（有 `target`）。

### 新建

```json
{ "t": 0, "id": "beam_1", "effect": "beam", "from": "@ctrl1", "to": "@boss_chest",
  "width": 0.15, "color": "#FF2020", "until": 2110 }
```

- `t`：开始刻。
- `id`：可选。要被后面的条目修改时必须写。
- `until`：结束刻。不写则效果自己决定（一次性效果播完即结束；光束这类持续效果会一直到场景结束）。
- 其余字段都是效果参数，见第 4 节。

### 修改

```json
{ "t": 1240, "target": "beam_1", "animate": { "width": [0.15, 0.6], "uv_speed": 3, "ticks": 40, "ease": "ease_out" } }
{ "t": 1700, "target": "beam_1", "set": { "color": "#FFFFFF" } }
{ "t": 2100, "target": "beam_1", "remove": true }
{ "t": 2100, "target": "beam_1", "until": 2110 }
```

- `animate`：在 `ticks` 刻内把参数从起始值插值到目标值。值写 `[起始, 目标]`，或只写 `目标`（从当前值开始）。任意数值、颜色、坐标数组都能插值。
- `ease`：`linear`（默认）/ `ease_in` / `ease_out` / `ease_in_out` / `step`。
- `set`：立即改值（等于 ticks = 0 的 animate）。
- `remove`：立即结束。`until`：改结束时间。

> 所有参数都只取决于「场景时间」，所以从任意一秒开始播放（中途加入、断线重连、`/gcinec preview 场景 60`）画面都是那一刻该有的样子。已经过去的一次性效果（闪光、震屏、声音、爆开）迟到超过 5 刻就不补播；持续效果（光束、印记）照常补出来。

---

## 3. 事件和跳过

### events

服务器用 `gcine{scene=...;event=<名字>;...}` 触发。事件组里的 `t` 从**收到事件那一刻**算起，`until` 也是。

事件参数（`pos`、`delay`、`radius`，或 `args=键:值|键:值` 带来的任意参数）用 `"$键"` 引用，数值参数可以加减常数：

```json
"strike": [
  { "t": 0,        "effect": "warning_circle", "pos": "@event", "radius": "$radius", "ticks": "$delay" },
  { "t": 10,       "effect": "projectile_trail", "from": "@event+0,30,0", "to": "@event", "ticks": "$delay-10" },
  { "t": "$delay", "effect": "impact_flash", "pos": "@event", "radius": 10 }
]
```

特殊参数：事件带 `bind` 和 `entity` 时，会把实体 ID 记成命名实体（`@entity:<bind>` 引用），事件组可以为空。

### on_skip

全员同意跳过后，服务器发 SKIP：清掉所有效果，只从当前时刻起播 `on_skip` 里的条目（`t`、`until` 从跳过那一刻算）。

---

## 4. 效果参数

括号里是默认值。所有数值 / 颜色参数都可以 animate。

### 世界内效果（32px 像素粒子 / 面片）

| 效果 | 说明 | 参数 |
|---|---|---|
| `beam` | 两点之间的像素光束，UV 滚动表示能量流向（from → to），带泛光、流动亮点 | `from` `to` `width`(0.15) `color`(#FF2020) `core_color`(#FFD0D0) `texture`(beam/energy_flow) `core_texture`(beam/energy_core) `tile`(1 格/张) `uv_speed`(1.5 格/秒) `bloom`(1) `jitter`(0.03) `grow`(10 刻射出) `start_frac`(0) `end_frac`(1) `dots`(6) `dot_size`(0.16) `flicker`(0；1 = 每 1~2 秒断开一下) `flicker_off`(2) `alpha`(1) |
| `sparks` | 电火花：跳动的电弧 + 火星 + 闪烁光点 | `pos` `rate`(10/秒) `radius`(0.6) `color`(#FF4040) `arcs`(2) `arc_len`(1.2) |
| `ring_decal` | 贴地旋转印记（自动贴合地面方块顶面） | `pos` `radius`(1.2) `texture`(decal/rune_ring) `rotate_speed`(30 度/秒) `color` `alpha`(1) `fade_in`(10) `fade_out`(10) `glow`(0.35) `embers`(4/秒) |
| `heat_haze` | 热气：上升、左右飘的淡色像素（1.0.3 起不再做屏幕扭曲） | `pos` `radius`(1.6) `strength`(0.15 越大越浓) `height`(1.2 升多高) `color`(#FF8060) |
| `fog_spread` | 地面扩散的像素黑雾 | `pos` `radius_from`(0.5) `radius_to`(4) `ticks`(30) `hold`(60) `fade`(20) `color`(#2A0808) `ember_color` `density`(1) `height`(1.6) |
| `fade_entity` | 实体「从雾里显形」：浓烟遮住出现瞬间后逐渐变稀（不改 ArcartX 模型） | `follow` `follow_fallback` `ticks`(30) `height`(2.4) `radius`(0.9) `color` `density`(1.5) |
| `debris_burst` | 爆炸碎片：客户端物理方块 + 像素碎片 + 火花 + 烟 | `pos` `count`(24) `speed`(0.6 格/刻) `lifetime`(60) `size`(0.35) `color`(#6B5A4E) `spark_color` `up`(0.6) `smoke`(true) |
| `falling_debris` | 高空落下的废铁：翻滚、弹跳 1~2 次、扬尘、停留后下沉。落点由服务器种子决定，所有人一样 | `pos` `min_radius`(8) `max_radius`(22) `height`(24) `interval`(20) `spawn_until` `lifetime`(100) `sink`(20) `size`([0.5,1.2]) `color` `sound`(minecraft:block.anvil.land) `volume`(0.6) `pitch`(0.5) |
| `glow_cracks` | BOSS 体表红光裂纹 + 胸口光晕，心跳脉冲 | `pos`/`follow` `radius`(4.5) `height`(14) `color`(#FF2A1A) `pulse_period`(24 刻) `intensity`(1) `cracks`(40) `embers`(8/秒) `chest`([0,11,0]) `chest_size`(2.5) |
| `trail` | 跟随实体的光带拖尾；实体不在时按 from→to 走预设路径 | `follow` `from` `to` `ticks`(60) `ease`(ease_in) `width`(0.6) `color` `length`(6) `embers`(2/刻) |
| `burst_ring` | 一圈向外爆开的光环 | `pos` `radius`(5) `ticks`(8) `color` `count`(28) |
| `shockwave` | 地面冲击波环 + 扬尘，扫过玩家时轻震 | `pos` `radius_to`(24) `ticks`(20) `color` `alpha`(0.8) `shake`(0.6) `dust`(true) |
| `warning_circle` | 贴地预警圈：外圈固定、内圈收缩到 0 时爆炸；**任何画质都不降级** | `pos` `radius`(6) `ticks`(50) `color`(#FF2A2A) `fill_alpha`(0.16) |
| `projectile_trail` | 炮弹拖尾（模型仍是服务器 ArcartX 实体） | `from`(@event+0,30,0) `to`(@event) `ticks`(40) `ease`(linear) `color`(#A8D8FF) `width`(0.35) `length`(8) |
| `impact_flash` | 落地爆炸闪光 + 贴地光斑（模拟动态光，低画质只留闪光） | `pos` `radius`(10) `ticks`(8) `color`(#CFE8FF) `stars`(16) |
| `scorch_decal` | 焦痕，停留后淡出 | `pos` `radius`(5) `texture`(decal/scorch) `lifetime`(100) `fade`(20) `color` `ember`(true) |
| `emitter` | 通用像素粒子发射器（烟柱、火星、光点…） | `pos`/`follow` `sprite`(smoke/ember/spark/star/dust/glow/shard) `rate`(20/秒) `burst`(0) `box`([0.5,0.5,0.5]) 或 `radius`+`height` `velocity`([0,0.05,0]) `spread`(0.02) `gravity` `drag`(0.98) `life`([20,40]) `size`([起,终]) `color` `color_to` `blend`(add/alpha) `ticks`(20) |
| `sound` | 客户端播放声音（服务器已经发的不要重复） | `id` `pos`（不写 = 耳边） `volume`(1) `pitch`(1) |

### 屏幕效果

| 效果 | 说明 | 参数 |
|---|---|---|
| `screen_flash` | 全屏闪光，受玩家「闪光强度」设置控制 | `color`(#FFFFFF) `in`(2) `hold`(4) `out`(20) `strength`(1) |
| `chromatic` | 色差闪烁：屏幕左右边缘错开的红 / 青像素条（受「闪光强度」控制） | `strength`(0.5) `ticks`(10) |
| `fov_kick` | FOV 瞬间变化后回弹 | `amount`(10) `ticks`(10) |
| `screen_shake` | 震屏，按距离衰减（near 内全强度，radius 外为 0）；玩家可关闭 | `pos` `strength`(1) `near`(20) `radius`(40) `ticks`(16) `freq`(1) |
| `letterbox` | 电影黑边，同时隐藏原版 HUD（不隐藏聊天 / 字幕 / 标题 / 其他 MOD 的界面，所以 SendCaption 字幕照常显示）；只是画面，不限制移动 | `height`(0.11) `in`(20) `out`(20) `hold`(60) `hide_hud`(true) `color` |
| `title_card` | BOSS 名牌：像素大字 + 副标题 + 扫光 + 上滑淡出 | `title` `subtitle` `color`(#FF3030) `sub_color`(#A0A0A0) `scale`(4) `sub_scale`(1.5) `y`(0.42) `in`(10) `hold`(50) `out`(12) `sweep`(true) `line`(true) |
| `edge_vignette` | 屏幕边缘闪色（像素台阶暗角） | `color`(#FF2020) `ticks`(12) `in`(3) `alpha`(0.6) `size`(0.12) |
| `camera` | 演出镜头（一镜到底）：按关键帧平滑移动，始终看向 look 点；开头从玩家视角过渡进来，结尾过渡回去；中途加入也先过渡。镜头卡进方块时自动拉出来。玩家可在 MOD 设置或 `/gcinec camera off` 关掉 | `keys`（数组，每帧 `t` 刻 / `pos` / `look` / 可选 `roll` `fov` `pos_fallback` `look_fallback`） `blend_in`(40) `blend_out`(40) `lock_move`(true 屏蔽本地移动按键) `avoid_walls`(true) `max_distance`(128) |

**改镜头：** 关键帧在 `wasteground_awaken.json` 第一条 `camera` 里，坐标都相对锚点（BOSS 出生点），BOSS 正面按 +X（阿克塞尔那一侧）。改完 `/gcinec reload`，再 `/gcinec preview wasteground_awaken 60` 从第 60 秒看。关键帧之间是平滑曲线（不会在关键帧处顿一下），两帧写同一个位置 = 停住。`look` 可以写 `@entity:axel+0,1.2,0` 跟拍实体（找不到实体时用 `look_fallback`）。

---

## 5. 画质档位

| 档位 | 区别 |
|---|---|
| 低 | 关闭贴地光斑；粒子 30%（热气 40%）；废铁每 2 秒 1 块（落点和别人一致）；光束无泛光 |
| 中 | 全部效果，粒子 60% |
| 高 | 全部效果，粒子 100% |

默认跟随原版「粒子」设置（全部 → 高，减少 → 中，最少 → 低）。预警圈、名牌、黑边、演出镜头任何档位都不降级。1.0.3 起没有任何读取屏幕画面的全屏后处理，所以不存在「开了某个渲染 MOD 就黑屏」的问题。

---

## 6. 调试

| 命令（客户端，单人世界也能用） | 说明 |
|---|---|
| `/gcinec preview <场景> [起始秒] [at x y z]` | 本地预览，锚点默认取脚下 |
| `/gcinec preview stop` | 停止 |
| `/gcinec event <场景> <事件> [半径] [刻]` | 在脚下触发事件，例如 `/gcinec event wasteground_bombard strike` |
| `/gcinec skip` | 本地跳过 |
| `/gcinec reload` | 重载场景 JSON 并显示错误 |
| `/gcinec camera on\|off` | 演出镜头开关（关掉后保持自己的视角，特效照常） |
| `/gcinec camera self on\|off` | 演出镜头期间是否画出自己的身体（默认关） |
| `/gcinec render particle\|vanilla\|own` | 特效用哪个着色器画：原版粒子着色器（默认）/ 原版 position_tex_color / 自带 gcine_fx，立即生效 |
| `/gcinec render stage particles\|weather\|level` | 特效在哪个阶段画：原版粒子之后（默认）/ 天气之后 / 整个世界画完之后，立即生效 |
| `/gcinec gldump` | 把下一帧画特效时真实的 OpenGL 状态（混合、着色器、贴图、帧缓冲）写进 latest.log，排查渲染异常用 |
| `/gcinec debug` | 左上角显示场景 / 当前刻 / 效果数，世界里标出锚点（黄）和命名点（蓝） |
| `/gcinec list` | 已加载的场景和 JSON 错误 |

预览废弃地：站到 BOSS 出生点 `-386 75 -165` 执行 `/gcinec preview wasteground_awaken 60`，或在任意地方 `/gcinec preview wasteground_awaken 60 at -386 75 -165`。

---

## 7. 替换贴图

`tools/gen_textures.py` 生成了全部 32px 像素贴图（预览见 `tools/texture_preview.png`）。美术替换时保持 32×32 一帧、帧数不变，直接覆盖 `GeneCinematic-Mod/src/main/resources/assets/gene_cinematic/textures/` 下的同名 PNG；也可以放进服务器资源包同路径覆盖。贴图尽量画成白色 / 灰度，颜色由 JSON 的 `color` 染。
