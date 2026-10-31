package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterGhostStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 路由组客户端缓存（P-11c② / RC-17）——独立于服务端 {@code RouterNetwork} 的组发现。
 *
 * <p><b>禁用 {@code RouterNetwork.cachedGroup}</b>：GROUP_CACHES 按 {@code ResourceKey<Level>}
 * 分桶的 static map 在单机集成服（singleplayer integrated server）里客户端/服务端共享同一
 * JVM 同一 map——客户端 BFS 写入会污染服务端传输缓存（t3 方案约束，P-11c 风险①）。
 * 本类是纯客户端静态缓存：BFS 逻辑对照 {@code RouterNetwork.findGroupUncached} 简化，
 * blocked 信息读 {@code RouterGhostStorage.get(clientLevel)} 的 CLIENT 单例
 * （SyncGhostPacket 维护，数据源可靠）；TTL 20t + 起点变化即重算。</p>
 */
public final class ClientRouterGroupCache {
    private static final int TTL_TICKS = 20;
    private static final int MAX_GROUP_SIZE = 512;

    private static long stamp = -1;
    private static BlockPos start = null;
    private static List<BlockPos> group = List.of();

    private ClientRouterGroupCache() {
    }

    /** 视线命中路由器时取组（客户端维度内）；未命中/过期清空返回空。 */
    public static List<BlockPos> groupAt(Level clientLevel, @Nullable BlockPos startPos) {
        long now = clientLevel.getGameTime();
        if (startPos == null) {
            start = null;
            group = List.of();
            return group;
        }
        boolean stale = stamp < 0 || now - stamp > TTL_TICKS
                || !(clientLevel.getBlockState(startPos).getBlock()
                        instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock)
                || (start != null && !start.equals(startPos));
        if (stale) {
            stamp = now;
            start = startPos.immutable();
            group = bridgedGroup(clientLevel, startPos);
        }
        return group;
    }

    /**
     * 无线桥接组（用户诉求：同频道连接器把两堆路由器"算同一堆"的视觉一致性）：
     * 物理组 + 组内邻接无线连接器的同频道其它连接器所邻接的路由器组（去重）。
     * 数据源 {@link ClientWirelessRegistry}（P-11a 快照，服务端广播维护）。
     */
    private static List<BlockPos> bridgedGroup(Level level, BlockPos startPos) {
        List<BlockPos> base = bfs(level, startPos);
        Set<BlockPos> seen = new HashSet<>(base);
        // 采集频道：base 成员**自身**若是连接器 → 取其频道（用户诉求：准星指向的往往就是
        // 连接器本身；旧实现只扫 6 邻接、漏掉"自己"，导致看向同频道连接器时 channels 为空、
        // 其它同频道连接器不亮）。另扫 base 各成员 6 邻接的连接器（连接器贴路由器时由邻居命中）。
        Set<String> channels = new java.util.LinkedHashSet<>();
        for (BlockPos member : base) {
            if (level.getBlockEntity(member)
                    instanceof com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity self
                    && self.getChannel() != null && !self.getChannel().isEmpty()) {
                channels.add(self.getChannel());
            }
            for (Direction dir : Direction.values()) {
                BlockPos near = member.relative(dir);
                if (level.getBlockEntity(near)
                        instanceof com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity conn) {
                    String ch = conn.getChannel();
                    if (ch != null && !ch.isEmpty()) {
                        channels.add(ch);
                    }
                }
            }
        }
        if (channels.isEmpty()) {
            return base;
        }
        List<BlockPos> merged = new ArrayList<>(base);
        for (String channel : channels) {
            for (RouterNetwork.DimPos connPos : ClientWirelessRegistry.connectorsOn(channel)) {
                if (!connPos.dim.equals(level.dimension())) {
                    continue;
                }
                // ① 同频道连接器**自身**也高亮（用户核心诉求：看向一个连接器，同频道其它连接器一起亮）。
                if (seen.add(connPos.pos)) {
                    merged.add(connPos.pos);
                }
                // ② 以及它们各自邻接的路由器组（同频道跨组物流互通的可视化）。
                for (Direction dir : Direction.values()) {
                    BlockPos near = connPos.pos.relative(dir);
                    if (level.getBlockState(near).getBlock()
                            instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock) {
                        for (BlockPos p : bfs(level, near)) {
                            if (seen.add(p)) {
                                merged.add(p);
                            }
                        }
                    }
                }
            }
        }
        return merged;
    }

    /** 简化 BFS（客户端维度内）：同类路由方块扩展 + ghost blocked 剪枝；不跨维不缓存跨 Level。 */
    private static List<BlockPos> bfs(Level level, BlockPos startPos) {
        RouterGhostStorage ghosts = RouterGhostStorage.get(level);
        List<BlockPos> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(startPos);
        queue.add(startPos);
        while (!queue.isEmpty() && out.size() < MAX_GROUP_SIZE) {
            BlockPos pos = queue.poll();
            out.add(pos);
            for (Direction dir : Direction.values()) {
                BlockPos next = pos.relative(dir);
                if (seen.contains(next) || ghosts.has(next)) {
                    continue;
                }
                if (level.getBlockState(next).getBlock()
                        instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return out;
    }
}
