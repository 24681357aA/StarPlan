package com.tqls.starplan.ae2lt_excessive.registry;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2lt_excessive.item.excessiveCrystalItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItems {
    public static final DeferredRegister.Items ITEMS;
    public static final DeferredItem<Item> EXCESSIVE_CRYSTAL;

    static {
        ITEMS = DeferredRegister.createItems(StarPlan.MODID);
        EXCESSIVE_CRYSTAL = ITEMS.registerItem(
                "excessive_crystal",
                excessiveCrystalItem::new,
                new  Item.Properties());
    }
}
