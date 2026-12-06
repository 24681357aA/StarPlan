package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import com.tqls.starplan.generallogistics.items.GhostWrenchItem;
import com.tqls.starplan.generallogistics.items.LogisticsCoreItem;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** GL 物品注册（BlockItem 跟随方块 + 扳手/核心独立物品，starplan 命名空间）。 */
public final class ModItems {
    private ModItems() {
    }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(StarPlan.MODID);

    // 8 个方块物品（同 ns/path 对齐方块）
    public static final DeferredItem<BlockItem> ITEM_PIPE_ITEM = ITEMS.register("item_pipe", () -> new BlockItem(ModBlocks.ITEM_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> FLUID_PIPE_ITEM = ITEMS.register("fluid_pipe", () -> new BlockItem(ModBlocks.FLUID_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> GAS_PIPE_ITEM = ITEMS.register("gas_pipe", () -> new BlockItem(ModBlocks.GAS_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> UNIVERSAL_PIPE_ITEM = ITEMS.register("universal_pipe", () -> new BlockItem(ModBlocks.UNIVERSAL_PIPE.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> ROUTER_ITEM = ITEMS.register("router", () -> new BlockItem(ModBlocks.ROUTER.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> ENERGY_ROUTER_ITEM = ITEMS.register("energy_router", () -> new BlockItem(ModBlocks.ENERGY_ROUTER.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WIRELESS_CONNECTOR_ITEM = ITEMS.register("wireless_connector", () -> new BlockItem(ModBlocks.WIRELESS_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WIRELESS_MANAGER_ITEM = ITEMS.register("wireless_manager", () -> new BlockItem(ModBlocks.WIRELESS_MANAGER.get(), new Item.Properties()));

    // 扳手 / 核心物品
    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.register("wrench", WrenchItem::new);
    public static final DeferredItem<GhostWrenchItem> GHOST_WRENCH = ITEMS.register("ghost_wrench", GhostWrenchItem::new);
    public static final DeferredItem<LogisticsCoreItem> LOGISTICS_CORE = ITEMS.register("logistics_core", LogisticsCoreItem::new);
    public static final DeferredItem<FactoryWrenchItem> FACTORY_WRENCH = ITEMS.register("factory_wrench", FactoryWrenchItem::new);

    /** 仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线统一由 ModuleRegistry 负责。 */
    public static void init() {
    }
}
