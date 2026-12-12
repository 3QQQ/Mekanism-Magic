# 1.0.7.9 — Unpublished development build

## English

Based on 1.0.7.8. This is a local development build, not a published release.

- New Unchained Transmuters, Pulverization Actuators, Focal Transmuters and Tree Beacon Harvesters default to internal processing. They consume real inventory inputs and keep paid results through normal saves and reloads. World processing remains an independent mode; existing machines and old block items retain their previous world mode.
- The internal nursery consumes real saplings, four for dark oak, using the selected native trunk and foliage configuration. Optional bone meal retains vanilla's success chance. No temporary world planting, sample-based free wood, bee nests or decoration duplication.
- Internal focal processing uses actual attributed crystals or valid incoming focused starlight as appropriate. Complex world predicates and states that cannot be represented exactly as ordinary block items require world mode. Internal combination no longer requires an extra external focal point.
- All four altar tiers retain continuous start authorization across ordinary non-chaining batches and input gaps. Stop prevents future starts without discarding paid work. Complete ordinary cauldron crafting auto-stirs and serves with its actual costs and containers; free-form brewing still requires an explicit completion decision.
- Authorized operators may leave the eight-block interaction radius while remaining online, alive, in the same dimension and permitted. Menu range is unchanged. Saved paid discoveries remain with their original player; opening another menu does not steal ownership.
- Added compact mode controls and real logistics slots, recentered native progress arrows, and strengthened journal, callback-reload and legacy-item migration guards. Existing ME pattern support, registry IDs, models and textures are unchanged. Player effects and real-target rituals are not converted into unattended fake-player loops.

Verification: 291 combined business GameTests, 41 full-AE GameTests, 112 original-machine network GameTests, 70 built-in-resource UI cases, and 35 actual held-machine cases plus four altar cases passed. These are suite totals, not exhaustive coverage of every data-pack recipe or third-party callback.

## 中文

基线为 1.0.7.8。本包是未发布开发版，不创建远程标签或上传发行文件。
本轮新增实际机内加工、连续运行、模式迁移和结算保护，属于同一轮实质运行时代码变更，开发编号只递增一次。

### 库存投入、机内加工

- 释缚嬗变仪：每批实付一个普通方块，保留腐枯泥土催化物，输出原生转化所放置的一个默认方块。
- 瓦解执行器：实付输入方块及实际魂费，保留施法时间与冷却，同时输出变后方块与原生副产；空气结果不虚构方块物品。
- 降星转化仪：以实际输入本身的原生零偏移方块谓词判断，不使用 JEI 展示图猜配方；加权结果付款时只抽一次。
- 树木信标采集器：消耗真实树苗培育，暗色橡树四株，骨粉可选。采用实际 configured feature 的原版树干/树叶算法，不临时占用世界工作位，也不凭样本免费生木。

树苗生长的 200 + 2×部件数工作 tick、骨粉成功后增加 40 生长 tick 是本附属机械设计，不冒称原生自然生长周期。
每秒最多实耗一份骨粉，使用原版 45% 成功概率；成熟后保留信标原采收、权重与消散规则。
专用土壤桥接只作用机内标记接口，真实世界仍执行原生土壤生长钩子。
不复制蜂巢、装饰、土壤或第三方世界效果。特殊树种、方块实体、额外组件与不可等价世界条件仍需世界模式。

降星合成仪的机内模式使用真实聚焦水晶，不额外要求旁置降星点；星座、夜空和材料费用仍有效。
聚焦转化可接收合法外来星能包，内置采星则要求真实水晶属性，不伪造原生降星节点。

### 连续运行与操作者

四阶祭坛和树木机点一次“开始工作”后持续等待后续投料，不因普通批次结束或暂时缺料自动关闭。
停止只阻止后续批次，已付培育与结算不会丢弃；原生 `may_chain` 独立保留，不让普通批次免费继承 chain 进度。
女巫精酿釜会自动搅拌完整普通制作配方并按实际 `take_with` 出货；自由追加材料的药酿仍需明确完成。

持续工作允许绑定主人离开八格，但仍须真实在线、同维度、存活且有权限；菜单交互距离不变。
付费研究通知按票据上的原玩家结算，不转给后来开菜单的访客。
真实献血、资格接触、献祭、召唤和传送不改成无确认的循环伤害或免费物品。

### 兼容与界面

机内/世界切换统一进入原有工作设置，按钮维持 14px。新机器默认机内；旧 NBT、旧原生库存附件及原始机器物品合并均保留世界模式。
新物流槽追加在原库存前缀之后，注册 ID、原有槽位、旧机器库存和已有 ME 样板不重排。
付费 journal 固定身份与加载代次，重入重载不继续操作新库存；物理扣款未完成不提前放出待结算产物。
新箭头按实际上下游槽居中并保留间隙，不扩写“主材/辅料/产物”常驻标签。
未修改此前 Ars Nouveau、自然灵气及禁忌机器的执行类，未改模型、材质或原有 ME 样板支持范围。

### 已完成验收

- 三模组业务联合：291 项必需测试通过，含原生树生成、真实成功/失败骨粉、机内输入、堵塞、旧物品、连续生产与回调重载。
- 全模组真实 AE：41 项必需测试通过；原有机器网络：112 项必需测试通过。
- 默认内置资源、中文界面：35 台机器、缩放 2/3，共 70 个真实 UI 场景通过；未加载外部材质包。
- 全模组真实客户端：35 台机器主手持有、四阶祭坛及创造栏检查通过；使用独立测试世界，不打开玩家存档。
- 完整 `check assemble validatePackagedIntegrations` 通过，55 项任务；含 87 台机器契约和标题测试。
- 源码与 JAR 范围核验通过：23 项既有源码/资源修改、7 个新运行时文件，2,811 项基线源码/资源不变；1,080 个旧类逐字节不变，全部 1,129 个类匹配当前编译输出。
- 1,161 张内置 GUI 风格贴图与源文件一致，未改已发布的全局资源覆盖。

对应回执：`build/unattended-business-ae-r4.log`、`build/unattended-old-network-r1.log`、
`build/unattended-ui-zh-r2.log`、`build/unattended-ui-zh/extended-compat-ui.json`、
`build/unattended-held-client-r1.log`、`build/development-held-machine-smoke/development-held-machine.json`。
最终构建、包内容审计及产物哈希由本版本归档清单记录；上述测试不是任意数据包/回调/跨存档异常断电的全覆盖承诺。

最终 JAR 为 `mekanism_magic-1.0.7.9-neoforge-1.21.1.jar`，5,026,626 字节，SHA-256：
`d61bc20ed8683eee25b6557b73cabb1fa97306981dc29804cac5d30e815f8632`。
历史 1.0.7.8 的 SHA-256 仍为 `bddf905a1765f4362a6c2a6cd1cc36e60289db4aa08be82bf7bb837227861e20`，未覆盖。

用法见 [兼容机器指南](COMPAT_MACHINE_GUIDE.md)。
