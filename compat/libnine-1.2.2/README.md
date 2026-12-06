# LibNine 1.2.2：单人世界重进兼容修复

在 Mystic Star_Arcane 中，同一客户端退回标题画面再进档时，Lazy AE2 1.1.26 的 `threng` 频道可能在客户端处理 `JoinGame` 之前就收到方块实体同步包。LibNine 1.2.2 在 Netty 线程调用 `getDimensionWorld`，当时 `Minecraft.world` 可以为空。Forge 随后断开连接；`NetworkDispatcher.get()` 为空和后续区块报错都是结果。机器正在工作不是断线的必要条件。

`rejoin.patch` 将方块实体查找和同步整体交给客户端主线程，检查连接是否仍然有效、维度是否匹配以及区块是否已加载。`getDimensionWorld` 本身也可以安全返回 `null`。补丁不改变包格式、模组 ID、存档格式或 PackagedBotania 1.9。

## 构建替换 JAR

先用 Java 8 构建 PackagedBotania 的 `reobfJar`，以生成 Minecraft 1.12.2 的映射和依赖路径。然后对原版 LibNine 1.2.2 源码和 JAR 运行：

```powershell
./compat/libnine-1.2.2/build.ps1 -LibNineSource <LibNine源码目录> -LibNineJar <原版LibNine-JAR> -Java8Home <JDK8目录>
```

替换包生成在 `build/libs/libnine-1.12.2-1.2.2-rejoin-fix.jar`，内附 LibNine 的 MIT 许可证。关闭游戏后，将整合包 `mods` 里的原版 LibNine JAR 移到其他目录备份，再放入替换包。`mods` 中只保留一份 LibNine，PackagedBotania、Lazy AE2 和 HybridFix 保持原样。

## 验证

在 Cleanroom 0.6.5-alpha 和 Java 25.0.3 的整合包副本中，原版 LibNine 在重进时因 `threng` 的同步包触发空世界异常并断开。仅替换 LibNine 后，按「暂停 → 保存并退出到标题画面 → 重进」完成首次进档和三次重进。两台封包符文祭坛每次退出前都在工作，重进后继续吸收魔力。正式实例和原存档没有修改。
