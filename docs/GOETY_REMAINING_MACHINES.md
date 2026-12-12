# Goety 剩余三机实施与审计记录

固定样本为 Goety 3.2.1（文件 SHA-256
`71026C15919792AC9E7A89CEDBBFC408386E62F138857C914818BA338C5CC153`）。
以下记录本轮源码接入、原生规则边界及已完成的运行验收；结果以文末对应日志和报告为证，
不以 IDEA 静态检查代替运行。最终 `check` / `build` 的完整复核结果仍由根任务的最终回执登记。
旧五台机器的执行类、配方与历史 JAR 不改。

## 稳定 ID 与命名

| ID | 本附属名称 | 原模组辨识术语 |
| --- | --- | --- |
| `necrotic_fabricator` | 亡灵合成炉 / Necrotic Fabricator | `block.goety.necro_brazier`：亡灵火炉 / Necrotic Brazier |
| `pulverization_actuator` | 瓦解执行器 / Pulverization Actuator | `item.goety.pulverize_focus`：瓦解聚晶 / Pulverize Focus |
| `dark_ritual_matrix` | 黑暗仪式台 / Dark Ritual Matrix | `block.goety.dark_altar`：黑暗祭坛 / Dark Altar |

这是本附属的组合器械名，不覆盖原模组译名。每台 block/container/JEI 双语标题一致。
机体成本实付原火炉、聚晶或祭坛，以及真实笼/蜡烛等组件；不旁放原装置。

## 亡灵合成炉

读取实际 `BRAZIER_TYPE` 的精确 `BrazierRecipe`，不把五份静态文件冒算为任意环境的有效配方数。
五个单件材料槽按原生紧凑顺序匹配，保持 RecipeManager 首匹配；未知子类不执行隐藏 assemble。
保留真实深暗之域、每次一魂的供魂步骤，以及完成时才消费整批材料。
本机实付一个内部灵魂蜡烛/笼来源，每世界 tick 至多推进一步，费用为 200 J/t，只有 ENERGY 升级。
FE 不生产灵魂，也不以 SPEED 免费增加供魂来源。

原包实际代码扫描 `ISoulCandle`，不是“亡灵金蜡烛”装饰物；书籍提及的下方笼不是原火炉 tick 的实际检测。
本机来源为单件真实 ITotem 或绑定 owner 的 SOUL_TRANSFER，保留原生 Loss 事件的 void 语义。
事件取消/改价仍只算一次已请求步骤，不通过观察余额补扣或重试。

原火炉 `getSouls()>0` 与原蜡烛 `drainSouls` 的严格 `>1` 存在最后一魂免费推进的矛盾。
本机明确采用严格 `>1` 的保守安全门槛，不复制该免费循环。
真实断供、离开深暗之域或定义变化会中止；返还仍未消费的材料，不退还已花魂。
新增的红石/FE 暂停不伪装为原生魂供应源丢失。已付款产物及完整物理扣费 journal 可保存和拆装。

## 瓦解执行器

新机器默认机内加工，真实输入槽与变后方块输出槽追加在原四个原生库存槽之后。每次消耗一个实际普通方块物品，
同时输出一个可等价表示的变后方块（空气则无方块产物）和原生副产。特殊组件、方块实体、不可破坏及非默认可表达结果拒绝。
真实输入与魂源的物理 after-image、两个产物先持久预留，完整结算后才出货，不靠展示图生成结果。
机内执行不再依赖主人在线或同维度，使用 `defaultSoulCost/defaultCastDuration/defaultSpellCooldown` 作为机器基准，
不读取人物装备、施法属性或环境折扣。固定样本默认 16 魂、最低 1 工作 tick、20 tick 冷却；费用与冷却实时取原生配置，单位本来就是 tick，不额外乘二十。
真正储魂的单件 `ITotem` 可离线支付；`SOUL_TRANSFER` 仍依赖真实在线同维度源账户，不伪造玩家、不修改离线玩家文件。
新的内部参数身份会清除旧规则下未付款进度，已付款 journal、魂源与两个产物均保留。
统一工作设置可空闲切换模式；旧机器与旧物品保留世界模式。

世界模式作用于正前方一格真实方块。保留实际 `PulverizeRecipe` 首匹配、
`blockResult.withPropertiesOf(oldState)` 与物品副产；世界替换不会伪装成第二个库存产物。
副产按原 `PulverizeSpell.pulverize` 的逐件默认 ItemStack 语义，不擅自继承 JEI 预览组件。

保留一件真实瓦解聚晶。仅世界模式持续要求操作者在线、同维度、存活且通过 Mek 安全检查；菜单配置仍限八格及真实玩家权限。
实际魂费调用原 `PulverizeSpell.soulCost(actor, focus)`，保留装备、属性和环境修正；
施法时长、冷却同样使用实际玩家原生方法，不借持有法杖扩大半径。
机械电耗为 1,000 J/t，只有 ENERGY 升级。当前执行器不接受带方块实体的目标或不可破坏方块。

操作前检查真实区块、`mayInteract`、建造权限和 NeoForge BreakEvent。
已付款世界 ticket 保存原/后 BlockState、目标位置及未来副产；恢复时先核对真实世界，不重复扣魂。
目标必须仍为本机正前方，不把随机器物品搬迁的旧绝对坐标当远程操作授权。
未知世界变化会暂停，不覆盖第三方新方块；不强载目标。

## 黑暗仪式台：六类执行，不是普通物品配方

原 `RitualRecipe.matches(CraftingInput)` 固定 false、assemble 固定空。
本机移植精确原生六类 Ritual 的执行规则，不构造隐藏 DarkAltarBlockEntity，也不使用 FakePlayer。

| 家族 | 实际规则 |
| --- | --- |
| 制造 | 原法杖内部聚晶、可配置附魔继承、耐久比例及真实 onCraftedBy |
| 附魔 | 原兼容检查和 getLevelCost；实际玩家每十 tick 扣一经验等级，保留书转附魔书和已有附魔升一级限幅 |
| 召唤 | 真实 EntityType、variant/tame/no_variant、finalizeSpawn、IOwned 归属与原生跨已加载实体数量限制 |
| 转化 | 真实注视绑定目标、原标签及 Prisoner 特殊分支、范围、原 MobUtil.convertTo 的装备/归属语义 |
| 定位 | 实际原生半径 100 的结构定位，成功后生成真实地图 saved data、标记及名称；找不到不伪造地图 |
| 传送 | 实际同维度 Waystone 和真实操作者；未加载目的地保留已付款任务，不强载或重复收完工魂费 |

统一保留真实操作者、研究/Forbidden 资格、Apostle 首次警告、真实死亡献祭、
原 duration 秒、每二十游戏 tick 的魂费、原逐辅料时间与实际容器返还。
十二个辅料角色按原 greedy 一物品台座/一组材料匹配；槽可堆叠供连续备料，每角色每次只消费一件。
缺料、手动改料、未知定义及同 ID 改写不会沿用旧进度，已消费材料/魂/经验不退款。
真实死亡由本机 BlockTile 的 GameEventListener 监听 ENTITY_DIE；活体伪事件、被取消伤害都不算献祭。
世界范围采用实际 `Ritual.range()`；安全支持 0–32，超限明确拒绝，不暗中截断或做无边界扫描。

本机机械工作为 400 J/t，只支持 ENERGY，不加速世界秒、经验或原生供魂次数。
操作者离线、红石或电力暂停不由假玩家推进。实时资格失效时立即安全中止，
这是相对原坛结构检测宽限的保守收紧，不将宽限期作为免费资格。

### 一物品十五种实付结构 profile

`dark_ritual_structure_module` 是一个物品，使用独立 CUSTOM_DATA 保存 profile 和实际点亮位。
原包是十五类，包含子目录中二十份定位定义使用的 divination；不是先前仅统计顶层文件得到的十四类。
装配模式从十二个真实材料槽全量预检，二十工作 tick、100 J/t 后一次提交，产出可复用模块。
各 profile 采用能生存取得、满足原谓词完整数量的标准材料；不靠无法取得的盆栽物品或假火焰方块付费。
完整成本见 `DarkRitualStructureModules.Profile.costs()` 及本机 JEI。
Sabbath 的 8 哭泣黑曜石 + 16 黑曜石为保守完整标准材料价，不将同一单位重复抵两类装配成本。
Storm 模块还支付原 Sky 结构替代项所需的白石、玉石和金砖，保留原环境 OR 结构的关系。

静态结构不是天气、介质或研究凭证：

- 下界、末地、死灵夜晚/天光维度和风暴天空/雷暴硬门槛仍查真实世界。
- 原 geoturgy/frost/sky/deep/overgrown 的环境 **或** 足量结构选择保留；完整 profile 已支付结构路线，不另加原本没有的硬生物群系条件。
- Forge/Deep 的 1 B 内槽是持续环境条件，不是 `RitualRecipe` 的配方流体输入，也不逐次扣液。
  水与熔岩使用两个独立的 1 B 储备，可同时保留；根据实际仪式类型自动检查对应液体，不再排空换液。
  原有共用注液容器口、流体输入端口自动分流。直连 AE 可从网络补足两类环境液，受补给总开关与独立“流体”分项控制，不把环境储备当作产物回网。
  新机器的流体分项默认开启；旧存档若已有明确的输入掩码，不擅自开启新功能，需在机器设置的 AE 页面开启一次“流体”。
  固定原包的 `RitualRequirements.getStructures("forge", ...)` 要求熔岩炼药锅；Forge 模块只支付空炼药锅、两座熔炉和铁砧，槽内保留 1 B 熔岩补足液体状态。
  原 `deepRitual` 是「含水 AND〔海平面以下的深海 OR 足量结构〕」；Deep 模块已支付结构路线，但外层含水条件仍须由槽内 1 B 水满足。
  两种模块装配都不收取水或熔岩，环境槽没有重复收费。原生配方中的水桶、熔岩桶等仍是实物 `Ingredient`，应放材料槽，不能用环境液替代；消耗后按实际容器余物返还。
- Magic 保留真实可放讲台的书；静态模块只支付书架、讲台和附魔台。
- Sabbath 支付四魂火灯位的基材；Divination 支付十六蜡烛，分四个四烛灯位。
  原 `BlockFinder.getNearbyLitCandles` 累加 CANDLES 数，不是只数方块。
  每次点亮一位，对真实火石钢单独 hurtAndBreak(1)，保留 Unbreaking；最后一耐久不能一次点满。
  完成时清除该组点亮 bits，后续重新逐位点火；正常存档、模块取出和拆装保留已付点亮位。
  这是明确的内部灯组适配，不宣称产生十六个世界烛火事件，也不破坏附近其他玩家的火堆/蜡烛。

### 回调与持久化边界

安全制造可在工作设置中显式开启自动模式并绑定操作者。原 21 号工作模块槽和所有旧原生物品槽保持位置，
追加 26—39 号逻辑槽作为 14 格保留库；按原生首匹配配方选同类型已付费模块，使用完整物品状态日志交换主槽与库位。
不会根据现有模块跳过原生首赢家。新物理日志为 31 项，旧 17 项活动/结算日志可恢复；旧 24 项原生物品附件恢复前缀后清空新库位。

自动启动仅适用于精确原生 CRAFT，非空物品结果、无献祭及实体/定位字段，并排除 Necroturgy、Storm 的世界效果。
仍验证绑定的真实在线同维度操作者、权限、研究与全部费用；仅显式授权的安全自动作业允许操作者离开菜单交互距离。
手动世界作业不放宽原距离限制。Sabbath/Divination 仍需完整付费灯位，完工只清所用模块的灯位，不自动免费重燃。

自动模式默认关闭。关闭自动模式只阻止后续启动，“取消”同时取消作业和自动模式，避免下一刻重新启动。
输出回网、普通物流与保留物品边界不变，模块库不是生产输出，也不新增 ME 样板资格。

物理扣费以十七角色 journal 保存，已付款物品队列在抽取前先预留；
中途保存、输出堵塞和实际掉落重放不再重新消费同一批材料。
完成的真实世界回调有独立 in-flight 防重放标记。若在不透明外部世界回调中产生异常或跨存档不一致，
机器保守停机，不自动重复召唤、转化、传送或玩家账本请求。
这不承诺异常进程退出时机器、玩家、实体和地图 saved data 的跨存档原子提交。
定位使用服务端原生有界查询，不设持久区块票；原生查询本身的地图/结构元数据 IO 不冒充为零 IO。

## 物流、界面与运行验收

三台均声明完整实物输出角色，沿用共用唯一 AE 节点和分项物流；
聚晶、魂源、模块、书、火石钢与电池不是产物。专用样板与 JEI 投料转移默认关闭。
GUI 沿用共享标题/主题、真实箭头和边框留白；所有启停、结构装配、点灯和目标绑定进入统一工作设置，按钮高 14px。

本轮新增 GameTest 源码为 `GoetyNecroticFabricationGameTests`、`GoetyPulverizationGameTests`、
`GoetyDarkRitualGameTests`，共用仅测试用真实玩家/存档 fixture。
覆盖实际加载目录、原火炉/瓦解/祭坛对照、真实价格/世界 tick、断供/最后一魂、
十五结构完整数量、真实介质/书/逐位点火、六类结果、实际死亡、权限拒绝、
同 ID 改写、物理回调保存/宿主替换和真实条件 loot 拆装。
实际定位用例按该测试世界的原生结构可用性检查结果；不把“找不到”分支冒称二十种结构的全部成功覆盖。
原包的 348 份静态仪式定义不等于任意装载组合的全部 live 配方，也不等于逐定义、逐环境、
逐世界参与者的所有成功与失败场景均已执行。六类执行路径、十五个实付结构 profile、真实操作者、
研究/维度/天气/介质及实体资格的边界仍以本文上述规则为准，不因测试通过而省略收费或改成假参与者。

中央语言增量片段：`config/remaining-goety-lang.{zh_cn,en_us}.json`；
机器标题、模块/十五 profile、工作设置与全部状态须合入主语言文件后才交付。

### 已完成的验收记录（1.0.7.6）

| 范围 | 已完成结果 | 证据 |
| --- | --- | --- |
| 三模组联合 GameTest，含本轮 Goety 三机及既有回归 | 214 / 214 必需测试通过 | `build/remaining-1.0.7.6-final-build-r1.log` 的 GameTest 完成记录 |
| Goety 单装矩阵 | 89 / 89 必需测试通过 | `build/remaining-goety-matrix-r1.log` |
| AE / 流明独立自动化套件 | 31 / 31 必需测试通过；仅证明该套件覆盖的物流与资源契约，不作为 Goety 六类世界行为的全矩阵 | `build/remaining-ae-r4.log` |
| 中文实际客户端 UI（加载 JEI） | 默认资源、35 台机器、GUI scale 2 / 3，共 70 个界面场景通过，含真实模块翻页、非模态设置及配方箭头点击 | `build/remaining-ui-zh-r3.log`、`build/remaining-ui-zh/extended-compat-ui.json` |
| 英文实际客户端 UI（未加载 JEI） | 默认资源、35 台机器、GUI scale 2 / 3，共 70 个界面场景通过，同时检查无配方查看器时的入口行为 | `build/remaining-ui-en-no-jei-r1.log`、`build/remaining-ui-en-no-jei/extended-compat-ui.json` |
| 原生客户端加载与模型资源验收 | 实际加载 57 个模组、注册 35 台兼容机器；280 个方块状态、35 个物品模型及 57 张引用纹理通过，实际渲染 35 个机器物品 | `build/remaining-model-client-r1.log`、`build/remaining-model-client/development-startup.json` |

以上记录区分独立套件的实际范围，不将模型加载/物品渲染等同于真实世界生产测试，
也不将联合或单装的测试总数冒称 Goety 新三机的独立用例数。
中文、英文 UI 报告的选中资源均只有 `vanilla` 与 `mod_resources`，不依赖外置材质包掩盖界面问题。

最终 `check assemble validatePackagedIntegrations` 已在 `build/remaining-1.0.7.6-final-build-r2.log` 通过，54 项任务成功。
`r1` 中的 214 项 GameTest 已通过，但该次后续 `testMachineSidebar` 失败，因此不能据此将整体构建记为通过；
最终 JAR 范围/GUI 审计通过，交付哈希见 [开发记录](RELEASE_NOTES_1.0.7.6.md)，仍为未发布开发包。
