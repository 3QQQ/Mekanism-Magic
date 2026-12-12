# 内置机器界面风格

本模组提供三种客户端界面风格。打开任意本模组机器，点击独立齿轮入口，在「外观」页切换。
该入口与 Mek 原生侧面配置的九宫格图标不同，仍使用原生侧栏按钮和点击区域。

| 选项 | 外观 |
| --- | --- |
| Mek 风格 / MEKANISM | 原生 Mek 贴图、原生底框渲染、普通/悬停白字与文字阴影，只有一套外观 |
| 通用魔法风格 / MAGIC | 原有本模组魔法界面，保留深浅主题偏好 |
| AE 风格 / AE | 用户提供的 AE Terminal 1.8 中本模组部分，保留原包深浅纹理和调色板 |

新风格选项默认 `MEKANISM`。旧 `guiTheme` 值不会被删除或重置，切回魔法/AE 时继续使用。
所有机器共用此客户端设置，包括原生与 Extras 工厂；不会修改配方、机器库存、网络、样板、槽位或存档数据。

## 配置

`config/mekanism_magic-client.toml`：

```toml
guiStyle = "MEKANISM" # MEKANISM / MAGIC / AE
autoAeStyle = true
guiTheme = "DARK"     # 仅 MAGIC / AE 使用：DARK / LIGHT
```

`autoAeStyle` 默认开启，界面中也有「AE 包联动」开关。
启用用户提供的 `Mekanism-AE-Terminal-1.8.zip` 并完成资源重载后，自动使用内置 AE 风格。
检测依据为同一启用资源包内的原调色板、深色按钮、浅色按钮三项内容指纹，改包文件名仍能识别。
仅安装但没有启用不触发；普通 `style: terminal` 文件、半套资源、跨包拼接或修改过的内容不冒充该包。

自动联动不覆盖保存的手动选择。停用包后恢复原选择；联动生效时，风格按钮显示「AE（资源包）」并暂时禁用，
先关闭联动即可自由选择三种风格。窗口和材质缓存会刷新，无须重新进入存档。

## 隔离与来源

三套材质放在 `assets/mekanism_magic/gui_style/` 的独立路径，原生 Mek 和通用魔法也不会被旧 AE 包的
`gui_theme` 路径串色。内置样式不写入 `assets/mekanism`、`assets/ae2` 或 `assets/minecraft`，
不包含全局字体或色表，不给其他模组换皮。自有 JEI 分类显式选择本模组样式，不把整个 JEI 屏幕纳入换皮。

如果另外启用了外部完整资源包，它本来对其他模组的覆盖仍由那个包负责；内置功能不会擅自禁用或过滤用户的外部包。

原生 Mek 的 248 张纹理从本地 Mekanism 10.7.19.85 原字节导入，未使用被否决的提亮按钮候选包。
AE 205×2 张 GUI 纹理、魔源条和调色板来自用户文件，来源 ZIP SHA-256：
`062163C700AB9FFBB582097E8146B5AF507E60B14B0C4550DDCCA89B74F0EFFE`。
原归属与许可证说明保存在 `META-INF/third-party/`；不得把未知参考素材授权视为本模组 MIT 授权的一部分。

`tools/import_builtin_ae_gui.py --check` 校验导入内容；`tools/generate_machine_settings_icon.py` 可复现独立齿轮图标。
这次实现不发布或上传远程版本，不覆盖正式 1.0.7 和历史开发包。
