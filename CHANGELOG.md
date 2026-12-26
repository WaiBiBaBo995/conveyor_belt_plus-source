# Changelog （English）

## 3.9.0 — Section mining, interfaces and splitter valves (2026-12-22)

- Add the pickaxe mining tag to all nine interface blocks, conveyor supports and splitters.
- Preview belt, support and interface costs. Charge by total curved length, place supports at the configured interval and allow open ends to wait for a continuation. Keep the original cost on existing lines, upgrades and refunds.
- Mine a belt using normal mining time and cracks. Ctrl crosses joins. Retain hardware, uncut sections and cargo, and reconnect the gap.
- Scroll to turn the approach to a fixed endpoint. Show the 80% material hint above the hotbar.
- Redraw supports with 12-pixel cradles and lift clamps. Mount an interface and a stand together in either order.
- Migrate stack limits to items per batch, 64 by default. Combine identical components across slots and unload partial batches.
- Craft an interface copier with copper, paper and redstone. Keep settings on the tool. Use a vanilla container layout for the splitter.
- Configure each splitter face independently with an item switch, input/output rates and five item or tag whitelist/blacklist slots. Fluids retain their current behavior.
- Add server-side rollback and permission checks, optional integration tests, localized controls and a real-client test for the complete interaction.

## 3.8.0 - Vertical lifting, universal interface replacement, and cargo silhouette outlines（2026-11-05）

- Interfaces support all six faces. Straight vertical item/fluid lifts use moving smooth-stone slab carriers.
- Top/bottom clicks default to horizontal placement; sneak places vertical interfaces, both directly and while connecting belts.
- Sneak-use a universal interface to replace an item/fluid interface of the same or a lower tier.
- Sneak-use a higher-tier belt on the belt body or source endpoint to upgrade the whole route; a flashing projection shows the replacement.
- Pickable cargo receives a white alpha silhouette outline with scene-depth occlusion. Local checks include item inventory space and fluid-container compatibility.
- Extend RTS Building interactions to vertical placement, body upgrades, interface replacement and selected-cargo outlines. Use selected server inventory materials and refund linked storage first, then player inventory, then drop overflow. Preserve the builder draft.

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

## 3.9.0 — 分段挖掘、接口与分流器阀门（2026-12-22）

- 九种接口、传送带支架和分流器加入镐挖掘标签。
- 预览带、支架和接口用量。默认每 16 格消耗一个传送带，沿全线自动放置支架。空地端点可停货和续接。旧线路、升级和回收都保留原用量。
- 按原版挖掘进度和裂纹直接挖带面，按住 Ctrl 穿过续接点。保留支架、接口和未拆段，断口可重新连接。
- 滚轮旋转固定末端的进入方向。材料提示缩至 80%，移到快捷栏上方。
- 支架换用 12 像素净宽的动态托槽和竖直侧夹，与接口可按任意顺序同格安装，分别交互和拆卸。
- 三档接口每批默认 64 件，自动备份并迁移旧组数配置。相同组件物品可跨槽提取，按接收容量分批入库。
- 铜锭、纸和红石粉无序合成接口配置复制器。分流器改用原版容器界面。
- 分流器四面可独立设置物品开关、收发上限和 5 格物品或标签黑白名单。流体保持原行为。
- 增加服务端权限检查和失败回退，补充本地化、游戏内测试、兼容性测试和客户端操作测试。

## 3.8.0 — 垂直升降、通用接口替换和货物描边（2026-11-05）

- 接口可在容器六面放置；同 X/Z 的上下接口可建立直线升降带，每份物品／流体由平滑石台阶托板承载。
- 直接放置接口及手持带自动安装接口统一：顶底面默认水平放置，潜行时才垂直放置。
- 潜行右键可用同级或更高级通用接口替换物品／流体接口。
- 手持高级带潜行右键带体或起点接口可升级整条线路，显示闪烁的新等级投影。
- 可拿取货物显示贴合外形的白色发光描边，兼容流体容器判断与场景深度遮挡。
- RTS Building 同步支持垂直放置、带体升级、接口替换、升级投影与货物描边；使用服务端实际材料，旧材料优先返还关联仓储，再到背包，余量掉落，保留建造草稿。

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
