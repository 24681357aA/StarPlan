package com.tqls.starplan.ecoextra.api;

import cn.dancingsnow.neoecoae.NeoECOAE;
import com.tqls.starplan.ecoextra.ECOExtra;
import cn.dancingsnow.neoecoae.api.ECOCellModels;
import com.tqls.starplan.ecoextra.all.NEEItems;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

public class ECOECellModels extends ECOCellModels {
    private static final Map<Holder<Item>, ResourceLocation> deferredRegistration = new HashMap<>();
    private static final Map<Item, ResourceLocation> registry = new IdentityHashMap<>();
    public static final ResourceLocation DEFAULT_MODEL = NeoECOAE.id("block/cell/storage_cell_default");

    static {
        register(NEEItems.ECO_ITEM_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_item"));
        register(NEEItems.ECO_ITEM_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_item"));
        register(NEEItems.ECO_ITEM_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_item"));
        register(NEEItems.ECO_ITEM_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_item"));
        register(NEEItems.ECO_FLUID_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_fluid"));
        register(NEEItems.ECO_FLUID_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_fluid"));
        register(NEEItems.ECO_FLUID_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_fluid"));
        register(NEEItems.ECO_FLUID_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_fluid"));
    }

    public static ResourceLocation getModelLocation(Item item) {
        if (item == null) {
            return DEFAULT_MODEL;
        }
        return registry.getOrDefault(item, DEFAULT_MODEL);
    }

    public static void register(Holder<Item> item, ResourceLocation model) {
        deferredRegistration.put(item, model);
    }

    public static void register(Item item, ResourceLocation model) {
        registry.put(item, model);
    }

    public static void runDeferredRegistration() {
        deferredRegistration.forEach((itemHolder, location) -> register(itemHolder.value(), location));
    }

    @SubscribeEvent
    public static void on(ModelEvent.RegisterAdditional e) {
        registry.forEach((__, location) -> e.register(ModelResourceLocation.standalone(location)));
        e.register(ModelResourceLocation.standalone(DEFAULT_MODEL));
    }

    public static Map<Item, ResourceLocation> getRegistry() {
        return ECOECellModels.registry;
    }
}
