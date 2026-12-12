# 新流明传输守恒审计

范围只含本轮新 Lumen 类型、魔力磁盘/AE 接入及新管道 extension；不修改旧 Essence 管道或既有 AE 通用输出实现。

## 已核对的只读路径

- `AstralLumenCapabilities.NativePort` 每次重新获取实际原生 capability，检查真实同一个 Tile/Data 实例、已加载区块和 server thread；不是另开余额。
- native 容量、可输入/可输出和 `SIMULATE` 都调用真实 `ILumenHandler`；原 Threshold/LumenHandlerView 仍控制接收边界。单位为原整数点数，没有乘或除 500 的瓶装换算。
- 原生数组输出-only 的退款仅限同适配器最后一笔实际提取记录，并通过真实 LumenHandlerView 的受控 bypass 返回，不授予常规输入权限。
- AE 新输入限定每 tick 共 1000 点、真实当前可接收类型和开关；提取后短收或宿主变化使用现有退款队列。新输出不导出可输入的工作缓存，只导出实际 selected 生产银行，复用现有预留—网络提交—退回/持久 escrow 的输出实现。
- `LUMEN=512` 使用独立输入/输出 mask 与 tracker。旧 `Snapshot.packedFlags` 的资源/转移字段仍严格 `ALL_RESOURCE_MASK=127`，没有把第 9 位挤入旧打包格式。

## 发现并修复的执行回调顺序问题

原新 Lumen `push` 在外部 `insert(EXECUTE)` 返回后才从网络减资源。接收回调若把全部管段升级并冻结旧余额，网络减量发生得太晚，升级 payload 已经复制了已交付部分。

原 `pull` 在外部 `extract(EXECUTE)` 返回后才加入调用前的网络。提取回调若拆掉/升级全部旧管，返回的实际提取量会进入已无物理归属的旧网络。

仅把 `push` 改成先减再加还不够：回调内可以立刻捕获不可变 upgradeData、移除旧管并解析新管；拒收部分在返回时才确定，不能偷偷改已经冻结的 payload，也不能还给旧对象。

修复限定新 Lumen extension：

1. 物理管拥有单独稳定 `magic_pipe_lumen_owner` UUID，随其正常 NBT 和真实 upgradeData 传递，不改旧资源保存键。
2. `push` 在外部调用前从网络预留全部报价；升级分配不再包含报价。返回后只有未接收部分可返还。
3. `pull` 的实际返回值和 `push` 的未接收值由短期 dimension SavedData 票据记录，按稳定 UUID 交给真实新物理管；不再写入调用前网络。
4. 回调内所有旧管都消失时，实付信用留在世界票据，不强制加载区块；将带原 UUID 的真实 payload 恢复后认领一次。正常票据认领立即删除，无完整历史堆积。
5. endpoint 同时绑定调用前网络身份；拓扑已经改变则本轮不继续操作旧端口。网络执行加重入保护。
   实付信用回收记录其真实 channel，不能把旧存档 saveCursor 带回活跃网络而令十四类型回退/饥饿；可视同步也只发给仍实际存在的有效管段。
6. 若外部 EXECUTE 抛异常，无法知道它在抛出前实际提交了多少；未明票据隔离，停止该 owner 新传输，不自动退款/重放制造资源。这是显式保守边界，不宣称任意坏 capability 的不透明异常仍可自动精确恢复。

`LumenTransportGameTests` 新增三项对抗：接收 5/500 后回调升级整段、提取 31/500 后回调升级整段、全部旧管消失且冻结 payload 延迟恢复（含票据真实 NBT round-trip）。继续保留 14 类型、单一末类型消费者、阈值和真实机器物理端口测试。

## 实际验收状态

AE/流明联合回归 **31/31 通过**，见 `build/remaining-ae-r4.log`。其中包含三项 EXECUTE 回调升级对抗、正常十四类型顺序输送、只接受末类型的消费者、真实原生端口/阈值，以及磁盘与直连 AE 的相关用例；修复后的游标活性不是通过延长原测试等待时间获得通过。

最终开发版本 `1.0.7.6` 的三模组业务联合用例另有 **214/214 通过**，见 `build/remaining-1.0.7.6-final-build-r1.log`。共享界面中英文各70项、全模组原生客户端模型（57模组/35机/280方块状态/35物品模型/57纹理检查）亦已通过；这些共享结果不替代上面的31项专用传输验收。

通过范围是已执行的代表性守恒、权限、拓扑和保存回归，不是任意第三方 capability/AE 回调或全部原生配方条件组合的穷尽证明。外部 EXECUTE 提交量不透明的异常仍按前述规则隔离，不自动重试、重放或退款；不使用 FakePlayer 或假原生 BE。
区块 NBT、dimension SavedData 与外部存储并无共同崩溃原子事务，正常保存/恢复的去重不等于异常退出或断电下跨存档原子提交。
最终完整 `check assemble validatePackagedIntegrations` 已通过（r2，54 项任务），最终包范围/GUI 审计通过；交付哈希与记录见 [开发记录](RELEASE_NOTES_1.0.7.6.md)。这不是正式发布或跨存档崩溃原子性的声明。
