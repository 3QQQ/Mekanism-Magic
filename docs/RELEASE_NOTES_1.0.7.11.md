# 1.0.7.11 — compact compatibility interfaces

Unpublished development build, based on 1.0.7.10.

## English

- Reworked the layouts of all 35 Malum, Goety and Astral Sorcery machines. Reduced unused space, retained full native slot frames, and added breathing room around the inventory and work areas.
- Corrected processing-arrow placement, including the Spirit Focusing Crucible's actual outputs and the Pulverization Actuator's internal-processing row. Native arrow dimensions and clickable recipe areas are preserved.
- Replaced oversized recipe buttons with 14 px book icons. Full labels, tooltips, narration and JEI navigation remain available.
- Improved compact status readouts without shrinking the text. Long values retain their full hover details; empty label columns no longer unnecessarily truncate ordinary readings.
- Kept the unified nonmodal settings module, built-in Mekanism / Magic / AE styles, retained-item modules and Astral altar material pages. No external resource pack is required.
- Inventory roles and order, recipes, save data, resource costs, AE integration and unattended-processing rules are unchanged. Previously integrated mod implementations and runtime resources are outside this change.

## 中文

- 统一调整 Malum、Goety、星辉魔法共 35 台机器的界面，压缩多余空白，保留完整原生槽框，并为库存标题与工作区留出间距。
- 修正聚焦坩埚实际产物区、瓦解机机内加工排等箭头位置；保留原生箭头尺寸与真实配方点击区域。
- 配方入口改为 14 像素书本图标，保留完整提示、无障碍名称和 JEI 跳转。
- 状态读数使用正常字号的紧凑布局，不再因空标签强制分栏而截断常见读数；悬浮可查看完整内容。
- 保留统一非模态设置、内置 Mek／魔法／AE 风格，以及材料模块和祭坛分页；不依赖外部材质包。
- 不改变库存角色与顺序、配方、存档数据、耗费、AE 接入或无人值守加工规则；不调整此前其他兼容模组的实现与运行资源。

## Verification / 验证

- Default resources only: 35 machines × 2 GUI scales × 3 built-in styles × 2 languages; 420 fresh screenshots, actual settings/module/JEI interaction checks passed.
- 323 processing GameTests and 41 AE GameTests passed.
- Entity bytecode audit: 646 methods in 20 recompiled entity classes; 627 instruction-equivalent methods and 19 layout-coordinate methods. All 200 bootstrap entries are equivalent. No non-layout entity changes.
- 开发号依据：相对 1.0.7.10，35 台机器的布局、原生配方按钮和紧凑读数运行时代码实际改变；完成编译、界面与加工测试后，末尾编号仅递增一次。
