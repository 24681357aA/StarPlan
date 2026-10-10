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
                if (Screen.hasControlDown()) {
                    ModLog.LOGGER.info("[GL batch] client sending pos={} side={} shift={}", event.getPos(), event.getHitVec().getDirection(), event.getEntity().isShiftKeyDown());
                    PacketDistributor.sendToServer(new SyncWrenchBatchFacePacket(List.of(event.getPos()), event.getHitVec().getDirection(), event.getEntity().isShiftKeyDown()));
                    event.setUseItem(TriState.TRUE);
                    event.setCancellationResult(InteractionResult.SUCCESS);
                    event.setCanceled(true);
                }
                play(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F);
            }
        }
    }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, pitch));
    }
}
