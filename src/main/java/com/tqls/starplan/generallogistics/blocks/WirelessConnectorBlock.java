package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.client.gui.WirelessConnectorMenu;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

public class WirelessConnectorBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WirelessConnectorTileEntity(pos, state);
    }

    @Override
    public boolean isMachineConnected(BlockState state, LevelAccessor world, BlockPos pos, Direction side) {
        if (isBlocked(state, side)) return false;
        BlockPos mpos = pos.relative(side);
        if (world.getBlockState(mpos).getBlock() instanceof RouterBaseBlock) return false;
        BlockEntity be = world.getBlockEntity(mpos);
        if (be == null) return false;
        Direction facing = side.getOpposite();
        try {
            if (world instanceof Level level) {
                BlockState mState = level.getBlockState(mpos);
                if (level.getCapability(Capabilities.ItemHandler.BLOCK, mpos, mState, be, facing) != null) return true;
                if (level.getCapability(Capabilities.FluidHandler.BLOCK, mpos, mState, be, facing) != null) return true;
            }
            if (MekanismUtils.isMekanismInstalled() && GasUtils.hasChemicalCapability(be, facing)) return true;
        } catch (Throwable e) {
            return false;
        }
        return false;
    }

    public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!world.isClientSide() && player instanceof ServerPlayer) {
            openGui((ServerPlayer) player, world, pos);
            return InteractionResult.sidedSuccess(true);
        }
        return InteractionResult.PASS;
    }

    private void openGui(ServerPlayer player, Level world, BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        WirelessConnectorTileEntity te = be instanceof WirelessConnectorTileEntity ? (WirelessConnectorTileEntity) be : null;
        String channel = te == null ? "" : te.getChannelRaw();
        final Collection<RouterNetwork.DimPos> connectors;
        if (world instanceof ServerLevel) {
            connectors = RouterWirelessStorage.get((ServerLevel) world).connectorsOn(channel);
        } else {
            connectors = java.util.Collections.emptySet();
        }
        player.openMenu(new MenuProvider() {
            @Override
            public @NotNull Component getDisplayName() {
                return Component.translatable("gui.general_logistics.wireless_title");
            }
            @Override
            public AbstractContainerMenu createMenu(int id, @NotNull Inventory inv, @NotNull Player p) {
                return new WirelessConnectorMenu(id, inv, pos, channel, null);
            }
        }, buf -> {
            buf.writeBlockPos(pos);
            buf.writeUtf(channel);
            buf.writeInt(connectors == null ? 0 : connectors.size());
            if (connectors != null) {
                for (RouterNetwork.DimPos dp : connectors) {
                    buf.writeLong(dp.pos.asLong());
                    buf.writeResourceLocation(dp.dim.location());
                }
            }
        });
    }

    @Override
    public void onPlace(BlockState state, Level world, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, world, pos, oldState, isMoving);
        if (!world.isClientSide && world instanceof ServerLevel serverLevel) {
            BlockEntity be = world.getBlockEntity(pos);
            WirelessConnectorTileEntity te = be instanceof WirelessConnectorTileEntity ? (WirelessConnectorTileEntity) be : null;
            RouterWirelessStorage.get(serverLevel).setChannel(new RouterNetwork.DimPos(serverLevel, pos), te == null ? null : te.getChannel());
        }
    }

    @Override
    public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, world, pos, newState, isMoving);
        if (!state.is(newState.getBlock()) && !world.isClientSide && world instanceof ServerLevel serverLevel) {
            RouterWirelessStorage.get(serverLevel).remove(new RouterNetwork.DimPos(serverLevel, pos));
        }
    }
}
