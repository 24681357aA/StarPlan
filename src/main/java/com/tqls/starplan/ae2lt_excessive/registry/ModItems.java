package com.tqls.starplan.ae2lt_excessive.registry;

import com.tqls.starplan.ae2lt_excessive.item.excessiveCrystalItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

import static com.tqls.starplan.register.SPItems.ITEMS;

public class ModItems {
    public static final DeferredItem<Item> EXCESSIVE_CRYSTAL= ITEMS.registerItem(
            "excessive_crystal",
            excessiveCrystalItem::new,
            new  Item.Properties());

    public static void register() {}
}
