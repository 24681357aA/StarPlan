package com.tqls.starplan.generallogistics.items;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

public class FactoryWrenchItem extends Item {
    public FactoryWrenchItem() {
        super(new Item.Properties().stacksTo(1));
    }

    public static boolean isFactoryWrench(ItemStack stack) {
        return stack.getItem() instanceof FactoryWrenchItem;
    }

    public static boolean isHoldingFactoryWrench(Player player) {
        return isFactoryWrench(player.getMainHandItem());
    }

    @Nullable
    public static BlockPos getBoundPos(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.contains("Bound")) {
            CompoundTag bound = tag.getCompound("Bound");
            return new BlockPos(bound.getInt("X"), bound.getInt("Y"), bound.getInt("Z"));
        }
        return null;
    }

    public static boolean isBoundTo(ItemStack stack, BlockPos pos) {
        BlockPos bound = getBoundPos(stack);
        return bound != null && bound.equals(pos);
    }

    public static boolean isBound(ItemStack stack) {
        return getBoundPos(stack) != null;
    }

    public static void setBound(ItemStack stack, BlockPos pos) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag bound = new CompoundTag();
        bound.putInt("X", pos.getX());
        bound.putInt("Y", pos.getY());
        bound.putInt("Z", pos.getZ());
        tag.put("Bound", bound);
        if (!tag.contains("Channel")) {
            tag.putInt("Channel", 1);
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int getChannel(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.contains("Channel") ? tag.getInt("Channel") : 1;
    }

    public static void setChannel(ItemStack stack, int channel) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putInt("Channel", Math.max(1, channel));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
