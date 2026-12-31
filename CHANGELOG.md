# Conveyor Belt Plus 3.9.3 · Forge 1.20.1

## 中文

### 修复断口与延长线路

- 拆掉最后一段后，可以先点空支架、地面或容器，再点旧带末端。新段沿原方向送货，等待中的货物会在下游有空位时继续前进。
- 补回中间缺段时，两侧断口先点哪边都行。滚轮只调整自由端，之前的滚轮操作不会把断口转向已占用的一侧。
- 两个入口或两个出口相接时，会提示方向冲突，原线路、选点和材料都保留。需要合流或分流时请使用分流器。已有传送带从中间穿过的支架不能用作端点。
- 选定第一端后，直接右键支架即可完成连接，按住 Shift 也可以。先点只有出带的支架可向上游反拉。未选点时，拿更高级的传送带按住 Shift 右键仍可升级原线路。

### 带面与模组联动

- 弯道和坡道按实际切点和角度接合，修复极短残段扭曲、变薄的问题。读档时，符合条件的旧补接段会自动对齐，保留染色、用料记录和货物。
- RTS 建造模式下，右键拖动画面、松开完成选点和升级各自独立。修复带面遮住支架时误投料、误升级的问题。预览与服务端使用相同的路线和材料计算。

升级前请备份世界，客户端和服务端同时换用 Forge 1.20.1 的 3.9.3，使用 Java 17。

## English

### Repairing and extending belts

- After removing the last span, you can select an empty support, ground or container before clicking the old belt's tail. The new span follows the original flow. Waiting cargo resumes when there is room downstream.
- Click the two sides of a gap in either order. Scrolling adjusts the free end. An earlier wheel turn can no longer redirect a fixed joint into an occupied port.
- Joining two inlets or two outlets shows a direction warning and preserves both lines, your selection and materials. Use a splitter to merge or branch. A support under a through belt cannot serve as an endpoint.
- Right-click a support to finish a run, with or without Shift. Start at a support with only an outgoing belt to extend upstream. With no selection, Shift + right-click with a higher tier still upgrades the existing line.

### Rendering and mod integration

- Repaired bends and slopes meet the original cut positions and angles. Very short sections keep their width and thickness. Eligible older repairs realign on load while retaining paint, material costs and cargo.
- RTS Building distinguishes dragging the camera, finishing a run and upgrading. A tread covering a support no longer intercepts the click as a cargo insertion or upgrade. The preview and server share route and cost calculations.

Back up the world and install 3.9.3 for Forge 1.20.1 on both client and server. Use Java 17.

---

# Conveyor Belt Plus 3.9.2 · Forge 1.20.1

## 中文

- 修复传送带上的物品在同步稍有延迟时反复停顿、突然跳进的问题。货物和带面按同一时间插值，接近末端和跨段交接时保留连续的移动轨迹。
- 修复准星选中接口或分流器时，背景沿选框透过金属外壳的问题。保留原来的选中范围、玻璃透明效果和货物描边。
- 本次调整只影响显示。服务器运输速度、每批数量、存档和网络格式保持不变。服务器长时间没有发来新位置时，货物会停在最后确认的位置，收到更新后继续移动。

## English

- Smoothed cargo movement when updates arrive unevenly. Cargo and treads share a buffered timeline that keeps the final approach to a handoff continuous.
- Fixed background colors showing through the metal frames of interfaces and splitters when targeted. Selection shapes, glass transparency and cargo outlines are preserved.
- Server throughput, batch sizes and save and network formats are unchanged. During a prolonged stall, cargo stops at the last confirmed position and resumes when updates arrive.

---

# Conveyor Belt Plus 3.9.1 · Forge 1.20.1

## 中文

### 给传送带分段染色

主手拿染料，瞄准已铺好的传送带。普通右键仍然投料，换成水桶后可以用同样的组合键洗色，桶里的水会保留。

| 操作 | 影响范围 |
| --- | --- |
| Shift ＋ 右键 | 只改变瞄准的一段。手动转向架、自动支架和线路端点都能作为分界。 |
| Ctrl ＋ 右键 | 沿线路向两端染色或洗色，穿过续接支架，遇到接口、分流器或线路末端就停止。交叉但未连接的带子互不影响。 |

- **每次成功改色消耗 1 个染料**，整线也只用 1 个。重复染成相同颜色或在创造模式下操作都不消耗染料。染整线时，请确保沿线区块已加载。
- 带面中间约三分之二会变色，保留滚动纹理和两侧的等级色。颜色只用于标记线路，不影响运输速度或分流规则。
- 支持原版 16 色。可选安装 [Dye Depot](https://modrinth.com/mod/dye-depot) 再增加 16 色。移除该模组后，已染好的传送带仍会保留颜色。
- 升级、重新读档和局部拆除后，留下的带面会保色。回收的传送带恢复为对应等级的普通物品，可正常堆叠。

### 挖掘时间与升级

九种接口和分流器的默认硬度提高到 **3.0**，传送带和支架提高到 **2.0**。工具和附魔仍能加快挖掘，创造模式仍可瞬间拆除。手动转向架能分隔颜色，普通挖带仍跳过只用于转向的支架。

服主可在 世界目录下的 `serverconfig/conveyor_belt_plus.toml` 的 `[mining]` 下分别调整 `chute_hardness`（接口）、`splitter_hardness`（分流器）、`belt_hardness`（带面）和 `support_hardness`（支架）。范围为 0.1 至 64，数值越大，挖掘越慢。

升级前请备份世界和配置，客户端和服务端一起换用 3.9.1。本版使用 Java 17 和 Forge 47.4.10 或更新的 47 系列版本。Dye Depot 联动已在 [1.3.0](https://modrinth.com/mod/dye-depot/version/fyxrF0Kp) 上验证。

## English

### Dye a section or a whole line

Hold a dye in your main hand and aim at an installed belt. A normal right-click still loads cargo. Use the same shortcuts with a water bucket to wash off the color without emptying the bucket.

| Control | What changes |
| --- | --- |
| Shift + right-click | The section you point at. Manual turn guides, automatic supports and endpoints all mark section boundaries. |
| Ctrl + right-click | The connected line in both directions. Color passes through joins and stops at an interface, splitter or open end. Belts that simply cross stay separate. |

- **One dye per color change**, even for a whole line. Applying the same color again costs nothing. Creative mode uses no dye. Keep the chunks along the line loaded when coloring the whole route.
- The moving tread takes the color across the middle two thirds of the belt. The animated texture and tier-colored edges stay visible. Color has no effect on speed or routing.
- All 16 vanilla dyes work. Install [Dye Depot](https://modrinth.com/mod/dye-depot) for 16 more. Existing belts keep their colors if you remove Dye Depot.
- Colors survive upgrades and world reloads. When you remove a section, the remaining belt keeps its colors. Recovered belts stack with ordinary belts of the same tier.

### Mining and upgrading

Default hardness increases to **3.0** for all nine interfaces and the splitter, and **2.0** for belts and supports. Tools and enchantments still speed up mining. Creative mode still breaks parts instantly. A turn-only guide separates colors but does not split a belt when mining.

Server owners can change `chute_hardness`, `splitter_hardness`, `belt_hardness` and `support_hardness` independently under `[mining]` in your world’s `serverconfig/conveyor_belt_plus.toml`. Each accepts values from 0.1 to 64. Higher values take longer to mine.

Back up your world and configuration, then update both the client and server to 3.9.1. Use Java 17 and Forge 47.4.10 or a later 47.x build. Dye Depot support was tested with [1.3.0](https://modrinth.com/mod/dye-depot/version/fyxrF0Kp).

---

# Conveyor Belt Plus 3.9.0 · Minecraft 1.20.1 Forge

## 本次更新

- 空手右键分流器打开原版容器界面。四个水平面可独立设置收发速率、开关、黑白名单，以及五个物品或标签过滤格。支持从 JEI 拖入标记。
- 直接长按左键挖带面，使用原版挖掘速度和十阶段裂纹。普通挖掘按计费点和续接支架分段，跳过仅用于转向的手动架。按住 Ctrl 可跨续接点拆除。保留接口、支架、设备、分流器和未拆段的货物。
- 铺设时滚轮旋转固定末端的进入方向，Shift 加滚轮保留快捷栏切换。建造提示缩至 80%，随状态条、物品名称和骑乘状态移动。
- 三档接口的物品输出上限默认每批 64 件，允许跨槽提取 NBT 一致的物品和分批接收。升级旧 Forge 配置时先备份，再迁移组数配置。
- 支架改用金属底座、伸缩立柱、动态托槽和竖直夹具。接口与支架可按任意顺序同格放置、分别交互和拆卸。
- 铜锭、纸、红石粉无序合成接口配置复制器。保存在物品 NBT 中的配置按目标兼容性粘贴，容量不足时整次拒绝。
- 保留既有 Forge 旧 ID、物品数据和运输记录。九种接口、支架和分流器均可用镐加速挖掘。提供简体中文、繁体中文和英语。

## Forge 安装

使用 Java 17 和 Forge 47.4.10 或同一 47 系列的更高版本。退出游戏并关闭服务器，备份世界和配置后替换旧 JAR。客户端和服务器使用同一份 3.9.0 Forge 文件。世界配置保存在 `serverconfig/conveyor_belt_plus.toml`。这份构建面向 1.20.1 Forge 世界，未提供将 1.21.1 世界降级的工具。

## 3.9.0 · English

- Add the pickaxe mining tag to all nine interface blocks, conveyor supports and splitters.
- Preview belt, support and interface costs. Charge by total curved length, place supports at the configured interval and allow open ends to wait for a continuation. Keep the original cost on existing lines, upgrades and refunds.
- Mine a belt using normal mining time and cracks. Ctrl crosses joins. Retain hardware, uncut sections and cargo, and reconnect the gap.
- Scroll to turn the approach to a fixed endpoint. Show the 80% material hint above the hotbar.
- Redraw supports with 12-pixel cradles and lift clamps. Mount an interface and a stand together in either order.
- Migrate stack limits to items per batch, 64 by default. Combine identical components across slots and unload partial batches.
- Craft an interface copier with copper, paper and redstone. Keep settings on the tool. Use a vanilla container layout for the splitter.
- Configure each splitter face independently with an item switch, input/output rates and five item or tag whitelist/blacklist slots. Fluids retain their current behavior.
- Add server-side rollback and permission checks, optional integration tests, localized controls and a real-client test for the complete interaction.

## 3.8.0

- After selecting the first endpoint in RTS, defer only the second-endpoint placement until native right-button release: dragging rotates/pans the camera and preserves the draft, while a stationary press connects on release. First-endpoint, support, upgrade and reset actions retain their existing behavior.
- Correct vertical belt contact using the horizontal interface's rotated connection frame, remove the horizontal-only Y shift from lifts, and align carriers, cargo, pickup hit paths and projections with the corrected surface. Existing cargo progress remains saved.

- Mirror upper/lower interface models and align lift endpoints with the interface lips, including existing routes.
- Top/bottom clicks default to horizontal placement; sneak places vertical interfaces, both directly and while connecting belts.
- Restore continuous construction previews toward blocks and empty air, with red invalid-route feedback.
- Extend RTS Building interactions to vertical placement, body upgrades, interface replacement and selected-cargo outlines. Use selected server inventory materials and refund linked storage first, then player inventory, then drop overflow. Preserve the builder draft.

- Interfaces support all six faces. Straight vertical item/fluid lifts use moving smooth-stone slab carriers; join horizontal and vertical routes through separate interfaces on a shared container.
- Sneak-use a universal interface to replace an item/fluid interface of the same or a lower tier, preserving routes, contents and existing settings. The new domain starts with normal defaults.
- Sneak-use a higher-tier belt on the belt body or source endpoint to upgrade the whole route; a flashing projection shows the replacement. Drafts persist, including on the refunded old belt when the last new belt is consumed.
- Pickable cargo receives a white alpha silhouette outline with scene-depth occlusion. Local checks include item inventory space and fluid-container compatibility; the server still validates interactions.
- Cache construction/upgrade preview meshes and model queries. Phase ordinary interface movement snapshots to 10 Hz while sending starts, stops and content changes immediately. Splitter update frequency is unchanged.
- Unloaded destination/support chunks pause ordinary interface routes without forcing chunks or dropping queued cargo.

# Changelog （English）

## 3.7.1 — Support-aware belt validation and performance improvements (2026-10-02)

- Reset `belt.minimum_angle` and `belt.minimum_turn_radius` at each explicitly selected conveyor support, so every endpoint-to-support section is validated independently instead of combining both sides of a support.
- Keep the client projection and server placement checks consistent with the support-aware validation, while retaining basic path geometry and endpoint direction checks.
- Optimize spline validation by caching segment boundaries and total path length, avoiding repeated list-front removal, and skipping full curvature sampling when the turn-radius limit is disabled.
- Add regression coverage for supported multi-section slopes and document the new configuration behavior.

## 3.7.0 — Hand insertion and construction rollback (2026-09-30)

- Keep the held belt and restore reserved interface items to their original slots when construction fails, including sharp turns and full inventories; do not spawn construction refunds as drops.
- Insert a held stack at the aimed belt position, including empty belts and splitter outputs. Preserve item data and fluid_packet contents, packet order, spacing and route capacity.
- Support RTS held-item and selected linked-storage insertion using authoritative server inventory, with camera, range, claim and interaction-permission checks.

## 3.7.0 — Fluid interfaces, Forge parity and rendering update (2026-09-29)

- Use Jade's native fluid icons for interface fluid whitelist/blacklist rules, belt parcels and splitter contents, preserving fluid tint and custom data without requiring a bucket item.
- Render recovered `fluid_packet` items with their saved fluid inside vanilla glass in dropped, inventory, hand and frame views, sharing the belt fluid renderer.
- Set both loader builds to the requested 3.7.0 version, retaining the fixes previously documented under the 3.7.1 development label.
- Isolate Forge GameTest configuration mutations from its autosaving file to prevent file-watcher races; restore the loaded world configuration after each batch.
- Draw fluid filter markers using the fluid sprite and tint, including universal-interface fluid tabs; show fluid names instead of bucket names.
- Show the edit button only for exact component/NBT rules. Item-type and tag rules have no edit button.
- Port fluid/universal interfaces, shared transport, container pickup, independent profiles and JEI/Jade/RTS support to Forge 1.20.1 using native NBT and sided fluid capabilities.
- Add Forge fluid configuration pages and preserve old chute IDs through missing-mapping migration.

- Rename chute block/item IDs to `item_chute`, `advanced_item_chute`, and `ultimate_item_chute`, retaining aliases for existing worlds.
- Add three fluid-interface tiers (1,000 / 16,000 / 64,000 mB, configurable) and three universal-interface tiers.
- Share belts and splitters across item and fluid transport; conserve fluid components and amounts through partial insertion, pickup, splitting, save/load and route teardown.
- Add separate item/fluid tabs, type/tag ghost rules, fluid JEI dragging, independent whitelist, redstone and extraction-side settings.
- Add bucket/mod-tank pickup, fluid Jade display and RTS selected-storage-container pickup with existing reach/claim checks.
- Expand GameTests for fluid capabilities, persistence, conservation, immutable components, tab security and optional RTS/Jade integration.

# 更新日志 (中文)

## 3.8.0 — 垂直升降、通用接口替换和货物描边（2026-11-05）

- 修正上下接口镜像与升降带端点位置，已有线路加载后采用新的显示位置，保留货物与进度。
- 直接放置接口及手持带自动安装接口统一：顶底面默认水平放置，潜行时才垂直放置。
- 恢复随鼠标持续显示的施工投影，支持空中落点及红色无效线路提示。
- RTS Building 同步支持垂直放置、带体升级、接口替换、升级投影与货物描边；使用服务端实际材料，旧材料优先返还关联仓储，再到背包，余量掉落，保留建造草稿。

- 接口可在容器六面放置；同 X/Z 的上下接口可建立直线升降带，每份物品／流体由平滑石台阶托板承载，不消耗额外材料。水平与垂直线路通过同一容器上的独立接口衔接。
- 潜行右键可用同级或更高级通用接口替换物品／流体接口，保留线路、在途货物及原有配置，新增领域使用默认设置。
- 手持高级带潜行右键带体或起点接口可升级整条线路，显示闪烁的新等级投影；生存模式消耗与返还各一条，保留未完成的连接草稿。
- 可拿取货物显示贴合外形的白色发光描边，兼容流体容器判断与场景深度遮挡。
- 缓存放置／升级投影网格与模型查询，普通接口连续运动同步降至 10 Hz；装卸、启停立即同步，分流器频率不变。目标或支架区块卸载时暂停线路并保留货物。

## 3.7.1 — 支架感知的传送带校验与性能优化（2026-10-02）

- 在每个手动选择的传送带支架处重新计算 `belt.minimum_angle` 和 `belt.minimum_turn_radius`，使端点到支架之间的每个区段独立判断，不再合并支架两侧的路径。
- 保持客户端传送带投影与服务器实际放置判断一致，同时继续保留基础路径几何和端点方向检查。
- 优化曲线校验：缓存区段边界和路径总长度，避免反复删除列表头部元素；关闭最小转弯半径限制时跳过完整曲率采样。
- 增加带支架多区段坡度的回归测试，并补充相关配置行为说明。

## 3.7.0 — 手持插入与建造回滚（2026-09-30）

- 当建造失败时，保留手持的传送带，并将预留的接口物品恢复到原始槽位，包括急转弯和满物品栏的情况；不要将建造退款生成为掉落物。
- 在瞄准的传送带位置插入手持堆叠，包括空传送带和分流器输出。保留物品数据和 `fluid_packet` 内容、包顺序、间距和路线容量。
- 使用权威服务器物品栏支持 RTS 手持物品和选定链接存储插入，并进行相机、范围、领地声明和交互权限检查。

## 3.7.0 — 流体接口、Forge 对等与渲染更新（2026-09-29）

- 使用 Jade 的原生流体图标来显示接口流体白名单/黑名单规则、传送带包裹和分流器内容，保留流体着色和自定义数据，无需桶物品。
- 在掉落、物品栏、手部和物品展示框视图中，将恢复的 `fluid_packet` 物品及其保存的流体渲染在原版玻璃内，共用传送带流体渲染器。
- 将两个加载器构建设置为请求的 3.7.0 版本，保留此前在 3.7.1 开发标签下记录的修复。
- 将 Forge GameTest 配置变更与其自动保存文件隔离，以防止文件监视器竞争；每批之后恢复已加载的世界配置。
- 使用流体精灵和着色绘制流体过滤器标记，包括通用接口流体标签页；显示流体名称而不是桶名称。
- 仅为精确组件/NBT 规则显示编辑按钮。物品类型和标签规则没有编辑按钮。
- 将流体/通用接口、共享运输、容器拾取、独立配置文件和 JEI/Jade/RTS 支持移植到 Forge 1.20.1，使用原生 NBT 和分面流体能力。
- 添加 Forge 流体配置页面，并通过缺失映射迁移保留旧滑槽 ID。

- 将滑槽方块/物品 ID 重命名为 `item_chute`、`advanced_item_chute` 和 `ultimate_item_chute`，为现有世界保留别名。
- 添加三个流体接口等级（1,000 / 16,000 / 64,000 mB，可配置）和三个通用接口等级。
- 在物品和流体运输之间共享传送带和分流器；在部分插入、拾取、分流、保存/加载和路线拆除过程中保持流体组件和数量。
- 添加独立的物品/流体标签页、类型/标签幽灵规则、流体 JEI 拖拽、独立白名单、红石和抽取侧设置。
- 添加桶/模组储罐拾取、流体 Jade 显示和 RTS 选定存储容器拾取，并沿用现有触及距离/领地声明检查。
- 扩展 GameTest，以覆盖流体能力、持久化、守恒、不可变组件、标签页安全和可选 RTS/Jade 集成。
