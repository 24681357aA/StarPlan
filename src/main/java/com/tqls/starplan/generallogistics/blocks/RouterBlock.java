package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.menu.RouterMenu;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.ModLog;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 路由器方块（S5，端点寻址）。三套 6 面属性见 {@link RouterBaseBlock}。
 * GUI/网络包（{@code RouterMenu}/{@code GuiPayloads}）在 P5/P6 挂入；P0b 保留核心：
 * 实体创建 + 机器连接判定。
 */
public class RouterBlock extends RouterBaseBlock {
    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        // 步骤 3.2（X9 后半）：真实 BE type——null type 会让 BlockEntity 构造器
        // validateBlockState → getType() NPE（机理同 X1）。
        return new RouterTileEntity(ModBlockEntities.ROUTER_BE.get(), pos, state);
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
     * 步骤 3.3（X11）：1.21.1 正确钩子——手持管道扳手点面 = 阻断/解封该面（1.20.1 语义平移）。
     * 鬼影扳手（隐藏/还原）与工厂扳手（无线）由 {@code BlockEvents} 按目标方块类型先行分派。
     */
    @Override
    protected @NotNull ItemInteractionResult useItemOn(@NotNull ItemStack stack, @NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Player player, @NotNull InteractionHand hand, @NotNull BlockHitResult hit) {
        if (WrenchItem.isWrench(stack)) {
            this.toggleBlocked(world, pos, state, hit.getDirection());
            return ItemInteractionResult.sidedSuccess(world.isClientSide());
        }
        return super.useItemOn(stack, state, world, pos, player, hand, hit);
    }

    /** 步骤 3.3（X11）：空手右键 → 打开路由器过滤 GUI（{@code RouterMenu} 已注册）。
     *  2026-11-22：Shift 惯例——按住 Shift 不打开 GUI（主流模组惯例，Shift 为 modifier）。 */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, @NotNull Level world, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        if (!player.isShiftKeyDown() && player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
            if (!world.isClientSide && player instanceof ServerPlayer serverPlayer) {
                openRouterGui(serverPlayer, world, pos);
            }
            return InteractionResult.sidedSuccess(world.isClientSide());
        }
        return InteractionResult.PASS;
    }

    /** 打开路由器 GUI：下发路由配置 + 当前组机器清单（1.20.1 collectMachines 语义平移）。 */
    private static void openRouterGui(ServerPlayer player, Level world, final BlockPos pos) {
        BlockEntity be = world.getBlockEntity(pos);
        RouterTileEntity te = be instanceof RouterTileEntity rte ? rte : null;
        final CompoundTag config = te == null ? new CompoundTag() : te.getConfigNbt();
        final CompoundTag machinesTag = collectMachines(world, pos);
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

    /** 组机器清单序列化（对齐 1.20.1 serializeMachines：R/P/S/C/D/Dim/N/M/ID）。 */
    private static CompoundTag collectMachines(Level world, BlockPos pos) {
        try {
            List<RouterNetwork.DimPos> group = RouterNetwork.findGroup(world, pos);
            List<RouterNetwork.Machine> machines = RouterNetwork.findMachines(world, group, pos);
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
                ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
                e.putString("N", block.getName().getString());
                e.putString("M", key == null ? "" : key.getNamespace());
                e.putString("ID", key == null ? "" : key.toString());
                list.add(e);
            }
            tag.put("Machines", list);
            return tag;
        } catch (Throwable t) {
            ModLog.LOGGER.warn("Failed to collect router machines at {}", pos, t);
            return new CompoundTag();
        }
    }

    private static Block blockFor(Level world, RouterNetwork.Machine m) {
        if (m.dim.equals(world.dimension())) {
            return world.getBlockState(m.pos).getBlock();
        }
        if (world instanceof ServerLevel serverLevel) {
            ServerLevel other = serverLevel.getServer().getLevel(m.dim);
            if (other != null && other.isLoaded(m.pos)) {
                return other.getBlockState(m.pos).getBlock();
            }
        }
        return Blocks.AIR;
    }

    @Override
    public @NotNull BlockState refreshState(LevelAccessor world, BlockPos pos, @Nullable BlockState oldState) {
        return super.refreshState(world, pos, oldState);
    }
}
