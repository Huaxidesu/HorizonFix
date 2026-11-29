package dev.dsmnh.horizon.fix.mixin;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修复 Inventory Bogo Sorter 与新版 VendingMachine 联动时的 {@code NoSuchFieldError} 崩溃。
 *
 * <p>VendingMachine 0.4.105+ 将 {@code VMConfig$TeamSettings.soloTeam} 更名为
 * {@code allowSoloTeamWallet}，而 BogoSorter 1.3.55~1.4.0 仍直接访问旧字段，
 * 导致玩家在沉浸整理界面切换自动存币设置时触发服务端崩溃。</p>
 */
@Mixin(targets = "com.cleanroommc.bogosorter.compat.VendingMachineCompat", remap = false)
public class MixinBogoSorterVendingMachine {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    private static boolean reflectionInitialized = false;
    private static boolean loggedError = false;
    private static Method getTeamByPlayerMethod;
    private static Method getMembersMethod;
    private static Field vmTeamField;
    private static Field soloTeamField;

    private static synchronized void initReflection() throws Exception {
        if (reflectionInitialized) {
            return;
        }
        Class<?> teamManagerClass = Class.forName("com.gtnewhorizon.gtnhlib.teams.TeamManager");
        getTeamByPlayerMethod = teamManagerClass.getMethod("getTeamByPlayer", UUID.class);

        Class<?> teamClass = Class.forName("com.gtnewhorizon.gtnhlib.teams.Team");
        getMembersMethod = teamClass.getMethod("getMembers");

        Class<?> vmConfigClass = Class.forName("com.cubefury.vendingmachine.VMConfig");
        vmTeamField = vmConfigClass.getField("team");

        Class<?> teamSettingsClass = Class.forName("com.cubefury.vendingmachine.VMConfig$TeamSettings");
        try {
            soloTeamField = teamSettingsClass.getField("allowSoloTeamWallet");
        } catch (NoSuchFieldException ignored) {
            soloTeamField = teamSettingsClass.getField("soloTeam");
        }
        reflectionInitialized = true;
    }

    @Inject(
            method = "canUseTeamWallet(Lnet/minecraft/entity/player/EntityPlayerMP;)Z",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0)
    private static void horizonfix$fixTeamWalletCheck(EntityPlayerMP player, CallbackInfoReturnable<Boolean> cir) {
        if (player == null) {
            cir.setReturnValue(false);
            return;
        }
        try {
            initReflection();
            Object team = getTeamByPlayerMethod.invoke(null, player.getUniqueID());
            if (team == null) {
                cir.setReturnValue(false);
                return;
            }
            Object teamSettings = vmTeamField.get(null);
            if (teamSettings != null && soloTeamField.getBoolean(teamSettings)) {
                cir.setReturnValue(true);
                return;
            }
            Object membersObj = getMembersMethod.invoke(team);
            boolean multiMember = membersObj instanceof Set<?> && ((Set<?>) membersObj).size() > 1;
            cir.setReturnValue(multiMember);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                LOG.warn("[HorizonFix] 修复 BogoSorter 团队钱包判定失败，已安全回退为 false", t);
            }
            cir.setReturnValue(false);
        }
    }
}
