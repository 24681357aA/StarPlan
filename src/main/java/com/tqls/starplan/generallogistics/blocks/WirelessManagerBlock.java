package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class WirelessManagerBlock extends Block implements EntityBlock {
    public WirelessManagerBlock() {
        super(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new WirelessManagerTileEntity(ModBlockEntities.WIRELESS_MANAGER_BE.get(), pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return level.isClientSide ? null : (lvl, pos, st, be) -> {
            if (be instanceof WirelessManagerTileEntity) {
                WirelessManagerTileEntity.serverTick(lvl, pos, st, (WirelessManagerTileEntity) be);
            }
        };
    }

    @Override
    public @NotNull RenderShape getRenderShape(@NotNull BlockState state) {
        return RenderShape.MODEL;
    }

    /** 步骤 3.3（X11）：原 {@code use} 非 1.21.1 重载不可达——改 {@code useWithoutItem}。
     *  2026-11-22：Shift 惯例——按住 Shift 不打开 GUI（主流模组惯例，Shift 为 modifier）。 */
    @Override
    protected @NotNull InteractionResult useWithoutItem(@NotNull BlockState state, @NotNull Level level, @NotNull BlockPos pos, @NotNull Player player, @NotNull BlockHitResult hit) {
        if (player.isShiftKeyDown() || !player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            openChannelGui(serverPlayer, pos, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * 步骤 3.3（X11）：createMenu 返回真实 {@link WirelessChannelMenu}（旧实现返回 null
     * → {@code openMenu} 静默失败）；config 下发当前频道的过滤/面清单（1.20.1
     * {@code getChannelConfigNbt} 语义平移）。
     */
    public static void openChannelGui(ServerPlayer player, BlockPos pos, int channel) {
        BlockEntity be = player.level().getBlockEntity(pos);
        if (be instanceof WirelessManagerTileEntity te) {
            te.ensureChannel(channel);
            te.setChanged();
            final CompoundTag config = te.getChannelConfigNbt(channel);
            player.openMenu(new MenuProvider() {
                @Override
                public @NotNull Component getDisplayName() {
                    return Component.translatable("gui.general_logistics.channel_title");
                }
                @Override
                public AbstractContainerMenu createMenu(int id, @NotNull Inventory inv, @NotNull Player p) {
                    return new WirelessChannelMenu(id, inv, pos, channel, config);
                }
            }, buf -> {
                buf.writeBlockPos(pos);
                buf.writeInt(channel);
                GuiPayloads.writeNbt(buf, config);
            });
        }
    }
}
