package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.client.gui.RouterMenu;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class RouterBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouterTileEntity(null, pos, state);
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
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty() && !world.isClientSide() && player instanceof ServerPlayer) {
            openRouterGui((ServerPlayer) player, world, pos);
            return InteractionResult.sidedSuccess(world.isClientSide());
        }
        return InteractionResult.PASS;
    }

    private void openRouterGui(ServerPlayer player, Level world, BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        RouterTileEntity te = be instanceof RouterTileEntity ? (RouterTileEntity) be : null;
        CompoundTag config = te != null ? te.getConfigNbt() : new CompoundTag();
        CompoundTag machinesTag = collectMachines(world, pos);
        player.openMenu(new MenuProvider() {
            @Override
            public @NotNull Component getDisplayName() {
                return Component.translatable("gui.general_logistics.router_title");
            }
            @Override
            public AbstractContainerMenu createMenu(int id, @NotNull Inventory inv, @NotNull Player p) {
                return new RouterMenu(id, inv, pos, config, machinesTag);
            }
        }, buf -> {
            buf.writeBlockPos(pos);
            GuiPayloads.writeNbt(buf, config);
            GuiPayloads.writeNbt(buf, machinesTag);
        });
    }

    private static CompoundTag collectMachines(Level world, BlockPos pos) {
        try {
            List<RouterNetwork.DimPos> group = RouterNetwork.findGroup(world, pos);
            List<RouterNetwork.Machine> machines = RouterNetwork.findMachines(world, group, pos);
            return serializeMachines(world, machines);
        } catch (Throwable e) {
            ModLog.LOGGER.warn("Failed to collect router machines at " + pos, e);
            return new CompoundTag();
        }
    }

    private static CompoundTag serializeMachines(Level world, List<RouterNetwork.Machine> machines) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (RouterNetwork.Machine m : machines) {
            CompoundTag e = new CompoundTag();
            e.putLong("R", m.routerPos.asLong());
            e.putLong("P", m.pos.asLong());
            e.putInt("S", m.side.get3DDataValue());
            e.putInt("C", m.caps);
            e.putInt("D", m.distance);
            e.putString("Dim", m.dim.location().toString());
            Block block = blockFor(world, m);
            ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
            e.putString("N", block.getName().getString());
            e.putString("M", key.getNamespace());
            e.putString("ID", key.toString());
            list.add(e);
        }
        tag.put("Machines", list);
        return tag;
    }

    private static Block blockFor(Level world, RouterNetwork.Machine m) {
        if (m.dim.equals(world.dimension())) {
            return world.getBlockState(m.pos).getBlock();
        } else {
            if (world instanceof ServerLevel) {
                ServerLevel other = ((ServerLevel) world).getServer().getLevel(m.dim);
                if (other != null && other.isLoaded(m.pos)) {
                    return other.getBlockState(m.pos).getBlock();
                }
            }
            return Blocks.AIR;
        }
    }
}
