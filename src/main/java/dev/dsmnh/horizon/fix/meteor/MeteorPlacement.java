package dev.dsmnh.horizon.fix.meteor;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S21PacketChunkData;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dev.dsmnh.horizon.fix.FixConfig;

/**
 * 把陨石落点的成千上万次方块写入合并成「直写区块段 + 每区块一次重光照」。
 *
 * <p>原版经由 {@code ItemBlock.placeBlockAt} 逐块调用 {@code World.setBlock(..., 3)}，
 * 每次都会通知六个邻居、派发 Bukkit 的方块物理事件、并各自重算一遍光照。
 * 半径 22 的陨石在空矿场上落满约四万八千块，这些工作全部挤在同一个 tick 内。</p>
 *
 * <p>这里改为直接写入 {@code ExtendedBlockStorage}：方块与元数据各一次数组赋值，
 * 受影响区块在结束时统一重算一次天空光并向附近玩家重发一次区块包。
 * 落点位置在 {@code createMeteorImpact} 的循环里已被判定为空气，因此不存在需要
 * 破坏旧方块或清理旧方块实体的情形。</p>
 */
public final class MeteorPlacement {

    private static final Logger LOG = LogManager.getLogger("HorizonFix");

    /**
     * 整区块重发使用的段掩码。
     *
     * <p>{@code S21PacketChunkData} 的载荷按「16 个段 × 5 种数组」逐段复制，每一段都要求
     * 掩码里对应位为 1；掩码为 0 时载荷只剩 256 字节生物群系数据，客户端
     * {@code Chunk.fillChunk} 会把该区块 16 个段全部置空，表现为区块在游戏内消失、
     * 必须重新进服才恢复。原版首包（{@code S26PacketMapChunkBulk}）用的正是全段掩码。</p>
     */
    private static final int FULL_SECTION_MASK = 0xFFFF;

    /** 收集期间被写入过的区块，按区块坐标去重。 */
    private static Map<Long, Chunk> dirty;

    private static int written;
    private static int fellBack;
    private static int droppedNoChunk;
    private static int droppedRange;

    private MeteorPlacement() {
    }

    /** 一次陨石落点开始前清空收集状态。 */
    public static void begin() {
        dirty = new LinkedHashMap<Long, Chunk>();
        written = 0;
        fellBack = 0;
        droppedNoChunk = 0;
        droppedRange = 0;
    }

    /** 当前是否处于批量收集状态。 */
    public static boolean collecting() {
        return dirty != null;
    }

    /** 写入一块；带方块实体的方块回落原版慢路径。返回原版语义下的「已放置」。 */
    public static boolean place(World world, ItemStack stack, int x, int y, int z) {
        if (world == null || world.isRemote || stack == null) {
            return false;
        }
        if (!(stack.getItem() instanceof ItemBlock)) {
            return false;
        }
        ItemBlock item = (ItemBlock) stack.getItem();
        Block block = item.field_150939_a;
        int meta = stack.getItemDamage();
        if (block == null) {
            return false;
        }
        if (block.hasTileEntity(meta)) {
            fellBack++;
            return item.placeBlockAt(stack, null, world, x, y, z, 0, 0, 0, 0, meta);
        }
        write(world, x, y, z, block, meta);
        return true;
    }

    /** 由 {@code setGTOresNaturalIfNeeded} 内的 {@code World.setBlock} 调用，只更新元数据。 */
    public static boolean overwrite(World world, int x, int y, int z, Block block, int meta) {
        if (world == null || world.isRemote || block == null) {
            return false;
        }
        write(world, x, y, z, block, meta);
        return true;
    }

    private static void write(World world, int x, int y, int z, Block block, int meta) {
        if (y < 0 || y > 255) {
            droppedRange++;
            return;
        }
        int cx = x >> 4;
        int cz = z >> 4;
        Chunk chunk = world.getChunkFromChunkCoords(cx, cz);
        if (chunk == null) {
            droppedNoChunk++;
            return;
        }
        ExtendedBlockStorage[] storage = chunk.getBlockStorageArray();
        int section = y >> 4;
        ExtendedBlockStorage ebs = storage[section];
        if (ebs == null) {
            if (block == Blocks.air) {
                return;
            }
            ebs = new ExtendedBlockStorage(section << 4, !world.provider.hasNoSky);
            storage[section] = ebs;
        }
        ebs.func_150818_a(x & 15, y & 15, z & 15, block);
        ebs.setExtBlockMetadata(x & 15, y & 15, z & 15, meta);
        written++;
        if (dirty != null) {
            dirty.put(Long.valueOf(key(cx, cz)), chunk);
        }
    }

    private static long key(int cx, int cz) {
        return ((long) cx & 0xFFFFFFFFL) << 32 | ((long) cz & 0xFFFFFFFFL);
    }

    /**
     * 结束收集：每个受影响区块重算一次光照，然后向附近玩家重发区块数据。
     *
     * <p>重发必须使用增量语义（{@code forceUpdate=false}）：该标志为真时客户端
     * {@code NetHandlerPlayClient.handleChunkData} 会先调 {@code doPreChunk(..., true)}，
     * 由 {@code ChunkProviderClient.loadChunk} 新建一个 {@code Chunk} 顶替旧区块，
     * 旧区块里的方块实体随之整体丢弃，而服务端并不会跟着补发 {@code S35PacketUpdateTileEntity}，
     * 于是格雷科技的管道与线缆渲染退化为错误贴图（紫黑格），只能重新进服恢复。
     * 增量语义下客户端只覆盖方块与光照数组，已有方块实体保留，原版
     * {@code PlayerManager} 的区块增量更新走的也是这一条路径。</p>
     */
    public static void flush(World world) {
        Map<Long, Chunk> chunks = dirty;
        dirty = null;
        if (chunks == null || chunks.isEmpty() || world == null) {
            return;
        }
        for (Chunk chunk : chunks.values()) {
            chunk.generateSkylightMap();
            chunk.setChunkModified();
        }
        if (!FixConfig.meteorBatchResend || world.playerEntities == null || world.playerEntities.isEmpty()) {
            return;
        }
        boolean logged = false;
        for (Chunk chunk : chunks.values()) {
            S21PacketChunkData packet = new S21PacketChunkData(chunk, false, FULL_SECTION_MASK);
            if (!logged) {
                logged = true;
                LOG.info("[HorizonFix] 坠星区块重发：{} 个区块，首包 {}", Integer.valueOf(chunks.size()),
                        packet.serialize());
            }
            int centerX = (chunk.xPosition << 4) + 8;
            int centerZ = (chunk.zPosition << 4) + 8;
            for (Object entry : world.playerEntities) {
                if (!(entry instanceof EntityPlayerMP)) {
                    continue;
                }
                EntityPlayerMP player = (EntityPlayerMP) entry;
                if (player.playerNetServerHandler == null) {
                    continue;
                }
                if (player.getDistanceSq((double) centerX, player.posY, (double) centerZ) > 262144.0D) {
                    continue;
                }
                if (!player.loadedChunks.contains(new ChunkCoordIntPair(chunk.xPosition, chunk.zPosition))) {
                    continue;
                }
                player.playerNetServerHandler.sendPacket(packet);
            }
        }
    }

    /** 上一次落点写入的方块数与回落慢路径的方块数，供日志与调试读取。 */
    public static int writtenCount() {
        return written;
    }

    public static int fallbackCount() {
        return fellBack;
    }

    /** 上一次落点因所在区块取不到而丢弃的方块数，供日志区分「写了」与「静默丢弃」。 */
    public static int droppedChunkCount() {
        return droppedNoChunk;
    }

    /** 上一次落点因 y 越界丢弃的方块数。 */
    public static int droppedRangeCount() {
        return droppedRange;
    }
}
