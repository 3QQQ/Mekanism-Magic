# Mekanism Magic 2.0 构建与发布检查

适用于 Minecraft 1.21.1 和 NeoForge。使用 JDK 21 和仓库中的 Gradle Wrapper。以下各步均可在独立检出目录里运行。只做编译和打包时不需要安装游戏、打开 IDEA 或准备玩家存档。

## 从干净检出开始

Windows PowerShell

```powershell
.\gradlew.bat build
```

Linux 或 macOS

```sh
sh ./gradlew build
```

首次联网构建会下载 Gradle、NeoForge、Minecraft 编译资源和外部依赖。网络中断时可用同一条命令重试，Gradle 会复用已经校验过的下载。已有完整缓存时可加 `--offline`。常规构建默认编译 AE2、Mek Energistics 和 Mekanism Extras 桥接代码。游戏仍按实际安装情况加载可选模组。

`gradle.properties` 的 `mod_version` 决定 JAR 文件名与内部版本。生成的文件位于 `build/libs/mekanism_magic-<mod_version>-neoforge-1.21.1.jar`。保留历史包时请在独立目录构建，避免旧包被同名构建结果覆盖。

## 编译依赖和客户端依赖

编译会优先使用下表中的本地文件，缺失时从固定的 Maven 坐标获取。下表列出此前只读取本地文件的五个依赖。公开下载的文件会核对 SHA-256，完整发布构建还会检查本地文件。坐标与哈希值在 `build.gradle` 的 `compileApi` 调用中。外部依赖不会被复制进本模组 JAR。

| 依赖及版本页 | 可选的本地文件 |
| --- | --- |
| [AE2 19.2.17](https://modrinth.com/project/XxWD5pD3/version/kfyIqgJ6) | `run/mods/appliedenergistics2-19.2.17.jar` |
| [Mekanism Extras 1.4.1](https://modrinth.com/project/HUZkxNTQ/version/fqPYikeY) | `libs/mekanism_extras-1.21.1-1.4.1.jar` |
| [Mek Energistics 3.0.6](https://www.curseforge.com/minecraft/mc-mods/mek-energistics/files/8698196) | `libs/mekenergistics-3.0.6.jar` |
| [Mekanism More Machine 1.3.3](https://modrinth.com/project/qDJXZJTz/version/3EMTKSFL) | `libs/mekmm-1.21.1-1.3.3.jar` |
| [Curios 9.5.1](https://modrinth.com/mod/curios/version/yohfFbgD) | `run/mods/curios-neoforge-9.5.1+1.21.1.jar` |

全模组开发客户端需要实际安装运行依赖。查看 `gradle/development-client.gradle` 的 `localDevelopmentFiles` 与 `fullDevelopmentRuntime`，运行 `verifyDevelopmentClientRuntime` 检查版本、缺失和重复。开发客户端使用 Extras 1.4.1 与 More Machine 1.4.0 组合，后者和编译基线不同。普通客户端启动配置是 `All Mods Development Client`。不要将开发模组、私有存档或整套 `run/` 提交到仓库。

## 发布前复核

在没有旧构建产物的检出目录里执行以下步骤。后两项使用 Python 3.11 或更高版本的标准库，在 Windows 可用 `py -3.11` 代替 `python3`。

```powershell
.\gradlew.bat build validatePackagedIntegrations "-Pmekanism_magic.require_full_integrations=true" --no-build-cache
python3 tools/verify_2x_release.py
python3 tools/test_verify_2x_release.py
```

完整构建关闭主代码增量编译，避免匿名类构造器参数名随旧编译缓存变化。归档忽略空目录、固定文件顺序和时间戳。比较两次独立构建时，请使用相同 JDK 和相同代码，分别计算 JAR 的 SHA-256。

`verify_2x_release.py` 默认检查当前版本的包和[双语说明](RELEASE_NOTES_2.0_CF_DRAFT.md)。它核对文件名、模组信息、可选兼容开关、接口清单、五台单机与工厂、中枢、旧档掉落和双语标题。79 台旧机及原型矩阵不得通过其他配方 ID 恢复获取。检查过程只读，测试中的错误包在内存里生成。

不传 `--tag` 时，开发版可以接受本地检查。只有在明确决定发布并使用正式版本重新构建后，才应传入与源码一致的正式标签。以下命令中的变量代表拟发布的真实附件、更新说明和标签。

```powershell
python3 tools/verify_2x_release.py --jar "$Jar" --notes "$Notes" --tag "$Tag"
```

- NeoForge 标签格式为 `v<正式号>-neoforge-1.21.1`。四段开发号只能用于开发验收。旧的 `2.0` 本地样包含有已退役的原型矩阵配方，不可用作本轮发布附件。
- 发布说明先放 `## English`，再放 `## 中文`。两个章节都要有实际内容。
- GitHub Release 仅附一个经过检查的游戏 JAR。CurseForge 工作流复核这个附件并读取完整 Release 正文。手动触发默认只验证。发布正式 GitHub Release 会触发 CurseForge 上传，因此本地预检、提交、打标签和公开发布分开处理。
- 真实游戏内回归范围见[项目验收记录](2.0_REVIEW_AND_PLAN.md)。普通 `build` 仅运行离线检查，开发客户端和 GameTest 另行验收。
