# 原生 Mek GUI 素材归属

内置 Mek 风格使用本地 `libs/Mekanism-1.21.1-10.7.19.85.jar` 中的 248 张原始 GUI PNG，
逐字节复制到模组自有 `assets/mekanism_magic/gui_style/mekanism/`。
不调色、不重编码、不复用曾被用户否定的提亮按钮候选包；只提供一套原生外观。

原始 JAR 的 `META-INF/neoforge.mods.toml` 声明 MIT 许可，作者和贡献者信息原样保留，
运行时归属文件位于 `META-INF/third-party/mekanism-gui/`。
许可证全文来自已核对的上游 [1.21.x LICENSE](https://github.com/mekanism/Mekanism/blob/1.21.x/LICENSE)，
版权声明为 `Copyright (c) 2017-2025 Aidan C. Brady`。

每张原始图像、输入 JAR 和导入路径的 SHA-256 均记录在自有素材目录的 `provenance.json`。
`python tools/import_builtin_ae_gui.py --check` 可只读核验原生/AE 两套导入的字节一致性。
原生素材的 MIT 声明不适用于另行导入的 AE 融合参考素材；后者的授权边界见
`resourcepacks/builtin-ae/NOTICE.txt`。
