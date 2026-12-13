# Mekanism Magic 2.0.0

## English

For Minecraft 1.21.1, NeoForge 21.1.228 or later, Mekanism 10.7.19 or later and Java 21.

### Upgrading an existing world

1. Back up your world and update the client and server together. Replace the previous Mekanism Magic JAR and keep the magic mods used by your world installed.
2. The 79 legacy machine types and the prototype Universal Magic Matrix keep their block and item IDs, inventories and normal drops. They continue to work in existing worlds. Their built-in crafting recipes and creative-tab entries have been retired.
3. Build new lines with the five shared machines. Check the inputs and returned items in JEI before moving a processing pattern to a different machine.

When a Malum repair recipe fails to load, the shared machines can use a built-in fallback for supported materials. The original recipe error may still appear in the log.

### Shared machines and factories

- The Magic Converter, Magic Assembler, Magic Ritual Machine, Universal Collector and Universal Resource Machine cover processes from Occultism, Ars Nouveau, Nature's Aura, Forbidden & Arcanus, Malum, Goety and Astral Sorcery. Each integration follows the installed mods.
- The Universal Resource Machine produces Common Magic and exchanges it for supported native resources. Supply the processing machines with FE and Common Magic. Reusable tools and catalysts stay in their own slots.
- Confirm the product when several recipes use the same materials. For continuous production, lock a recipe from the picker or transfer it from JEI to an empty machine. The lock filters incoming items and fluids.
- The converter has six input slots for larger Malum repairs. Converter and assembler factories each have four standard tiers and four additional tiers with Mekanism Extras. Upgrading a stocked machine preserves its ingredients and products exactly once.

### AE2 automation

- For component-sensitive recipes, view uses of the actual item in JEI (default **U**) and click **+** from an AE2 Pattern Encoding Terminal. Check the resulting inputs, outputs and returned containers before encoding. A reusable bath such as lava must already be in the machine. It stays there between orders.
- Supported examples include equipment repairs, enchanted apparatus ingredients, flower-specific suspicious stew and wands with an installed focus.
- For augmented Malum Spirit Focusing and Astral Sorcery Stardew binding, lock the recipe on a machine in the same dimension and ME network. Install the required media before transferring from JEI. For Stardew, view uses of the actual potion. The media stay in the machine. Conflicting results and uncertain yields leave your terminal filters unchanged.
- The AE2-powered Mohist Core accepts processing patterns, supports automatic construction and can generate Common Magic. Each Mohist Pattern Vault holds 90 patterns, with up to four vaults per core.

## 中文

适用于 Minecraft 1.21.1、NeoForge 21.1.228 及以上、Mekanism 10.7.19 及以上和 Java 21。

### 旧存档升级

1. 先备份世界，再同步更新客户端和服务端。用新版替换旧版 Mekanism Magic，保留存档中使用的魔法模组。
2. 已放置的旧机可以继续运行。79 种旧设备和原型通用魔法矩阵保留方块和物品 ID、库存及正常拆机掉落，内置制作配方与创造栏入口已关闭。
3. 新产线使用五台通用机器。把加工样板移到新机器前，在 JEI 核对投料和返还物。

部分 Malum 修复配方加载失败时，通用机器会为支持的材料使用内置备用配方。日志中仍可能出现原配方的报错。

### 通用机器与工厂

- 铜轮转化仪、榫卯合成台、八方仪式台、循迹采集仪、聚灵换能塔按工序承接七个模组的加工，涵盖神秘学、新生魔艺、自然灵气、禁忌与奥秘、Malum、Goety 和星辉魔法。相应内容按实际安装的模组启用。
- 聚灵换能塔生产通用魔力，并提供与原模组资源的兑换。加工机器使用 FE 与通用魔力，工具和触媒可留在独立媒介槽复用。
- 多条配方共用材料时，点击预览选择本次产物。连续生产可以在预览中锁定配方，也可以从 JEI 向空机传入配方。锁定后，机器会过滤输入的物品和流体。
- 铜轮转化仪有六个输入格，可容纳材料较多的 Malum 修复配方。转化和合成各有四阶基础工厂，安装 Mekanism Extras 后各增加四阶。修复了带库存升级工厂时可能重复恢复原料和产物的问题。

### AE2 自动化

- 在 AE2 样板编码终端里，对实际物品查看 JEI 用途（默认按 **U**），再点 **+**。核对原料、成品和返还容器后编码。熔岩等可复用工作液需要提前注入，连续下单时会留在机内。
- 支持装备修复、附魔装置加工、由花朵决定效果的谜之炖菜，以及携带法术核心的法杖加工。
- Malum 强化精魂聚焦和星辉魔法的星之酿流明绑定，可以在同一维度、同一 ME 网络的机器上先锁定配方并装好媒介，再从 JEI 转入样板。星之酿需从实际药水查看用途。媒介留在机器里，产物冲突或产量不确定时保留终端原有内容。
- 墨家机关中枢通过 AE2 接收加工样板订单，支持自动搭建和通用魔力生产。每个机关样板匣有 90 格，每座中枢最多安装四个。
