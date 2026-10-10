package com.tqls.starplan.generallogistics.events;

import com.tqls.starplan.generallogistics.blocks.ModBlocks;
import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBlock;
import com.tqls.starplan.generallogistics.blocks.UniversalPipeBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.blocks.tileentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.client.gui.PipeMenu;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeMenu;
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
                if (!level.isClientSide() && player instanceof ServerPlayer) {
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
                if (!level.isClientSide() && player instanceof ServerPlayer) {
                    serverPlayer = (ServerPlayer) player;
                    boolean shift = player.isShiftKeyDown();
                    Direction side = event.getHitVec().getDirection();
                    if (!isBatchProcessed(event.getPos(), side, shift, level.getGameTime())) {
                        setFactoryWrenchFace(serverPlayer, held, event.getPos(), side, shift);
                    }
                }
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

    private static void spawnFaceParticles(ServerLevel level, BlockPos pos, Direction side, boolean extract) {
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
                    revealRouter(serverLevel, pos);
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
                        revealRouter(serverLevel, ghostPos);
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
                        revealRouter(serverLevel, ghostPos);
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

    private static void revealRouter(ServerLevel level, BlockPos pos) {
        RouterGhostStorage storage = RouterGhostStorage.get(level);
        RouterGhostStorage.GhostData ghost = storage.remove(pos);
        if (ghost != null) {
            if (!level.getBlockState(pos).isAir()) {
                level.destroyBlock(pos, true);
            }
            RouterBaseBlock router = ModBlocks.ROUTER.get();
            BlockState state = router.defaultBlockState();
            Direction[] directions = Direction.values();
            int var7 = directions.length;
            int var8;
            for (var8 = 0; var8 < var7; ++var8) {
                Direction dir = directions[var8];
                state = state.setValue(router.getBlockedProperty(dir), ghost.isBlocked(dir));
            }
            level.setBlock(pos, state, 3);
            RouterTileEntity te = new RouterTileEntity(null, pos, state);
            te.load(ghost.getTeTag());
            level.setBlockEntity(te);
            level.setBlockAndUpdate(pos, router.refreshState(level, pos, state));
            Direction[] var16 = Direction.values();
            var8 = var16.length;
            for (int var17 = 0; var17 < var8; ++var17) {
                Direction dir = var16[var17];
                BlockPos np = pos.relative(dir);
                BlockState ns = level.getBlockState(np);
                Block block = ns.getBlock();
                if (block instanceof RouterBaseBlock rb) {
                    level.setBlockAndUpdate(np, rb.refreshState(level, np, ns));
                }
            }
            RouterNetwork.invalidateGroupCaches(level, pos);
            te.syncData();
            broadcastGhosts(level);
        }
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
                if ("general_logistics".equals(key.getNamespace())) {
                    level.destroyBlock(pos, true);
                }
            }
        }
    }

    private void onPipeClick(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockState state = level.getBlockState(event.getPos());
        Block var5 = state.getBlock();
        if (var5 instanceof PipeBlock pipe) {
            Player player = event.getEntity();
            Direction side = pipe.getSelection(state, level, event.getPos(), player).key();
            if (side != null) {
                ItemStack held = player.getItemInHand(event.getHand());
                boolean shiftWrench = player.isShiftKeyDown() && WrenchItem.isWrench(held);
                if (!shiftWrench && pipe.isExtracting(level, event.getPos(), side) && player instanceof ServerPlayer serverPlayer) {
                    openFilterGui(serverPlayer, event, side);
                } else {
                    InteractionResult result = pipe.onPipeSideForceActivated(state, level, event.getPos(), player, event.getHand(), event.getHitVec(), side);
                    if (result.consumesAction()) {
                        event.setUseBlock(TriState.FALSE);
                        event.setUseItem(TriState.FALSE);
                        event.setCancellationResult(result);
                        event.setCanceled(true);
                    }
                }
            }
        }
    }

    private void openFilterGui(ServerPlayer player, PlayerInteractEvent.RightClickBlock event, final Direction side) {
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
