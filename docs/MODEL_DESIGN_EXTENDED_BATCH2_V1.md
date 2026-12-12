# 三模组第二批机器模型 V1

本轮三台使用独立模型设计号 V1，不是曾被否决的九台整方壳 V1。
继承已确认的开放平台、分层钢护板、仪表、夹持和加工机构，按原模组及功能区分内部组件。

| 机器 | 功能结构 | 原生视觉依据 |
| --- | --- | --- |
| 精魂聚焦坩埚 | 内凹聚焦锅、四个增强件接触座、独立核心接收座、两侧八路催化燃料腔 | Malum `spirit_crucible` 与 `spirit_catalyzer` 模型和准确贴图面区 |
| 星能浸润槽 | 长浸润槽、双夹持位、白石管汇、内部生长接收头与空输出托架 | Astral 纳星圣杯的入口和杯体面区，白石/星辉色系 |
| 女巫精酿釜 | 电热容器、真实原锅口沿、顺序投料入口、绑定供魂模块、取用嘴与空瓶托架 | Goety 女巫坩埚模型、准确锅壁/口沿贴图面区 |

固定接触点是结构标记，不显示假库存、动态液位或免费原料。运行条件与当前库存由机器界面和实际状态机决定。
贴图均按资源 ID 引用，不向模组 JAR 复制原模组贴图；可编辑 BB 项目为工作用途嵌入原图。

几何源：`tools/extended_batch2_models_v1.mjs`。
原生 Blockbench MCP 生成入口：`tools/build_extended_batch2_models_v1.mjs`。
工程、Java 导出、前后预览和哈希回执：`assets/blockbench/extended_batch2_v1/`。
分别为 86 / 67 / 69 个部件，共 222 个部件；三份 BB/Java 原生导出均通过边界、UV、粒子和可见共面校验。

对应新机资源通过 `tools/install_batch2_assets.mjs --write` 同步，不改变旧十台模型、状态或物品 parent。
三模组共十三台在 1.0.7.5 全量真实客户端完成验收：57 个加载标识、104 个 baked 方块状态、
13 个原生物品模型与 40 个贴图引用均通过，未打开世界、不启用外部文件材质包。
实际 `GuiGraphics.renderItem` 总览与 `development-startup.json` 位于 `build/extended-batch2-model-client/`。
最终构建与交付见 [1.0.7.5 开发记录](RELEASE_NOTES_1.0.7.5.md)，不以静态模型校验替代真实客户端。
现有 1.0.7.4 及更早 JAR 不重打、不覆盖。
