# HorizonFix

面向 GTNH（1.7.10）混合服务端（Crucible / Thermos）的服务端修复与防护模组合集。

- **服务端修复为主，1.14.0 起支持一个客户端渲染防护**：服务端修复仍只需在服务端安装；RandomThings 能量分配器渲染判空（`randomThingsIconNpe`）只在物理客户端加载，需要把同一 JAR 安装到客户端。未安装客户端的服务器功能不受影响。
- **模块化开关**：所有功能均可在 `config/HorizonFix.cfg` 中独立开关，关闭后对应监听器与 Mixin 不加载，无额外运行开销。
- **无侵入回滚**：不修改存档数据，移除 jar 即完全回滚。
- **前置依赖**：运行期需具备 Mixin 环境（GTNH 2.9.0+ 自带的 UniMixins 已包含）。

> 自动重生与 0 血修正位于 Bukkit 插件侧，由独立仓库 [HorizonFixPlugin](https://github.com/Huaxidesu/HorizonFixPlugin) 提供。

---

## 兼容性与更新摘要

| 版本 | 整合包兼容性 | 主要变更 |
|---|---|---|
| **1.14.0**（最新） | GTNH 2.9.2 客户端 | 新增 **RandomThings 能量分配器渲染防护**（`randomThingsIconNpe`，仅物理客户端加载）：`BlockEnergyDistributor.getIcon(IBlockAccess, ...)` 在区块网格重建期间直接读取 `te.facing`，当 `getTileEntity` 返回空或朝向尚未初始化时抛出空指针并终止客户端区块构建线程，表现为跨服或切维度瞬间客户端崩溃。Mixin 在方法入口判空，异常状态回退到侧面图标；正常状态下的正面/侧面选择逻辑不变。**测试环境验证：原版 v148 与新补丁均复现，安装本防护后 Huaxidesu 在 70 个后端假玩家负载下完成 tks↔sjd 往返且不再崩溃** |
| **1.13.0** | GTNH 2.9.2 | 新增**魔导手册假玩家防护**（`thaumonomiconFakePlayer`）：ProjectRed 方块放置器等自动装置经 Forge 假玩家模拟右键时，Thaumcraft 的 `ItemThaumonomicon` 仍会向该使用者发送 `PacketSyncResearch` / `PacketSyncAspects`，而假玩家没有网络连接，`FMLOutboundHandler` 在取 `playerNetServerHandler` 时抛空指针。Crucible 内置 Netty 的 `EmbeddedChannel` 会暂存该发送异常，并在**同一通道的下一次收包**重抛，因此故障装置一旦触发，随后任何玩家经 `thaumcraft` 通道发包（登录同步、研究台操作）都会被踢下线。补丁在右键入口判定使用者为 `FakePlayer` 时直接返回原物品栈，真人玩家与研究台流程零改动。**生产服已升级验证：登录、开手册、研究台操作不再掉线** |
| **1.12.3** | GTNH 2.9.2 | **级联世界生成诊断改为默认关闭**（`worldgen.enabled` 默认 `false`）：该诊断只输出日志、不改变生成行为，但首次启动默认开启会在排查完卡顿源后长期留在运行服上。需要排查时把 `config/HorizonFix.cfg` 中 `worldgen` 节的 `enabled` 改为 `true` 后重启服务端；启动日志会输出「级联世界生成诊断已注册」或「已关闭」，可据此确认开关状态。**已有 `config/HorizonFix.cfg` 不会自动改值**：Forge 仅在该键缺失时写入默认值，升级后需手动把 `worldgen.enabled` 改为 `false`。 |
| **1.12.2** | GTNH 2.9.2 | 修复 1.12.1 未覆盖的**坠星后落点区块内管道与线缆变成紫黑格、必须重新进服才恢复**：区块重发包此前以 `forceUpdate=true` 发送，客户端 `NetHandlerPlayClient.handleChunkData` 会先 `doPreChunk(..., true)`，由 `ChunkProviderClient.loadChunk` 新建 `Chunk` 顶替旧区块，旧区块内所有方块实体被整体丢弃；服务端不补发 `S35PacketUpdateTileEntity`，格雷科技的管道与线缆因失去 `mMetaTileEntity` 绑定而渲染为错误贴图。改为增量语义 `forceUpdate=false`，客户端只覆盖方块与光照数组、保留已有方块实体（原版 `PlayerManager` 的区块增量更新同此路径），并只向真正跟踪该区块的玩家发送 |
| **1.12.1** | GTNH 2.9.2 | 修复 1.12.0 引入的**坠星后区块在客户端消失**：落点重发用的区块包掩码被写成 0，客户端 `Chunk.fillChunk` 在掩码位为 0 时会把该区块的 16 个段全部置空，表现为区块在游戏内不可见、必须重新进服才恢复；改为全段掩码 `0xFFFF`（与原版首包 `S26PacketMapChunkBulk` 一致），并在日志中打印首个重发包的段掩码便于核对。另把「写入完成」日志补齐区块缺失与越界丢弃计数、落点坐标与维度 |
| **1.12.0** | GTNH 2.9.2 | 新增**血魔法坠星落点批量写入与爆炸射线跳过**（`meteor`）：半径 22 的坠星原本逐块调用 `placeBlockAt`（约四万八千次带邻居通知的写入、各自一次光照重算与客户端刷新），并在落点前构造威力 88 的爆炸（37 万至 69 万次方块射线，产物在默认配置下被整体丢弃）。改为直写区块段、每区块统一重光照与一次区块重发，爆炸只结算实体伤害。镜像实测单次落点耗时由 4638 ms 降至 147 ms（约 30 倍），MSPT 峰值由 1170 ms 降至 57 ms |
| **1.11.0** | GTNH 2.9.2 | 新增 **EnderIO 物品导管外部容器失效防护**（`enderioConduitNpe`）：导管指向的容器被替换为非容器方块后，`transferItems()` 首行解引用空容器，导致服务器 tick 抛空指针并停服；守卫在入口判定失效并跳过本次抽取 |
| **1.10.0** | GTNH 2.9.2 | 新增**Opis 按需采集与使用播报**（`opisBroadcast` / `opisOnDemand`）：无人使用时停用 Opis 的四个实时分析段；玩家实际使用 Opis 时公屏提示，此后每 5 分钟播报一次累计时长；新增 `/horizonfix opis` 汇总当前全部采样与录制状态 |
| **1.9.0** | GTNH 2.9.1+（默认）<br>GTNH 2.9.0（可选） | 新增**主线程停顿保活**（`keepalive`）：主线程被大型爆炸、存档写入等操作阻塞期间，由守护线程直接向每个玩家的 Netty 通道补发心跳，避免客户端 20 秒读超时导致的集体掉线 |
| **1.8.0** | 同上 | 新增 Crucible 传送门区块加载死锁修复（`crucible.portalFix`），解决 Hodgepodge `preventEntityChunkLoading=true` 下进入地狱门卡死主线程的问题 |
| **1.7.0** | 同上 | 补齐「先放存储总线、再放抽屉管理器」反方向爆炸判定；默认污染量提高至 `30000000` |
| **1.6.1** | 同上 | 修订存储总线爆炸播报文案与替代方案指引 |
| **1.6.0** | 同上 | 存储总线与抽屉管理器结合时触发立即解体爆炸与区块污染（`ae2.explodeOnPlace`） |
| **1.5.0** | 同上 | 禁止 AE2 存储总线读取 Storage Drawers 抽屉管理器（`ae2.denyDrawerController`） |
| **1.4.0** | 同上 | 正式适配 GTNH 2.9.1+；因上游 Hodgepodge 2.7.223+ 已内置分割徽章修复，默认关闭 `extrautils.divisionSigil` |
| **1.3.1 及以下** | GTNH 2.9.0 | 墓碑落点修正、位置提醒、失败自动返还与被破坏防复制、被取消死亡快照清理、无线红石 NPE 补建、第三方模组 Mixin 适配 |

> **GTNH 2.9.0 用户提示**：若服务端运行于 GTNH 2.9.0（Hodgepodge 未内置分割徽章修复），请在 `config/HorizonFix.cfg` 中将 `extrautils.divisionSigil` 设为 `true`。

---

## 功能模块

| 模块 | 解决的问题 | 配置节 |
|---|---|---|
| **坠星落点批量写入** | 血魔法坠星一次性落满约四万八千块，逐块写入与逐块光照重算挤在同一 tick，造成秒级卡顿与集体掉线 | `meteor` |
| **Opis 使用播报与按需采集** | Opis 无人使用时不再常驻占用算力；玩家开启 Opis 时公屏提示，并按每名玩家每 5 分钟播报累计时长 | `opisBroadcast` / `opisOnDemand` |
| **EnderIO 导管空容器防护** | 外部容器失效后物品导管每 tick 抛空指针并中断服务器 tick | `enderioConduitNpe` |
| **RandomThings 能量分配器渲染防护** | 区块构建时 TE/朝向为空导致客户端渲染线程 NPE，切服瞬间客户端崩溃 | `randomThingsIconNpe`（客户端） |
| **主线程停顿保活** | 主线程长时间停顿时维持玩家连接，防止客户端读超时导致的集体掉线 | `keepalive` |
| **Crucible 传送门死锁修复** | 修复 Crucible 绕过 Hodgepodge `findingSpawnPoint` 保护导致的传送门卡死 | `crucible` |
| **AE2 存储总线与抽屉防护** | 禁止存储总线轮询抽屉管理器导致 TPS 下降，并在放置时触发爆炸惩罚 | `ae2` |
| **OpenBlocks 墓碑落点修正** | 避免墓碑生成在液体中，或在区块未加载时放置失败丢物品 | `grave` |
| **墓碑位置追踪** | 放置时、登录时提醒未取走的墓碑坐标，提供 `/graves` 查询命令 | `graveTracker` |
| **墓碑失败自动返还** | 墓碑未生成时自动回收地面掉落物并返还玩家背包（防爆炸/凋零破坏复制） | `graveRecovery` |
| **被取消死亡快照清理** | 清理免疫死亡（如吸血鬼）后 OpenBlocks 误生成的 `-death-` 背包快照 | `deathSnapshot` |
| **无线红石 NPE 修复** | 切维度或登录前补建 WR-CBE Addons 缺失的玩家附加数据，防止崩服 | `wirelessredstone` |
| **第三方模组适配** | 修复 ExtraUtilities 垃圾桶/分割徽章、Botania 特殊花、MrTJPCore 区块集合问题、EnderIO 导管空容器、Thaumcraft 魔导手册假玩家发包 | `extrautils` / `botania` / `mrtjp` / `enderioConduitNpe` / `thaumonomiconFakePlayer` |
| **级联世界生成诊断** | 记录区块填充期间触发相邻区块加载的调用来源，用于排查卡顿源 | `worldgen` |

---

## 核心修复说明

### 0. 主线程停顿保活（`keepalive`）

客户端 `NetworkManager` 装配了 20 秒读超时：只要 20 秒内收不到任何数据包，客户端就会自行关闭连接，服务端随后记录 `lost connection: Disconnected`。服务端主线程被长时间操作阻塞时（大型 IC2 核爆、区块批量写入、死亡物品转储），正常心跳发不出去，满员状态下会造成整服掉线。

- **实现**（`StallKeepAlive`）：主线程每 tick 刷新时间戳，守护线程每 200 毫秒检查一次；停顿超过阈值（默认 5000 毫秒）后，按固定间隔（默认 3000 毫秒）对在线快照中的每个玩家执行 `netManager.channel().writeAndFlush(new S00PacketKeepAlive(n))`。写前逐层判断 `playerNetServerHandler`、`netManager.isChannelOpen()` 与 `channel.isActive()`，任一不满足即跳过该玩家。
- **不使用反射、不使用 Mixin**：`NetHandlerPlayServer.netManager` 为 `public final`，`NetworkManager.channel()` 为公开方法，写入绕过主线程直接进入 Netty 事件循环。
- **与代理共存**：BungeeCord / HexaCord 对 `S00PacketKeepAlive` 只记录 ping 并原样转发，不吞包也不自造心跳。
- **停顿结束时**：输出一条汇总日志（时长、在线人数、补发条数）；停顿超过 `notifyResumeMinMs` 时向全服发送一条聊天提示，说明无需重连。
- **状态查询**：`/horizonfix keepalive`（同义 `/horizonfix status`）输出开关、线程存活、距上次 tick 毫秒数、在线快照人数、累计停顿次数与累计补发条数。

> **能力边界**：本模块只能解决「客户端因收不到数据包而主动断开」这一类掉线。整进程冻结、整机内存交换、真实网络中断三种情形下守护线程同样无法被调度，无法覆盖。另外，若服务端启用 Watchdog（`spigot.yml` 的 `settings.timeout-time`），停顿超过该值仍会被强制重启，需把它设得大于预期的最长停顿。

### 0.1 Opis 使用播报与按需采集（`opisBroadcast` / `opisOnDemand`）

Opis 默认常驻：只要服务端在跑，它的四个实时分析段（`DIMENSION_TICK`、`TICK`、`PACKET_INBOUND`、`PACKET_OUTBOUND`）与每秒、每两秒、每五秒的周期汇总就一直在采样，无人查看时同样消耗算力。本模块把「谁真正在用 Opis」变成采集的前提。

- **按需采集**（`opisOnDemand.enabled`）：没有窗口订阅、没有运行中的服务端采样、没有排队请求时，把四个实时分析段替换为空实现；任一需求出现时立刻装回真实实现。历史数据（`profilerSuspended`）始终保留真实类型，图层与一次性查询的结果不受影响。
- **使用播报**（`opisBroadcast.enabled`）：某名玩家首次实际启用 Opis 时全服提示 `[HorizonFix] 玩家 xxxx 开始使用 Opis。`，此后每 5 分钟播报一次 `[HorizonFix] 玩家 xxxx 已运行 Opis N 分钟。`。计时按玩家独立进行，窗口、服务端采样与两类图层活动合并到同一会话；关闭窗口或登出结束计时。
- **状态查询**：`/horizonfix opis`（权限等级 2，仅回复执行者）列出当前全部采样与录制（Opis、Spark、Timings、原版 debug、JFR）、Opis 实时分析段状态、按需采集状态与会话列表；处于休眠时该命令不会唤醒采样。
- **适配方式**：Opis 适配走独立晚期 Mixin 配置（`mixins.horizonfix.opis.json`），加载前校验模组 ID 与已验证 jar 的 SHA-256；不匹配时跳过全部注入、维持 Opis 原行为，查询中标注按需采集不可用。

> **能力边界**：`REALTIME` 段的空实现只能省下统计记录与装箱，Opis 的 tick 钩子与网络包的少量判定仍在；周期汇总在无窗口订阅时本就跳过。图层有效期固定 75 秒，只有图层活动时到期后不会主动补发请求，需下一次真实请求续期。

### 1. Crucible 传送门死锁修复（`crucible`）

Hodgepodge 的 `preventEntityChunkLoading=true` 会在实体 tick 期间阻止区块加载以优化 TPS，其自带的 `ServerConfigurationManager_FixTeleporter` 仅在 Forge 原版 `transferEntityToWorld` 期间临时设置 `destination.findingSpawnPoint = true` 放行加载。

Crucible/Bukkit 混合服务端走的是三参数重载 `transferPlayerToDimension(EntityPlayerMP, int, PlayerTeleportEvent$TeleportCause)`，绕过了 Hodgepodge 的保护，导致 `Teleporter.findPortal` 搜索传送门时被 EntityGuard 拦截并触发主线程死锁。

- **实现**：`MixinCruciblePortalFix` 在检测到 `org.bukkit.Bukkit` 时加载，在 `transferPlayerToDimension` 入口临时设置 `destination.findingSpawnPoint = true`，返回时恢复原值。

### 2. AE2 存储总线与抽屉管理器（`ae2`）

AE2 存储总线贴在抽屉管理器（`TileEntityController` / `TileEntitySlave`）上时，每次轮询都会遍历所有抽屉并完整复制带有 NBT 的 `ItemStack`，抽屉越多 TPS 越低。

- **静默拦截**（`MixinAe2ExternalStorageRegistry`）：在 `ExternalStorageRegistry.getHandler` 返回恒空库存（避免返回 `null` 导致每 tick 重建缓存），使存储总线进入休眠，并向 8 格内玩家发送提示。启动时会进行一次功能自检，日志输出 `[HorizonFix] 存储总线拦截已生效`。
- **双向放置爆炸**（`MixinAe2CableBusPlacement` + `DrawerControllerPlaceGuard`）：无论「先放管理器再贴总线」还是「先放总线再放管理器」，都会立即清除抽屉管理器、生成爆炸（默认强度 `4.0`）、通过反射向所在区块追加 GregTech 污染（默认 `30000000`），并全服播报坐标与放置者。读档重建时 `player == null`，不会误炸已有结构。

### 3. OpenBlocks 墓碑系列（`grave` / `graveTracker` / `graveRecovery` / `deathSnapshot`）

- **落点修正**：监听 `GraveSpawnEvent`，在原落点位于液体中或 `hasLocation() == false` 时同步加载所在区块并按曼哈顿距离重选安全坐标；同一玩家同一 tick 只允许生成一座墓碑，避免重复掉落头颅。
- **位置追踪**：记录坐标至 `config/HorizonFix-graves.txt`，放置与登录时提醒玩家，支持 `/graves` 查看未取走墓碑（不主动加载远处区块）。
- **失败返还**：在 `GraveSpawnEvent` 后 2 tick 校验方块。仅当 `Placed=false` 确认放置失败时，移除地面掉落物、返还物品（离线或死亡界面暂存至 `config/HorizonFix-returns.dat`）并删除本次失败的 `-grave-` 备份；若墓碑生成后被爆炸或凋零摧毁（`Placed=true`），则不返还以杜绝复制。
- **快照清理**：在 `LivingDeathEvent` 早期记录快照目录，若死亡事件被取消（如 Witchery 吸血鬼），删除本次新增的 `-death-` 快照，防止 `/ob_inventory restore` 刷物品。

### 4. 无线红石 NPE 修复（`wirelessredstone`）

在 `PlayerLoggedInEvent` 与 `PlayerChangedDimensionEvent` 以 `HIGHEST` 优先级通过反射检查 WR-CBE Addons 的 `playerInfos` 表，缺失时提前调用 `onLogin(player)` 补建，避免切维度触发 `deactivateRemote` 空指针崩溃。

### 5. 第三方模组 Mixin 适配

通过 `MixinPlugin` 按目标模组存在性与配置开关条件加载：
- `ExtraUtilities`：垃圾桶读档后重扫库存（`trashCan`）；混合服务端分割徽章仪式、右键附魔台/信标、围城判定修复（`divisionSigil`，GTNH 2.9.1+ 默认关闭）。
- `Botania`：特殊花在无 TileEntity 位置查询亮度时防御 NPE（`specialFlower`）。
- `MrTJPCore`：活跃区块集合仅加入已加载区块，防止触发额外区块载入（`blockUpdate`）。
- `EnderIO`：物品导管指向的外部容器失效时跳过本次抽取（`enderioConduitNpe`）。
- `RandomThings`（仅物理客户端）：能量分配器渲染时 TE 或 `facing` 为空，回退侧面图标（`randomThingsIconNpe`）。
- `Thaumcraft`：假玩家使用魔导手册时直接返回原物品栈，跳过研究同步与要素同步发包（`thaumonomiconFakePlayer`）。

#### Thaumcraft 魔导手册假玩家防护（`thaumonomiconFakePlayer`）

- **成因**：ProjectRed 方块放置器经 `FakePlayerFactory` 取得假玩家模拟右键，假玩家的 `playerNetServerHandler` 为空；`ItemThaumonomicon.onItemRightClick` 在服务端分支无条件向使用者发送 `PacketSyncResearch` 与 `PacketSyncAspects`，发包路径在取该字段时抛出空指针。
- **影响扩散的原因**：异常本身只发生在一次发包，但 Crucible 内置 Netty 的 `EmbeddedChannel` 把失败暂存在 `lastException`，同一通道的下一次收包会重新抛出。故障装置一旦触发，随后任何玩家经 `thaumcraft` 通道发包都会被断开，表现为换人、换位置、换存档均无效。
- **拦截点**：`onItemRightClick` 的 `HEAD`，使用者为 `FakePlayer` 时直接返回原物品栈。手册不被消耗，假玩家行为退化为「无效果」；真人右键与研究台流程不经过该分支。
- **加载条件**：配置开关为真且探测到 Thaumcraft 时装载；`@Pseudo` 保证未安装 Thaumcraft 时不会因目标类缺失而报错。
- **能力边界**：只覆盖手册这一条发包路径。其他模组对假玩家发包导致的同通道异常不受影响。

#### 验证状态

生产服已升级到 1.13.0 并完成线上验证：**玩家登录、打开手册、在研究台操作不再被踢下线**，原先每日数十次的 `channel thaumcraft` 空指针断连随之消失。修复前受影响的玩家共 8 名（`linsshi` 34 次、`Yuan09QWQ` 15 次、`HelianthusCaz` 12 次，另有 `Allure_Max`、`ShiABCda`、`Huaxidesu`、`LOVELYhamste`、`Sen1041`）。

已确认的主症状（真人被踢）已消除。以下三项尚未单独核对，需要时按后述步骤补测：

- 假玩家使用手册后手册未被消耗（预期返回原物品栈）
- 关闭 `thaumonomiconFakePlayer.enabled` 后补丁不装载
- 启动日志出现 `MixinThaumonomicon`（启用项由 9 项变为 10 项）

补测方法：让 ProjectRed 放置器反复使用手册，同时用真人账号登录、打开手册、在研究台放置和合成要素；检查手册未被消耗、真人研究正常同步、日志中没有源自放置器的 `ItemThaumonomicon → sendTo → selectNetworks` 空指针。移除 Thaumcraft 时该补丁同样不应装载。

#### 离线验证

通道异常传递的离线实验（Windows，在仓库根目录使用 JDK 8，按需替换 Crucible 路径）。该实验仅验证 Netty 行为，不加载 Mixin，不能代替联机测试。

```bat
javac -proc:none -cp "..\gtnh1\server\Crucible.jar" -d "%TEMP%" src\test\manual\ThaumcraftChannelReplay.java
java -cp "%TEMP%;..\gtnh1\server\Crucible.jar" ThaumcraftChannelReplay
```

#### RandomThings 能量分配器渲染防护（`randomThingsIconNpe`）

- **成因**：RandomThings 2.7.14 的 `BlockEnergyDistributor.getIcon(IBlockAccess, int, int, int, int)` 直接使用 `IBlockAccess.getTileEntity(x,y,z)` 的返回值并读取 `facing` 字段，没有处理方块实体为 `null` 或朝向尚未初始化的状态。跨服、切维度或区块重建触发区块网格构建时，一旦遇到该状态即在客户端区块构建线程抛出空指针，客户端进程退出；代理侧只看到连接被客户端关闭。
- **拦截点**：目标方法 `func_149673_e` / `getIcon` 的 `HEAD`。`RandomThingsRenderGuard.hasUsableFacing(TileEntity)` 通过反射读取 `facing`，目标方块实体不存在、字段不存在、无访问权限或字段值为 `null` 时均判定为不可用，返回 `sides` 侧面图标；正常状态保持原有的 `facing.ordinal() == side ? front : sides` 逻辑。
- **加载条件**：仅物理客户端、配置开关为真且探测到 RandomThings 时加载 `MixinRandomThingsEnergyDistributor`；专用服务端、集成服务器或其他物理端不加载该 mixin。客户端侧只加载这一项渲染防护，HorizonFix 的其余服务端监听器与命令不会注册。
- **无侵入**：不修改 RandomThings 的 JAR、方块实体或存档数据；移除 HorizonFix 客户端 JAR 即回退到原版行为（也会恢复原版崩溃风险）。不需要把 RandomThings 字段名变成编译期依赖，RandomThings 更新字段名时防护仍会安全回退到侧面图标。
- **验证**：`RandomThingsRenderGuardTest` 覆盖方块实体为空、`facing` 为空、目标类缺少字段以及跨不同方块实体类的缓存复用。1.14.0 构建（SHA-256 `499d5862a47c7a85ea889e7c3ccbfbcbf0bfcc4de83ba5db5995c59ed4cf2d71`）安装到两个测试客户端并恢复原始 `RandomThings-2.7.14.jar`（不再使用 RandomThings 字节码补丁）后，客户端日志确认只加载 `MixinRandomThingsEnergyDistributor`；Huaxidesu 完成 tks 的 `PERSONAL_DIM_184`（`dim=184`）到 sjd（`dim=0`）的切换，无新崩溃报告；ttest 完成 `sjd → tks → sjd` 往返。

### 6. 坠星落点批量写入与爆炸射线跳过（`meteor`）

血魔法的坠星仪式（`Meteor.createMeteorImpact`）在同一个 tick 内做两件重活：先以「半径 × 4」的威力构造爆炸（半径 22 时威力 88），再对球体范围内每一格空气调用 `ItemBlock.placeBlockAt` 落矿。半径 22 的球体有 47833 个候选格，全部落在同一 tick 内。

- **爆炸射线的开销**：`Explosion.doExplosionA` 固定发射 1352 条射线，每条按 `size × (0.7~1.3) / 0.225` 步进；威力 88 时约 37 万至 69 万次 `getBlock` 与 `getExplosionResistance`。但 `doExplosionA` 内部不引用 `isSmoking`，射线结果只在 `doExplosionB` 的方块破坏分支被消费；镜像 `config/AWWayOfTime.cfg` 的 `doMeteorsDestroyBlocks` 为 `false`，五个试剂配置也没有 `invertExplosionBlockDamage`，因此射线产物 100% 丢弃。
- **方块写入的开销**：`placeBlockAt` 以 `flags = 3` 调用 `World.setBlock`，每块触发六个邻居的 `onNeighborBlockChange`（Crucible 每次外包一层可取消的 `BlockPhysicsEvent`）、两次光照更新与一次单点客户端刷新；`setGTOresNaturalIfNeeded` 还会对同一格再写一次 `setBlock` 并再算一遍光照。
- **实现**（`MeteorPlacement`）：落点位置在循环中已判定为空气，因此不存在需要破坏旧方块或清理旧方块实体的情形。改为直接写 `ExtendedBlockStorage` 的方块数组与元数据数组，记录受影响区块，收尾时每区块执行一次 `generateSkylightMap` 与 `setChunkModified`，并按 512 格范围向玩家重发 `S21PacketChunkData`。带方块实体的方块回落原版慢路径。
- **重发语义必须为增量**（1.12.2）：区块重发包用 `forceUpdate=false`。该标志为真时客户端 `NetHandlerPlayClient.handleChunkData` 先 `doPreChunk(x, z, true)`，`ChunkProviderClient.loadChunk` 会新建 `Chunk` 顶替旧区块，旧区块内的方块实体全部丢弃；服务端此时不补发 `S35PacketUpdateTileEntity`，格雷科技的管道与线缆失去 `mMetaTileEntity` 绑定，渲染退化为错误贴图（紫黑格），只能重新进服恢复。增量语义下客户端只覆盖方块与光照数组、保留已有方块实体，与原版 `PlayerManager` 的区块增量更新一致。发送范围另加「玩家已加载该区块」判定。
- **爆炸实现**（`MeteorBlast`）：跳过射线，按原版公式 `(d*d+d)/2*8*size+1` 结算实体伤害（`d` 由距离比与可选遮蔽系数得出），保留 `DamageSource.setExplosionSource`、`EnchantmentProtection.func_92092_a` 击退、`ForgeEventFactory.onExplosionStart` 与 `S27PacketExplosion` 客户端反馈。`meteor.occlusion` 打开时按原版做法采样方块密度，关闭时视为全通（开阔地形无需采样）。
- **保留的对外行为**：`ForgeEventFactory.onExplosionStart` 与 `onExplosionDetonate` 照常派发，`ExplosionEvent` 的取消语义与监听顺序不变；客户端仍收到 `S27PacketExplosion`。与原版的差异只在于 `affectedBlockPositions` 为空（原版在 `doMeteorsDestroyBlocks=false` 时该列表同样被丢弃）。
- **性能实测**（GTNH 2.9.2 生产服镜像，主世界 y=220，半径 22 落点各 6 次，互不重叠的坐标）：关闭时单次 3125–5591 ms（均值 4638 ms），MSPT 峰值 1170 ms；开启时 93–221 ms（均值 147 ms），MSPT 峰值 57 ms。批量路径写入 47833–95666 块，回落慢路径 0 块。
- **伤害验收**（同一镜像，半径 3 落点，威力 12，落点位于出生点已加载区块）：骷髅以 `NoGravity` 固定在落点上方，距离 0.71 格命中 88 点伤害当场死亡，距离 9.01 格预测 14 点、实测由 40 降至 23，距离 12.46 格在威力圈外血量不变。假玩家（`EntityPlayerMP`）距离 2 格时被判定死亡、距离 13 格时不受伤。伤害公式、距离衰减与圈外免疫三项均与原版一致。
- **验收注意**：落点或测试实体若位于未加载区块，`getEntitiesWithinAABBExcludingEntity` 返回空列表，看上去像「伤害失效」，实际是该区块未参与实体扫描。假玩家还需等登录无敌计时结束（约 3 秒）后才可受伤，`capabilities.disableDamage` 需通过 `bot.mortal` 关闭。

---

### 7. EnderIO 物品导管空容器防护（`enderioConduitNpe`）

EnderIO 的 `NetworkedInventory` 在构造时与每次 `updateInventory()` 中重算 `inv` 字段，位置上的方块不是容器时该字段被置为 `null`；而 `isInvalid()` 只比较 `connectedTileEntity`，位置未变时恒为 `false`，`onTick()` 的重查守卫因此永不触发。此后每 tick 进入 `transferItems()` 首行 `getInventory().getAccessibleSlotsFromSide(...)` 即抛出空指针，异常沿事件总线向上传播，服务器直接退出。

- **触发条件**：导管的外部连接未被重建（`AbstractConduit.onNeighborBlockChange` 只在外部连接集合变化时标记脏），而该位置的方块已换成非容器方块。物品导管默认抽取模式为 `INPUT`，且抽取红石模式缺省为 `ON`（需要红石信号），因此该崩溃只在供能且容器被替换时出现，属低频但必然复现的状态型故障。
- **拦截点**：`transferItems()` 的 `HEAD`，判定为失效时整体返回 `false`，与 EnderIO 自身「没有可抽容器」的语义一致，同时覆盖该方法内全部容器解引用。
- **不改动 `isInvalid()`**：该判定还被 GUI、网络路由与 `getInventoryRecheck()` 使用，修改语义会扩大到面板扫描路径。
- **判定与日志分离**：判定在 `ConduitGuard`（纯函数，可脱离 EnderIO 单测），混入类只负责取值与记日志；跳过提示只输出一次，避免坏状态长期存在时刷屏。
- **已知残留**：`insertItem()` 的有限过滤器分支、`canExtractItem()` 的过滤器路径与聊天栏的容器名显示仍可能解引用空容器，本次只按崩溃栈收敛抽取路径。

---

## 配置说明

配置文件：`config/HorizonFix.cfg`（首次启动自动生成）。

<details>
<summary>点击展开完整配置项说明</summary>

### `opisBroadcast` / `opisOnDemand`
| 键 | 默认值 | 说明 |
|---|---|---|
| `opisBroadcast.enabled` | `true` | 首次使用提示与每 5 分钟累计时长播报 |
| `opisOnDemand.enabled` | `true` | 无人使用 Opis 时停用四个实时分析段 |

### `keepalive`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 主线程停顿保活总开关 |
| `stallThresholdMs` | `5000` | 主线程空闲多少毫秒后判定为停顿（1000–60000） |
| `keepAliveIntervalMs` | `3000` | 停顿期间补发心跳的间隔（200–10000），须远小于 20 秒读超时 |
| `logOnStall` | `true` | 停顿结束时输出一条汇总日志 |
| `notifyOnResume` | `true` | 停顿结束后向在线玩家发送聊天提示 |
| `notifyResumeMinMs` | `10000` | 触发提示的最短停顿时长（1000–300000） |
| `debugCommand` | `false` | 注册 `/horizonfix stall <秒>` 停顿模拟命令，**生产环境务必保持关闭** |

### `crucible`
| 键 | 默认值 | 说明 |
|---|---|---|
| `portalFix` | `true` | 在 Crucible 的 `transferPlayerToDimension` 期间临时启用 `findingSpawnPoint`，修复与 Hodgepodge `preventEntityChunkLoading=true` 冲突导致的传送门死锁 |

### `ae2`
| 键 | 默认值 | 说明 |
|---|---|---|
| `denyDrawerController` | `true` | 禁止存储总线读取抽屉管理器及其从站 |
| `denyDrawers` | `false` | 是否同时禁止读取单个抽屉方块 |
| `notifyPlayers` | `true` | 拦截生效时向附近玩家发送聊天提示 |
| `explodeOnPlace` | `true` | 存储总线与抽屉管理器以任意顺序结合时立即引爆并释放污染 |
| `explosionPower` | `4.0` | 爆炸强度（`0` 表示只清除方块不爆炸） |
| `explosionPollution` | `30000000` | 追加到所在区块的 GT 污染量（未安装 GT 时忽略） |

### `grave`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 墓碑落点修正总开关 |
| `avoidLiquid` | `true` | 落点位于液体内时重新选点 |
| `rescueMissing` | `true` | 未找到落点时自动补选坐标 |
| `singlePerTick` | `true` | 同一玩家同一 tick 只生成一座墓碑 |
| `searchRadius` | `8` | 选点搜索半径（方块） |
| `requireSupport` | `true` | 第一轮搜索要求下方为实体方块 |
| `diagnosticLimit` | `16` | 单次启动输出的墓碑诊断日志条数上限（`0` 关闭） |

### `graveTracker`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 墓碑追踪与 `/graves` 命令总开关 |
| `notifyOnPlace` | `true` | 放置时聊天栏提示坐标 |
| `notifyOnLogin` | `true` | 登录时提醒未取走的墓碑 |
| `loginLimit` | `3` | 登录时最多直接列出的墓碑数量 |

### `graveRecovery`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 墓碑未能生成时自动返还物品至背包 |
| `removeDroppedItems` | `true` | 返还时清理地面上的同一批掉落物 |
| `removeGraveBackup` | `true` | 返还后删除本次失败放置产生的 `-grave-` 备份 |

### `deathSnapshot`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 清理被取消死亡产生的 OpenBlocks 快照 |
| `logCleanup` | `true` | 记录快照清理日志 |
| `logCanceled` | `true` | 记录被取消死亡的伤害源、攻击者与血量 |

### `wirelessredstone`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 无线红石附加数据补建总开关 |
| `repairOnLogin` | `true` | 登录时也执行补建 |
| `logLoginRepair` | `false` | 登录路径补建输出 INFO 日志 |
| `logDimensionRepair` | `true` | 跨维度路径补建输出 INFO 日志 |

### `enderioConduitNpe`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 物品导管外部容器失效时的抽取拦截总开关；关闭后 `MixinEnderIONetworkedInventory` 不装载 |

### `randomThingsIconNpe`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | RandomThings 能量分配器渲染时对缺失方块实体与空朝向做判空的总开关；仅物理客户端加载，关闭后 `MixinRandomThingsEnergyDistributor` 不装载。未安装 RandomThings 时同样不装载 |

### `thaumonomiconFakePlayer`
| 键 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 假玩家使用魔导手册时跳过研究同步与要素同步发包的总开关；关闭后 `MixinThaumonomicon` 不装载。未安装 Thaumcraft 时同样不装载 |

### `meteor`
| 键 | 默认值 | 说明 |
|---|---|---|
| `fastExplosion` | `true` | 跳过坠星爆炸的方块射线，只结算实体伤害；关闭后恢复原版 `createExplosion` |
| `batchPlacement` | `true` | 坠星落点直写区块段并统一重光照；关闭后恢复逐块 `placeBlockAt` |
| `batchResend` | `true` | 落点收尾时向 512 格内玩家重发受影响区块；关闭后新方块在客户端下次刷新时才出现 |
| `occlusion` | `false` | 爆炸伤害是否按未遮挡射线比例缩放；洞穴或掩体内落点建议打开，开阔地形无需 |

### `extrautils` / `botania` / `mrtjp` / `worldgen`
| 配置项 | 默认值 | 说明 |
|---|---|---|
| `extrautils.divisionSigil` | `false` | 分割徽章混合服务端适配（GTNH 2.9.0 请设为 `true`） |
| `extrautils.trashCan` | `true` | 垃圾桶读档后重扫库存 |
| `botania.specialFlower` | `true` | 特殊花亮度查询防 NPE |
| `mrtjp.blockUpdate` | `true` | 活跃区块集合防载入未加载区块 |
| `worldgen.enabled` | `false` | 开启级联世界生成诊断日志（默认关闭，仅排查卡顿源时临时开启） |
| `worldgen.logLimit` | `16` | 级联生成诊断日志条数上限（`0` 关闭） |

</details>

---

## 安装与回滚

1. 从 [Releases](https://github.com/Huaxidesu/HorizonFix/releases) 下载 `HorizonFix-1.14.0.jar`（或自行构建）。
2. 服务端修复：放入服务端 `mods/` 目录。客户端渲染防护：把同一 JAR 放入客户端 `mods/` 目录。仅安装服务端时 `MixinRandomThingsEnergyDistributor` 不加载，其余服务端修复正常生效。
3. 重启服务端，确认日志出现 `[HorizonFix] 适配 mixin 已启用`；客户端启动日志出现 `[HorizonFix] 客户端适配 mixin 已启用` 且包含 `MixinRandomThingsEnergyDistributor`。

**回滚**：删除服务端 `mods/` 中的 jar 并重启即可；如需清理数据，可一并删除 `config/HorizonFix.cfg`、`config/HorizonFix-graves.txt` 与 `config/HorizonFix-returns.dat`。

---

## 构建

需要 **JDK 8** 与网络连接（依赖 GTNH ForgeGradle 1.2.13 及 Overmind / GTNH Maven 仓库）：

```bash
export JAVA_HOME=<JDK 8 路径>
./gradlew.in build
```

产物位于 `build/libs/HorizonFix-1.14.0.jar`。

> **注意事项**：
> - `manifest` 中禁止添加 `ModSide` 属性，否则 GTNH 的 JarJar 在 Java 17+ 环境下读取该属性会抛出 `IllegalAccessError`。
> - 仓库配置须保留 `https://gregtech.overminddl1.com/` 以解析 Forge 1.7.10 的 `scala-xml` 依赖。
