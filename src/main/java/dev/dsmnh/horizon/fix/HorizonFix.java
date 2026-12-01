package dev.dsmnh.horizon.fix;

import java.io.File;

import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.MinecraftForge;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppedEvent;
import cpw.mods.fml.common.eventhandler.EventBus;
import dev.dsmnh.horizon.fix.grave.CommandGraves;
import dev.dsmnh.horizon.fix.grave.CommandPermission;
import dev.dsmnh.horizon.fix.grave.GraveHandler;
import dev.dsmnh.horizon.fix.grave.GraveRecovery;
import dev.dsmnh.horizon.fix.grave.GraveTracker;
import dev.dsmnh.horizon.fix.keepalive.CommandHorizonFix;
import dev.dsmnh.horizon.fix.keepalive.StallKeepAlive;
import dev.dsmnh.horizon.fix.opis.OpisBroadcastService;
import dev.dsmnh.horizon.fix.snapshot.DeathSnapshotGuard;
import dev.dsmnh.horizon.fix.sync.FluidSyncGuard;
import dev.dsmnh.horizon.fix.sync.FluidSyncTicker;
import dev.dsmnh.horizon.fix.world.CascadeWorldgenDiagnostic;
import dev.dsmnh.horizon.fix.wr.WrNpeHandler;

/**
 * 服务端修复合集。
 *
 * <p>每个修复项都在 {@link FixConfig} 中有独立开关，关闭后对应的监听器不会被注册，
 * 运行期开销为零。所有修复都不修改目标模组的字节码，卸载 jar 即完全回滚。</p>
 */
@Mod(
        modid = HorizonFix.MODID,
        name = HorizonFix.NAME,
        version = HorizonFix.VERSION,
        acceptableRemoteVersions = "*",
        dependencies = "after:OpenBlocks;after:appliedenergistics2;after:StorageDrawers")
public class HorizonFix {

    public static final String MODID = "horizonfix";
    public static final String NAME = "Horizon Fix";
    public static final String VERSION = "@VERSION@";

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        File file = new File(event.getModConfigurationDirectory(), "HorizonFix.cfg");
        FixConfig.load(file);
        GraveTracker.get().init(event.getModConfigurationDirectory());
        GraveRecovery.get().init(event.getModConfigurationDirectory());
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        registerGrave();
        registerGraveTracker();
        registerGraveRecovery();
        registerDeathSnapshot();
        registerWirelessRedstone();
        registerWorldgenDiagnostic();
        checkAe2StorageBusGuard();
        registerDrawerControllerPlaceGuard();
        registerStallKeepAlive();
        registerFluidSyncGuard();
    }

    /**
     * 注册主线程停顿保活。
     *
     * <p>监听器只在 {@code FMLCommonHandler} 的总线上注册：{@code TickEvent} 与
     * {@code PlayerEvent} 都由该总线派发，注册到 {@code MinecraftForge.EVENT_BUS} 收不到。
     * 守护线程在服务端启动完成后才拉起，避免在世界尚未开始 tick 时误判为停顿。</p>
     */
    private void registerStallKeepAlive() {
        if (!FixConfig.keepAliveEnabled) {
            LOG.info("[HorizonFix] 主线程停顿保活已关闭");
            return;
        }
        try {
            FMLCommonHandler.instance().bus().register(new StallKeepAlive());
            LOG.info("[HorizonFix] 主线程停顿保活监听器已注册");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 主线程停顿保活注册失败，该功能不生效", t);
        }
    }

    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        try {
            StallKeepAlive.start();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 主线程停顿保活启动失败，该功能不生效", t);
        }
        if (!FixConfig.opisBroadcastEnabled && !FixConfig.opisOnDemandEnabled) {
            LOG.info("[HorizonFix] Opis 播报与按需采集均已关闭");
            return;
        }
        try {
            OpisBroadcastService.start();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] Opis 播报与按需采集启动失败，Opis 维持原有行为", t);
        }
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        try {
            StallKeepAlive.stop();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 主线程停顿保活停止时出现异常", t);
        }
        try {
            OpisBroadcastService.stop();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] Opis 播报与按需采集停止时出现异常", t);
        }
        try {
            FluidSyncGuard.reset();
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] AE2FC 流体同步守卫重置时出现异常", t);
        }
    }

    /**
     * 注册 AE2FC 流体同步守卫的 tick 推进。
     *
     * <p>发包处的拦截由三个 mixin 完成，这里只负责推进 tick 序号；两者由同一个开关控制，
     * 关闭时 mixin 不加载、监听器也不注册。</p>
     */
    private void registerFluidSyncGuard() {
        if (!FixConfig.ae2fcFluidSyncGuard) {
            LOG.info("[HorizonFix] AE2FC 流体同步守卫已关闭");
            return;
        }
        try {
            FluidSyncGuard.configure(
                    FixConfig.ae2fcFluidSyncMinTicks,
                    FixConfig.ae2fcFluidSyncStallMs,
                    FixConfig.ae2fcFluidSyncCooldownTicks);
            FMLCommonHandler.instance().bus().register(new FluidSyncTicker());
            LOG.info(
                    "[HorizonFix] AE2FC 流体同步守卫已注册：间隔 {} tick，阻塞阈值 {} ms，停发 {} tick",
                    FixConfig.ae2fcFluidSyncMinTicks,
                    FixConfig.ae2fcFluidSyncStallMs,
                    FixConfig.ae2fcFluidSyncCooldownTicks);
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] AE2FC 流体同步守卫注册失败，该功能不生效", t);
        }
    }

    /**
     * 注册「先有存储总线、后放抽屉管理器」方向的爆炸判定。
     *
     * <p>反方向（先有抽屉管理器、后贴存储总线）由 {@code MixinAe2CableBusPlacement} 覆盖，
     * 两者合起来才构成完整规则。</p>
     */
    private void registerDrawerControllerPlaceGuard() {
        if (!FixConfig.storageBusExplodeOnPlace) {
            LOG.info("[HorizonFix] 抽屉管理器放置爆炸已关闭");
            return;
        }
        if (!Loader.isModLoaded("appliedenergistics2") || !Loader.isModLoaded("StorageDrawers")) {
            LOG.info("[HorizonFix] 未检测到 AppliedEnergistics2 或 StorageDrawers，抽屉管理器放置爆炸不注册");
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.register(new dev.dsmnh.horizon.fix.ae2.DrawerControllerPlaceGuard());
            LOG.info("[HorizonFix] 抽屉管理器放置爆炸已注册（存储总线贴附方向由 mixin 负责）");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 抽屉管理器放置爆炸注册失败，该方向不生效", t);
        }
    }

    /** 确认存储总线拦截的 mixin 已注入，注入失败时明确告警，避免误以为生效。 */
    private void checkAe2StorageBusGuard() {
        if (!FixConfig.storageBusDenyDrawerController && !FixConfig.storageBusDenyDrawers) {
            LOG.info("[HorizonFix] 存储总线拦截已关闭");
            return;
        }
        if (!Loader.isModLoaded("appliedenergistics2") || !Loader.isModLoaded("StorageDrawers")) {
            LOG.info("[HorizonFix] 未检测到 AppliedEnergistics2 或 StorageDrawers，存储总线拦截不注册");
            return;
        }
        dev.dsmnh.horizon.fix.ae2.StorageDrawerBlocker.beginSelfTest();
        try {
            // 直接构造一个抽屉管理器，走一遍 AE2 的取处理器入口：返回拦截器即说明注入生效
            TileEntity probe = (TileEntity) Class
                    .forName("com.jaquadro.minecraft.storagedrawers.block.tile.TileEntityController")
                    .newInstance();
            boolean blocked = dev.dsmnh.horizon.fix.ae2.StorageDrawerBlocker.verifySilently(probe);
            Object handler = appeng.api.AEApi.instance().registries().externalStorage().getHandler(
                    probe,
                    net.minecraftforge.common.util.ForgeDirection.UNKNOWN,
                    appeng.util.item.AEItemStackType.ITEM_STACK_TYPE,
                    new appeng.api.networking.security.MachineSource(null));
            boolean intercepted = handler == dev.dsmnh.horizon.fix.ae2.StorageDrawerBlocker.INSTANCE;
            if (blocked && intercepted) {
                LOG.info("[HorizonFix] 存储总线拦截已生效（抽屉管理器={}，单个抽屉={}）",
                        FixConfig.storageBusDenyDrawerController ? "禁止" : "允许",
                        FixConfig.storageBusDenyDrawers ? "禁止" : "允许");
            } else {
                LOG.warn("[HorizonFix] 存储总线拦截未生效（判定={}，入口={}），请检查 mixin 是否注入",
                        blocked, intercepted);
            }
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 存储总线拦截自检失败，无法确认是否生效", t);
        } finally {
            dev.dsmnh.horizon.fix.ae2.StorageDrawerBlocker.endSelfTest();
        }
    }

    private void registerGrave() {
        if (!FixConfig.graveEnabled) {
            LOG.info("[HorizonFix] 墓碑修正已关闭");
            return;
        }
        if (!Loader.isModLoaded("OpenBlocks")) {
            LOG.info("[HorizonFix] 未检测到 OpenBlocks，墓碑修正不注册");
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.register(new GraveHandler());
            LOG.info("[HorizonFix] 墓碑修正已注册");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] 墓碑修正注册失败，该功能不生效", t);
        }
    }

    private void registerGraveTracker() {
        if (!FixConfig.graveTrackerEnabled) {
            LOG.info("[HorizonFix] 墓碑位置提醒已关闭");
            return;
        }
        if (!Loader.isModLoaded("OpenBlocks")) {
            LOG.info("[HorizonFix] 未检测到 OpenBlocks，墓碑位置提醒不注册");
            return;
        }
        GraveTracker tracker = GraveTracker.get();
        MinecraftForge.EVENT_BUS.register(tracker);
        FMLCommonHandler.instance().bus().register(tracker);
        LOG.info("[HorizonFix] 墓碑位置提醒已注册");
    }

    private void registerGraveRecovery() {
        if (!FixConfig.graveRecoveryEnabled && !FixConfig.graveTrackerEnabled) {
            LOG.info("[HorizonFix] 墓碑失败后的处理已关闭");
            return;
        }
        if (!Loader.isModLoaded("OpenBlocks")) {
            LOG.info("[HorizonFix] 未检测到 OpenBlocks，墓碑失败处理不注册");
            return;
        }
        GraveRecovery recovery = GraveRecovery.get();
        MinecraftForge.EVENT_BUS.register(recovery);
        FMLCommonHandler.instance().bus().register(recovery);
        LOG.info(
                "[HorizonFix] 墓碑失败{}已注册",
                FixConfig.graveRecoveryEnabled ? "自动返还" : "提示");
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        registerKeepAliveCommand(event);
        if (!FixConfig.graveTrackerEnabled) return;
        try {
            event.registerServerCommand(new CommandGraves());
            CommandPermission.allowEveryone("bukkit.command.graves");
            CommandPermission.resetAttempts();
            CommandPermission.ensureNoPermission("graves");
            LOG.info("[HorizonFix] 命令 /graves 已注册（权限节点 bukkit.command.graves）");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] /graves 命令注册失败，可能是命令名冲突", t);
        }
    }

    /**
     * 注册 {@code /horizonfix}。
     *
     * <p>命令本身始终注册：{@code opis} 子命令用于查询其他已接入的采样器，与保活、播报和按需采集
     * 的开关无关；{@code stall} 子命令由 {@code keepAlive.debugCommand} 单独控制。</p>
     */
    private void registerKeepAliveCommand(FMLServerStartingEvent event) {
        try {
            event.registerServerCommand(new CommandHorizonFix());
            LOG.info("[HorizonFix] 命令 /horizonfix 已注册");
        } catch (Throwable t) {
            LOG.warn("[HorizonFix] /horizonfix 命令注册失败，可能是命令名冲突", t);
        }
    }

    private void registerDeathSnapshot() {
        if (!FixConfig.deathSnapshotEnabled) {
            LOG.info("[HorizonFix] 被取消死亡的快照清理已关闭");
            return;
        }
        if (!Loader.isModLoaded("OpenBlocks")) {
            LOG.info("[HorizonFix] 未检测到 OpenBlocks，快照清理不注册");
            return;
        }
        MinecraftForge.EVENT_BUS.register(new DeathSnapshotGuard());
        LOG.info("[HorizonFix] 被取消死亡的快照清理已注册");
    }

    private void registerWorldgenDiagnostic() {
        if (!FixConfig.worldgenDiagnosticEnabled || FixConfig.worldgenDiagnosticLimit <= 0) {
            LOG.info("[HorizonFix] 级联世界生成诊断已关闭");
            return;
        }
        MinecraftForge.EVENT_BUS.register(new CascadeWorldgenDiagnostic(FixConfig.worldgenDiagnosticLimit));
        LOG.info("[HorizonFix] 级联世界生成诊断已注册");
    }

    private void registerWirelessRedstone() {
        if (!FixConfig.wrEnabled) {
            LOG.info("[HorizonFix] 无线红石补建已关闭");
            return;
        }
        WrNpeHandler handler = new WrNpeHandler();
        if (!handler.arm()) {
            return;
        }
        EventBus fmlBus = FMLCommonHandler.instance().bus();
        fmlBus.register(handler);
        if (MinecraftForge.EVENT_BUS != fmlBus) {
            MinecraftForge.EVENT_BUS.register(handler);
        }
        LOG.info("[HorizonFix] 无线红石补建已注册");
    }
}