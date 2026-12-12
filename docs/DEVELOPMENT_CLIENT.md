# 全模组开发客户端

IDEA 选择 `All Mods Development Client`，或直接运行 `gradlew.bat runClient`。
普通开发入口默认加载完整兼容环境，旧 `Ars Compatibility Client` 也指向同一入口，不再需要每次拼启动开关。
如果仍使用旧的 Java 类型 `Client` 配置，请刷新 Gradle 项目一次，以更新它的运行模块；共享的 Gradle 入口可直接使用。

默认使用现有 `run/` 开发目录，不自动进入或改写存档。加载 46 个固定依赖 JAR：
包括神秘学、Ars、自然灵气、禁忌、新增的 Malum/Goety/Astral Sorcery，
以及 Mek 附属、AE2、Ars Energistique、ExtendedAE、AppFlux、PackagedFAA、Jade、JEI、
现有容器/生物产物兼容及它们的前置库。实际清单由 `build/development-client-runtime.json` 记录。

`run/mods/` 内的依赖原文件直接复用；`libs/` 只选定兼容版本，不把历史版本全部加入。
运行组合使用 Extras 1.4.1 + MoreMachine 1.4.0；ExtendedAE 2.2.35 对应项目现有 AE2 19.2.17。
缺少本地依赖或出现重复 Mod ID 时，启动前检查会报具体文件，不静默漏加载。

## 隔离

`mekanism_magic.full_dev_runtime=true` 仅选择 Client 专用的 `fullDevelopmentClient` 运行源集。
模组必须进入这个真实运行类路径，不能放到仅供普通库使用的 `additionalRuntimeClasspath`。
它不改变 `main`、缺失模组 GameTest、其他专项验收的运行类路径，也不改变最低编译基线或发布 JAR。

需要旧的专项组合时，使用 `-Pmekanism_magic.full_dev_runtime=false` 并指定各运行依赖开关；
要得到纯净缺失环境，还应选独立游戏目录，因为 `run/mods/` 内现有模组仍会被正常扫描。
现有 `Nature Compatibility Client` 已显式关闭全量配置，原有专项参数和世界目录保留。

客户端最大堆默认 6G，可用 `-Pmekanism_magic.development_heap=8G` 单次调整。
游戏运行时不要同时重建同一套共享类输出，先退出再编译，以免删除尚未加载的类。

## 验证

- `verifyDevelopmentClientRuntime prepareClientRun`：检查所有依赖并准备普通开发入口。
- `runDevelopmentClientSmokeClient`：使用相同全量依赖在独立目录后台启动，真正到达主菜单后检查模组版本和十三台兼容机器注册，不打开世界，随后自动退出。

额外检查内置模型时，先由已校验的原生导出生成测试清单，再运行同一全量客户端：

```powershell
node tools/write_installed_model_manifest.mjs --write
.\gradlew.bat runDevelopmentClientSmokeClient "-Pmekanism_magic.development_model_acceptance=true" "-Pmekanism_magic.development_smoke_directory=build/extended-installed-model-client" --offline --no-parallel
```

该选项逐项检查 104 个实际 baked 方块状态、13 个物品模型、贴图与源导出哈希，并用原生
`GuiGraphics.renderItem` 截图。它只在真实主菜单到达后运行，不打开存档、不启用外部文件资源包。

后台验收代码只属于单独测试源集，不进入普通开发客户端或模组 JAR。
最初引入全量开发启动环境时未改 `mod_version` 或已有 JAR；后来新增机器的版本和构建另按各轮开发记录登记。
