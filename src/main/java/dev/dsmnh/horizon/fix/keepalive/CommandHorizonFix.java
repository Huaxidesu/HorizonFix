package dev.dsmnh.horizon.fix.keepalive;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import dev.dsmnh.horizon.fix.FixConfig;
import dev.dsmnh.horizon.fix.opis.OpisQuery;
import dev.dsmnh.horizon.fix.sync.FluidSyncGuard;

/**
 * {@code /horizonfix}：保活模块的状态查询与停顿模拟。
 *
 * <p>状态查询对管理员开放；停顿模拟只在 {@code keepAlive.debugCommand} 打开时可用，
 * 且限制在 1 到 120 秒之间，避免误操作把主线程长时间占死。</p>
 */
public class CommandHorizonFix extends CommandBase {

    /** 停顿模拟允许的最长秒数。 */
    private static final int MAX_STALL_SECONDS = 120;

    @Override
    public String getCommandName() {
        return "horizonfix";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/horizonfix keepalive | /horizonfix opis | /horizonfix fluid | /horizonfix stall <秒>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }

        String action = args[0].toLowerCase();
        if ("keepalive".equals(action) || "status".equals(action)) {
            status(sender);
            return;
        }
        if ("opis".equals(action)) {
            opis(sender);
            return;
        }
        if ("fluid".equals(action)) {
            fluid(sender);
            return;
        }
        if ("stall".equals(action)) {
            stall(sender, args);
            return;
        }
        sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
    }

    private void status(ICommandSender sender) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.YELLOW + "[HorizonFix] " + EnumChatFormatting.RESET + "保活状态"));
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.GRAY + " 开关：" + (FixConfig.keepAliveEnabled ? "开启" : "关闭")
                        + "，线程：" + (StallKeepAlive.isWorkerAlive() ? "运行中" : "未运行")));
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.GRAY + " 距上次 tick：" + StallKeepAlive.idleMillis() + " 毫秒，阈值 "
                        + FixConfig.keepAliveStallThresholdMs + " 毫秒，间隔 "
                        + FixConfig.keepAliveIntervalMs + " 毫秒"));
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.GRAY + " 在线快照：" + StallKeepAlive.onlineCount() + " 人，累计停顿 "
                        + StallKeepAlive.stallTotal() + " 次，累计补发 " + StallKeepAlive.sentTotal() + " 条"));
    }

    /**
     * 只读查询当前子服正在运行的采样与 Opis 活动。
     *
     * <p>结果仅回复执行者，不触发采集；处于休眠的 Opis 保持休眠。</p>
     */
    private void opis(ICommandSender sender) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.YELLOW + "[HorizonFix] " + EnumChatFormatting.RESET + "采样状态快照"));
        try {
            for (String line : OpisQuery.lines(System.currentTimeMillis())) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GRAY + line));
            }
        } catch (Throwable t) {
            sender.addChatMessage(new ChatComponentText(
                    EnumChatFormatting.RED + "[HorizonFix] 读取采样状态失败：" + t));
        }
    }

    /** 只读查询 AE2FC 流体同步守卫的累计数据。 */
    private void fluid(ICommandSender sender) {
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.YELLOW + "[HorizonFix] " + EnumChatFormatting.RESET + "流体同步守卫"));
        try {
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GRAY + " " + FluidSyncGuard.summary()));
        } catch (Throwable t) {
            sender.addChatMessage(new ChatComponentText(
                    EnumChatFormatting.RED + "[HorizonFix] 读取流体同步状态失败：" + t));
        }
    }

    private void stall(ICommandSender sender, String[] args) {
        if (!FixConfig.keepAliveDebugCommand) {
            sender.addChatMessage(new ChatComponentText(
                    EnumChatFormatting.RED + "[HorizonFix] 停顿模拟未启用，请把 HorizonFix.cfg 的 keepAlive.debugCommand 设为 true"));
            return;
        }
        if (args.length < 2) {
            sender.addChatMessage(new ChatComponentText(getCommandUsage(sender)));
            return;
        }

        int seconds;
        try {
            seconds = Integer.parseInt(args[1]);
        } catch (Throwable t) {
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "[HorizonFix] 秒数不是整数"));
            return;
        }
        if (seconds < 1 || seconds > MAX_STALL_SECONDS) {
            sender.addChatMessage(new ChatComponentText(
                    EnumChatFormatting.RED + "[HorizonFix] 秒数须在 1 到 " + MAX_STALL_SECONDS + " 之间"));
            return;
        }

        String thread = Thread.currentThread().getName();
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.YELLOW + "[HorizonFix] " + EnumChatFormatting.RESET + "在 " + thread
                        + " 上停顿 " + seconds + " 秒"));
        try {
            StallKeepAlive.stallNow(seconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        sender.addChatMessage(new ChatComponentText(
                EnumChatFormatting.GREEN + "[HorizonFix] 停顿结束，当前距上次 tick " + StallKeepAlive.idleMillis()
                        + " 毫秒"));
    }
}