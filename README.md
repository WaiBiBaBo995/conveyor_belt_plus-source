# Conveyor Belt Plus （English）

Conveyor Belt Plus 3.9.3 runs on Minecraft 1.21.1 with NeoForge and Java 21. This project extends SimpleBelts. The independent Minecraft 1.20.1 Forge port uses Java 17. The mod ID is `conveyor_belt_plus`, the package is `pureneko.conveyor_belt_plus` and the entry point is `pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus`.

JEI, Jade and RTS Building are optional. Replace the previous jar rather than installing two versions together, and back up existing worlds before upgrading.

## Attribution and third-party licenses

Conveyor Belt Plus contains adapted code and behavior derived from [SimpleBelts](https://github.com/Rearth/SimpleBelts), created and maintained by [Rearth](https://github.com/Rearth). The upstream material is licensed under the [Creative Commons Attribution 4.0 International License (CC BY 4.0)](https://github.com/Rearth/SimpleBelts/blob/master/LICENSE). This project is an independent port and extension: the adapted material has been changed for the supported Minecraft/NeoForge versions, package layout and features, and includes further fixes and additions by the Conveyor Belt Plus contributors. No endorsement by Rearth is implied.

The upstream CC BY 4.0 license includes its warranty disclaimer. Project-original material remains available under the MIT License in `LICENSE`; the attribution and license terms above continue to apply to the adapted SimpleBelts material.


## 3.9.3 Reconnecting belts

Repair a gap or replace the last span by clicking either end first. For example, with A → B in place, select an empty support C and then the tail at B to build A → B → C. Scrolling leaves fixed joints alone. Use a splitter to merge or branch. See the [changelog](CHANGELOG.md).

## 3.9.2 Rendering fixes

Cargo moves smoothly across uneven network updates. Targeting an interface or splitter now draws the selection outline over its frame without exposing the background. Transport rates and saved routes are unchanged. See the [changelog](CHANGELOG.md).

## 3.9.1 Belt dyeing and mining

Hold a dye in your main hand and aim at the moving tread. Right-click still loads cargo. Shift + right-click dyes the span between two adjacent supports, including turn guides and automatic supports. Ctrl + right-click follows both directions through continuations until an interface, splitter or open end. A crossing does not join two lines. Keep the route loaded. Use the same gestures with a water bucket to wash without placing or consuming water.

A change costs one dye, even for a whole line. Repeated colors and creative mode cost nothing. The central two thirds take the color. Tier trim and transport behavior are unchanged. Colors survive upgrades, saves and partial cuts. Recovered belts stack normally. [Dye Depot](https://modrinth.com/mod/dye-depot) adds 16 optional colors to the 16 vanilla dyes. Stored colors survive its removal.

The four mining hardness settings in `conveyor_belt_plus.toml` accept 0.1 to 64. Higher values slow mining. Tools, effects and enchantments still apply.

```toml
[mining]
chute_hardness = 3.0
belt_hardness = 2.0
splitter_hardness = 3.0
support_hardness = 2.0
```

Use an official Dye Depot 2.1.3 jar with NeoForge 21.1.209+ for the optional dye test. The test verifies all 32 registered dyes in a separate world. To check client rendering, first run the base GameTest task without optional mods.

```powershell
.\gradlew.bat :neoforge:runGameTest "-PdyeDepotJar=C:/path/to/dye-depot.jar"
.\gradlew.bat :neoforge:runClient -PlineClientSmoke=true -PlinePaintSmoke=true
```

## Building and removing lines

Install the same jar on the server and all clients. Hold a belt and right-click the start, then the destination. Aim at an inventory or tank face to attach an interface, including the top and bottom for straight lifts. An existing interface or splitter port needs no additional interface. Click ordinary terrain to place a support in the adjacent space. Both open ends need their own support.

- **Extend downstream.** Right-click the end of the incoming belt and the new destination in either order. Cargo waits at the join until the next belt has room.
- **Extend upstream.** Right-click a support with only an outgoing belt, then right-click the new source. Cargo flows from the second point into the first and continues along the existing belt. With no point selected, Shift + right-click with a higher-tier belt upgrades the outgoing belt.
- **Finish at a support.** After selecting the first point, right-click the other support with or without Shift. Each click on a valid second support completes a run. For another turn, start another run there. A support carrying a belt through the middle of a run cannot serve as an endpoint. Older routes and drafts retain their saved guides.
- **SolarFlare machine inputs.** If you select a SolarFlare machine input first, right-click a support to add a guide. Shift + right-click a support to use it as the source, or right-click a machine output.
- Sneak and right-click air to discard the draft. The preview shows costs, new support positions and blocked positions. A shortage, obstruction or denied placement cancels construction and keeps the draft for retry.
- The server setting `belt.max_span` defaults to 16. Each run costs one belt per started span, measured between block centers along the curve. Turns, slopes and vertical lifts count. A support is placed at each complete span before the destination, counting from the source. A support already at that position is reused.
- Setting `max_span = 0` under `[belt]` disables automatic intermediate supports and restores one belt per run. Free ends still need stands. Existing lines retain their original cost for upgrades and refunds. Older lines cost one belt. Mining an intermediate support leaves the line running.

| Run at the default span | Belts | New supports |
| --- | ---: | ---: |
| 12 blocks between existing supports | 1 | 0 |
| 16 blocks, two equipment ports | 1 | 0 |
| 17 or 32 blocks, two equipment ports | 2 | 1 at block 16 |
| 32 blocks, one open end | 2 | 2 |
| 32 blocks, two open ends | 2 | 3 |

The table excludes interfaces. A device needs one if its port has no interface yet.

After choosing the first point, scroll up or down to rotate the destination's inlet 90° clockwise or counterclockwise. When building upstream, the wheel turns the new source's outlet. Fixed interfaces keep their facing. Shift-scroll changes the hotbar slot. Material counts are shown just above the hotbar.

Hold attack on the belt to mine a section. Automatic supports, guides that replace a charged support and joins stop the cut. A bend alone does not. Ctrl + attack crosses joins and stops at equipment, splitters and free ends. Release or look away to cancel. Belts and cargo drop at the hit, with only cargo in creative. The stands and interfaces stay. To repair a gap, hold a belt and right-click the two exposed supports in either order. The new section meets the retained ends at their original positions and angles. All nine interfaces, the support and the splitter use the `minecraft:mineable/pickaxe` tag.

Place a support and an interface in the same cell in either order. Aim at the part to interact or mine it. An idle interface can unload a waiting end. A through route keeps running independently.

Craft the interface copier from one copper ingot, one redstone dust and one paper in any order. Sneak-use on an interface to copy, use to paste, or sneak-use in air to clear. It copies compatible settings and rejects oversized rule sets without changing the target.

## Splitter item valves

Right-click with an empty main hand. Select a compass face and set its item switch, input and output rates in items per second. Leave a field blank for unlimited flow, enter `0` to close that direction, or set a positive cap. Enter applies the rate. Each face remembers its settings even when disconnected.

Each face has five non-consuming whitelist or blacklist slots. Left-click with a carried item or drag one from JEI. Select a slot, type an item tag such as `minecraft:logs` and press Enter or **+**. Right-click a slot to clear it. An empty filter allows all items in either mode.

Only connected belts transfer items. A rejected packet waits at the belt end. The splitter keeps one item type at a time and waits when every exit is blocked. Eligible exits share batches, with surplus going to exits that still have capacity. A batch of 20 splits into 2 and 18 when one output allows 2 and the other is unlimited. A steady input at 5 items/s receives one item every four game ticks at 20 TPS. Belt spacing may combine output into small batches. Fluids ignore these item settings.

## Features

- Interfaces attach to top/bottom container faces as well as sides. When placing the interface item directly, hold sneak to select a vertical face. Automatic belt endpoints follow the clicked device face. Connect aligned UP/DOWN interfaces for a straight lift; each item/fluid batch rides a horizontal smooth-stone carrier. Use two interfaces on a shared chest/tank to change between horizontal and vertical routes.
- Same/higher-tier universal interfaces replace item/fluid interfaces in place using sneak + right-click. Existing settings and connections remain; the newly supported domain uses normal defaults.
- Sneak + right-click the belt surface with a higher-tier belt upgrades the whole route, with a flashing new-tier projection. Survival upgrades exchange the original number of belts for the same number at the new tier. Unfinished connection drafts remain available.
- Aimed cargo that fits your inventory/held fluid container shows a white silhouette outline. Terrain occludes it; ordinary server permission and visibility checks still apply.
- Ordinary interface routes send continuous-motion snapshots at 10 Hz; loading, unloading and movement start/stop remain immediate. Construction previews and baked-model queries are cached.

- Three item, fluid and universal interface tiers, with shared belts and splitters. Item IDs are now `item_chute`, `advanced_item_chute`, and `ultimate_item_chute`; old IDs migrate through registry aliases.
- Fluid interfaces extract up to 1,000 / 16,000 / 64,000 mB per batch (configurable) using sided NeoForge fluid capabilities. Glass fluid parcels render the actual fluid sprite/tint, preserve components, and wait or partially unload when a destination tank fills.
- Universal interfaces alternate items and fluids with independently saved filters, blacklist/whitelist, redstone and extraction sides in right-side UI tabs.
- Mark fluid types/tags with filled buckets or tanks, or drag fluid ingredients from JEI. Fill held buckets/mod tanks directly from aimed belt parcels; Jade shows fluid names and mB. RTS supports held containers and selected containers from linked storage.
- Jade shows native fluid sprites for fluid filter rules, belt parcels and splitter contents. Recovered `fluid_packet` items render the contained fluid inside vanilla glass when dropped, held or viewed in inventory.
- Curved conveyors with three speed tiers, matching orange/blue/purple materials and smooth item motion.
- Per-route animation that stops when transport stops; conveyor-shaped placement previews.
- Automatic chute installation using the offhand first, then inventory order, with shortage and sharp-turn checks.
- A four-sided splitter with a configurable 512-item buffer that divides batches evenly between available outputs, automatically skipping blocked entrances; oversized incoming batches enter in bounded parts.
- Three item-interface tiers, with default rule limits of 5/10/15 and a default batch limit of 64 individual items per tier.
- Optional per-chute extraction-side multi-selection in a gear/side-panel UI: query selected faces of the same attached container in round-robin order while obeying sided permissions, filters, redstone and one-batch limits. Defaults to the attached face; insertion is unchanged. Settings persist through saves and upgrades.
- Five per-chute redstone modes: always, no signal, with signal, never, or rising-edge pulse. State survives save/load and upgrades.
- Non-consuming item/JEI markers, exact editable component rules, item tags and blacklist/whitelist modes.
- Sneak + right-click in-place chute upgrades preserve rules, mode, facing, connections and in-flight packets.
- Sneak + right-click in-place belt upgrades preserve route geometry and packet progress; select an individual splitter output face.
- Survival upgrades consume one higher-tier item and return the previous item. Creative upgrades do neither.
- Empty-main-hand right-click pickup of the aimed-at rendered batch, with server-side reach/visibility checks and overflow retained on the belt.
- Right-click any free belt surface with a held stack to insert it at that position, including empty belts and splitter outputs. Recovered fluid parcels reenter fluid transport with their saved contents. Occupied packet spacing refuses insertion without consuming items.
- Failed belt construction restores reserved interfaces to their original inventory/offhand slots and retains the held belt and retry draft, including with a full inventory. RTS supports insertion from held stacks and selected linked-storage items, as well as construction rollback.
- Player-oriented tooltips: purpose, current statistics, basic controls, and Ctrl for extra help.

- After selecting the first point in RTS, right-drag to move the camera. Release without dragging to connect the second point, including when aiming at a support.

- Optional RTS Building integration: continuous cursor/air construction previews, vertical placement with Shift, body upgrades and interface replacement, flashing upgrade previews and pickable cargo outlines. Builder drafts survive material extraction and upgrades. Refunds prefer linked storage, then player inventory, then drop overflow; all actions validate server materials, camera, range and permissions.
- Optional Jade 15.10.6 integration: splitter buffer contents/count, chute filter icons, a text-only chute redstone mode line, and the aimed-at belt packet/count, using existing client synchronization without a new polling channel. Chute redstone mode has its own Jade display toggle.

## Configuration

All settings now use a native NeoForge `ModConfigSpec`, registered as `SERVER` config with the existing filename `conveyor_belt_plus.toml`. NeoForge handles loading, validation, saving, file watching and initial server-to-client synchronization. Legacy stack keys are read during migration only.

The global file remains `config/conveyor_belt_plus.toml`. NeoForge also supports per-world overrides with the same filename in a world's `serverconfig` directory. Existing TOML keys/values are reused; NeoForge may refresh comments, add defaults or correct values and make its standard backups. The supplied 3.6.0 source no longer includes the legacy `.properties` importer: users of that old format must transfer values to TOML manually .

The built-in configuration screen is registered: Mods → Conveyor Belt Plus → Config. SERVER options can be edited while playing a local world, not when connected to someone else's server. File/GUI updates use the native lifecycle. Reopen any chute menu whose rule capacity changed; reconnect remote clients if necessary to refresh displayed settings.

`splitter.buffer_items` still defaults to 512 individual items (range 1..1048576); reducing capacity never deletes existing contents.

Belt speeds range from 0.1 to 64 blocks/s. Set chute.<tier>.items to 1..4096 and filters to 1..54. Existing items values take priority. The old stacks defaults 1/4/8 become 64 for each tier. Other old counts are multiplied by 64 once, after a backup. Matching components can be combined across slots. Receivers accept partial batches. Rules beyond a reduced capacity remain saved but inactive.

`belt.minimum_angle` and `belt.minimum_turn_radius` apply to each new run. A value of `0` disables that individual limit. Basic path geometry and endpoint direction checks remain active.

`fluid_chute.<standard|advanced|ultimate>.millibuckets` sets the fluid batch size (1..1048576 mB); `.filters` sets each fluid rule limit (1..54). Universal interfaces use the item and fluid settings for the respective tab.

`chute.extraction_sides_enabled` defaults to `true`. Disable it to hide the side-settings UI and restore attached-face-only extraction, without deleting per-chute selections. The server rejects side edits while disabled; open menus synchronize the switch and mask through native menu properties.

## Development

The 1.21.1 source and resources are under `neoforge/src`; the independent 1.20.1 build lives in the sibling `1.20.1forge/forge/src` project.
Build and run the automated regression and NeoForge GameTest suites:

```powershell
.\gradlew.bat build --no-daemon --max-workers=1 --console plain
```

Launch only NeoForge:

```powershell
.\gradlew.bat :neoforge:runClient
```

Include optional JEI in the development client:

```powershell
.\gradlew.bat :neoforge:runClient -PwithJei=true
```

Include the optional integrations (RTS 1.1.7 itself requires NeoForge 21.1.221 or newer; the `withRts` test profile uses 21.1.234, while normal release builds retain 21.1.172):

```powershell
.\gradlew.bat :neoforge:runClient '-PwithRts=true' '-PwithJade=true' '-PwithJei=true' '-Prts_test_neoforge_version=21.1.234'
```

The same properties on `:neoforge:runGameTest` additionally enable the real-RTS integration tests in `neoforge/src/compatTest/java` and the Jade text/snapshot tests in `neoforge/src/jadeTest/java`. Quote dotted property values in PowerShell.

After `:neoforge:runGameTest`, use `:neoforge:runClient -PlineClientSmoke=true` to exercise construction, the splitter menu and removal in a disposable copy of the test world. Screenshots are saved in `neoforge/run-line-smoke/screenshots/zh_cn`. Add `-PlineClientLanguage=en_us` for English.

Run `:neoforge:regressionTest` to replay delayed position updates at 30, 60, 120 and 144 FPS. After the base GameTest run, `:neoforge:runClient -PverticalClientSmoke=true` checks parcel travel against the tread and compares block selection with and without F3+B. Screenshots are in `neoforge/run-vertical-smoke/vertical-screenshots/`.

Add `-PsmokeRun=true` for a separate startup-test directory. Tests use `neoforge/build/run-gametest-conveyor-belt-plus` and never open the normal development world's save files. GameTest classes/resources are not included in the release jar.

Create a complete source distribution, including the Gradle wrapper, resources, tests and documentation:

```powershell
.\gradlew.bat sourceZip --no-daemon --max-workers=1 --console plain
```

This runs all checks and writes `build/distributions/conveyor_belt_plus-3.9.3-source.zip`.
On Linux/macOS use `./gradlew` in place of `.\gradlew.bat`. Extract the archive, enter its root
directory and run the same build command. Java 21 and internet access to download Gradle and
dependencies are required on a new machine. Build caches, local worlds, IDE settings, reference
images, previous archives and migration backups are excluded. `clean` removes generated build
output, including source distributions.

Earlier notes describe those releases; current loader requirements and config format are those above.

# Conveyor Belt Plus （中文）

Conveyor Belt Plus 3.9.3 基于 SimpleBelts，适用于 Minecraft 1.21.1、NeoForge 和 Java 21。Minecraft 1.20.1 的 Forge 移植版独立维护。模组 ID 为 `conveyor_belt_plus`，Java 包为 `pureneko.conveyor_belt_plus`，入口类为 `pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus`。

JEI、Jade 和 RTS Building 是可选的。请替换之前的 jar，而不是同时安装两个版本，并在升级前备份现有世界。

## 署名与第三方许可证

Conveyor Belt Plus 包含改编自 [SimpleBelts](https://github.com/Rearth/SimpleBelts) 的代码和行为实现，原作者/维护者为 [Rearth](https://github.com/Rearth)。上游内容采用 [Creative Commons Attribution 4.0 International（CC BY 4.0）许可证](https://github.com/Rearth/SimpleBelts/blob/master/LICENSE)。本项目是独立的移植和扩展：相关内容已针对支持的 Minecraft/NeoForge 版本、包结构和功能进行修改，并由 Conveyor Belt Plus 贡献者加入了额外修复和功能；这不表示 Rearth 对本项目的背书。

上游 CC BY 4.0 许可证包含其“按现状提供”的免责声明。项目原创内容继续按照本项目 `LICENSE` 中的 MIT 许可证提供；上述署名和许可证条款仍适用于改编自 SimpleBelts 的内容。

## 3.9.3 断口续接

补回中间或末尾的一段时，先点哪一端都可以。例如已有 A → B，先点空支架 C，再点带尾 B，接好后货物仍按 A → B → C 前进。滚轮不会改变已有断口的方向。两个入口或两个出口不能直接相接，需要合流或分流时请使用分流器。详见[更新日志](CHANGELOG.md)。

## 3.9.2 渲染修复

修复网络同步不均匀时货物走走停停的问题，以及瞄准接口、分流器时金属外壳沿选框透出背景的问题。运输速度和已保存的线路保持不变。详见[更新日志](CHANGELOG.md)。

## 3.9.1 传送带染色与挖掘

主手拿染料瞄准已铺好的带面。普通右键依旧投料，Shift＋右键染相邻支架之间的一段，Ctrl＋右键向两端染整线。单段染色把转向架和自动支架都当作边界。整线染色穿过续接支架，在接口、分流器或线端停止，交叉的线路各自独立。请保持相关区块加载。换成水桶用相同按键清洗，不消耗水。

生存模式每次改色消耗一个染料。整线只用一个，同色、清洗和创造模式不消耗。带面中间约三分之二着色，两侧边框仍显示等级，运输和过滤不受影响。升级、存读档和局部拆除后，保留的带面维持原色。拆下返还对应等级的普通传送带。原版 16 色始终可用，安装 [Dye Depot](https://modrinth.com/mod/dye-depot) 后新增 16 色，移除它后已存的带面颜色仍保留。

在 `conveyor_belt_plus.toml` 中单独调整挖掘硬度，范围为 0.1～64。数值越大，挖掘越慢。工具和附魔仍然生效，创造模式照常瞬拆。

```toml
[mining]
chute_hardness = 3.0
belt_hardness = 2.0
splitter_hardness = 3.0
support_hardness = 2.0
```

联动版本为 Dye Depot 2.1.3，搭配 NeoForge 21.1.209+。客户端和服务端请同时更新至 3.9.3。

## 铺设与回收

客户端和服务端使用同一版本。手持传送带，依次右键起点和终点。点击容器、储罐或机器的可连接面会自动安装接口。直接点击设备顶面、底面可连接上下对齐的垂直带。已有接口和分流器端口无需再装接口。点击普通方块会在所点面的相邻位置放置支架，空地起点和终点都要用支架。

- **向下游续接**时，右键只有进带的末端支架和新终点，顺序不限。后续线路接通且有空位时，带尾等待的货物会继续运输。
- **向上游反拉**时，先右键只有出带的支架，再右键新起点。货物从第二次点击的位置送往第一次点击的支架，再沿原线路前进。尚未选点时，拿更高级的传送带按住 Shift 右键该支架，仍可升级原出带。
- **接到支架**时，选定第一端后直接右键另一端支架即可，按住 Shift 也能完成连接。需要继续转弯时，再从该支架拉下一段。已有传送带穿过的中间支架不能作为端点。旧线路和旧草稿中的转向点仍会保留。
- **先选 SolarFlare 机器输入口**时，右键支架可添加曲线支点。要从支架出发，按住 Shift 右键支架即可。也可以直接右键机器输出口完成连接。
- 潜行右键空气可重置选点。预览会标出材料数量、支架位置和障碍。缺料、位置被占用或放置被拒绝时，整次取消并保留选点，可直接重试。
- 服务端的 `belt.max_span` 默认为 16。每次连接都按两端方块中心间的曲线长度除以上限，向上取整计算传送带数量。弯道、坡道和垂直段都计入总长。从货物出发的起点开始，每满 16 格且尚未到终点时放置一个支架。该格已有支架就直接复用。
- 在 `[belt]` 下设 `max_span = 0` 可关闭长度限制，每条线路只消耗一个传送带，空地端仍需支架。改配置不会追收旧线路材料。升级、拆除都按原用量计算，旧版线路按一个带处理。建好后单独挖掉中间支架，传送带仍可运行。

| 默认上限下的线路 | 传送带 | 新支架 |
| --- | ---: | ---: |
| 全长 12 格，两端已有支架 | 1 | 0 |
| 16 格，两端接设备 | 1 | 0 |
| 17 格或 32 格，两端接设备 | 2 | 1，放在第 16 格 |
| 32 格，一端接设备，一端为空地 | 2 | 2 |
| 32 格，两端均为空地 | 2 | 3 |

表中未计入接口。设备端尚无接口时，每端另需一个接口。

选择第一端后，滚轮上滑顺时针旋转终点进带方向，下滑逆时针旋转，每次 90°。反拉时，滚轮调整新起点的出带方向。固定接口的朝向不变。Shift 加滚轮切换快捷栏。快捷栏上方显示建造用量。

长按左键挖带面，松开或移开准星即可取消。普通挖掘止于计费支架和续接点，跳过只用于转弯的支架。按住 Ctrl 可以穿过续接点，到设备、分流器或线路末端停止。传送带和在途货物在挖掘处掉落，创造模式只掉货物。接口和支架保留。修复时手持传送带，依次右键断口两侧的支架，先点哪一侧都可以。新带会对齐两侧原有带面的断点和方向。九种接口、支架和分流器均有 `minecraft:mineable/pickaxe` 标签。

同一格内可以按任意顺序放置接口和支架，瞄准对应部件交互或单拆。末端停货可加装接口接入相邻设备，已贯通线路独立运行。

铜锭、红石粉和纸各一个无序合成接口配置复制器。潜行右键接口复制，右键目标粘贴，潜行右键空气清空。只写入兼容设置，过滤格不足时整次拒绝。

## 分流器物品阀门

主手空手右键分流器，默认选中点击的水平面。东、南、西、北四面各自保存物品开关、输入上限、输出上限及过滤规则。速率按件/秒计算，留空表示不限速，`0` 表示关闭该方向。输入数值后按回车生效，断开传送带仍保留设置。

每面有 5 个不消耗物品的过滤格。拿起物品左击格子，或从 JEI 拖入物品。选中格子后还可输入 `minecraft:logs` 等物品标签，按回车或 **+** 应用。右键格子清除规则。未设过滤规则时两种模式都放行。

阀门只作用于连接的传送带，不会主动抽取相邻箱子。入口拒收时，货物停在带尾。分流器仍然只缓存一种物品，所有出口都堵住时保留缓存等待，其他物品也可能排队。能放行的出口均分货物，超出额度的部分转给仍有余量的出口。一次收到 20 件，A 限 2 件/秒、B 不限速且两边都有空间时，分别发出 2 件和 18 件。入口设为 5 件/秒且持续有货时，每 4 个游戏刻接收 1 件。出口受带面间距影响可合并小批次。流体不受物品阀门影响。

## 特性

- 三个物品、流体和通用接口等级，共享传送带和分流器。物品 ID 现在为 `item_chute`、`advanced_item_chute` 和 `ultimate_item_chute`；旧 ID 通过注册表别名迁移。
- 流体接口使用分面 NeoForge 流体能力，每批最多抽取 1,000 / 16,000 / 64,000 mB（可配置）。玻璃流体包裹渲染实际流体精灵/着色，保留组件，并在目标储罐满时等待或部分卸载。
- 通用接口在右侧 UI 标签页中交替处理物品和流体，具有独立保存的过滤器、黑名单/白名单、红石和抽取侧设置。
- 用装满的桶或储罐标记流体类型/标签，或从 JEI 拖拽流体原料。直接从瞄准的传送带包裹填充手持桶/模组储罐；Jade 显示流体名称和 mB。RTS 支持手持容器和来自链接存储的选定容器。
- Jade 为流体过滤规则、传送带包裹和分流器内容显示原生流体精灵。恢复的 `fluid_packet` 物品在掉落、手持或物品栏中查看时，在原生玻璃内渲染所含流体。
- 弯曲传送带，具有三个速度等级，匹配橙色/蓝色/紫色材质和流畅的物品运动。
- 每条路线独立动画，运输停止时动画停止；传送带形状的放置预览。
- 自动安装滑槽，优先使用副手，然后按物品栏顺序，并检查短缺和急转弯。
- 四面分流器，具有可配置的 512 物品缓冲，将批次平均分配到可用输出，自动跳过被阻塞的入口；超大传入批次以有界部分进入。
- 三个物品接口等级，默认规则限制为 5/10/15，每级每批默认 64 件。
- 可选的每个滑槽抽取侧多选，位于齿轮/侧面板 UI 中：以轮询顺序查询同一连接容器的选定面，同时遵守分面权限、过滤器、红石和一批限制。默认为连接面；插入不变。设置通过存档和升级持久化。
- 五种每个滑槽的红石模式：始终、无信号、有信号、从不或上升沿脉冲。状态在保存/加载和升级后保留。
- 非消耗性物品/JEI 标记、精确可编辑组件规则、物品标签和黑名单/白名单模式。
- 潜行 + 右键原地滑槽升级，保留规则、模式、朝向、连接和运输中的包裹。
- 潜行 + 右键原地传送带升级，保留路线几何和包裹进度；选择单个分流器输出面。
- 生存升级消耗一个更高等级物品并返回之前的物品。创造升级两者都不消耗。
- 空主手右键拾取瞄准的已渲染批次，带服务器端触及距离/可见性检查，溢出保留在传送带上。
- 手持堆叠右键任意空闲传送带表面，将其插入该位置，包括空传送带和分流器输出。恢复的流体包裹带着保存的内容重新进入流体运输。被占用的包裹间距会拒绝插入而不消耗物品。
- 失败的传送带建造将预留接口恢复到其原始物品栏/副手槽位，并保留手持传送带和重试草稿，包括在满物品栏时。RTS 支持从手持堆叠和选定链接存储物品插入，以及建造回滚。
- 面向玩家的提示：用途、当前统计、基本控制，按 Ctrl 获取额外帮助。

- 可选 RTS Building 1.1.7 集成：基于光标的传送带预览、跨存储抽取的每个建造者端点草稿，以及远程空手渲染物品拾取，带 RTS 范围/领地/能力检查。
- 可选 Jade 15.10.6 集成：分流器缓冲内容/数量、滑槽过滤图标、仅文本的滑槽红石模式行，以及瞄准的传送带包裹/数量，使用现有客户端同步而不新增轮询通道。滑槽红石模式有自己的 Jade 显示开关。

在 RTS 中选定第一端后，按住右键拖动可移动视角。瞄准第二端后，轻点右键并松开即可连接，瞄准支架时也一样。

## 配置

所有设置现在使用原生 NeoForge `ModConfigSpec`，注册为 `SERVER` 配置，使用现有文件名 `conveyor_belt_plus.toml`。NeoForge 处理加载、验证、保存、文件监视和初始服务器到客户端同步。仅迁移时另外读取旧组数键。

全局文件仍为 `config/conveyor_belt_plus.toml`。NeoForge 还支持世界 `serverconfig` 目录中同名文件的每世界覆盖。现有 TOML 键/值会被复用；NeoForge 可能会刷新注释、添加默认值或修正值，并创建其标准备份。提供的 3.6.0 源码不再包含旧版 `.properties` 导入器：使用该旧格式的用户必须手动将值转移到 TOML。

内置配置屏幕已注册：模组 → Conveyor Belt Plus → 配置。SERVER 选项可以在游玩本地世界时编辑，连接到他人服务器时不能编辑。文件/GUI 更新使用原生生命周期。重新打开任何规则容量已更改的滑槽菜单；如有必要，重新连接远程客户端以刷新显示的设置。

`splitter.buffer_items` 仍默认为 512 个单个物品（范围 1..1048576）；减少容量绝不会删除现有内容。

传送带速度为 0.1～64 格/秒，各接口每批 1～4096 件，过滤格 1～54 个。优先使用 chute.<等级>.items。迁移时备份原文件，旧 stacks 默认值 1/4/8 均改为 64 件，其余旧值只换算一次，乘以 64。同种且组件相同的物品可跨槽合并，接收端按容量分批入库。超出减少后容量的规则仍会保存但处于非活动状态。

`belt.minimum_angle` 与 `belt.minimum_turn_radius` 在每次连接时分别检查。单项设为 `0` 可关闭对应限制，基础路径几何和端点方向检查仍然生效。

`fluid_chute.<standard|advanced|ultimate>.millibuckets` 设置流体批次大小（1..1048576 mB）；`.filters` 设置每个流体规则限制（1..54）。通用接口对相应标签页使用物品和流体设置。

`chute.extraction_sides_enabled` 默认为 `true`。禁用它以隐藏侧设置 UI 并恢复仅连接面抽取，而不删除每个滑槽的选择。服务器在禁用时拒绝侧编辑；打开的菜单通过原生菜单属性同步开关和掩码。

## 开发

1.21.1 源码和资源位于 `neoforge/src` 下；独立的 1.20.1 构建位于同级 `1.20.1forge/forge/src` 项目。

构建并运行自动回归和 NeoForge GameTest 套件：

```powershell
.\gradlew.bat build --no-daemon --max-workers=1 --console plain
```

仅启动 NeoForge：

```powershell
.\gradlew.bat :neoforge:runClient
```

在开发客户端中包含可选 JEI：

```powershell
.\gradlew.bat :neoforge:runClient -PwithJei=true
```

包含可选集成（RTS 1.1.7 本身需要 NeoForge 21.1.221 或更新版本；`withRts` 测试配置默认使用 21.1.234，普通发布构建仍使用 21.1.172）：

```powershell
.\gradlew.bat :neoforge:runClient '-PwithRts=true' '-PwithJade=true' '-PwithJei=true' '-Prts_test_neoforge_version=21.1.234'
```

`:neoforge:runGameTest` 上的相同属性还会启用 `neoforge/src/compatTest/java` 中的真实 RTS 集成测试和 `neoforge/src/jadeTest/java` 中的 Jade 文本/快照测试。在 PowerShell 中为带点的属性值加引号。

运行 `:neoforge:runGameTest` 后，执行 `:neoforge:runClient -PlineClientSmoke=true` 可在测试世界副本中自动验证铺设、阀门和拆除。中文截图位于 `neoforge/run-line-smoke/screenshots/zh_cn`。添加 `-PlineClientLanguage=en_us` 可测试英文界面。

执行 `:neoforge:regressionTest` 可在 30、60、120、144 FPS 下模拟延迟到达的位置更新。基础 GameTest 完成后，执行 `:neoforge:runClient -PverticalClientSmoke=true` 可核对货物和带面的位移，并比较打开和关闭 F3+B 时的选框。截图位于 `neoforge/run-vertical-smoke/vertical-screenshots/`。

添加 `-PsmokeRun=true` 以使用单独的启动测试目录。测试使用 `neoforge/build/run-gametest-conveyor-belt-plus`，并且绝不打开正常开发世界的存档文件。GameTest 类/资源不包含在发布 jar 中。

创建完整的源码分发，包括 Gradle wrapper、资源、测试和文档：

```powershell
.\gradlew.bat sourceZip --no-daemon --max-workers=1 --console plain
```

这会运行所有检查并写入 `build/distributions/conveyor_belt_plus-3.9.3-source.zip`。
在 Linux/macOS 上使用 `./gradlew` 代替 `.\gradlew.bat`。解压归档，进入其根目录并运行相同的构建命令。在新机器上需要 Java 21 和互联网访问以下载 Gradle 和依赖。构建缓存、本地世界、IDE 设置、参考图像、之前的归档和迁移备份会被排除。`clean` 删除生成的构建输出，包括源码分发。

早期说明描述了那些版本；当前加载器要求和配置格式以上文为准。
