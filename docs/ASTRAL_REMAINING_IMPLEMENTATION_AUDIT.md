# Astral 剩余设备实施与原生规则审计

2026-10-22，固定文件 `AstralSorcery-2.0.2.51.jar`，内部版本 2.0.2。
实际运行清单定位文件 SHA-256 为 `2C13D63EF94FE1F5723588C7ADBFF5E6E3EB69A0013A8FE91B666476602BDB8A`。
14 台新增机体（11 个执行家族）的注册、执行类、GUI/JEI、14 条取得配方及测试源码已落地。
根任务已取得下文列出的联合服务端、Astral 单装、AE/流明及真实客户端分项结果。
本文和元数据只索引实际运行范围，不是独立验证回执；最终构建/交付签署以
[1.0.7.6 开发记录](RELEASE_NOTES_1.0.7.6.md) 和对应日志为准，不由 JSON 状态推出“全部功能完成”。
静态定义数不等于已验收覆盖率。
既有四台机器执行类不在本轮改造范围；没有因增加设备而重写凝液、注入、浸润或双液反应逻辑。

本次按固定二进制生成的参考代码位于 `build/native-audit-as-remaining/sources/hellfirepvp/astralsorcery/common/`。
这里只保存生成式审计资料，不进入运行 JAR，也不替换上游代码。

## 设备族与名称依据

下列名称是本附属的组合设备名。原语言资源中的辨识术语为：启明工作台、共振工作台、
辉光/虹彩合成祭坛、流明阵列、流明炼金阵列、流明结晶器、天辉水晶簇、宝石水晶簇、
天空/烈阳/皎月曜变宝石、共鸣祭坛、星辉金属凿子、树木信标。

| 家族 | 已注册 ID | 实现与验收焦点 |
| --- | --- | --- |
| 四阶祭坛合成机 | `illumination_altar_assembler`、`resonance_altar_assembler`、`luminance_altar_assembler`、`radiance_altar_assembler` | 对应原 `ILLUMINATION/RESONANCE/LUMINANCE/RADIANCE`；同族原位升级，不能四台共享错误等级或重排库存 |
| 降星转化仪 | `focal_transmuter` | 真实方块谓词、加权结果、降星点/星座、实际星能；显示物品不是输入资格 |
| 降星合成仪 | `focal_combiner` | 真实多材料分配、星座和原时长；原料不能被重复分配 |
| 流明发生器 | `lumen_generator` | 基础流明、类型锁定、中段库存效率、星能液与催化物碎裂 |
| 流明炼金炉 | `lumen_alchemy_furnace` | 同生成周期，但实际逐类扣组合流明；不允许仅靠催化物生成合成类型 |
| 流明结晶舱 | `lumen_crystallization_chamber` | 催化物、实际维护消耗、形成/生长/满熟、真实 typed 流明晶体产物 |
| 天辉水晶培育器 | `celestial_crystal_cultivator` | 内部实际晶簇物品/属性；可换矿石催化槽、退化结算，成熟采收 |
| 曜变宝石培育器 | `dynamism_gem_cultivator` | 真实成熟时刻决定类型；成熟后保留过熟退级，采收不能任选品质 |
| 物品共鸣台 | `item_attunement_station` | 真实可共鸣物品、星座、夜晚、天空、500 世界 tick；玩家共鸣不代办 |
| 星辉凿刻工坊 | `starmetal_chiseling_workbench` | 星辉金属/水晶/遗物分别适配，真实凿子耐久、时运、原事件、真实操作者 |
| 树木信标采集器 | `tree_beacon_harvester` | 默认实付库存树苗机内培育，或世界模式捕获真实生长；保留部件权重、采收与消散，不凭样本免费生木 |

## 流明接口、生成与结晶

原 `LumenAS` 注册 `none` 加十四个非空流明类型。五基础类型为 aevitas/armara/discidia/evorsio/vicio，
其余为 virel/solyn/nullae/caldor/hyle/dynamis/aion/akasha/prismatic；none 不作为可生产库存。
原 `ILumenHandler.BLOCK` 是实际方块 capability，支持按类型 `fill/drain` 及 `SIMULATE/EXECUTE`。
`AstralLumenBuffer` 是实际实现 `ILumenHandler` 的单一库存，native capability、公共 `LumenResourceHost`、
AE 和管道视图使用同一余额，不另建物流影子池。14 类各容量 4,000，原生单位为 `int` 流明点；
500 点是原 `FLASK_VALUE`，不是本机内部的小数或瓶数。公共 `long` 边界有界转换为原生整数，不作舍入。
原样本没有可用的注册流明瓶物品，AE 图标采用真实 typed `lumen_crystal` 组件，不杜撰 flask ID。
输入与产物权限按具体类型区分，发生器不输入流明，炼金炉只输入实际选方所需类型，只有锁定产物从底部输出；
只有全部流明清空且没有未完成付款时才可切换产物类型，不能把耗材缓存重新标成产物。
原 `LumenNode`、`LumenNetworkHelper` 可在附属位置建立真实 SOURCE/RECEIVER 节点；
节点视线、距离、传输/直供选择及区块生命周期仍由原网络控制，不能用方块相邻就假称原生供能成功。

`LumenGenerationRecipe.consumeInputs` 抛异常、`createOutput` 为空，实际算法在 `TileLumenArray`：

- 每 20 世界 tick 生成一次，库存容量 4,000，中心区为容量一半的上下 1/8。偏离中心时效率乘数按距离限幅在 0.05–0.8，再乘 0.5 做概率取整。
- 合成配方每个尝试都要按 `lumen_combination_inputs` 真扣每种输入；输出容量限幅会限制可执行尝试数。
- 启用时耗液尝试至少为 2，再乘配方耗液系数向上取整；即使没有产出也可能照原生损耗。
- 红石关闭原阵列仍有 5% 的尝试统计分支，但不会进入产出分支；该分支不能误改为关闭时免费出流明。
- 催化物碎裂概率分母 `max(ceil(1500 / catalyst_shatter_multiplier),1)`，无液/无催化物时执行原清理分支。
- `TileLumenAlchemyArray` 唯一功能差异是选方时允许含组合输入的配方，不能重复实现不一致公式。

`LumenCrystallizationRecipe.consumeInputs/createOutput` 均抛异常，`TileLumenCrystallizer` 执行：

- 需要至少本次成本加 100 的对应类型库存，形成与每次生长均扣 `lumen_consumed_per_operation`。
- 正在形成/生长时每秒维护扣 2 流明；催化物阶段每秒 4 mB 星能液，成簇阶段每秒 2 mB。
- 催化物有效时每 tick 碎裂概率分母 `max(ceil(1200/shatter_multiplier),1)`。
- 形成概率 1/1200，成长概率 1/6000；阶段上限为 4，满熟不继续维护消耗。
- 原形态是世界晶簇，但机内化必须保存这些真实阶段、维护、已付款资源与采收产物，不能直接把 27 条定义变成固定加工时间。

原 `RecipeEvent.LumenGeneration` 与 `RecipeEvent.LumenCrystallization` 的构造器分别强制持有原 `TileLumenArray` / `TileLumenCrystallizer`。
新增机器改发可取消的 `AstralAdvancedMachineEvent` 开工事件，不构造假原生 BE，也不宣称旧强类型事件会收到通知。
目前代码在无星能液时保留发生器的催化物并暂停，而不是原阵列 `breakCatalyst` 的毁物清理；这是机内库存的明确差异。
红石暂停不推进、扣 FE 或额外耗液，不模拟原阵列关闭时的 5% 尝试统计分支。
成功产出把原真实操作者 UUID 和流明类型写入同一 paid after-image 的发现票据；journal settled 后调用原
`ResearchHelper.discoverLumen(RecipeUtil.findAnyLumenMakingUp(...))` 和 `sendLumenDiscovery`。
离线或权限暂不可用时保留票据，后续 GUI 访客不能冒领；先移除并保存票据再调玩家回调，正常重载不会重复发送。
这项接线已进入本轮统一构建与运行测试；已执行范围见下文日志，不把单一产出断言或元数据状态
当作研究流程所有边界均已逐项覆盖的证明。

原生端点的公共能力仅明确注册原流明阵列、炼金阵列、结晶器、流明灯丝和树木信标五类设备，不扫描世界任意第三方。
适配器每次重取真实 capability，并校验弱引用宿主、原 Data 身份、区块可用性和服务端主线程。
正常抽取保留原 side、1,000/2,000 等实际流出阈值；退回本次未交付抽取才使用原 `bypassFilters`，不把它开放成正常输入。
原生 direct/relayed 链路与物流管道是不同路径：机内缓存替代原装置必须即取即付的外部供能方式，
真正请求外部原生端点时仍校验原链路距离、视线和端点资格。

## 祭坛、降星与星能

`AltarRecipe` 实际数据包括 3×3 主网格、5×5 转继网格、额外有量材料、流体、分类型流明、
所需星座星能、聚焦星座及破碎概率、夜晚、duration、chain 和有序 output_modifiers。
`AltarRecipeGrid.matches` 同时检查空位不可多料；不能把转继输入合并成无序九槽。
`ActiveAltarRecipe` 等待缺料/星能时会将进度清零；已吸收流明和流体必须保留在已付款记录，不能重试时再扣。
原祭坛每 40 tick 以最多 100 的分批流明吸收推进，各所需星座当 tick 至少收到正值实际星能才能进度。

`AltarCraftingInput` 持有 `TileAltar`；安全的纯物品 modifier 可使用真实输入快照，
但 SetBlock、ArtifactShardLoot 直接读宿主，需要专门适配。SetBlock 的升级结果应走本机原位等级升级，
不能替换成原生祭坛而丢库存；UpdateResearchTier 作用本次真实操作者，不能为离线 owner 造玩家。
原 Altar Start/End 只持配方与 ActiveAltarRecipe，本轮通过真实活动 DTO 与持久完成票据桥接，无需假 TileAltar；
强原宿主的特效不能据此宣称全部原动画已复用。

`FocusCrystalSourceNode.produceStarlight` 的纯生成公式为：
`CrystalPropertyCalculator.getStarlightFocusRate(attributes) × constellationDistribution(level,cst) × dayTimeDistribution(level)`。
机内采集模块必须有真实带星座/属性水晶并按真实天空、天象运行；仅世界模式额外要求实际降星点资格，不能仅条件通过就填满缓存。
原生 forwarding 接收节点可以作为额外输入，不能以强制外置原机器绕开独立单方块设计。

降星转化 `FocalTransmutationRecipe` 直接运行真实 `BlockPredicate`，输出是加权 BlockState。
机内物品子集只能精确承接可证明等价的方块；涉及世界条件时必须在实际目标处运行。
`getInputDisplay` 和 JEI 输出图标不能代替谓词。原活动转化超 20 tick 未推进就失效，
暂停持久化若改变此规则，需明确作为机内适配而非冒称原生完全一致。
降星合成每个 Ingredient 只消费一件，原生允许同一实体中的多件分配，但必须有数量守恒的分组计划。

## 培育、共鸣、凿刻和树木

浸润槽已提供两类晶簇形成、生长和即熟采收，独立培育器不能重复声称这是新解锁配方。
差异应是输入真实晶簇/晶种、独立催化槽及可选择采收时机，不改现有浸润槽的执行类。
天辉晶簇 4 阶，基础成长分母 18,000，实际昼夜乘数，星辉矿催化减半并按 1/24,000 退化铁矿；
原生实际星能输入还会触发额外成长尝试。曜变宝石为两阶，基础 12,000 及昼夜乘数，
最后一阶当时的昼/夜/过渡决定类型；成熟后每 tick 1/7,200 退回上一阶。

物品共鸣是原硬编码 ItemAttunementRecipe，不是数据包固定清单。真实物品 tag 和已有共鸣组件参与资格，
500 世界 tick，末端保留实际物品替换、组件与真实 owner 成就；不新增代玩家共鸣功能。

星辉金属凿刻原 `ItemEntityStarmetal.onAttack`：40% 出一星尘，出尘后金属损耗概率为
`0.9-clamp(chiselFortune,0,10)×0.07`，成功时凿子受损 1，未成功时再有 60% 耐久损耗。
水晶凿刻用真实玩家身上的时运、按属性 tier 分割、原 Split 事件及随机损失；不能复用金属公式。
遗物凿刻只接受真实 Artifact 组件，按原 `createShard` 与独立成功、损耗概率执行，不当作固定遗物→碎片配方。

树木信标原生通过真实 TreeGrowUtil 事件捕获成长快照，并用 TileTranslucentTree 保存每个部件。
后者定期强查宿主必须是 TileTreeBeacon，否则还原真实方块，因此不能直接复用作附属的内部对象。
世界模式的 `AstralTreeExecution` 通过真实 `BlockGrowFeatureEvent`、`TreeUtil.wrapTree/growTree` 与专用快照适配
捕获正面一格真实树苗的原生生长快照；低优先级尊重原信标和保护取消，需要实际操作者、启动及已加载区域。
它保留真实长成树块，不放置原透明树 BE，不复刻其视觉；逐部件比较实际世界状态（允许叶片 distance 的自然更新），
玩家正常砍树/改变方块后，相应记录失效。真正拆机只释放 world claim，未消散的真实树仍留在世界中。
原逻辑有树部件数量 pivot 效率、log 权重、每部件真实掉落和独立消散概率，不能只按树苗名称硬编码木头。

## 已确认的机内化和运行边界

### 库存树苗培育

新树木机默认机内模式，角色 58 为真实树苗，59 为可选骨粉，原能量/聚焦/四产物前缀不动。
开始后先实付一株普通树苗；仅可选 mega 配置的暗色橡树实付四株。不是留下样本无限复制。
从实际 `TreeGrower` 选加权 configured feature，在有界的 `LevelSimulatedReader` 生长床调用原版 trunk/foliage 算法；
此对象不是假 Level/WorldGenLevel，未调用真实世界种植，也不创建原生信标 BE。拒绝根部生成器、自定义生成器及非普通 SaplingBlock。
NeoForge 的 `setDirtAt` 原本强转真实 `LevelReader` 调用土壤事件。专用 mixin 只识别本附属的 `InternalTreeGrowthBed`，
对它执行原版内部土壤选择，不运行真实土壤事件；真实世界所有其他 reader 完全走原逻辑，机内土壤也不会作为产物导出。
只保存信标实际支持的树干/树叶部件，不运行或复制蜂巢、装饰、土壤与第三方世界效果。
200 + 2×部件数工作 tick 是本附属明确的机械培育时长，不宣称是原信标生长周期。骨粉每二十世界 tick 最多消耗一件，
保留原版树苗 45% 成功概率，成功增加 40 生长 tick；不放骨粉也可用 FE 慢速完成。
成熟后用与世界模式相同的原信标 pivot、logWeight、harvestChance、breakChance 和 fortune2 掉落机制，部件消散后才需付下一株。
培育 crop 与随机实付结果随公共 journal 保存。停止只关后续开苗，不丢付费树苗；红石、断电或区块卸载暂停，但主人离线、跨维度或没有主人记录均不阻塞机内培育。
内部机不截获外界树生长事件。模式切换须先完成已付 crop，旧存档缺模式字段保留世界模式。

四阶分别使用实际 `ILLUMINATION/RESONANCE/LUMINANCE/RADIANCE`。主网格 9 格，原 5×5 转继网格中心无槽，
保留 24 个转继位置及 10 个独立额外物料角色；56/57 是追加的最后两额外槽，不重排 0–55 的稳定编号。
完整结构材料进入制作费用而不是世界摆放要求：共振 25 煤灰大理石/20 符文/8 聚焦转继；
辉光为 57/52/24 并加原 slab/chiseled/pillar/engraved/arch；虹彩为 105/100/24 并加对应完整构件；
共鸣结构实付 225 煤灰大理石/80 拱/12 柱/4 錾纹。精确计数见 `config/astral-advanced-structure-costs.json`，
每个原坐标覆写只计最终方块，原中心装置另由 3×3 主配方支付。
所有有量材料分为每组最多 64 件，最大 10 组；没有在不可用槽中藏超栈材料。
14 条配方均以 `integration_enabled` 门控，使用真实原生设备加 Mek 材料；两培育器用原浸润装置取得，
不要求不可生存取得的晶簇物品作为唯一成本。初次取得需原装置不等于运行时仍依赖外部原装置。

两专用培育器有 5 个真实形成材料槽及实际星能液成本，也接受合法原晶簇物品作为可选入口；
专机与旧浸润槽的区别是可切手动/自动采收，以及天辉独立真实矿石催化槽。
手动采收以实际当前阶段结算，曜变宝石按最终成熟时刻选择类型、留待采收时仍可过熟退级，不能选菜单伪造品质。
红石或缺 FE 暂停机械成长，已付款 crop 保留，未付款 formation/共鸣/凿刻进度因材料变更失效。

星辉凿刻的 20 世界 tick 行程及每工作 tick 200 J 是本附属机械时长/能源设计值；原物品攻击没有加工时长。
金属、水晶和遗物全部只读取机器真实凿子的附魔、原随机损失和耐久/Unbreaking，不再读取主人装备或享受其创造免损；原 Split 事件保留。
原生世界水晶实体使用人物装备 Fortune，机内工具计算是用户确认的独立机械参数，并非宣称原世界实体也改为该规则。
旧缺少 `chisel_tool_rules=1` 的未付行程重置，不继承旧人物规则下的十九刻进度；已付 journal 不变。
破损和耐久通知在付款 journal 完整后独立保存，每原 UUID 只保留最近一份，不能阻塞纯加工，也不临时装备玩家主手。

树木机最多记录 4,096 个真实部件，每世界 tick 至多处理 64 个 cycle，超出 cycle 持久留待下 tick；
这是避免单 tick 无上限工作的本附属限幅，不宣称原信标也有相同上限。
采收继续使用原配置 pivot/logWeight/harvestChance/breakChance 和实际世界 loot 的时运 2；
`breakChance=0` 在固定二进制中经 `max(1, value)` 意味每次被选中就消散，不照配置文案误写成“永不”。
世界应用和消散通过 `tree_apply/tree_cut` 持久 before/after ticket 维护，未加载区块不强载，搬迁机体不重放旧坐标。
捕获前检查正面树苗周围 ±32 的整片已加载区域，捕获后检查每个快照的距离、实际区块、世界边界和高度。
固定原 `BlockUtil.captureLevelChanges` 对多次写同一位置的 before 序列正序回滚，树苗→空气→树干可能遗留空气，
不能把这一副作用当成目标被玩家改变。本机改用真实 `tree.growTree` 捕获 before 序列与每位置最终快照，
finally 反序恢复；异常也继续回滚其余 before，并恢复原 capture/restoring 旗标与外层 captured 列表，兼容已有骨粉捕获上下文。
这不是沙箱：运行的是真实 ServerLevel 和原 ConfiguredFeature，任意第三方自定义 feature 仍可能自行访问界外世界，
不能承诺对任意扩展树种从不触发远端区块；本轮已验证真实橡树捕获、回滚及拆机搬迁，不能据此推广到任意自定义树种。
真实拆机走 `level.destroyBlock` 时，原生顺序是先构造物品掉落、再调用 blockRemoved；因此 Tree 的
HIGHEST BlockDropsEvent 提前释放可复用 claims/cycles，再由公共掉落保存状态。已经付款的 world ticket 和产物不清理。
claims 另绑定原位置及维度，不能从物品搬迁或跨维度载入复用旧树。对应回归必须抓真实物品掉落再由真实 BlockItem 放置，
仅直接调用 blockRemoved 不能证明此顺序安全。
每个真实星能包先按原 `roundChanced(packet.amount)` 取整入账，再与环境取得的整数星能合计，
最后做 `0.75` 概率取整生成 cycle；不先聚合浮点小包改变概率分布。无星能时原生仍至少产生一次基础尝试，
本机保留这一最低尝试，同时每次实际机械尝试都需 FE。

祭坛六机的完整 modifier、研究、原位升级、真实降星点、方块谓词及超 20 tick 失效适配见
`docs/ASTRAL_ALTAR_FOCAL_EXECUTION.md`。公开 `commit` 返回日志已被接受，不意味着所有物料均已扣完；
任何世界、研究、升级副作用须等 journal settled 后才执行。研究、实际玩家和原生星能不以 FE 代替。

## 事务、事件与测试状态

每次操作先保存精确物品/流体/typed 流明 after-image、随机结果、下一状态与产物；逐项付款标记写在实际 setter 前。
自写每个物理槽有一次预期通知令牌，不假定固定 revision+1：固定 Mek 的非空相同副本 setStack 也会通知，
而 EMPTY→EMPTY 不会。额外 listener 修改任何后续物料（含抽出再放同组件副本）会持久标为 blocked，
停止继续扣款，不退款已付款物、不发布尚未结清的结果，也不以保存/重载重新抽概率。
输入 revision 包含自写；material revision 只用于外部材料变化，并清未付款进度，不触碰已付托管/crop/world ticket。
正常 BlockItem 的 NBT 加物品组件二次恢复不被误认为玩家换料。
这不是机器、玩家账本、第三方事件或世界区块之间的共同原子提交；异常进程终止的跨存档恰好一次不在已验证承诺内。

新增专用测试主要分三份，已进入下列实际联合与单装运行；覆盖边界仍以具体断言及日志为准：

- `AstralAdvancedResourceGameTests`：14 类型整数库存、实际原阵列对照、完整耗液/组合流明、取消重入、
  正常 typed 晶簇保存/采收、实际原曜变退级和矿石退化对照、生存形成、真实原生物品共鸣 Active 对照。
- `AstralChiselingTreeGameTests`：注册的原生三类凿刻实体及实际时运/组件、拆放相同副本、正常组件恢复、
  partial journal listener 换料、付费后 host 更换、破损通知、真实树苗生长/破坏/拆机、取消和未加载世界票据。
- `AstralAltarFocalGameTests`：四级严格网格、10 额外组和真实资源/星能、动态 modifier、原位升级、
  原生事件和同 ID 更方、真实降星节点/交叠材料/世界谓词与 packet 计数。

## 已取得的分项验收与最终构建状态

以下是根任务实际执行结果，不把三模组总数误写为 Astral 独占测试数，也不把渲染验收当作世界功能全覆盖：

| 检查范围 | 结果 | 实际记录 |
| --- | --- | --- |
| 1.0.7.6 三模组联合 GameTest | 214/214 | `build/remaining-1.0.7.6-final-build-r1.log`，含新增与既有回归 |
| Astral 单装 GameTest | 76/76 | `build/remaining-astral-matrix-r1.log` |
| AE、十四类流明管道与磁盘 | 31/31 | `build/remaining-ae-r4.log` |
| 中文默认材质、含 JEI、缩放 2/3 | 70/70，三模组合计 35 台 | `build/remaining-ui-zh/extended-compat-ui.json`、`build/remaining-ui-zh-r3.log` |
| 英文默认材质、无 JEI、缩放 2/3 | 70/70，三模组合计 35 台 | `build/remaining-ui-en-no-jei/extended-compat-ui.json`、`build/remaining-ui-en-no-jei-r1.log` |
| 完整原生客户端启动、模型烘焙/物品渲染 | 57 个加载模组；35 机、280 方块状态、35 物品模型、57 纹理 | `build/remaining-model-client/development-startup.json`、`build/remaining-model-client-r1.log` |

原生模型验收报告明确 `worldOpened=false`：它证明完整客户端加载及渲染资源，不代替服务端世界流程或上方实际 GUI 交互测试。
真实拆机掉落→物品 NBT→真实 BlockItem 搬迁和玩家主手/库存时运相反的原生对照，均包含在本轮 Astral 回归中。

`final-build-r1` 的 214 项 GameTest 通过后，后续 `testMachineSidebar` 自测仍曾失败，
因此该文件不能被整体标为最终 build PASS。最终 check/build 重跑见
`build/remaining-1.0.7.6-final-build-r2.log` 已完整通过，54 项任务成功；最终 JAR 范围及 GUI 审计也通过。
最终制品、哈希和未发布边界见 [开发记录](RELEASE_NOTES_1.0.7.6.md)。本审计与元数据不是所有原模组条件组合的穷尽证明。
