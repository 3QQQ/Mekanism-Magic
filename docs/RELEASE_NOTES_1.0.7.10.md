# 1.0.7.10 — Offline internal processing (unpublished)

## English

Based on 1.0.7.9. This is an unpublished development build. Historical JARs remain unchanged.

- Internal Unchained Transmutation, Tree Beacon processing, Focal Transmutation/Combination, all four altar tiers, mechanical chiseling and ordinary cauldron production no longer require an online or same-dimension owner. Real inputs, resources, tools, timing, night/sky conditions and backpressure remain.
- Internal Pulverization uses the native configured default soul cost, cast duration and cooldown, not a player's equipment or attributes. The pinned defaults are 16 souls, a one-tick minimum working step and a 20-tick cooldown. Chiseling uses the actual retained tool's Fortune and native durability/Unbreaking, without a player's creative immunity.
- Automatic cauldron serving uses real containers and exactly one water level per portion. It neither borrows player bonuses nor increases personal bottling skills. Manual serving retains the actual player's native rules; free-form brewing still needs explicit completion.
- Real stored-soul totems support offline production. `SOUL_TRANSFER` links still need their genuine source account online in the same dimension. No fake/offline player is created, and offline player files are not modified.
- Altar research, lumen discoveries and item-attunement rewards keep their original recipient and wait independently for that real player. Manufacturing, paid outputs and machine upgrades do not wait. Notifications are coalesced to prevent unbounded offline queues; material and durability accounting remains exact.
- Menu permissions/range, external-world operations and native personal-account/qualification effects remain protected. Unattended processing requires a running, ticking server and loaded machine chunks; no force-loading or processing after closing/pausing singleplayer is added.

Verification: 323 combined business tests, 41 full-AE tests and 112 original-machine network tests passed, along with the complete build and a real full-mod client regression holding all 35 machines and checking four altar cases. These are suite totals, not exhaustive verification of all data packs or third-party callbacks.

## 中文

基线为 1.0.7.9。本轮实际修改纯制造运行条件、机械参数、延迟奖励及结算回调守卫，开发号只递增一次到 1.0.7.10，不发布、不覆盖旧包。

### 真正独立的机内生产

释缚嬗变仪、树木信标采集器、降星转化/合成仪、四阶祭坛、星辉凿刻工坊和女巫普通制造不再把主人在线、同维度、存活或人物装备作为加工条件。
原有库存、配方、魔法资源、天象、计时、电力、工具磨损、输出堵塞、红石与存档结算仍生效。
部分其他纯物品设备原本已无主人门槛，不重复改其实现。祭坛/树木初次配置仍须启用；祭坛保留真实初次 START 的历史 UUID，原生事件不使用虚构离线玩家。

瓦解内部读取原 `defaultSoulCost/defaultCastDuration/defaultSpellCooldown`，不继承玩家装备、施法属性或位置折扣。
锁定样本默认 16 魂、最低 1 工作 tick、20 tick 冷却；默认冷却原本就是 tick，不再乘二十。
三类凿刻统一使用机内真实凿子的附魔和原生耐久/Unbreaking；水晶原世界实体仍使用玩家装备，这是明确的机械适配差别。
旧玩家参数下的未付凿刻/瓦解部分进度重置，已付 journal 与产物不重抽、不重新付款。

### 灵魂与精酿

离线供魂使用机器内真实储魂图腾。`SOUL_TRANSFER` 是原生玩家账本连接，不是有独立余额的物品，仍要求其源主人在线、同维度和启用；不会缓存其余额、造玩家或读写离线玩家档案来绕过。
女巫完整普通配方自动搅拌、加工及取用不需要主人；自动每份扣真实取用物和一格水位，无人物帽子/药效/黑猫/瓶装技能的免费份数，也不刷人物技能。
手动取用保留真人加成。自由投料药酿仍需显式结束，真实死亡献祭、Taglock/Waystone 目标条件及人物效果不伪造。

### 奖励与回调

研究奖励按原 UUID 合并最高阶段，流明发现按原人和类型保存，物品共鸣按原人和星座保留最近一次实际结果。
原本人真实上线且有安全权限后可跨维度领奖；产物、机器自升级和下一批不等待，不把奖送给后来开菜单的人。
工具破损/耐久等可选个人通知每原人合并最近一份，不回放长期离线时的海量通知；实际物料、产物与工具费用不合并。
同实例回调重载会立即终止旧 tick，不继续抽新快照的电力、发产物或启动新批。

### 保留的边界

菜单距离、安全权限以及操作外部方块的真实玩家要求不放宽。
魂缚、资格接触、献祭、原生玩家账户和仍有玩家研究/资格门槛的仪式，不以虚构机器人物替代真人；本轮不取消黑暗仪式的原生资格门槛。
服务器必须继续运行并 tick，机器区块必须保持加载。未添加强制加载；单机暂停、退出或服务器停止时不能生产。
本轮未改模型、材质、布局、机器名称、注册 ID、物流角色或 ME 样板支持范围，原有兼容模组实现保持边界。

### 验证记录

- 三模组业务：323 项必需测试通过，包含离线/真实跨维度/无主人、机械附魔与耗费、奖励归属/合并、旧结算、回调重载及世界模式拒绝路径。
- 全模组实际 AE：41 项通过；真实两份蜜脾自动完成三份锅制作、实际取用/返桶和磁盘出货，原保留库存与网络开关仍保护。
- 旧机器网络：112 项通过。
- 完整 `check assemble validatePackagedIntegrations` 与全模组真实客户端持机验收均通过，共 61 项构建任务；含 87 台机器契约/标题、35 台机器主手、四阶祭坛及创造栏回归，不打开玩家存档。
- 包内容及源码范围核验通过：仅 13 个既有运行时文件和两份语言文件修改；1,102 个旧类逐字节不变，全部 1,129 个目标类匹配当前编译输出。
- 1,161 张内置 GUI 风格贴图与源文件一致，全局资源覆盖与已发布 1.0.7 相同；本轮未改布局，不将 1.0.7.9 的界面测试冒称本轮新执行。

回执为 `build/offline-business-ae-r4.log` 和 `build/offline-old-network-r1.log`。
最终构建、持机客户端及包内容核验结果由本版本本地归档清单记录。不把单个套件计数冒称每类配方全矩阵，不承诺异常断电下玩家账本/机器/区块之间的共同原子提交。

使用方式见 [兼容机器指南](COMPAT_MACHINE_GUIDE.md)。

目标 JAR：`mekanism_magic-1.0.7.10-neoforge-1.21.1.jar`，5,030,287 字节。
SHA-256：`92edf820ff138b9826b7ed71a9c1696eb8dcc743e6e19a67b0d1c769f585e6f3`。
