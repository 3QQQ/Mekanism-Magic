# 三模组下一批原生机制审计

审计记录：2026-10-22。本文保留本轮实施前对本地固定样本的配方、语言、源码与实际二进制机制审计，
不以旧版本玩法或未核实的上游分支替代样本。下文的先行切分是历史建议；当前实施及验收状态见下方说明，
不以机制分析本身替代运行回执。

| 固定样本 | SHA-256 | 本次关联前置 |
| --- | --- | --- |
| `AstralSorcery-2.0.2.51.jar`，内部版本 `2.0.2` | `2C13D63EF94FE1F5723588C7ADBFF5E6E3EB69A0013A8FE91B666476602BDB8A` | ObserverLib 1.10.3.31、Curios 9.5.1 |
| `goety-3.2.1.jar` | `71026C15919792AC9E7A89CEDBBFC408386E62F138857C914818BA338C5CC153` | Curios 9.5.1 |
| `malum-1.21.1-1.8.2.jar` | `38F4FA53E8DA9E3D67AA5F54F98FD7C83CB342F0463CE5C63A6864229C88EFA8` | Lodestone 1.8.2、Curios 9.5.1 |

上表定位原始审计样本，实际运行依赖则由 `build/development-client-runtime.json` 的文件路径、文件哈希与验收回执定位，
二者职责不同，不能仅凭版本号或文件名推断同包。此次按清单路径读取实际文件并计算 SHA-256，三份目标 JAR 均与表值一致；
这只证明本次对应文件的身份，不替未来同版本替换包背书。Gradle 缓存目录的 40 位标识不是这里的 SHA-256，
例如 Goety 的 `d7f7…` 目录与 `71026…` 文件 SHA-256 并不矛盾。Astral/Malum 也遵循相同的逐文件核对规则。

目标环境仍为 Minecraft 1.21.1 / NeoForge 21.1.244 / Java 21 / Mekanism 10.7.19.85。
以下“定义数”指原 JAR 数据文件，不等于条件过滤后的 RecipeManager 数，也不等于已支持数量。
已验收的首轮九台及既有补强见 [接入记录](EXTENDED_COMPATIBILITY.md)。

上一轮四工位阴咒注入舱已完成 Goety 服务端 38/38
（新增阴咒 17 项、既有 21 项）、独立真实 AE 套件 11/11、客户端及最终包本地验收，
交付开发包 1.0.7.4，未发布；
具体回执见 [1.0.7.4 开发记录](RELEASE_NOTES_1.0.7.4.md)，不能以机制审计代替实际运行结果。

当前精魂聚焦坩埚、星能浸润槽与女巫精酿釜均已实现，三模组服务端 134/134、独立真实 AE 14/14、
Malum/Goety/Astral/全缺席矩阵 37/57/42/1 通过，中文默认 GUI 验收通过。
具体适配及未覆盖边界见 [精魂聚焦坩埚](MALUM_FOCUSING_CRUCIBLE.md)、
[星能浸润槽](ASTRAL_IMMERSION_VAT.md)、[女巫精酿釜](GOETY_BREWING_VAT.md)。
英文无 JEI 客户端、全量真实模型及最终整包也已通过本地验收，
见 [1.0.7.5 开发记录](RELEASE_NOTES_1.0.7.5.md)；未发布，也不将其他长期设备标为完成。
长期设备路线见 [兼容规划](ASTRAL_GOETY_MALUM_COMPATIBILITY_PLAN.md)。

## Malum：精魂聚焦不是普通固定输出加工

### 配方层与真实执行层

`SpiritFocusingRecipe` 的可读字段为 `input`、`output`、`spirits`、`time`、`durabilityCost`，
注册配方类型由 `MalumRecipeTypes` 提供。原包 `data/malum/recipe/spirit_crucible/` 共 14 份定义：

| 示例/分组 | 配方 `time` 字段 | 促符耐久成本 | 基础结果与精魂 |
| --- | --- | --- | --- |
| `blazing_quartz` | 300 | 1 | `malum:alchemical_impetus`；`malum:blazing_quartz` ×4；infernal/arcane 精魂各 2 |
| 12 种金属结点聚焦 | 900 | 2 | 对应金属促符；结点 3；大地/狱火精魂各 2；部分定义有目标金属标签条件 |
| `wind_nucleus` | 2700 | 1 | `malum:zephyr_impetus`；`malum:wind_nucleus` ×4；aerial/arcane/wicked 精魂各 2 |

主输入是可持续使用、会受损的真实促符，不能默认按普通 `InputUse(0, 1)` 每轮吞掉一个。
真正的执行规则在
`com.sammy.malum.common.block.curiosities.spirit_crucible.SpiritCrucibleCoreBlockEntity.serverTick/craft/updateRecipe`，
不在上述五个配方字段里。每 tick 进度按实际 `focusingSpeed` 浮点属性增加，不能把原时间统一替换成固定周期。

完成时的已核实顺序包括：屏蔽损伤判定、失稳损伤计算、分类精魂扣除、核心特殊行为、
连锁/同情状态更新、基础与幸运产物、促符实际 `hurtAndBreak`、修复及重新选方。
`queuedCracks` / `crackTimer` 是裂纹声效序列；促符实际耐久伤害并不是等这段声效播完才扣。

失稳分支命中后，耐久成本先乘 2；`instability > 1` 时，再按乘后的成本与失稳值相乘并取整。
幸运按“额外整份产物”结算：每个完整的 1 提供一份，最后的小数部分做一次概率判断。
不能直接乘期望值、拆散成均匀单件抽奖，或在失败/输出满后重试到抽中。

### 增强件、催化器与可保存属性

核心数据是 `com.sammy.malum.core.systems.artifice.ArtificeAttributeData`，有公开 `CODEC`。
其属性包括聚焦速度、失稳、燃料速率、幸运、连锁、损伤吸收、修复，以及最弱属性调谐、调谐强度/负担、
苛性同调、谐振调谐和厄运逆转。跨周期字段还包括 `tunedAttribute`、`demandsFuel`、
`chainProcessingBonus`、`sympathyDamageStacks`、`sympathyBuffStrength`、`sympathyBuffedCycles`。
只存一个百分比进度和输入物品不足以恢复原流程。

原坩埚区分四个普通增强槽与一个核心增强槽。实际增强数据通过
`com.sammy.malum.registry.common.item.MalumDataComponents.ARTIFICE_AUGMENT` /
`ArtificeAugmentDataComponent(isCoreAugment, modifiers)` 表达，不能只按物品名字硬编码效果。
除一般属性修正外，审计必须包括以下具体行为入口：

- `ShieldingApparatusItem.shieldImpetus`、`WarpingEngineItem.skipForward`、`MendingDiffuserItem.repairImpetus`。
- `CausticCatalystItem.scalePotency`、`ResonanceTuner.exchangeSpeed`、`StellarMechanismItem` 的调谐修正。
- `SympathyDrive.completeCycle/repairImpetus` 的累计伤害与后续增强周期。
- `SuspiciousDeviceItem.blowUp` 的特殊世界效果，不能只应用它的失稳属性而忽略后果。

原催化器 `CatalyzerArtificeModifierSourceInstance` 的构造器受保护，并持有真实
`SpiritCatalyzerCoreBlockEntity`；它不是一个可直接塞入任意机器的纯函数。
其原生同类来源上限为 8，每个基础修正为速度 `+0.5`、失稳 `+0.05`。
有效供能时，真实浮点 `burnTicks` 按 `fuelUsageRate × focusingSpeed` 减少；补燃料使用
`getBurnTime(RecipeType.SMELTING) / 2`，消耗一个燃料，并处理实际容器返还。
因此机内化需要逐来源保存燃料、余量和增强件，不得用廉价 FE 槽免费代替这一链路。

促符碎裂使用 `MalumDataMaps.FRACTURED_IMPETUS_VARIANT`，修复映射为 `REPAIRED_IMPETUS_VARIANT`。
缺失映射、不同实际组件、最后一次耐久和修复取整都应有反例，不得用固定默认物品覆盖真实促符状态。

### 可疑装置的对象约束

`SuspiciousDeviceItem.blowUp(ServerLevel, BlockPos)` 登记的是 Lodestone `WorldEventHandler` 中的
`SuspiciousDeviceTriggerWorldEvent`，不是一个同步的普通爆炸回调。
其后续 `createBlight` 只在宿主是原生 `SpiritCrucibleCoreBlockEntity` 时明确执行
`destroyMultiblock` 和 `destroyBlock(pos, false)`，然后执行 TNT 型爆炸并推进 `ActiveBlightWorldEvent`。
本样本还具有检查下方 `TheDevice` 的特殊分支。

所以在新的 Mek 方块位置直接调用 `blowUp`，不等于已经保留原生坩埚的宿主销毁/存档语义。
需要独立适配其真实世界效果、一次性触发与待执行归属，不能暗放假原生方块实体来通过类型判断。
被审计的聚焦开工/完成路径没有可直接套用的原生可取消配方事件；`hurtAndBreak` 和世界事件机制则是实际接口，
不能虚构一个“原生聚焦完成事件已兼容”的声明。

### 实施前切分与持续验收门槛

实施前曾建议先交付**不注册新机的执行计划与原生对照测试**，之后整体接入单方块。
当前已完成单方块实现和本轮服务端验收，实际状态见 [聚焦实施说明](MALUM_FOCUSING_CRUCIBLE.md)；
该历史切分不再表示机器未实现。
不把“只转录 14 条固定结果”称为完成精魂聚焦兼容，也不先允许增强件入槽却省略其损耗、连锁或危险后果。
工厂、专用 AE 样板和额外世界功能可后续做，但本机接受的物品/增强件所触发的原生规则不能降级成装饰。

下列审计门槛继续保留，具体已运行项目与未验证边界以实施说明为准：

- 分类精魂分堆、缺料、完整扣费、真实促符组件及最后一次耐久/碎裂返还。
- 失稳为 0、1、超过 1；幸运跨越整份边界；屏蔽、修复、连锁、同情与调谐交互。
- 四普通增强件/核心、催化器燃料与余留容器的保存、抽走、更换、失效和重载。
- 浮点进度、属性状态、一次性随机计划、可为空的已结算结果，以及队列输出堵塞/部分回网后的正常恢复。
- 同 ID 配方/标签/映射变化；断电、红石、区块卸载、正常重启、拆机重放不得重抽或二次扣款。
- 特殊世界事件排队后宿主移除/替换、权限拒绝和存档边界；未完成世界侧幂等适配前，不承诺异常进程终止的跨存档恰好一次。

较小替代项是验证既有 Mek 熔炼机对金属结点的动态标签/数量承接。原 Malum 自定义结点熔炼类继承
`SmeltingRecipe`，Mek `MekanismRecipeType.SMELTING` 会读取原版熔炼类型；不能因此额外造重复机器，
也不能声称该通用转换保留了原炉子的加工时间和经验。

## Astral Sorcery：15 条星能液交互须分组

### 已确认的定义与匹配

实际类型为 `RecipeTypesAS.LIQUID_STARLIGHT_TYPE.get()`，ID `astralsorcery:liquid_starlight`。
原包共 15 份定义：

| 输出处理分类 | 数量 | 机制分类与当前承接 |
| --- | --- | --- |
| 木材转换/drop | 1 | 已接入物品结果 |
| `GrowSize` | 1 | 已接入实际晶体属性/概率 |
| `MergeCrystal` | 1 | 已接入两份真实晶体属性转移 |
| `EngraveLumen` | 8 | 已接入各类属性雕刻及失败成本 |
| `BindLumen` / `FillLumen` | 各 1 | 已接入独立流明/绑定处理，仍不等同前 11 条普通物品结果 |
| `FormCrystalCluster` / `FormGemCrystalCluster` | 各 1 | 原生放世界晶簇；本机已适配内部生长与成熟采收，不是即时物品转换 |

前 11 条在实施前被划为物品/组件候选，不能由此推断其余四条等价。
当前 15 条/八类 modifier 已分别接入并通过本轮服务端分类与专用测试，
机内化差异和验收范围见 [浸润实施说明](ASTRAL_IMMERSION_VAT.md)。

`LiquidStarlightRecipe` 关键入口是 `matches`、`consumeInputs`、`consumeItemInputs`、
`splitOtherInputs`、`createOutput`；输入是 `SizedIngredient` 加 `otherInputs`。
辅料组按实际 `ItemEntity` 身份分别分配，每组拿足后 `removeAll`；过滤 modifier 认可的已有产物后，
不允许还有剩余实体。`RecipeFinder.findLiquidStarlightRecipe` 的选择顺序为辅料组数再 recipe ID。
内部槽位适配不能忽略额外辅料、改变选择顺序，或把同一个来源虚计给多组。

### 原生计时、事件和液体边界

`ActiveLiquidStarlightRecipe.tryProgressCraft/doServerCraftTick` 每 tick 以同一个位置/实体 seed 创建随机源：
`(pos.asLong() + entityId + entityId) << 16`。其所需时间为
`duration + nextInt(max(randomAdditionalDuration + 1, 1))`；先读取旧 `craftTick`、再递增、比较旧值。
例如无随机附加的 `duration=6` 需第 7 次调用完成，不是第 6 次。
该 seed/移位与比较顺序已对实际二进制核对。世界实体离开有效触液环境超过
`WORLD_TIME_TOLERANCE=4` 世界 tick 后，原进度归零。
若机器选择把停机进度收进内部存档，这属于明确的机内化适配，不能宣称完全照搬世界实体计时。

`RecipeEvent.LiquidStarlight.Start/End` 只携带 `RecipeHolder`；Start 可取消。
原顺序为 Start → 计时 → 再次匹配 → `consumeInputs` → `createOutput` → End。
`CustomRecipe.assemble` 会调用有副作用的 `createOutput` 后返回 EMPTY，不能拿它当纯结果预览 API。

`consumes_liquid=true` 时，原 `consumeInputs` 只有在实际液体状态为 source 时才将世界方块设为 AIR。
`LiquidStarlightBlock` 同时处理 flowing 接触，因此“内部至少 1000 mB 源液”或“每次固定扣 1000 mB”
不是原配方 API 自带的毫桶字段。当前本机明确采用至少 1000 mB 工作环境，
仅耗液配方每次提交扣 1000 mB 的保守设计；耗液和 modifier 的物品消耗/产物分支仍分开核算。

### 动态结果与不能重抽的失败分支

- `LiquidStarlightOutputGrowSize`：总属性容量满可直接早退；此时没有物品产物/消耗，但外层可能已先耗液。
  一般成功概率按 `generateCount` 为 1 或 0.4，失败仍返原晶体并消耗输入；SIZE 自身已满而抽中成功时也可能无产物。
  `CrystalPropertyEvent.Change(GROW_SIZE)` 可修改组件，应按原流程一次更新 modifiers。
- `LiquidStarlightOutputEngraveLumen`：加权选择包含已满属性；抽到已满属性会原样输出且辅料照耗，
  不能删掉失败候选再重抽。总容量满同样可能只耗液而早退；结果可由 `Change(ENGRAVE_PROPERTY)` 修改。
- `LiquidStarlightOutputMergeCrystal`：属性总量高者为目标，同量取 primary；按可转移 tier 加权挑选来源，
  逐次传递成功率为 1、0.8、0.6、0.4……，失败的 tier 仍从来源扣除，目标满也可能浪费来源。
  保留目标的实际晶体类型与组件，触发 `CrystalPropertyEvent.Merge(MERGE_CRYSTALS)`，不能固定输出某一种水晶。

随机结果、实际扣料/扣液和可为空的已结算结果必须作为一次事务保存；输出堵塞、拆装或 AE 部分接受不能重抽，
也不能用固定期望值替代原生失败成本。

### 绑定/填充及世界晶簇不是上述 11 条

`LiquidStarlightOutputBindLumen/FillLumen` 涉及服务端 `LumenBindingTypeLoader` 映射、
`StoredLumen` 容量、binding 组件、`IdentifierComponent` UUID 首次生成、旗标/稀有度及 potion 分支。
这些必须单独设计、单独验收，不能因为 JEI 显示相近物品就直接并入普通输出桥；
当前独立 Bind/Fill 实现与运行边界已记录于浸润实施说明。

特别是当前 `.51` 二进制的 BindLumen prismatic-potion 分支直接跳到 return，本 modifier 分支没有 consume/drop；
这是对实际字节码的确认，不是旧版文档推测。外层耗液仍须独立判断，不能据此声称整条配方绝对无成本。
此行为的上游意图未确认，不能顺手“修复”为本附属自创产物或免费补全绑定。

`FormCrystalCluster/FormGemCrystalCluster.createOutput` 会放置真实方块/方块实体并启动后续生长。
没有完整的机内生长、属性/成熟度转化和采收测试前，不能把这两条转成静态晶体物品后称完整兼容。

实施前曾提出先白名单前 11 条的最小方案；当前实现已覆盖全部八类已审计 modifier 和 15 条 live 配方，
未知组合仍明确拒绝。真实组件、事件、随机失败、容量边界、重载、拆装及物流的实际验收范围以浸润实施说明为准。

## Goety：目录、四工位与不同魂来源

### 只统计 1.21 的 recipe 目录

本样本同时携带 `data/goety/recipe/` 与遗留 `data/goety/recipes/`，内容并非可相加的运行时目录。
逐份读取前者的顶层 `type`，固定样本静态数量如下：

| 配方类型 | `data/goety/recipe/` 定义数 |
| --- | --- |
| `goety:ritual` | 348 |
| `goety:pulverize` | 82 |
| `goety:cursed_infuser_recipes` | 31 |
| `goety:brewing` | 22 |
| `goety:soul_absorber_recipes` | 8 |
| `goety:brazier` | 5 |
| `goety:cauldron` | 5 |
| `goety:cauldron_sus` | 1 |

例如旧 684 仪式是 348 与遗留目录 336 的混加，旧 63 诅咒是 31 与遗留 32 的混加；旧数量撤回。
348 条仪式按类型合并为制造 211、附魔 54、召唤系 38、转化系 24、定位 20、传送 1。
以上全部只是静态定义数，不能用于宣称运行时或本附属支持率。

31 条注入定义含 30 普通、1 阴咒；两条普通定义受 Caverns & Chasms 条件控制。
本次无该模组的基线为 29 条加载结果（28 普通、1 阴咒），其他组合仍以实际 RecipeManager 为准。
唯一 `grim=true` 定义是 `crypt_stone`：`#c:obsidian` → `goety:crypt_stone` ×1，`cookingTime=20`。

### 原生 64 与本附属 4 是两种容量

`GrimInfuserBlockEntity` 原构造器建立 64 个输入、64 份 progress/times；`placeItem` 将一个物品放到首个空位，
各工位按原 `cookingTime` 独立执行，没有额外魂耗、燃料或经验。原机失去下方刷怪笼时会进度减 2。

上一轮 `grim_infusion_chamber` / 阴咒注入舱使用原 `goety:grim_infuser` 作为制作材料，
四个独立单件工位是本附属明确设计，不修改或冒称等同原生 64 工位。
普通/阴咒仍遵循原生首匹配，旧诅咒注入舱不因此开放阴咒；电力按活跃工位收取，停电暂停而不是模拟丢失刷怪笼。
新机只支持已审计的精确 `CursedInfuserRecipes` 数据类，不承诺未知 assemble 子类的副作用。

代码已有独立输入、预期结果、签名与已付款待产物，每世界 tick 有界工作。
上一轮 Goety 服务端已通过 38/38（其中新增阴咒 17 项），独立真实 AE 套件已通过 11/11，
覆盖了四工位对应的保存/拆装、重载、堵塞与回网检查。真实客户端及最终包验收随后均通过，
该轮交付范围详见 1.0.7.4 记录，不宣称已发布；本轮三台扩展的实现状态另见本文开头及实施说明。

### 普通锅 5+1 与完整药酿分开

普通类是 `com.Polarice3.Goety.common.crafting.CauldronRecipe`，可疑炖菜为其子类
`CauldronSusStewRecipe`；执行体是 `com.Polarice3.Goety.common.blocks.entities.BrewCauldronBlockEntity`。
关键入口包括 `tick/isHeated/canCraft/getRecipe/updateRecipe/getCraftedItem/brew/drainSouls`。
其配方 `matches(Container, Level)` 处理压紧的一单位材料列表；`matches(CraftingInput, Level)` 为 false。
可疑炖菜另有实际 `assemble(Container, Provider)`，不能错误改走普通合成入口。

这六份 `data/goety/recipe/cauldron/` 定义均受“不安装 `goety_revelation`”条件门控：

| 子集 | 材料/取用 | 原灵魂费用 |
| --- | --- | --- |
| candle | `minecraft:honeycomb`（蜜脾）×2；`take_with=#c:string` | 0 |
| mushroom_stew | 红/棕蘑菇；`take_with=minecraft:bowl` | 0 |
| suspicious_stew，类型 `goety:cauldron_sus` | 红/棕蘑菇与真实花效果；碗取用 | 0 |
| aging_cream | 原生材料序列、玻璃瓶取用、`levelLeft=1` | 1000 |
| flying_ointment | 原生材料序列、玻璃瓶取用、`levelLeft=1` | 2000 |
| resilience_lotion | 原生材料序列、玻璃瓶取用、`levelLeft=1` | 1000 |

取用物 `take_with` 不是材料数组里另一个永不消耗的催化剂；例如线必须按原取用流程结算。
加热阶段为 100 tick；`levelLeft` 默认 3、范围 1..3。材料按一锅准备一次，逐份取用时消耗实际容器/取用物并扣水位 1，
不能每份重复扣整锅材料，也不能无限取用。可疑炖菜须用真实花组装 `SUSPICIOUS_STEW_EFFECTS`，
并按 `getFlowers/invalidateFlowerCache` 处理重载，而非只输出 JEI 默认炖菜。

实施前曾提出先交付三个无魂合成/炖菜子集；当前女巫精酿釜已接入六条 live 普通锅及真实供魂来源，
也接入原生 `BrewEffects` 硬编码催化剂、modifier 与实际玩家装瓶规则，详见 [精酿实施说明](GOETY_BREWING_VAT.md)。
原包独立 `goety:brewing` 的 22 份 JSON 均带可选模组条件，本轮基线实际加载为 0；
不把文件定义数写成已加载或逐条运行通过，Taglock/Waystone 的完整世界矩阵也仍未验收。

### 魂蜡烛、玩家与图腾不能混成一个余额

有魂锅流程通过 `com.Polarice3.Goety.api.blocks.entities.ISoulCandle` 执行实际邻域供魂，
接口包括 `drainSouls(int, BlockPos)`、`getSouls/soulDrainAmount/checkCage`；原扣款调用为逐次 `drainSouls(1, pos)`。
不能把这一路替换成 `SEHelper` 玩家/图腾支付，也不能把蜡烛、诅咒之笼和方舟压成匿名无限魂槽。
机内化必须分别设计真实来源、燃尽/不足、暂停、费用进度及保存重载。
当前精酿釜以真实魂蜡烛/诅咒之笼为合成成本，内部来源接受实际 ITotem/SOUL_TRANSFER，
保留真实主人和原生 Loss 路线；这不是把原供魂链路免费替换为匿名玩家余额。

已有灵魂吸收流程的玩家/图腾路由仍由实际主人及 `SEHelper.increaseSouls` 决定；
该接口为 void 且可被事件修改，没有模拟、确认金额或事务 ID。
增益被事件改为零、走图腾或触及容量时，不能因玩家余额未增加而重试/补写/返料。
玩家账本与机器 NBT 没有共同原子提交：正常保存与异常进程终止必须分开验收，
不能用离线 FakePlayer 或事后余额补账绕过限制。

## 本记录的实施边界

本文件保留机制证据与历史实施门槛，不授权删减增强件/费用，也不修改原 JAR。
当前三台已实现并通过本轮服务器/中文默认 GUI 验收，具体状态以三份实施说明和最终交付记录为准；
英文无 JEI 与最终整包尚在验收，不由本审计提前判定通过。三台配方样板自动化仍明确关闭，
其他长期设备仍按兼容规划逐项实施。
版本、打包和发布仍遵循 [版本规则](VERSIONING.md)，文档审计本身不产生新运行时代码版本或 JAR。
