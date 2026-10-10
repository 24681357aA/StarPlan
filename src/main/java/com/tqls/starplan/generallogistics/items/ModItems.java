package com.tqls.starplan.generallogistics.items;

import com.tqls.starplan.generallogistics.blocks.*;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModItems {
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems("general_logistics");

    // Tool items
    public static final DeferredItem<WrenchItem> WRENCH =
            ITEMS.register("wrench", WrenchItem::new);
    public static final DeferredItem<GhostWrenchItem> GHOST_WRENCH =
            ITEMS.register("ghost_wrench", GhostWrenchItem::new);
    public static final DeferredItem<LogisticsCoreItem> LOGISTICS_CORE =
            ITEMS.register("logistics_core", LogisticsCoreItem::new);
    public static final DeferredItem<FactoryWrenchItem> FACTORY_WRENCH =
            ITEMS.register("factory_wrench", FactoryWrenchItem::new);

    // Block items
    public static final DeferredItem<BlockItem> ITEM_PIPE_ITEM =
            ITEMS.register("item_pipe", () -> new BlockItem(ModBlocks.ITEM_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> FLUID_PIPE_ITEM =
            ITEMS.register("fluid_pipe", () -> new BlockItem(ModBlocks.FLUID_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> GAS_PIPE_ITEM =
            ITEMS.register("gas_pipe", () -> new BlockItem(ModBlocks.GAS_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> ROUTER_ITEM =
            ITEMS.register("router", () -> new BlockItem(ModBlocks.ROUTER.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> UNIVERSAL_PIPE_ITEM =
            ITEMS.register("universal_pipe", () -> new BlockItem(ModBlocks.UNIVERSAL_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> ENERGY_ROUTER_ITEM =
            ITEMS.register("energy_router", () -> new BlockItem(ModBlocks.ENERGY_ROUTER.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WIRELESS_CONNECTOR_ITEM =
            ITEMS.register("wireless_connector", () -> new BlockItem(ModBlocks.WIRELESS_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WIRELESS_MANAGER_ITEM =
            ITEMS.register("wireless_manager", () -> new BlockItem(ModBlocks.WIRELESS_MANAGER.get(), new Item.Properties()));

    public static void init(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}