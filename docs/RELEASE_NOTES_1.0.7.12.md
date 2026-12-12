# 1.0.7.12 — version-tolerant integration checks

Unpublished development build based on 1.0.7.11. No official release or upload is performed.

## English

- Removed the exact-version startup locks for Forbidden & Arcanus / Valhelsia Core, Malum / Lodestone / Curios, Goety and Astral Sorcery. Compiler and regression-test baselines remain pinned; a different installed version label is no longer treated as proof of incompatibility.
- Added build-generated requirements for the actual external classes, methods and fields used by the addon. Runtime checks verify these symbols without initializing dependency classes, including inherited members, descriptors, access and static/final changes. Dedicated servers do not require client-only symbols.
- Missing dependencies, incompatible APIs or missing validation data still produce an actionable startup error before saved machine registrations or inventories can be silently omitted. Passing this binary-interface check does not promise compatibility with every future behavioral change upstream.
- Kept machine IDs, inventories, recipes, processing, AE logic, models and all GUI styles unchanged.
- Added isolated verification inputs for testing another Forbidden JAR without replacing the user's normal development mods or changing the compiler baseline.

## 中文

- 移除禁忌／Valhelsia Core、Malum／Lodestone／Curios、Goety、星辉的精确版本号启动锁。编译与回归测试仍使用固定基线；安装版本号变化本身不再被视为不兼容。
- 构建时从本模组实际调用中生成类、方法、字段需求；运行时检查真实接口，而不初始化第三方类。覆盖继承、签名、访问权限及 static／final 变化，专用服务器会排除纯客户端接口。
- 缺少前置、真实接口不兼容或校验数据缺失时，仍会在存档内容可能被忽略前明确停止并报告原因，不会通过跳过机器注册来勉强启动。接口校验不能保证上游所有未来行为变化都自动兼容。
- 机器 ID、库存、配方、加工、AE 逻辑、模型及全部界面风格保持不变。
- 新增隔离测试输入，可验证其他禁忌 JAR，不替换开发目录原模组，也不改变编译基线。

## Verified input / 已验证输入

Official Forbidden & Arcanus 2.6.2, CurseForge file 9308904:
<https://www.curseforge.com/minecraft/mc-mods/forbidden-arcanus/files/9308904>

SHA-256: `b6a37ddceb2d1a4260f2463983c4c24f0835244de4bdcb040027dca89d70772d`.

开发号依据：实际新增运行时接口校验，并替换三模组和禁忌的版本号门槛；验证完成后仅递增一次，不因检查、下载依赖、重试或资源生成额外加号。

## Verification / 验证

- Symbolic ABI fixtures: 30 checks, including changed signatures, missing classes/members, inheritance, access/static/final changes and client/server isolation; no dependency class initialization.
- Forbidden 2.6.1 and official 2.6.2: 94 required GameTests passed on each; Forbidden absent: 3 passed.
- Malum / Goety / Astral: 323 required GameTests; with real AE grids and Forbidden 2.6.2: 41; all three absent: 1.
- Full development client with official Forbidden 2.6.2: real world opened, 35 held-machine cases and 4 altar cases passed, all curated mods loaded. The user's regular run/mods were not changed.
