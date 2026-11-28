package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import com.tqls.starplan.generallogistics.network.SyncWrenchBatchFacePacket;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public class ClientBlockEvents {
    private ClientBlockEvents() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getEntity().getItemInHand(event.getHand());
        if (FactoryWrenchItem.isFactoryWrench(held)) {
            BlockState state = event.getLevel().getBlockState(event.getPos());
            if (state.getBlock() instanceof WirelessManagerBlock) {
                if (!FactoryWrenchItem.isBoundTo(held, event.getPos())) {
                    play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F);
                } else {
                    play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F);
                }
            } else {
                // 对齐 AE2LT：扳手右键方块的控制统一交给服务端 packet 处理（客户端只发意图；Ctrl=整组、非Ctrl=单块）。
                java.util.List<net.minecraft.core.BlockPos> group = Screen.hasControlDown()
                        ? WrenchHighlightRenderer.computeBatchGroup(event.getLevel(), event.getPos())
                        : java.util.List.of(event.getPos());
                ModLog.LOGGER.info("[GL batch] client sending {} face(s) ctrl={} side={} shift={}",
                        group.size(), Screen.hasControlDown(), event.getHitVec().getDirection(), event.getEntity().isShiftKeyDown());
                PacketDistributor.sendToServer(new SyncWrenchBatchFacePacket(group, event.getHitVec().getDirection(), event.getEntity().isShiftKeyDown()));
                event.setUseItem(TriState.TRUE);
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F);
            }
        }
    }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, pitch));
    }
}
