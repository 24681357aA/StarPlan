package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.GLModule;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

public class WrenchClientEvents {

    @SubscribeEvent
    public static void onMouseScrolled(MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null) {
            if (mc.player.isShiftKeyDown()) {
                ItemStack wrench = mc.player.getMainHandItem();
                if (FactoryWrenchItem.isFactoryWrench(wrench)) {
                    if (FactoryWrenchItem.isBound(wrench)) {
                        event.setCanceled(true);
                        // 遗留项 A9（G2 断链回填）：滚轮换频道 → C2S 包（此前空 TODO，
                        // SyncWrenchChannelPacket.handle 是 setChannel 全仓唯一调用方 = 死码）。
                        // 1..64 循环；服务端 handle 侧补「必须已绑定」守卫（低危改自己物品）。
                        int current = FactoryWrenchItem.getChannel(wrench);
                        int delta = event.getScrollDeltaY() > 0 ? 1 : -1;
                        int next = ((current - 1 + delta + 64) % 64) + 1;
                        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                                new com.tqls.starplan.generallogistics.network.SyncWrenchChannelPacket(
                                        FactoryWrenchItem.getBoundPos(wrench), next));
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        
        Player player = mc.player;
        ItemStack wrench = player.getMainHandItem();
        if (FactoryWrenchItem.isFactoryWrench(wrench)) {
            GuiGraphics guiGraphics = event.getGuiGraphics();
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            int x = width / 2;
            int y = height - 36;
            
            Component hint;
            if (FactoryWrenchItem.getBoundPos(wrench) == null) {
                hint = Component.translatable("gui.general_logistics.wrench_unbound");
            } else {
                hint = Component.translatable("gui.general_logistics.channel_hint", FactoryWrenchItem.getChannel(wrench));
                // TODO: Check if channel is unused and show warning
            }
            guiGraphics.drawString(mc.font, hint, x - mc.font.width(hint) / 2, y, 0xFFFFFF, true);
        }
    }
}
