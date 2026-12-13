# Mekanism Magic

Mekanism Magic 将不同魔法模组的加工流程接入 Mekanism 的供电、升级和物流接口。2.0.0 按工序统一操作，支持 JEI、Jade 和 AE2。

[2.0.0 更新说明](docs/RELEASE_NOTES_2.0.0_CF.md) · [旧档迁移](docs/UNIVERSAL_MACHINE_MIGRATION.md)

## 双版本支持

**NeoForge 1.21.1 的 2.0.0 版**按工序整合魔法模组。安装对应模组后，配方会出现在铜轮转化仪、榫卯合成台、八方仪式台、聚灵换能塔或循迹采集仪中。转化和合成各有四阶基础工厂，安装 Mekanism Extras 后各扩展到八阶。

- 手动投料遇到多种产物时，从配方图标确认本次加工。连续生产可锁定配方，也可在空机上从 JEI 锁定。铜轮转化仪提供六个输入格，支持 Malum 修复材料分批进料。
- 在 AE2 样板编码终端，对需要修复或加工的实物查看 JEI 用途（默认按 `U`），再点 `+`。终端会按实际组件填入样板，确认成品和返还物后编码。配方中的可复用工作液应先注入机器。
- 媒介影响成品时，先在同维度、同一 ME 网络的机器上锁定配方并放好媒介。Malum 精魂聚焦可用加速衬层搭配对应触媒，从 JEI 直接转入。星辉魔法的流明绑定需要对实际的星之酿按 `U`。机器中的媒介不用写入样板。若多台机器给出不同成品，先统一其媒介或解除多余的锁定。
- 聚灵换能塔生产通用魔力并提供资源兑换。安装 AE2 后可搭建墨家机关中枢，用机关样板匣提供加工样板。每匣 90 格，最多四匣。
- 79 台旧设备和原型「通用魔法矩阵」均已关闭内置合成和创造栏入口。旧档中的机器仍可运行，新建巨构使用墨家机关中枢。各机器的承接工序和例外见[迁移台账](docs/UNIVERSAL_MACHINE_MIGRATION.md)。

| Minecraft | Mod Loader | 分支 | 核心依赖 |
| --- | --- | --- | --- |
| 1.21.1 | NeoForge | `codex/release-2.0.0` | NeoForge 21.1.228+、Mekanism 10.7.19+ |
| 1.20.1 | Forge | `codex/1.20.1` | Forge 47.4.x、Mekanism 10.4.16.80、Occultism 1.158.0 |

两个版本共用相同的功能目标，但注册、配方、NBT、GUI 和 Mekanism API 分别使用对应加载器与游戏版本的实现，不能混用构建产物或依赖 JAR。

当前构建版本以 `gradle.properties` 中的 `mod_version` 为准。详见[版本规则](docs/VERSIONING.md)和 [2.0 检查与后续任务](docs/2.0_REVIEW_AND_PLAN.md)。

<details>
<summary>1.x 旧档机器与历史开发记录</summary>

- Malum、Goety、Astral Sorcery 三十五台独立单方块机器已接入开发线，包括世界/玩家仪式、四阶祭坛、流明、培育、共鸣、凿刻与树木设备，按已安装模组自动启用；
  完整实现范围、固定版本及验收状态见 [三模组接入记录](docs/EXTENDED_COMPATIBILITY.md)。
  流明支持魔力磁盘、直接 AE 和魔力管道；长期规划中的工厂、Extras 和专用样板仍分阶段验证，不宣称全部原模组场景已经覆盖。

- 魔灵处理器：按原版魔灵职业处理灵火、粉碎、结晶、熔炼和交易配方；JEI 按职业分页，同职业四个等级集中显示，普通机和各级工厂配方按钮同步接入。
- 魔灵工厂：基础、高级、精英、终极工厂；安装 Mekanism Extras 时支持绝对、至尊、宇宙、无限工厂。
- 仪式引擎：16 个无序材料槽，完整映射 Occultism 158 条仪式，并保留激活、献祭、
  动态物品组件、实体复活和随机召唤语义。
- 微缩五芒星：可用 4 张纸和 1 个紫水晶碎片制作空白微缩仪式，右键完整法阵的中心祭祀碗
  或结构方块将其收起；嵌套法阵优先收取完整的最高级结构，保留实际材质与蜡烛数量。
  微缩仪式制作机仍可按原配方制作；成品右键顶面展开，再用原物品潜行右键回收。
  未发布开发版 `1.0.6.5` 的 `check`、47 项机器资源契约与联合 GameTest 82/82 通过，
  包含全部 18 种原生法阵的捕获、展开与回收；详见 [开发版说明](docs/RELEASE_NOTES_1.0.6.5.md)。
- 终极微缩仪式：使用四个最高等级 Marid 五芒星制作，可作为通用仪式选择器。
- 维度矿工处理机：单个不消耗矿工输入，三行九槽输出，支持附魔和自动输出。
- 安装 Mekanism Extras 时，维度矿机支持最高 256 倍并行的堆叠升级。
- Ars 机器提供“创造魔力升级”，使用 Mekanism Extras 时可放入原版升级界面。
- Ars 机器在 FE 不足时可依靠足量 Source 缓慢工作，供电恢复后自动恢复正常速度。
- Ars 机器在 Mek 原有侧面配置窗口中提供“魔源”页签，可分别设置六个方向的 Source 输入/输出。
- 本模组机器打开侧面配置时优先显示“物品”页；不支持物品配置时保留原默认页，不影响手动切换。
- 自然灵气机器与八级祭坛工厂在同一侧面配置入口提供“灵气”页签，主界面灵气槽与魔源槽统一为 Mek 原生窄条。开发版 `1.0.6.7` 同步收紧主界面、背包及状态提示布局，详见 [开发版说明](docs/RELEASE_NOTES_1.0.6.7.md)。
- 魔源转换机可消耗 FE 直接生成 Source，并输出到 Ars Source 网络。
- 催化剂标识制作机可将 3 个灌注材料合成为一个不消耗的催化剂标识；
  灌注处理机使用可展开标识库，并支持从 JEI 拖拽标识锁定配方。
- 安装 AE2 后，灌注处理机支持带 `recipe_id/catalyst_id` 虚拟上下文的 AE 自动化。
- 魔法灌注工厂包含 Mekanism 四级工厂；安装 Mekanism Extras 时扩展至
  绝对、至尊、宇宙、无限等级（最高 17 个并行进程）。
- 安装 AE2 后，维度矿机与德格米模拟器可直接连接 AE 线缆，
  无需 ME 工厂升级即可把全部物品输出写入网络；在线时按 20 tick 聚合相同
  物品后整批写入，并在 GUI 显示在线、离线或存储受阻状态。
- Mekanism 风格 GUI、能量槽、侧面配置、速度/能量升级和 JEI 配方分类。
- 开发版 `1.0.7.2` 内置 Mek、通用魔法与 AE 三种界面风格，统一齿轮设置入口；
  可自动跟随启用的 AE Terminal 1.8 资源包，详见 [界面风格与配置](docs/GUI_STYLES.md)。
- Ars Nouveau 收容罐、Occultism 灵魂容器、刷怪蛋和魔灵职业数据兼容。
- 献祭槽与德格米还支持神化附魔三种末影拴绳、工业先锋生物捕捉工具、Just Dire Things 生物捕捉器及 Ender IO 灵魂瓶。德格米只读不损耗，献祭按原容器规则返还空物品，详见 [1.0.6.11 开发说明](docs/RELEASE_NOTES_1.0.6.11.md)。
- 德格米可从坚守者获得回响碎片，从海龟、犰狳获得对应鳞甲；仅增加德格米固定产物，不改原版生物死亡掉落，详见 [产物策略](docs/DRYGMY_LOOT_POLICY.md)。
- 开发版 `1.0.6.13` 为德格米一次补齐鸡蛋、嗅探兽挖掘物、羊角、蘑菇与炖菜、蜂脾、
  龙息、蛙明灯和成对海龟/嗅探兽的蛋，并扩展 EarthMobs 与 Occultism 已核实的活体产物。
  物品直接产出，无需桶、瓶、碗或剪刀耗材槽；牛奶等真实流体仅按在线 AE 的实际接收量
  直入网络，未接 AE 或容量不足时没有桶瓶替代产物，也不增加流体槽或储罐。
  默认目录含 35 条定义、33 条启用，保留年龄、变种、剩余羊角及升级条件；详见
  [1.0.6.13 开发说明](docs/RELEASE_NOTES_1.0.6.13.md)与[活体产物审计](docs/DRYGMY_HARVEST_AUDIT.md)。
- Ars Nouveau 收容罐兼容；FE魔源增强器、灌注处理机、附魔装置处理机和
  德格米生态模拟器在完成全部适配验证前不在发布版中启用。

- 新增 1K–256K ME 魔力磁盘，共享容量存储魔源、各类型自然灵气及四种禁忌精华，支持 ME 驱动器、
  ME 箱子和元件工作台分区。通过魔法资源标识器配置 ME 接口，接入现有魔力管道；
  详见 [1.0.6.14 开发说明](docs/RELEASE_NOTES_1.0.6.14.md)。
- 机器直连 AE 即自动回网实际产出：四相精华凝聚器的四精华、魔源凝聚器的 Source、
  灵气发生器的 Aura 以及普通机器和工厂的成品，不需额外 ME 接口。
  物品进入物品存储，魔法资源进入魔力磁盘；满盘/断网保留产物，不抽走样本、催化剂或未满容器。
- 新增 FE 灵气转换器与燃料灵气发生器：前者消耗 FE，后者按原生产灵气素材规则
  处理花、苔石、投掷物、烟花、滞留药水等，不需 FE；沿用灵气槽、侧面配置、
  魔力管道和 ME 接口，详见 [1.0.6.15 开发说明](docs/RELEASE_NOTES_1.0.6.15.md)。
- `1.0.6.16` 通过后台 Blockbench MCP 统一自然灵气机器系列模型，覆盖七台独立机器
  与八档祭坛工厂，保留原版等级灯。见[系列建模记录](docs/MODEL_DESIGN_NATURE_V4_SERIES.md)。
- 开发构建提供基础、高级、精英、终极四级魔力管道；支持 Mekanism 合金
  原地升级，并按相邻输出端的管道等级限制 Ars Source 传输速率。
- Nature's Aura `41.9` 已接入 36 条自然祭坛配方、“灵气场接口”、单方块处理机、
  3/5/7/9 工位四级工厂；开发版 `1.0.6.2` 在同时安装 Nature's Aura 与 Mekanism Extras
  时新增绝对、至尊、宇宙、无限自然祭坛工厂，分别提供 11/13/15/17 工位，共享 Aura
  储槽与持久催化剂，并连接处理机至无限工厂的完整升级链。高阶工厂沿用 Nature
  单方块主体与 Extras 原版正面等级灯。本轮 `check`、47 个机器资源契约及联合服务端
  GameTest 55/55、关闭 Ars/Occultism 的独立 Nature + Extras/AE 测试 31/31 通过。
  升级槽沿用速度、能量与本附属创造魔力升级，不额外启用 Extras 堆叠或创造升级；
  最高 17 工位来自工厂等级。
- 本轮修复自然祭坛全链升级时能量升级导致的 FE 提前裁剪；普通与 Extras 升级器
  同时保留 ME 样板、优先级、恢复缓存和节点，真实 ME 全链升级用例已通过本轮复验。
  客户端两次在进入世界前因原生 GLFW 崩溃受阻，GUI、动画及帧率待用户实测。
- 现有八级魔力管道共用外壳并分别存储 Source/Aura/四种精华，接口负责环境 Aura 吸收/回注，机器按
  配方声明值原子扣除 Aura。专用 JEI 类别与签名化 AE/MekE 样板会保存但不消耗
  catalyst 上下文，并能在数据包重载后拒绝旧配方。
- 四相精华凝聚器用四个不消耗的原版样本并行产出四种精华，保留原版容器装填和
  可选 PackagedFAA 流体出口。管道按耀金、灵魂、血液、经验顺序送往锻炉，当前种
  抽空或目标存满后再切换；自动锻炉可直接接AE补充四精华，机内显示1—5级，
  原版升阶配方完成后自动提高本机等级，不需要实体核心或锻锤。
- 新增自然献祭处理机，自动处理全部 7 条 Offering 配方，保留花环、每批一个启动物、
  双倍产物和凋零玫瑰副产物；待输出物品在堵塞和重启时持久保存。
- 树木仪式处理机已实现 17 条配方：补齐真实黄金粉环、种植树苗并等待原版生长，
  完成时消耗树木与材料。动物生成处理机已实现 72 条配方，保留原版底座并限频生成真实
  实体，不输出替代刷怪蛋。上一轮 `1.0.6.1` 联合服务端 GameTest 48/48、独立 Nature
  测试 24/24、机器资源契约 43/43 通过；这些历史结果与 `1.0.6.2` 本轮记录分别保存，
  客户端视觉结果也不能由服务端结果代替。
- Offering、Tree Ritual、Animal Spawner 均不支持 ME 样板升级自动下单；管道和
  AE 导出总线仍可向真实物品槽供料，世界环境条件继续生效。

</details>

## 1.21.1 NeoForge

2.0.0 正式版对应标签 `v2.0.0-neoforge-1.21.1`。

推荐环境：

- Minecraft 1.21.1
- NeoForge 21.1.228 或更高
- Mekanism 10.7.19 或更高
- 可选的神秘学兼容需要 Occultism 1.222.0 或更高
- Java 21

### 从源码构建

使用 JDK 21，在新检出的项目根目录运行以下命令。首次构建需要联网。Gradle 会下载缺少的编译依赖，无需事先建立 `libs` 或 `run/mods`。

```powershell
.\gradlew.bat build
```

完整发布前检查使用下列命令。它会校验编译依赖的 SHA-256、运行测试并核对打包内容。建议使用独立检出目录，以免覆盖本地同名历史包。

```powershell
.\gradlew.bat build validatePackagedIntegrations "-Pmekanism_magic.require_full_integrations=true" --no-build-cache
```

构建产物位于 `build/libs`。详见 [2.0 构建与发布检查](docs/RELEASE_BUILD_2.0.md)，其中包含 Linux 命令、可选依赖来源和 CurseForge 校验步骤。

### IDEA 全模组开发

以 Gradle 项目打开根目录，准备开发客户端需要的本地模组后，先运行 `.\gradlew.bat verifyDevelopmentClientRuntime`。检查通过后，运行 `All Mods Development Client` 或 Gradle 的 `runClient`。仅编译、打包和运行普通自检时无需启动游戏。

项目还提供两个 IDEA 专用 Ars Nouveau 测试配置：

- `Ars Compatibility Client`：启动带 Ars Nouveau 运行时和开发机器内容的客户端；
- `Ars Compatibility Server`：启动同样开关的专用服务器。

这些配置会为 IDEA 启动加入 Ars Nouveau 运行时；Ars 机器内容现已默认进入普通
`build` 和发布包，以保证方块注册 ID 在重启及重新进入存档后保持稳定。

## 1.20.1 Forge

切换到 `codex/1.20.1` 分支。

推荐环境：

- Minecraft 1.20.1
- Forge 47.4.22
- Mekanism 10.4.16.80
- Occultism 1.158.0
- JEI 15.49.0.190
- Java 17

Forge 版本位于 `codex/1.20.1` 分支，可通过独立 worktree 或 checkout 使用：

```text
git switch codex/1.20.1
```

构建和启动：

```powershell
.\gradlew.bat idea build
.\gradlew.bat runClient
```

Forge 分支已验证 Mekanism Generators、Mekanism Extras 1.5.0、MoreMachine 1.2.1、Ars Nouveau 4.12.7、Occultism 和 JEI 的联合加载。

## 依赖与文档

第三方模组 JAR 不提交到仓库。NeoForge 1.21.1 的编译依赖可自动解析。开发客户端和专用模组组合测试另有本地运行依赖，具体文件名见 `gradle/development-client.gradle` 和对应测试脚本。Forge 1.20.1 请遵循该分支的说明。

兼容性记录：

- [Forge 1.20.1 移植状态](https://github.com/3QQQ/Mekanism-Magic/blob/codex/1.20.1/docs/FORGE_1201_PORT.md)
- [附属模组兼容性](docs/COMPATIBILITY.md)
- [Ars Nouveau 适配说明](docs/ARS_NOUVEAU_ADAPTATION.md)
- [Nature's Aura 适配说明与后续计划](docs/NATURES_AURA_ADAPTATION.md)
- [Forbidden & Arcanus 适配计划](docs/FORBIDDEN_ARCANUS_ADAPTATION.md)
- [Astral Sorcery、Goety 与 Malum 兼容规划](docs/ASTRAL_GOETY_MALUM_COMPATIBILITY_PLAN.md)

构建产物位于（`<mod_version>` 取自 `gradle.properties`）：

```text
build/libs/mekanism_magic-<mod_version>-neoforge-1.21.1.jar
```

请使用与 Minecraft/加载器版本匹配的分支和 JAR；不要将 NeoForge 1.21.1 构建产物放入 Forge 1.20.1。
