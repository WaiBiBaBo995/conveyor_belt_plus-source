# Conveyor Belt Plus 3.9.3 · 传送带增强

**Minecraft 1.20.1 · Forge 47.4.10 · Java 17**

`conveyor_belt_plus-forge-1.20.1-3.9.3.jar` · [更新日志 / Changelog](CHANGELOG.md)

## 安装和升级

在客户端和服务器的 `mods` 目录中安装同一份 Forge 版本。请先备份世界和配置，移除旧版本的同模组 JAR。可选集成使用 JEI 15、Jade 11 和 RTS Building 1.1.8-beta。保留 Forge 旧版物品、接口和线路存档。请勿用此版本直接打开 1.21.1 世界。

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

联动版本为 Dye Depot 1.3.0，搭配 Forge 47.4.10。客户端和服务端请同时更新至 3.9.3。

## 操作

| 操作 | 效果 |
| --- | --- |
| 手持传送带，右键起点和终点 | 铺设线路，预览显示实际需要的传送带、支架和接口数量。直接右键支架即可收尾。先选只有出带的支架可向上游反拉，贯穿线路的中间支架不能用作端点 |
| 选点后滚轮 / Shift 加滚轮 | 自由端每次转动 90°，反拉时调整新起点 / 切换快捷栏。潜行右键空气重置草稿 |
| 瞄准带面长按左键 | 拆至两侧最近的计费支点或续接点，跳过只负责转弯的支架。按 Ctrl 跨过续接支架，到接口、分流器或线路末端为止 |
| 单独拆除中间支架 | 保留曲线，原处不再分段。接口和支架可以按任意顺序同格放置，分别瞄准、设置和拆卸 |
| 空手右键分流器 | 切换四个面，设置每秒收发件数和五个物品或标签过滤格。留空不限速，0 关闭该方向。JEI 可拖入过滤标记 |
| 手持铜锭、红石粉、纸各一合成的接口配置复制器 | 潜行右键复制，右键粘贴兼容页，潜行右键空气清空。规则超出目标容量时整次拒绝 |

生存拆带返还该段实际用带和货物，创造只掉货物。断开时上游等待，下游继续输送。重新连接断口两侧支架即可恢复。接口或分流器的其他支路、未拆段及其货物保留。旧 Forge 3.8 线路保留原计费，不因跨度变更补扣。

保留三档物品、流体和通用接口、原地升级、竖直升降、手动投放与拾取、流体包、抽取面、五种红石模式和过滤功能。物品接口按件跨槽提取，要求物品和 NBT 一致。流体以 mB 计。分流器仍使用单品缓存，物品阀门不改变流体包的运输规则。

## 世界配置

`<世界目录>/serverconfig/conveyor_belt_plus.toml` 由服务器管理。单人游戏可在存档打开时通过 Forge 模组配置界面编辑。

- `belt.max_span` 默认 16，0 关闭长度限制。只影响新铺设线路。
- `chute.standard.items`、`chute.advanced.items` 和 `chute.ultimate.items` 默认每批 64 件，范围 1～4096。
- 旧 `stacks` 迁移前先备份。各级原默认 1、4、8 都变成 64，其他组数乘以 64 一次。已有 `items` 优先。
- `splitter.buffer_items` 默认 512。三档过滤上限默认 5、10、15。流体单批上限默认 1000、16000、64000 mB。

## 3.9.3 Reconnecting belts

Repair a gap or replace the last span by clicking either end first. For example, with A → B in place, select an empty support C and then the tail at B to build A → B → C. Scrolling leaves fixed joints alone. Use a splitter to merge or branch. See the [changelog](CHANGELOG.md).

## 3.9.2 Rendering fixes

Cargo moves smoothly across uneven network updates. Targeting an interface or splitter now draws the selection outline over its frame without exposing the background. Transport rates and saved routes are unchanged. See the [changelog](CHANGELOG.md).

## 3.9.1 Belt dyeing and mining

Hold a dye in your main hand and aim at the moving tread. Right-click still loads cargo. Shift + right-click dyes the span between two adjacent supports, including turn guides and automatic supports. Ctrl + right-click follows both directions through continuations until an interface, splitter or open end. A crossing does not join two lines. Keep the route loaded. Use the same gestures with a water bucket to wash without placing or consuming water.

A change costs one dye, even for a whole line. Repeated colors and creative mode cost nothing. The central two thirds take the color. Tier trim and transport behavior are unchanged. Colors survive upgrades, saves and partial cuts. Recovered belts stack normally. [Dye Depot](https://modrinth.com/mod/dye-depot) adds 16 optional colors to the 16 vanilla dyes. Stored colors survive its removal.

The four mining hardness settings in `conveyor_belt_plus.toml` accept 0.1 to 64. Higher values slow mining. Tools, effects and enchantments still apply.

Use an official Dye Depot 1.3.0 jar with Forge 47.4.10 for the optional dye test. The test verifies all 32 registered dyes in a separate world. To check client rendering, first run the base GameTest task without optional mods.

```powershell
.\gradlew.bat :forge:runGameTest "-PdyeDepotJar=C:/path/to/dye-depot.jar"
.\gradlew.bat :forge:runClient -PlineClientSmoke=true -PlinePaintSmoke=true
```

## Building and testing

Use a Java 17 JDK. The project uses Forge 47.4.10 for Minecraft 1.20.1. Install the same Forge JAR on both sides. Optional test dependencies are JEI 15.20.0.106, Jade 11.13.3+forge and RTS Building 1.1.8-beta. The mod ID is `conveyor_belt_plus`.

```powershell
.\gradlew.bat build sourceZip
.\gradlew.bat :forge:regressionTest
.\gradlew.bat :forge:runGameTest
.\gradlew.bat :forge:runGameTest -PwithRts=true -PwithJade=true -PwithJei=true
.\gradlew.bat :forge:runClient -PlineClientSmoke=true -PwithJei=true
.\gradlew.bat :forge:runClient -PlineClientSmoke=true -PlineMountSmoke=true
.\gradlew.bat :forge:runClient -PverticalClientSmoke=true
```

The regression suite replays delayed position updates at 30, 60, 120 and 144 FPS. The vertical client check measures parcel travel against the tread and compares block selection with and without F3+B. Screenshots are in `forge/run-vertical-smoke/vertical-screenshots/`.

The installable JAR goes to `forge/build/libs/`. The complete source ZIP goes to `build/distributions/`. Dedicated tests use separate worlds for the base and integration profiles. Run the base GameTest task before the client scenarios. They copy the disposable base world and exclude player data. Set `-PlineClientLanguage=en_us` or `-PlineClientLanguage=zh_tw` to test other languages. The optional `lineLegacyWorld` fixture expects the matching Forge 3.8.0 test layout with a blocked 128-diamond batch, 21 coal in the splitter and a log tag on the source.

## Key controls

- Right-click a support to finish a run. Start at a support with only an outgoing belt to extend upstream. Scroll to turn the free end, sneak-scroll to select a different hotbar slot. Sneak-use in air to reset. Costs follow the combined curve length.
- Mine the surface for one section. Hold Ctrl to cross joins and stop at a device, splitter or open end. Turn-only guides do not split a section. Reconnect the two sides of a gap with a belt.
- Use an empty hand on the splitter for per-face rates and five filter slots. Craft the copier with copper, paper and redstone. Sneak-use an interface to copy, use another to paste, or sneak-use empty air to clear.
- Each item interface defaults to 64 items per batch. Existing Forge server configs are backed up before converting old stack limits. Settings are in `serverconfig/conveyor_belt_plus.toml` inside each world.

## Attribution and third-party licenses

Conveyor Belt Plus contains adapted code and behavior derived from [SimpleBelts](https://github.com/Rearth/SimpleBelts), created and maintained by [Rearth](https://github.com/Rearth). The upstream material is licensed under the [Creative Commons Attribution 4.0 International License (CC BY 4.0)](https://github.com/Rearth/SimpleBelts/blob/master/LICENSE). This project is an independent port and extension: the adapted material has been changed for the supported Minecraft/Forge versions, package layout and features, and includes further fixes and additions by the Conveyor Belt Plus contributors. No endorsement by Rearth is implied.

The upstream CC BY 4.0 license includes its warranty disclaimer. Project-original material remains available under the MIT License in `LICENSE`; the attribution and license terms above continue to apply to the adapted SimpleBelts material.

## 署名与第三方许可证

Conveyor Belt Plus 包含改编自 [SimpleBelts](https://github.com/Rearth/SimpleBelts) 的代码和行为实现，原作者/维护者为 [Rearth](https://github.com/Rearth)。上游内容采用 [Creative Commons Attribution 4.0 International（CC BY 4.0）许可证](https://github.com/Rearth/SimpleBelts/blob/master/LICENSE)。本项目是独立的移植和扩展：相关内容已针对支持的 Minecraft/Forge 版本、包结构和功能进行修改，并由 Conveyor Belt Plus 贡献者加入了额外修复和功能；这不表示 Rearth 对本项目的背书。

上游 CC BY 4.0 许可证包含其“按现状提供”的免责声明。项目原创内容继续按照本项目 `LICENSE` 中的 MIT 许可证提供；上述署名和许可证条款仍适用于改编自 SimpleBelts 的内容。
