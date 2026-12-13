package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.events.BlockEvents;
import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线连接器方块（S7，Q1 保留跨区）。把本方块按 {@code channel} 拉进同一组
 * （可跨维度）。GUI 在 P5 挂入；P0b 保留核心：实体创建 + 机器判定 + 频道 onPlace/onRemove。
 */
public class WirelessConnectorBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new WirelessConnectorTileEntity(ModBlockEntities.WIRELESS_CONNECTOR_BE.get(), pos, state);
    }

    @Override
    public boolean isMachineConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side) {
        if (isBlocked(state, side)) {
            return false;
        }
        BlockPos mpos = pos.relative(side);
        if (world.getBlockState(mpos).getBlock() instanceof RouterBaseBlock) {
            return false;
        }
        BlockEntity be = world.getBlockEntity(mpos);
        if (be == null) {
            return false;
        }
        Direction facing = side.getOpposite();
        try {
            if (world instanceof Level level) {
                BlockState mState = level.getBlockState(mpos);
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, mpos, mState, be, facing) != null) {
                    return true;
                }
                if (level.getCapability(Capabilities.FluidHandler.BLOCK, mpos, mState, be, facing) != null) {
                    return true;
                }
            }
            return MekanismUtils.isMekanismInstalled() && GasUtils.hasChemicalCapability(be, facing);
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * 步骤 3.3（X11）：手持管道扳手点面 = 阻断/解封该面（1.20.1 语义平移）。
     * 工厂扳手（无线面绑定）由 {@code BlockEvents.onFactoryWrenchClick} 先行分派。
     */
    @Override
    protected @NotNull ItemInteractionResult useItemOn(@NotNull ItemStack stack, @NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hit) {
        if (WrenchItem.isWrench(stack)) {
            this.toggleBlocked(world, pos, state, hit.getDirection());
            return ItemInteractionResult.sidedSuccess(world.isClientSide());
        }
        return super.useItemOn(stack, state, world, pos, player, hand, hit);
    }

    /** 步骤 3.3（X11）：空手右键 → 打开无线频道配置 GUI（{@code WirelessConnectorMenu} 已注册）。
     *  2026-11-22：Shift 惯例——按住 Shift 不打开 GUI（主流模组惯例，Shift 为 modifier）。 */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        if (!player.isShiftKeyDown() && player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
            if (!world.isClientSide && player instanceof ServerPlayer serverPlayer && world instanceof ServerLevel serverLevel) {
                openConnectorGui(serverPlayer, serverLevel, pos);
            }
            return InteractionResult.sidedSuccess(world.isClientSide());
        }
        return InteractionResult.PASS;
    }

    /** 打开连接器 GUI：下发当前频道 + 全频道列表（1.20.1 openGui 语义平移）。 */
    private static void openConnectorGui(ServerPlayer player, ServerLevel level, final BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        WirelessConnectorTileEntity te = be instanceof WirelessConnectorTileEntity wte ? wte : null;
        final String channel = te == null ? "" : te.getChannelRaw();
        final List<String> channels = new ArrayList<>(RouterWirelessStorage.get(level).allChannels());
        player.openMenu(new MenuProvider() {
            @Override
            public @NotNull Component getDisplayName() {
                return Component.translatable("gui.general_logistics.wireless_title");
            }
            @Override
            public AbstractContainerMenu createMenu(int id, @NotNull Inventory inv, @NotNull Player p) {
                return new WirelessConnectorMenu(id, inv, pos, channel, channels);
            }
        }, buf -> {
            buf.writeBlockPos(pos);
            GuiPayloads.writeNbt(buf, WirelessConnectorMenu.buildPayload(channel, channels));
        });
    }

    @Override
    public void onPlace(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        if (!world.isClientSide && world instanceof ServerLevel serverLevel) {
            BlockEntity be = world.getBlockEntity(pos);
            WirelessConnectorTileEntity te = be instanceof WirelessConnectorTileEntity ? (WirelessConnectorTileEntity) be : null;
            // 修复：新放置的连接器 channel 为空，旧实现 setChannel(dp,"") 会把空串登记进
            // channelConnectors（空键条目污染 allChannels/GUI 列表）——空频道应直接 remove。
            String ch = te == null ? "" : te.getChannel();
            if (ch == null || ch.isEmpty()) {
                RouterWirelessStorage.get(serverLevel).remove(new RouterNetwork.DimPos(serverLevel, pos));
            } else {
                RouterWirelessStorage.get(serverLevel).setChannel(new RouterNetwork.DimPos(serverLevel, pos), ch);
            }
            // 步骤 3.4：频道注册变化 → 全服广播（1.20.1 平移），客户端列表保持新鲜
            BlockEvents.broadcastWireless(serverLevel);
        }
    }

    @Override
    public void onRemove(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull BlockState newState, boolean isMoving) {
        super.onRemove(state, world, pos, newState, isMoving);
        if (!state.is(newState.getBlock()) && !world.isClientSide && world instanceof ServerLevel serverLevel) {
            RouterWirelessStorage.get(serverLevel).remove(new RouterNetwork.DimPos(serverLevel, pos));
            BlockEvents.broadcastWireless(serverLevel);
        }
    }
}
