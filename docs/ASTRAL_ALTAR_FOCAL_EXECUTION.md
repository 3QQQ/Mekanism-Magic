# 星辉祭坛与降星执行接线

原始 1.0.7.6 实施新增 `AstralAltarExecution`、`AstralFocalExecution` 与独立 GameTest，不改更早四台执行类。
当前自动化批次另加机内转化/树苗培育、模式及持续运行支持，以下区分机内与保留的世界处理路线。
依据固定实际运行 JAR `AstralSorcery-2.0.2.51.jar`，SHA-256
`2C13D63EF94FE1F5723588C7ADBFF5E6E3EB69A0013A8FE91B666476602BDB8A`。
主审计生成代码在 `build/native-audit-as-remaining/sources`，补充的 IngredientBridge、
AltarBlock、FocalPointData、Research、LootUtil 等在 `build/native-as-altar-focal-sources`。
这些目录不进入运行 JAR。

## 四阶祭坛

- “开始工作”保存持续运行意图，普通非 chain 批次完成或暂时无配方不会解除；后续物流投料可自动开新批。原生 `may_chain` 的保留进度语义独立，不把普通连续批次伪装为 chain。停止按钮仅阻止后续，当前已付 journal 可结清。
- 机内制造不再要求主人在线、同维度或处于可操作状态。原生活动仅保存初次真实 START 的历史 UUID，不创建离线玩家。
  研究奖励按原人最高阶段独立合并持久保存，待真实本人上线且有权限后跨维度领取；产物、自升级和下一批不等待奖励。菜单距离、权限及防抢绑定保持。
- 四种真实 `AltarType`，9 主格和 25 转继位置逐格匹配，转继中心留空。额外材料是 10 个独立物理角色（34–41、56、57），不再错误压成 8 组。
- 原生 `AltarBlock.useItemOn → TileAltar.findMatchingRecipe → RecipeFinder.findAltarRecipe` 没有开工研究阶段检查；不杜撰该门槛。研究提升依然通过实际操作者及真实 ResearchHelper 完成。
- 夜晚、聚焦星座、真实当 tick 的各类型星能要求都保留。输入 focus 必须是原功能物品 tag 且带真实 attuned constellation，不使用界面显示图标当资格。
- 额外有量材料使用原生同物品且同组件的可合并组。机内适配把完整组一次转入持久实付托管，不伪造原捕获 ItemEntity；缺整组时仍然等待。每组数量和交叠分配均守恒。退出配方只退未消耗托管物品；已经吸收的流体、流明按原生中止语义不退。
- 保留 40 tick 的分批节奏：流体在错开 10 tick 的相位，每组最多 250 mB，必须整笔可付；流明每相位每次仅第一个可传输类型，最多 100，可不足额。多相同流体组不会重复借用同一桶余额。
  原虹彩工具是五笔同种星能液要求，不能误把四个物理槽当成最多四笔要求；逐组独立付款账本允许同槽分付五笔。
- 等待额外材料、流体、流明、星能时把未付款进度清零，已付款账本仍保留。`may_chain` 按固定原生代码保留已完成进度和已吸收流体/流明；每次仍实付主格、转继格和新捕获额外物品。不擅自把原生 chain 重置成新的完整时长。
- 主格/转继格直接在离线副本上调用原 `IngredientBridge.consume`，保留真实合成余物与流体容器，不用空桶固定替代所有容器。
- 支持固定样本全部 14 类有序 output modifier：实际输入替换/组件复制、旗标、组件、晶体数量/合并/铭刻、附魔提升、宝石与附魔 modifier、标识、遗物碎片战利品、研究、SetBlock。未知 recipe 子类/输出 modifier 拒绝加工。
- 涉随机的铭刻、宝石、附魔增级、遗物战利品和加权 SetBlock 使用机器先持久化推进的随机源；原生纯物品 ID/附魔 modifier helper 只在提交最终实付结果时调用，不伪造宿主。
- 原生晶体属性事件仍发出。原 Altar Start/End 使用真实配方与真实活动 DTO；不调用需要强 TileAltar 的动画效果。End 的已付款进度、流体、流明从持久票据恢复，没有编造已捕获实体 UUID。
- SetBlock 原生升级适配为本机等级原位变化：等待公共付款 journal 完整重放，持久 End 票据和完整 NBT 随真实新 BE 恢复，保存方向、全部角色库存、升级、流体、typed 流明、FE 和其他组件。新 BE 确认实际等级后才结束票据并发 End，不替换成原生祭坛。

## 两台降星设备

- 新机器默认机内模式，旧保存缺模式字段时继续世界模式，工作设置仅空闲可切换。合成机的机内模式要求实际 RockCrystal、有效真实属性及 attuned constellation，保留夜晚/天空与材料费用，不额外要求外部降星点；世界模式仍使用真实 `FocalPointData` 中的 BasicFocalPointNode。
- 降星的纯机内物品加工与原生 Focal Start/End 无玩家字段，不要求任何在线或同维度主人；旧带 actor 的内部完成票据也可正常结算，不阻塞后续批次。外部方块替换仍检查真实操作者。
- 机内转化从新增角色 58 消耗一件真实普通方块，在角色 47 输出一个原生加权结果。只读取 `BlockPredicate.CODEC` 的明确零偏移匹配/组合谓词；不读取 JEI `input_display_stacks` 猜资格。未知、邻位或需要真实世界的首条件保守停机，不跳到后面的弱配方。
- 输入输出都必须无特殊组件/方块实体、普通可破坏实心默认状态；不能精确表示为物品的结果整个配方拒绝。结果在实际付款前只抽一次并随 journal 结算，不因堵塞或重载重抽。
- 内部聚焦源使用真实水晶原生星能公式，不伪造 `FocalPointData` 节点。要求 focused 的转化仍依赖实际有效星能包，按包数推进而非 amount；未聚焦路线保留实际水晶与夜空条件。
- 合成按原每 Ingredient 一件进行整数最大流分配，可从同一真实栈支付多件；重叠 tag/物品组不会重复用一件材料。持续时间逐真实 server tick 推进。原 Combine 事件强绑定世界 ItemEntity，采用明确附属开工/完成事件，而不是伪造原物品实体。
- 世界模式转化在机器正面实际目标运行原 `FocalTransmutationCraftingInput` 和 BlockPredicate；`input_display_stacks` 不参与资格。真实 focused 星能每 packet 推进一步，不按 packet.amount 加速；非 focused 路径要求实际降星点/夜晚/天空。
- 保留原转化超过 20 tick 未推进即失效的时限。真实操作者、Mek 安全、已加载区块、世界边界、世界交互权限参与检查；实际目标有 BE 时不执行破坏性替换。
- 加权方块结果只抽一次，真实目标前后状态、绝对位置、实付定义写入持久世界票据；只有 journal 全部结算才应用。目标已等于 after 时直接结算，付款后宿主移除不误退款，也不重新抽结果。
- 原生 Transmutation Start/End 可用真实活动状态 DTO 发出，不使用假原生 BE、FakePlayer 或假输入 ItemEntity。

## 保存、回调和测试边界

公共 `commit` 返回“持久 journal 已接受”，不意味着所有 slot/fluid listener 已完成。两执行类只在 `live && !hasUnsettledJournal` 时运行世界、研究、原位升级及 End。普通输出仍由公共实付队列发布。

跨 tick 的物品更改采用运行时 WeakHashMap 绑定 `loadGeneration/materialRevision`：正常原生 NBT/物品组件恢复后重新绑定，不误删进度；两 tick 间抽出又放回完全相同副本，会重置未付款进度，不清已付款托管/世界票据。单次事件前后另外检查 inputRevision 和真实全部材料副本。

同 ID 配方替换比较真实 CODEC 定义及展开后的主/转继/额外物品集合指纹，不只按 ID 或固定产物继续旧进度。

`AstralAltarFocalGameTests` 覆盖实际 94 + 14 定义的 modifier 分类、四级严格主/转继格、10 有量额外组、5 笔流体、分批流明、星能等待、正常加载/抽回同副本、真实容器余物、夜晚/星座/碎裂/chain、动态组件、原位升级、原生取消事件、同 ID 更换配方、真实降星节点、交叠材料分配、真实世界谓词和 packet 计数。

## 实际验收状态

- 最终开发版本 `1.0.7.6` 的三模组业务联合 GameTest **214/214 通过**，见 `build/remaining-1.0.7.6-final-build-r1.log`，包括上述祭坛/降星回归；不是声称本文件所属六机单独运行了 214 项。
- Astral Sorcery 单装矩阵 **76/76 通过**，见 `build/remaining-astral-matrix-r1.log`；已有四台和本批新增设备的相关用例均在该矩阵内。
- 共享界面中文、英文各 **70/70 通过**。全模组原生客户端模型验收通过：57 个模组、35 台机器、280 个方块状态、35 个物品模型及57项纹理检查，见 `build/remaining-model-client-r1.log` 及对应客户端回执。

108 条实际祭坛定义的支持分类已检查，代表性完整付款、动态输出、世界转化和取消/回调/保存边界已执行；这不等于对每条原生配方的所有天象、星座、输入组件与外部事件组合完成穷尽矩阵。
上述明确的机内托管、原位升级、事件桥接适配仍然适用，没有使用 FakePlayer、假原生 BE 或假输入实体。
玩家研究、世界方块、机器 NBT 与外部回调没有共同崩溃原子事务；正常保存后的票据恢复，不是断电/进程异常终止下跨存档原子性的承诺。
最终完整 `check assemble validatePackagedIntegrations` 已通过（r2，54 项任务），JAR 与旧实现边界审计通过；交付与哈希见 [开发记录](RELEASE_NOTES_1.0.7.6.md)，未发布。
