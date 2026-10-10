package com.tqls.starplan.generallogistics.items;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class GhostWrenchItem extends Item {
    public GhostWrenchItem() {
        super(new Item.Properties().stacksTo(1));
    }

    public static boolean isGhostWrench(ItemStack stack) {
        return stack.getItem() instanceof GhostWrenchItem;
    }

    public static boolean isHoldingGhostWrench(Player player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (isGhostWrench(stack)) return true;
        }
        return false;
    }
}