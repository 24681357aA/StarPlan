package com.tqls.starplan.ae2ltoverlimit.registry;

import com.tqls.starplan.ae2ltoverlimit.item.OverlimitCrystalItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

import static com.tqls.starplan.register.SPItems.ITEMS;

public class ModItems {
    public static final DeferredItem<Item> OVERLIMIT_CRYSTAL = ITEMS.registerItem(
            "overlimit_crystal",
            OverlimitCrystalItem::new,
            new Item.Properties());

    public static final DeferredItem<Item> OVERLIMIT_CRYSTAL_DUST = ITEMS.registerItem(
            "overlimit_crystal_dust",
            Item::new,
            new Item.Properties());

    public static void register() {}
}
