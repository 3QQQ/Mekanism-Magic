# 星能浸润槽实施记录

记录日期：2026-10-22。设备 ID 为 `mekanism_magic:starlight_immersion_vat`，
中英文方块、容器及 JEI 标题分别统一为“星能浸润槽” / `Starlight Immersion Vat`。
这是本附属的设备名。固定机制样本为 `AstralSorcery-2.0.2.51.jar`；
其文件身份与原生流程见 [原生机制审计](EXTENDED_COMPATIBILITY_NEXT_AUDIT.md)。

## 已接入的原生规则

本轮实际加载并分类全部 15 条 `astralsorcery:liquid_starlight` 配方，覆盖八类已审计 modifier：
木材/drop、GrowSize、MergeCrystal、八种 EngraveLumen，以及 BindLumen、FillLumen、
FormCrystalCluster、FormGemCrystalCluster。只接受精确原生数据类及一个受支持 modifier；
未知子类、未知组合或重叠的未知配方不会被跳过后偷偷改选另一配方。

五个实物输入槽按原生“辅料组数再 ID”选方，一个来源槽不能重复分配给两组辅料，
也不能忽略额外来源。真实晶体的类型、属性、装备修正及流明组件保留，
Grow/Engrave 的失败与容量满分支、Merge 的逐 tier 损失均只结算一次，空结果也可成为已结算状态。
Bind/Fill 使用服务端原生绑定映射、StoredLumen 容量和 Identifier；
`.51` 的 prismatic-potion 绑定原生无物品变化分支原样保留，外层耗液仍独立结算。

保留可取消的 `RecipeEvent.LiquidStarlight.Start`、提交后的 End，
以及真实 `CrystalPropertyEvent.Change/Merge`；取消和输入被回调替换时不能继续给替换物付费加工。
原生时长采用旧计数器比较，`duration=6` 且随机附加为零时需 7 次推进；
随机时长、动态结果、物品/液体扣费及待产物均持久化，输出堵塞不重抽。

## 明确的机内化设计

内部液槽为 16,000 mB，所有浸润都需至少 1,000 mB 星能液作为工作环境；
仅 `consumes_liquid=true` 的配方每次提交扣 1,000 mB，不耗液配方保留液体。
“一源液等效 1,000 mB”是本附属的保守设计，不是原生配方 API 的毫桶字段。
基础电耗为 200 J/t。机器保存停机进度和独立随机状态，不冒称世界物品离开液体后
超过四 tick 重置的原生实体环境；运行时不构造假实体、假原生方块实体或隐藏液体方块。

两类晶簇保留内部生长状态，形成后不会立即吐出成品。普通晶簇保留四阶段、
实际天空/昼夜、下方真实星辉矿加速及可能退化为铁矿、真实星能传输的生长作用；
宝石晶簇保留两阶段及昼/夜/天空终态和原生动态修正。
成熟后立即采收是本机的明确适配：普通晶簇产出实际属性水晶及两份星尘，
宝石晶簇产出相应终态宝石。机器不要求玩家再挖一块世界晶簇。

星能接收注册真实 `ForwardingStarlightReceiverNode`，拆机清理原生网络节点并通知网络，
没有另建匿名星能余额。输入/配方/标签/绑定定义变化会重新核对持久签名；
已提交扣费队列、已付款输出及生长状态随机器物品保存。

## 物流与已验证范围

支持普通物品/流体物流和共享 AE 节点的实物输出；产品及液体容器返还可回网，
未付款材料、容器输入和电池不作为产物导出。配方样板自动化明确关闭。

| 环境 | 回执 | 结果 |
| --- | --- | --- |
| 三模组一起加载 | `build/extended-batch2-all-three-r2.log` | 134/134 |
| Astral 独立矩阵 | `build/extended-batch2-astral-matrix.log` | 42/42 |
| 独立真实 AE 套件 | `build/extended-batch2-ae.log` | 14/14 |
| 三模组均缺席 | `build/extended-batch2-absent-matrix.log` | 1/1 |

这些是对应套件总数。浸润专项实际覆盖全部 15 条分类、来源分组、旧计时边界、
Start 取消/重入、属性修改/合并事件、真实失败成本、绑定/填充容量及 UUID、
prismatic-potion 无产物、晶簇形成与成熟、真实 forwarding 节点及拆机清理、
错误液体 NBT、同 ID 重载、真实掉落/重放和已付款队列。原生对照测试使用真正的自定义晶体实体，
并等待原生异步掉落注册完成；这些测试对象不属于运行时的机内实现。
AE 专项覆盖实际木材产物和桶返还，不代表已接入配方样板或已遍历每种整合包环境。

上述回执生成时源码版本为 `1.0.7.4`；本轮实现不归入该号既有历史 JAR。
本轮开发号为 `1.0.7.5`；中文有 JEI/英文无 JEI 默认界面及全量模型客户端均已通过。
最终 JAR 与完整回归统一见 [本轮交付记录](RELEASE_NOTES_1.0.7.5.md)，不构成正式发布。

主要实现入口：`StarlightImmersionVatBlockEntity`、`AstralImmersionRecipeBridge`、
`AstralImmersionExecution`、`AstralImmersionStarlightReceiver`。
