package com.tqls.starplan.generallogistics.events;

import com.tqls.starplan.generallogistics.registry.ModBlocks;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBlock;
import com.tqls.starplan.generallogistics.blocks.UniversalPipeBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.menu.PipeMenu;
import com.tqls.starplan.generallogistics.menu.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import com.tqls.starplan.generallogistics.items.GhostWrenchItem;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import com.tqls.starplan.generallogistics.logic.RouterGhostStorage;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import com.tqls.starplan.generallogistics.network.SyncGhostPacket;
import com.tqls.starplan.generallogistics.network.SyncWirelessPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;

public class BlockEvents {
    private static final double GHOST_REACH = 5.0D;
    private static final long BATCH_WINDOW_TICKS = 10L;
    private static long batchTick = -1L;
    private static long batchPos;
    private static byte batchSide = -1;
    private static boolean batchExtract;

    @SubscribeEvent
    public void onBlockClick(PlayerInteractEvent.RightClickBlock event) {
        if (!onFactoryWrenchClick(event)) {
            if (!onGhostWrenchClick(event)) {
                onPipeClick(event);
            }
        }
    }

    @SubscribeEvent
    public void onItemClick(PlayerInteractEvent.RightClickItem event) {
        if (!onFactoryWrenchAirClick(event)) {
            onGhostWrenchAirClick(event);
        }
    }

    @SubscribeEvent
    public void onBlockPlace(EntityPlaceEvent event) {
        onGhostPlacement(event);
        // P3-1（2026-11-15）：放置方块若涉及 GL 网络拓扑 → 精准失效组缓存
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel
                && isGLRelevant(serverLevel, event.getPos())) {
            RouterNetwork.invalidateGroupCaches(serverLevel, event.getPos());
        }
    }

    /**
     * P3-1（2026-11-15）：玩家破坏方块 → 若涉及 GL 网络拓扑，精准失效组缓存。
     *
     * <p>
     * 现状：{@code invalidateGroupCaches} 只在 3 个场景被调用（路由器改面 / ghost 隐藏 / ghost 放置），
     * 管道与下游机器被破坏时无人通知 → 只能等 {@code GROUP_CACHE_TTL=20} 过期全量重建。本监听补齐该缺口。
     */
    @SubscribeEvent
    public void onBlockBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel
                && isGLRelevant(serverLevel, event.getPos())) {
            RouterNetwork.invalidateGroupCaches(serverLevel, event.getPos());
        }
    }

    /**
     * P3-1（2026-11-15）：邻居通知（活塞推动 / 爆炸 / 流体 / 其他 mod 改方块）→ 全覆盖兜底。
     *
     * <p>
     * 该事件极高频，因此先用 {@link #isGLRelevant} 做廉价前置过滤（O(7) 次 getBlockState，纯本地内存），
     * 只有真正涉及 GL 方块（路由器 / 管道 / 无线连接器）才进 {@code invalidateGroupCaches}。
     */
    @SubscribeEvent
    public void onNeighborNotify(net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel
                && isGLRelevant(serverLevel, event.getPos())) {
            RouterNetwork.invalidateGroupCaches(serverLevel, event.getPos());
        }
    }

    /** GL 方块判定（路由器 / 管道 / 无线连接器）。 */
    private static boolean isGLBlock(net.minecraft.world.level.block.Block block) {
        return block instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock
                || block instanceof com.tqls.starplan.generallogistics.blocks.PipeBlock
                || block instanceof com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
    }

    /**
     * 位置本身或其 6 邻居是 GL 方块 → 可能影响 GL 网络拓扑。
     *
     * <p>
     * 廉价前置过滤：7 次 {@code getBlockState}（纯本地内存读，无跨 mod 调用），
     * 绝大多数方块变化在此立即返回 false，不进入昂贵的 {@code invalidateGroupCaches}。
     */
    private static boolean isGLRelevant(net.minecraft.world.level.LevelAccessor level,
                                        net.minecraft.core.BlockPos pos) {
        if (isGLBlock(level.getBlockState(pos).getBlock())) {
            return true;
        }
        for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
            if (isGLBlock(level.getBlockState(pos.relative(dir)).getBlock())) {
                return true;
            }
        }
        return false;
    }

    private boolean onFactoryWrenchClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        if (!FactoryWrenchItem.isFactoryWrench(held)) {
            return false;
        } else {
            Level level = event.getLevel();
            BlockState state = level.getBlockState(event.getPos());
            ServerPlayer serverPlayer;
            if (state.getBlock() instanceof WirelessManagerBlock) {
                // 客户端侧放行，交给 ClientBlockEvents 播音效/发包（同 else 分支的理由：顺序不保证）。
                if (level.isClientSide()) {
                    return false;
                }
                if (player instanceof ServerPlayer) {
                    serverPlayer = (ServerPlayer) player;
                    if (FactoryWrenchItem.isBoundTo(held, event.getPos())) {
                        WirelessManagerBlock.openChannelGui(serverPlayer, event.getPos(), FactoryWrenchItem.getChannel(held));
                    } else {
                        FactoryWrenchItem.setBound(held, event.getPos());
                        BlockPos pos = event.getPos();
                        serverPlayer.displayClientMessage(Component.translatable("msg.general_logistics.wrench_bound", pos.getX() + ", " + pos.getY() + ", " + pos.getZ()), false);
                    }
                }
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return true;
            } else {
                // 客户端侧必须完全放行，绝不能 cancel：ClientBlockEvents（同样挂在 NeoForge.EVENT_BUS 上）
                // 负责发批量/单面 packet，两个 handler 的执行顺序不保证——若本 handler 先跑并 cancel，
                // ClientBlockEvents 就永远收不到事件，[GL batch] 一条都不会出现（2026-11-28 实测踩坑）。
                if (level.isClientSide()) {
                    return false;
                }
                // 服务端权威设面：统一由 SyncWrenchBatchFacePacket 处理（客户端非 Ctrl 发单 pos、
                // Ctrl 发整组），其 allPresent 判定天然就是 toggle 语义（已在→移除、不在→添加）。
                // 【不可在此再做单面 setFactoryWrenchFace】：会与 packet 对点击方块双处理——
                //   添加时 A 被本处 toggle 一次、packet 再 ensure 整组（看起来"成功"）；
                //   移除时 A 被本处先删掉，导致 packet 的 allPresent 变 false 走"添加"分支，
                //   整组移除永远进不去（2026-11-28 用户实测：能加不能移）。
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return true;
            }
        }
    }

    public static boolean tryBatch(BlockPos facePos, Direction side, boolean extract, long gameTime) {
        if (gameTime - batchTick <= 10L && batchPos == facePos.asLong() && batchSide == side.get3DDataValue() && batchExtract == extract) {
            return false;
        } else {
            batchTick = gameTime;
            batchPos = facePos.asLong();
            batchSide = (byte) side.get3DDataValue();
            batchExtract = extract;
            return true;
        }
    }

    private static boolean isBatchProcessed(BlockPos facePos, Direction side, boolean extract, long gameTime) {
        return gameTime - batchTick <= 10L && batchPos == facePos.asLong() && batchSide == side.get3DDataValue() && batchExtract == extract;
    }

    private static void setFactoryWrenchFace(ServerPlayer player, ItemStack wrench, BlockPos pos, Direction side, boolean shift) {
        BlockPos bound = FactoryWrenchItem.getBoundPos(wrench);
        if (bound == null) {
            player.displayClientMessage(Component.translatable("msg.general_logistics.wrench_not_bound"), true);
        } else {
            int channel = FactoryWrenchItem.getChannel(wrench);
            Level level = player.level();
            BlockEntity be = level.getBlockEntity(bound);
            if (be instanceof WirelessManagerTileEntity te) {
                WirelessManagerTileEntity.FaceResult result = te.interactFace(channel, pos, side, shift);
                // A：面数据变更后同步客户端 BE（否则客户端 BE 无新面数据，WrenchHighlightRenderer 当场读不到、需重进存档才由 getUpdateTag 同步）
                level.sendBlockUpdated(bound, level.getBlockState(bound), level.getBlockState(bound),
                        net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                switch (result) {
                    case CHANNEL_LIMIT:
                        player.displayClientMessage(Component.translatable("msg.general_logistics.channel_max"), true);
                        break;
                    case FACE_LIMIT:
                        player.displayClientMessage(Component.translatable(shift ? "msg.general_logistics.face_limit_extract" : "msg.general_logistics.face_limit_output", channel), true);
                        break;
                    case ADDED:
                        Level level2 = player.level();
                        if (level2 instanceof ServerLevel serverLevel) {
                            spawnFaceParticles(serverLevel, pos, side, shift);
                        }
                }
            } else {
                if (level.getBlockState(bound).getBlock() instanceof WirelessManagerBlock) {
                    player.displayClientMessage(Component.translatable("msg.general_logistics.manager_other_dim"), true);
                } else {
                    player.displayClientMessage(Component.translatable("msg.general_logistics.manager_missing"), true);
                }
            }
        }
    }

    /** 绑面粒子反馈（A7 批量绑面复用：SyncWrenchBatchFacePacket.handle 调用）。 */
    public static void spawnFaceParticles(ServerLevel level, BlockPos pos, Direction side, boolean extract) {
        double cx = (double) pos.getX() + 0.5D + (double) side.getStepX() * 0.52D;
        double cy = (double) pos.getY() + 0.5D + (double) side.getStepY() * 0.52D;
        double cz = (double) pos.getZ() + 0.5D + (double) side.getStepZ() * 0.52D;
        Vector3f color = extract ? new Vector3f(1.0F, 0.62F, 0.17F) : new Vector3f(0.24F, 0.8F, 0.95F);
        level.sendParticles(new DustParticleOptions(color, 1.0F), cx, cy, cz, 14, 0.18D, 0.18D, 0.18D, 0.02D);
    }

    private boolean onGhostWrenchClick(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        if (!GhostWrenchItem.isGhostWrench(held)) {
            return false;
        } else {
            Level level = event.getLevel();
            BlockPos pos = event.getPos();
            BlockState state = level.getBlockState(pos);
            ServerLevel serverLevel;
            if (state.getBlock() instanceof RouterBlock) {
                if (!level.isClientSide() && level instanceof ServerLevel) {
                    serverLevel = (ServerLevel) level;
                    hideRouter(serverLevel, pos, player);
                }
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return true;
            } else if (level instanceof ServerLevel && RouterGhostStorage.get((ServerLevel) level).has(pos)) {
                if (!level.isClientSide()) {
                    serverLevel = (ServerLevel) level;
                    revealRouter(serverLevel, pos, player);
                }
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return true;
            } else {
                if (!level.isClientSide() && level instanceof ServerLevel) {
                    serverLevel = (ServerLevel) level;
                    Vec3 eye = player.getEyePosition(1.0F);
                    Vec3 hit = event.getHitVec().getLocation();
                    double dist = eye.distanceTo(hit);
                    BlockPos ghostPos = findGhostOnRay(serverLevel, eye, hit.subtract(eye).normalize(), dist, 0.3D);
                    if (ghostPos != null) {
                        revealRouter(serverLevel, ghostPos, player);
                        event.setUseBlock(TriState.FALSE);
                        event.setUseItem(TriState.FALSE);
                        event.setCancellationResult(InteractionResult.SUCCESS);
                        event.setCanceled(true);
                        return true;
                    }
                }
                return false;
            }
        }
    }

    private boolean onFactoryWrenchAirClick(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        if (!FactoryWrenchItem.isFactoryWrench(held)) {
            return false;
        } else {
            if (!event.getLevel().isClientSide() && player instanceof ServerPlayer serverPlayer) {
                BlockPos bound = FactoryWrenchItem.getBoundPos(held);
                if (bound == null) {
                    serverPlayer.displayClientMessage(Component.translatable("msg.general_logistics.wrench_not_bound"), true);
                } else if (serverPlayer.level().getBlockEntity(bound) instanceof WirelessManagerTileEntity) {
                    WirelessManagerBlock.openChannelGui(serverPlayer, bound, FactoryWrenchItem.getChannel(held));
                } else if (serverPlayer.level().getBlockState(bound).getBlock() instanceof WirelessManagerBlock) {
                    serverPlayer.displayClientMessage(Component.translatable("msg.general_logistics.manager_other_dim"), true);
                } else {
                    serverPlayer.displayClientMessage(Component.translatable("msg.general_logistics.manager_missing"), true);
                }
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return true;
        }
    }

    private void onGhostWrenchAirClick(PlayerInteractEvent.RightClickItem event) {
        ItemStack held = event.getEntity().getItemInHand(event.getHand());
        if (GhostWrenchItem.isGhostWrench(held)) {
            if (!event.getLevel().isClientSide()) {
                Level level = event.getLevel();
                if (level instanceof ServerLevel serverLevel) {
                    Player player = event.getEntity();
                    Vec3 eye = player.getEyePosition(1.0F);
                    Vec3 look = player.getLookAngle();
                    BlockPos ghostPos = findGhostOnRay(serverLevel, eye, look, GHOST_REACH, 0.0D);
                    if (ghostPos != null) {
                        revealRouter(serverLevel, ghostPos, event.getEntity());
                        event.setCanceled(true);
                        event.setCancellationResult(InteractionResult.SUCCESS);
                    }
                    return;
                }
            }
        }
    }

    @Nullable
    private static BlockPos findGhostOnRay(ServerLevel level, Vec3 from, Vec3 dir, double maxDist, double stopBefore) {
        RouterGhostStorage ghosts = RouterGhostStorage.get(level);
        if (ghosts.isEmpty()) {
            return null;
        } else {
            double limit = Math.max(0.0D, maxDist - stopBefore);
            for (double t = 0.25D; t <= limit; t += 0.25D) {
                BlockPos pos = BlockPos.containing(from.x + dir.x * t, from.y + dir.y * t, from.z + dir.z * t);
                if (ghosts.has(pos)) {
                    return pos;
                }
            }
            return null;
        }
    }

    private static void hideRouter(ServerLevel level, BlockPos pos, Player player) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof RouterBlock) {
            List<RouterNetwork.DimPos> group = RouterNetwork.findGroup(level, pos);
            int physicalRouters = 0;
            for (RouterNetwork.DimPos p : group) {
                if (p.dim.equals(level.dimension()) && level.getBlockState(p.pos).getBlock() instanceof RouterBlock) {
                    ++physicalRouters;
                }
            }
            if (physicalRouters <= 1) {
                player.displayClientMessage(Component.translatable("msg.general_logistics.hide_denied"), true);
            } else {
                CompoundTag teTag = new CompoundTag();
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof RouterTileEntity te) {
                    teTag = te.saveWithFullMetadata();
                }
                RouterGhostStorage.get(level).put(pos, state, teTag);
                RouterNetwork.invalidateGroupCaches(level, pos);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                broadcastGhosts(level);
            }
        }
    }

    /**
     * ghost 还原（步骤 3.0b，X9 前半 + 3.0c/X2）。重建逻辑随 3.2 恢复注册一并解封；
     * 清障条件收紧：仅当现方块是 starplan 方块或空气才允许清除，普通玩家方块
     * （其他 mod / 原版建筑方块）拒绝还原并提示，ghost 数据保留不丢。
     */
    private static void revealRouter(ServerLevel level, BlockPos pos, @Nullable Player player) {
        RouterGhostStorage storage = RouterGhostStorage.get(level);
        RouterGhostStorage.GhostData ghost = storage.get(pos);
        if (ghost == null) {
            return;
        }
        BlockState current = level.getBlockState(pos);
        if (!current.isAir()) {
            boolean starplan = StarPlan.MODID.equals(
                    net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(current.getBlock()).getNamespace());
            if (!starplan) {
                if (player != null) {
                    player.displayClientMessage(Component.translatable("msg.general_logistics.reveal_blocked"), true);
                }
                return;
            }
            // starplan 方块占据 ghost 位（异常放置/旧档残留）：清障后从 ghost 重建
            level.destroyBlock(pos, true);
        }
        storage.remove(pos);
        RouterBaseBlock router = ModBlocks.ROUTER.get();
        BlockState state = router.defaultBlockState();
        for (Direction dir : Direction.values()) {
            state = state.setValue(router.getBlockedProperty(dir), ghost.isBlocked(dir));
        }
        level.setBlock(pos, state, 3);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RouterTileEntity te) {
            // 步骤 3.0c（X2）：显式传 level.registryAccess()，避免新建 TE 的
            // level 尚未就绪时 PipeFilter.load 收到 null provider 即 NPE。
            te.loadAdditional(ghost.getTeTag(), level.registryAccess());
            te.setChanged();
            te.syncData();
        }
        // 重算本方块 machine/连接位，并刷新 6 邻居的连接位
        level.setBlockAndUpdate(pos, router.refreshState(level, pos, level.getBlockState(pos)));
        for (Direction dir : Direction.values()) {
            BlockPos npos = pos.relative(dir);
            BlockState nstate = level.getBlockState(npos);
            if (nstate.getBlock() instanceof RouterBaseBlock neighbor) {
                level.setBlockAndUpdate(npos, neighbor.refreshState(level, npos, nstate));
            }
        }
        RouterNetwork.invalidateGroupCaches(level, pos);
        broadcastGhosts(level);
    }

    private static void broadcastGhosts(ServerLevel level) {
        SyncGhostPacket packet = new SyncGhostPacket(RouterGhostStorage.get(level).save(new CompoundTag(), level.registryAccess()));
        for (ServerPlayer player : level.players()) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    public static void sendGhostsTo(ServerPlayer player, ServerLevel level) {
        PacketDistributor.sendToPlayer(player, new SyncGhostPacket(RouterGhostStorage.get(level).save(new CompoundTag(), level.registryAccess())));
    }

    public static void sendGhostsTo(ServerPlayer player) {
        sendGhostsTo(player, player.serverLevel());
    }

    public static void broadcastWireless(ServerLevel level) {
        SyncWirelessPacket packet = new SyncWirelessPacket(RouterWirelessStorage.get(level).save(new CompoundTag(), level.registryAccess()));
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }

    public static void sendWirelessTo(ServerPlayer player, ServerLevel level) {
        PacketDistributor.sendToPlayer(player, new SyncWirelessPacket(RouterWirelessStorage.get(level).save(new CompoundTag(), level.registryAccess())));
    }

    public static void sendWirelessTo(ServerPlayer player) {
        sendWirelessTo(player, player.serverLevel());
    }

    private static void onGhostPlacement(EntityPlaceEvent event) {
        LevelAccessor levelAccessor = event.getLevel();
        if (levelAccessor instanceof ServerLevel level) {
            BlockPos pos = event.getPos();
            if (RouterGhostStorage.get(level).has(pos)) {
                ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(event.getPlacedBlock().getBlock());
                if ("starplan".equals(key.getNamespace())) {
                    level.destroyBlock(pos, true);
                }
            }
        }
    }

    private void onPipeClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        // 步骤 1.2（X3）：双端守卫——RightClickBlock 双端都派发，状态变更只允许服务端执行，
        // 否则客户端会在客户端 Level 上 setBlockAndUpdate/建客户端 BE，双端各自用本地
        // getSelection/isShiftKeyDown 重算 → 持久 desync。客户端反馈走 S→C 同步（步骤 1.3/1.4）。
        if (level.isClientSide()) {
            return;
        }
        BlockState state = level.getBlockState(event.getPos());
        if (state.getBlock() instanceof PipeBlock pipe) {
            Player player = event.getEntity();
            // 面选择：先走射线选面；选不中（连接位 false 的断开面，MAX_VALUE 自锁）时用
            // hit 面兜底（X7②），使 onWrenchClicked 的 side==null 恢复分支重新可达。
            Direction side = pipe.getSelection(state, level, event.getPos(), player).key();
            if (side == null) {
                side = event.getHitVec().getDirection();
            }
            ItemStack held = player.getItemInHand(event.getHand());
            // 2026-11-22 [wrench-gui-diag]：定位「配置扳手改抽取面时 GUI 弹出」——三个入口指认日志
            if (com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.isDebugEnabled()) {
                com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                        "[GL wrench-diag] onPipeClick pos={} side={} held={} isWrench={} extracting={} shift={}",
                        event.getPos().toShortString(), side, held.getItem(),
                        WrenchItem.isWrench(held), pipe.isExtracting(level, event.getPos(), side), player.isShiftKeyDown());
            }
            if (WrenchItem.isWrench(held)) {
                if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
                    // 用户实测：扳手操作气体管道后服务端疑卡死、随后所有方块 GUI 打不开——
                    // 事件处理器抛异常会打穿服务端 tick（PlayerInteractEvent 在 tick 内派发），
                    // 异常一旦逃逸，后续交互/开窗链路全乱。此处必须隔离：单次扳手逻辑失败
                    // 只记 ERROR，绝不外溢污染 tick。
                    try {
                        InteractionResult result = pipe.onWrenchClicked(state, level, event.getPos(), player, event.getHand(), event.getHitVec(), side);
                        if (result.consumesAction()) {
                            // 扳手成功 → 粒子反馈（X4③，复用工厂扳手的既有效果）
                            spawnFaceParticles(serverLevel, event.getPos(), side, pipe.isExtracting(level, event.getPos(), side));
                        }
                    } catch (Throwable t) {
                        com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.error(
                                "[GL] wrench interaction failed at {} side {} — isolated to protect server tick",
                                event.getPos(), side, t);
                    }
                }
                // GUI 分支与扳手分支都无条件吞掉本次交互（保持双端预测一致，对照 openFilterGui）
                event.setUseBlock(TriState.FALSE);
                event.setUseItem(TriState.FALSE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            // 2026-11-22：GUI 开启双层限制——①任一手持扳手不开（修复：配置扳手主手改面时，
            // 副手空手事件实例会在此刻看到刚改出的抽取态而误开 GUI，wrench-diag 日志实证
            // hand=OFF_HAND canceled=false）②Shift 按下不开（主流模组惯例：Shift 是 modifier，
            // 不弹任何 GUI）。
            } else if (!player.isShiftKeyDown()
                    && !WrenchItem.isHoldingWrench(player)
                    && pipe.isExtracting(level, event.getPos(), side) && player instanceof ServerPlayer serverPlayer) {
                openFilterGui(serverPlayer, event, side);
            }
        }
    }

    private void openFilterGui(ServerPlayer player, PlayerInteractEvent.RightClickBlock event, final Direction side) {
        // 2026-11-22 [wrench-gui-diag]：GUI 打开入口指认——谁调到这里、事件是否已被取消
        com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.info(
                "[GL wrench-diag] openFilterGui CALLED pos={} side={} hand={} held={} canceled={}",
                event.getPos().toShortString(), side, event.getHand(),
                player.getMainHandItem().getItem(), event.isCanceled());
        final BlockPos pos = event.getPos();
        BlockEntity be = event.getLevel().getBlockEntity(pos);
        PipeTileEntity pipe = be instanceof PipeTileEntity ? (PipeTileEntity) be : null;
        final boolean universal = event.getLevel().getBlockState(pos).getBlock() instanceof UniversalPipeBlock;
        final CompoundTag config = pipe == null ? new CompoundTag() : pipe.getConfigNbt();
        player.openMenu(new MenuProvider() {
            @Override
            public @NotNull Component getDisplayName() {
                return universal ? Component.translatable("gui.general_logistics.universal_title") : Component.translatable("gui.general_logistics.title");
            }
            @Override
            public AbstractContainerMenu createMenu(int id, @NotNull Inventory inv, @NotNull Player p) {
                return universal ? new UniversalPipeMenu(id, inv, pos, side, config) : new PipeMenu(id, inv, pos, side, config);
            }
        }, buf -> {
            buf.writeBlockPos(pos);
            buf.writeEnum(side);
            GuiPayloads.writeNbt(buf, config);
        });
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
}
