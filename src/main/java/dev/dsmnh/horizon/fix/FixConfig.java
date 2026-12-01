package dev.dsmnh.horizon.fix;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 统一配置。
 *
 * <p>每一项修复都有独立开关，关闭后对应的监听逻辑直接返回，行为与未安装本模组一致。
 * 配置读取失败时全部使用默认值，不影响服务端启动。</p>
 */
public class FixConfig {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /** 墓碑修正总开关。 */
    public static boolean graveEnabled = true;

    /** 原落点在液体内部时重新选点（缺陷 A）。 */
    public static boolean graveAvoidLiquid = true;

    /** OpenBlocks 没有找到落点时补一个（缺陷 B）。 */
    public static boolean graveRescueMissing = true;

    /** 同一玩家在同一 tick 内只生成一座墓碑。 */
    public static boolean graveSinglePerTick = true;

    /** 搜索半径，按方块计。 */
    public static int graveSearchRadius = 8;

    /** 第一轮搜索要求下方有实体方块，避免墓碑悬空。 */
    public static boolean graveRequireSupport = true;

    /** 诊断日志条数上限，0 表示关闭。 */
    public static int graveDiagnosticLimit = 16;

    /** 墓碑位置记录与提醒总开关。 */
    public static boolean graveTrackerEnabled = true;

    /** 墓碑放置时给玩家发一条带坐标的提示。 */
    public static boolean graveTrackerNotifyPlace = true;

    /** 玩家登录时提醒未取走的墓碑。 */
    public static boolean graveTrackerNotifyLogin = true;

    /** 登录时最多直接列出几座墓碑，超出则只给数量提示。 */
    public static int graveTrackerLoginLimit = 3;

    /** 墓碑未能生成时自动把物品放回玩家背包。 */
    public static boolean graveRecoveryEnabled = true;

    /** 自动返还时移除 OpenBlocks 丢到地面的同一批物品，避免复制。 */
    public static boolean graveRecoveryRemoveDropped = true;

    /** 自动返还后删除本次失败放置留下的备份，避免 {@code /ob_inventory restore} 再复制一份。 */
    public static boolean graveRecoveryRemoveBackup = true;

    /** 被取消的死亡是否清理 OpenBlocks 背包快照。 */
    public static boolean deathSnapshotEnabled = true;

    /** 清理时是否输出日志。 */
    public static boolean deathSnapshotLog = true;

    /** 死亡被取消时是否输出伤害源、攻击者与当前血量。 */
    public static boolean deathSnapshotLogCanceled = true;

    /** 无线红石附加数据补建总开关。 */
    public static boolean wrEnabled = true;

    /** 玩家登录时补建表项。 */
    public static boolean wrRepairOnLogin = true;

    /** 登录路径的补建是否打 INFO 日志（默认只打 DEBUG，避免刷屏）。 */
    public static boolean wrLogLoginRepair = false;

    /** 跨维度路径的补建是否打 INFO 日志（这是真正有诊断价值的一类）。 */
    public static boolean wrLogDimensionRepair = true;

    /** 是否记录区块填充期间触发的相邻区块载入（默认关闭，仅排查卡顿源时临时开启）。 */
    public static boolean worldgenDiagnosticEnabled = false;

    /** 单次启动最多输出多少条级联世界生成日志。 */
    public static int worldgenDiagnosticLimit = 16;

    /** ExtraUtilities 分割徽章激活与仪式修复（GTNH 2.9.1+ 已由 Hodgepodge 2.7.223 官方内置修复，默认关闭以避免冲突）。 */
    public static boolean extraUtilsDivisionSigil = false;

    /** ExtraUtilities 垃圾桶读档后重扫库存修复。 */
    public static boolean extraUtilsTrashCan = true;

    /** Botania 特殊花亮度查询空指针修复。 */
    public static boolean botaniaSpecialFlower = true;

    /** MrTJPCore 活跃区块集合防载入修复。 */
    public static boolean mrtjpBlockUpdate = true;

    /** 禁止存储总线读取抽屉管理器（含其下属从站）。 */
    public static boolean storageBusDenyDrawerController = true;

    /** 禁止存储总线读取单个抽屉方块。 */
    public static boolean storageBusDenyDrawers = false;

    /** 拦截生效时向附近玩家发送聊天提示。 */
    public static boolean storageBusNotifyPlayers = true;

    /** 玩家把存储总线贴到抽屉管理器上时立即引爆该抽屉管理器。 */
    public static boolean storageBusExplodeOnPlace = true;

    /** 爆炸强度，取值对应 GT 机器爆炸的强度表（1.0 为低压机器，4.0 与一个 TNT 相当）。 */
    public static double storageBusExplosionPower = 4.0D;

    /** 爆炸向所在区块追加的污染量，GT 未安装时忽略。 */
    public static int storageBusExplosionPollution = 30000000;

    /** Crucible 传送门区块加载死锁修复。 */
    public static boolean cruciblePortalFix = true;

    /** 沉浸整理与 VendingMachine 团队钱包字段兼容修复。 */
    public static boolean bogoSorterTeamWalletFix = true;

    /** 主线程停顿保活总开关。 */
    public static boolean keepAliveEnabled = true;

    /** 主线程停顿多少毫秒后开始补发心跳。 */
    public static int keepAliveStallThresholdMs = 5000;

    /** 补发心跳的间隔，单位毫秒。 */
    public static int keepAliveIntervalMs = 3000;

    /** 停顿结束时是否输出一条汇总日志。 */
    public static boolean keepAliveLogOnStall = true;

    /** 停顿结束后是否向全服发一条恢复提示。 */
    public static boolean keepAliveNotifyOnResume = true;

    /** 达到多少毫秒的停顿才发恢复提示。 */
    public static int keepAliveNotifyResumeMinMs = 10000;

    /** 是否注册停顿模拟命令 /horizonfix stall。 */
    public static boolean keepAliveDebugCommand = false;

    /** Opis 使用计时与公屏播报。 */
    public static boolean opisBroadcastEnabled = true;

    /** Opis 按需采集：无人使用时停用实时分析段。 */
    public static boolean opisOnDemandEnabled = true;

    /** EnderIO 物品导管在外部容器失效时跳过抽取，避免整条 tick 循环被空指针中断。 */
    public static boolean enderioConduitNpeGuard = true;

    /** 坠星爆炸跳过方块射线，只结算实体伤害与击退。 */
    public static boolean meteorFastExplosion = true;

    /** 坠星落点改为直写区块段，收尾统一重光照。 */
    public static boolean meteorBatchPlacement = true;

    /** 批量写入后向附近玩家重发区块数据，保证客户端立刻看到新方块。 */
    public static boolean meteorBatchResend = true;

    /** 坠星爆炸是否按方块遮蔽折算伤害；关闭时密度恒为 1，适合空旷地形。 */
    public static boolean meteorBlastOcclusion = false;

    /** AE2FC 流体接口等容器每次同步都向每个观察者重发整份流体表，拦住重复与阻塞的发送。 */
    public static boolean ae2fcFluidSyncGuard = true;

    /** 同一玩家两次流体同步之间的最小间隔（tick），0 表示不节流。 */
    public static int ae2fcFluidSyncMinTicks = 2;

    /** 单次发送耗时达到该值（毫秒）即判定为阻塞，向该玩家停发一段时间。 */
    public static int ae2fcFluidSyncStallMs = 200;

    /** 判定阻塞后向该玩家停发的 tick 数。 */
    public static int ae2fcFluidSyncCooldownTicks = 100;

    public static void load(File file) {
        if (file == null) return;
        Configuration cfg = new Configuration(file);
        try {
            cfg.load();

            graveEnabled = cfg.getBoolean(
                    "enabled",
                    "grave",
                    graveEnabled,
                    "Master switch for the grave placement fix.");
            graveAvoidLiquid = cfg.getBoolean(
                    "avoidLiquid",
                    "grave",
                    graveAvoidLiquid,
                    "Relocate the grave when OpenBlocks picked a spot inside lava or water.");
            graveRescueMissing = cfg.getBoolean(
                    "rescueMissing",
                    "grave",
                    graveRescueMissing,
                    "Supply a position when OpenBlocks failed to find one ('No location for grave found').");
            graveSinglePerTick = cfg.getBoolean(
                    "singlePerTick",
                    "grave",
                    graveSinglePerTick,
                    "Only one grave per player per tick. A player dying twice in the same tick otherwise "
                            + "produces two graves and duplicates the extra drops.");
            graveSearchRadius = cfg.getInt(
                    "searchRadius",
                    "grave",
                    graveSearchRadius,
                    1,
                    32,
                    "Search radius in blocks around the death point.");
            graveRequireSupport = cfg.getBoolean(
                    "requireSupport",
                    "grave",
                    graveRequireSupport,
                    "First pass requires a solid block below the grave.");
            graveDiagnosticLimit = cfg.getInt(
                    "diagnosticLimit",
                    "grave",
                    graveDiagnosticLimit,
                    0,
                    256,
                    "How many diagnostic log lines to emit per server start. 0 disables them.");

            graveTrackerEnabled = cfg.getBoolean(
                    "enabled",
                    "graveTracker",
                    graveTrackerEnabled,
                    "Remember grave positions and remind players, so graves are not left behind unnoticed.");
            graveTrackerNotifyPlace = cfg.getBoolean(
                    "notifyOnPlace",
                    "graveTracker",
                    graveTrackerNotifyPlace,
                    "Send the grave coordinates to the player in chat right after placement.");
            graveTrackerNotifyLogin = cfg.getBoolean(
                    "notifyOnLogin",
                    "graveTracker",
                    graveTrackerNotifyLogin,
                    "Remind the player of unclaimed graves when they log in.");
            graveTrackerLoginLimit = cfg.getInt(
                    "loginLimit",
                    "graveTracker",
                    graveTrackerLoginLimit,
                    1,
                    16,
                    "How many graves to list on login. Above this only the count is shown.");

            graveRecoveryEnabled = cfg.getBoolean(
                    "enabled",
                    "graveRecovery",
                    graveRecoveryEnabled,
                    "Return the items to the player when the grave could not be placed. "
                            + "Disabling it restores the old behaviour of only telling the player to ask an admin.");
            graveRecoveryRemoveDropped = cfg.getBoolean(
                    "removeDroppedItems",
                    "graveRecovery",
                    graveRecoveryRemoveDropped,
                    "Remove the loot OpenBlocks dropped on the ground after the failed placement, "
                            + "so the returned items are not duplicated.");
            graveRecoveryRemoveBackup = cfg.getBoolean(
                    "removeGraveBackup",
                    "graveRecovery",
                    graveRecoveryRemoveBackup,
                    "Delete the '-grave-' backup written for the failed placement. Restoring it with "
                            + "'/ob_inventory restore' would duplicate the returned items.");

            deathSnapshotEnabled = cfg.getBoolean(
                    "enabled",
                    "deathSnapshot",
                    deathSnapshotEnabled,
                    "Remove the inventory snapshots OpenBlocks writes for deaths that were later cancelled "
                            + "(e.g. Witchery vampires). Restoring such a snapshot would duplicate items.");
            deathSnapshotLog = cfg.getBoolean(
                    "logCleanup",
                    "deathSnapshot",
                    deathSnapshotLog,
                    "Log every cleanup of cancelled-death snapshots.");

            deathSnapshotLogCanceled = cfg.getBoolean(
                    "logCanceled",
                    "deathSnapshot",
                    deathSnapshotLogCanceled,
                    "Log damage type, attacker and health whenever a death is cancelled. "
                            + "Used to diagnose repeated cancelled deaths.");

            wrEnabled = cfg.getBoolean(
                    "enabled",
                    "wirelessredstone",
                    wrEnabled,
                    "Master switch for the WR-CBE addon NPE fix.");
            wrRepairOnLogin = cfg.getBoolean(
                    "repairOnLogin",
                    "wirelessredstone",
                    wrRepairOnLogin,
                    "Create the missing player entry on login as well. WR-CBE does this itself, "
                            + "so disabling it only saves one redundant call.");
            wrLogLoginRepair = cfg.getBoolean(
                    "logLoginRepair",
                    "wirelessredstone",
                    wrLogLoginRepair,
                    "Log login-path repairs at INFO. They are expected on every login, so they are DEBUG by default.");
            wrLogDimensionRepair = cfg.getBoolean(
                    "logDimensionRepair",
                    "wirelessredstone",
                    wrLogDimensionRepair,
                    "Log dimension-change repairs at INFO. These are the ones that used to crash the server.");

            worldgenDiagnosticEnabled = cfg.getBoolean(
                    "enabled",
                    "worldgen",
                    worldgenDiagnosticEnabled,
                    "Log chunk loads triggered while another chunk is being populated.");
            worldgenDiagnosticLimit = cfg.getInt(
                    "logLimit",
                    "worldgen",
                    worldgenDiagnosticLimit,
                    0,
                    256,
                    "Maximum number of cascading worldgen log lines per server start. 0 disables them.");

            extraUtilsDivisionSigil = cfg.getBoolean(
                    "divisionSigil",
                    "extrautils",
                    extraUtilsDivisionSigil,
                    "Fix ExtraUtilities Division Sigil activation ritual and right-click on enchantment tables/beacons under Crucible/Thermos. "
                            + "GTNH 2.9.1+ includes this fix natively in Hodgepodge (PR #1058), so it is disabled by default. "
                            + "Enable this option if running GTNH 2.9.0.");
            extraUtilsTrashCan = cfg.getBoolean(
                    "trashCan",
                    "extrautils",
                    extraUtilsTrashCan,
                    "Force ExtraUtilities Trash Can to rescan inventory after loading save.");

            botaniaSpecialFlower = cfg.getBoolean(
                    "specialFlower",
                    "botania",
                    botaniaSpecialFlower,
                    "Fix Botania special flower NPE when querying light value without TileEntity.");

            mrtjpBlockUpdate = cfg.getBoolean(
                    "blockUpdate",
                    "mrtjp",
                    mrtjpBlockUpdate,
                    "Prevent MrTJPCore from loading unloaded chunks when computing active chunk set.");

            storageBusDenyDrawerController = cfg.getBoolean(
                    "denyDrawerController",
                    "ae2",
                    storageBusDenyDrawerController,
                    "Stop AE2 storage buses from reading a Storage Drawers drawer controller. "
                            + "Every polling pass walks all connected drawers and copies each stored item stack with its NBT, "
                            + "which scales with drawer count and is the main cause of the TPS drop. "
                            + "Use an ME Interface instead of a storage bus.");
            storageBusDenyDrawers = cfg.getBoolean(
                    "denyDrawers",
                    "ae2",
                    storageBusDenyDrawers,
                    "Also stop storage buses from reading standalone drawer blocks. "
                            + "Disabled by default because a single drawer is cheap to poll.");
            storageBusNotifyPlayers = cfg.getBoolean(
                    "notifyPlayers",
                    "ae2",
                    storageBusNotifyPlayers,
                    "Send a chat hint to nearby players when a storage bus is denied.");
            storageBusExplodeOnPlace = cfg.getBoolean(
                    "explodeOnPlace",
                    "ae2",
                    storageBusExplodeOnPlace,
                    "Detonate the drawer controller the moment a player attaches a storage bus to it, "
                            + "mirroring the GT machine explosion flow: clear the block, create the explosion, then add pollution. "
                            + "Only fires on placement, never on chunk load, so existing builds survive a restart. "
                            + "The runtime read block below still applies as a fallback.");
            storageBusExplosionPower = cfg.getFloat(
                    "explosionPower",
                    "ae2",
                    (float) storageBusExplosionPower,
                    0.0F,
                    20.0F,
                    "Explosion strength, using the GT machine explosion scale: 1.0 is a low voltage machine, "
                            + "4.0 equals one block of TNT, 20.0 is the maximum GT uses. 0 disables the explosion "
                            + "while keeping the pollution and the broadcast.");
            storageBusExplosionPollution = cfg.getInt(
                    "explosionPollution",
                    "ae2",
                    storageBusExplosionPollution,
                    0,
                    1000000000,
                    "Pollution added to the chunk on detonation. GT defaults to 100000 per machine explosion; "
                            + "30000000 is 300 times that and exceeds every GT pollution threshold (smog, poison, "
                            + "vegetation death, acid rain) by more than an order of magnitude, and spreads to "
                            + "neighbouring chunks. 0 disables it. Requires GregTech.");

            cruciblePortalFix = cfg.getBoolean(
                    "portalFix",
                    "crucible",
                    cruciblePortalFix,
                    "Set destination.findingSpawnPoint=true during Crucible's transferPlayerToDimension "
                            + "to prevent Hodgepodge's EntityGuard from blocking chunk loads needed by "
                            + "portal search. Only effective when Hodgepodge's preventEntityChunkLoading is enabled.");

            bogoSorterTeamWalletFix = cfg.getBoolean(
                    "bogoSorterTeamWalletFix",
                    "bogosorter",
                    bogoSorterTeamWalletFix,
                    "Fix NoSuchFieldError in BogoSorter VendingMachineCompat.canUseTeamWallet when "
                            + "VendingMachine 0.4.105+ renamed VMConfig$TeamSettings.soloTeam to allowSoloTeamWallet.");

            keepAliveEnabled = cfg.getBoolean(
                    "enabled",
                    "keepAlive",
                    keepAliveEnabled,
                    "Keep player connections alive while the server main thread is stalled. "
                            + "Vanilla clients drop the connection after 20 seconds without receiving any packet, "
                            + "which turns a long main-thread stall (a large explosion, a world save, "
                            + "a death dump) into a mass disconnect. A watchdog thread sends keep-alive packets "
                            + "straight to each player's Netty channel while the main thread is busy.");
            keepAliveStallThresholdMs = cfg.getInt(
                    "stallThresholdMs",
                    "keepAlive",
                    keepAliveStallThresholdMs,
                    1000,
                    60000,
                    "How long the main thread must be idle, in milliseconds, before keep-alives start. "
                            + "5000 leaves room for ordinary world-save hiccups.");
            keepAliveIntervalMs = cfg.getInt(
                    "keepAliveIntervalMs",
                    "keepAlive",
                    keepAliveIntervalMs,
                    200,
                    10000,
                    "Interval between keep-alive packets, in milliseconds. Must stay well below the "
                            + "20 second client read timeout; 3000 also keeps the proxy from treating every "
                            + "packet as a ping sample.");
            keepAliveLogOnStall = cfg.getBoolean(
                    "logOnStall",
                    "keepAlive",
                    keepAliveLogOnStall,
                    "Write one summary line when a stall ends: duration, players, packets sent.");
            keepAliveNotifyOnResume = cfg.getBoolean(
                    "notifyOnResume",
                    "keepAlive",
                    keepAliveNotifyOnResume,
                    "Send a short chat notice to everyone after a stall longer than notifyResumeMinMs.");
            keepAliveNotifyResumeMinMs = cfg.getInt(
                    "notifyResumeMinMs",
                    "keepAlive",
                    keepAliveNotifyResumeMinMs,
                    1000,
                    300000,
                    "Minimum stall length, in milliseconds, before the resume notice is sent.");
            keepAliveDebugCommand = cfg.getBoolean(
                    "debugCommand",
                    "keepAlive",
                    keepAliveDebugCommand,
                    "Register every command /horizonfix stall <seconds> that blocks the main thread on purpose. "
                            + "Keep it off on production servers.");

            opisBroadcastEnabled = cfg.getBoolean(
                    "enabled",
                    "opisBroadcast",
                    opisBroadcastEnabled,
                    "Announce when a player starts using Opis, then repeat the elapsed time every five minutes. "
                            + "Each player is timed separately; closing the window or logging out ends the session.");
            opisOnDemandEnabled = cfg.getBoolean(
                    "enabled",
                    "opisOnDemand",
                    opisOnDemandEnabled,
                    "Keep Opis idle until someone actually needs it. While nobody has a window open, no sampling "
                            + "runs and no request is pending, the four realtime profiling sections are detached, "
                            + "which is what keeps an unused Opis near zero cost.");
            enderioConduitNpeGuard = cfg.getBoolean(
                    "enabled",
                    "enderioConduitNpe",
                    enderioConduitNpeGuard,
                    "Skip item extraction when the inventory a conduit points at is gone. EnderIO keeps the "
                            + "conduit connection after the block is replaced with a non-inventory tile entity, "
                            + "so the extraction path dereferenced a null inventory on every tick and the "
                            + "exception aborted the whole server tick loop.");
            meteorFastExplosion = cfg.getBoolean(
                    "fastExplosion",
                    "meteor",
                    meteorFastExplosion,
                    "Skip the block-ray pass of the meteor explosion and settle entity damage directly. The rays "
                            + "cost several hundred thousand block lookups per impact and their result is discarded "
                            + "unless meteors destroy blocks, which they do not by default.");
            meteorBatchPlacement = cfg.getBoolean(
                    "batchPlacement",
                    "meteor",
                    meteorBatchPlacement,
                    "Write meteor blocks straight into the chunk sections instead of calling setBlock per block, "
                            + "then relight each affected chunk once. A radius 22 impact otherwise places about "
                            + "48000 blocks with one neighbour notification and one light update each.");
            meteorBatchResend = cfg.getBoolean(
                    "batchResend",
                    "meteor",
                    meteorBatchResend,
                    "Resend the affected chunks to nearby players after a batched meteor impact so the new blocks "
                            + "show up immediately instead of on the next chunk refresh.");
            meteorBlastOcclusion = cfg.getBoolean(
                    "occlusion",
                    "meteor",
                    meteorBlastOcclusion,
                    "Scale meteor blast damage by the share of unobstructed rays, as the vanilla explosion does. "
                            + "Turn this on for impacts inside caves or under cover; open terrain does not need it.");
            ae2fcFluidSyncGuard = cfg.getBoolean(
                    "enabled",
                    "ae2fcFluidSync",
                    ae2fcFluidSyncGuard,
                    "Skip redundant and blocking fluid sync packets sent by the ae2fc fluid interface containers. "
                            + "They rebuild the whole fluid map and send it to every viewer on each container tick, "
                            + "and a single write that blocks the server thread stalls the server until the watchdog "
                            + "shuts it down.");
            ae2fcFluidSyncMinTicks = cfg.getInt(
                    "minTicks",
                    "ae2fcFluidSync",
                    ae2fcFluidSyncMinTicks,
                    0,
                    200,
                    "Minimum number of ticks between two fluid sync packets for the same player. 0 disables the "
                            + "throttle and leaves only the duplicate check.");
            ae2fcFluidSyncStallMs = cfg.getInt(
                    "stallMs",
                    "ae2fcFluidSync",
                    ae2fcFluidSyncStallMs,
                    50,
                    10000,
                    "A single fluid sync send that takes at least this many milliseconds counts as blocking, and "
                            + "the player stops receiving fluid sync packets for cooldownTicks.");
            ae2fcFluidSyncCooldownTicks = cfg.getInt(
                    "cooldownTicks",
                    "ae2fcFluidSync",
                    ae2fcFluidSyncCooldownTicks,
                    10,
                    12000,
                    "How many ticks a player stops receiving fluid sync packets after a blocking send.");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 读取配置失败，全部使用默认值", t);
        } finally {
            if (cfg.hasChanged()) {
                cfg.save();
            }
        }
    }
}