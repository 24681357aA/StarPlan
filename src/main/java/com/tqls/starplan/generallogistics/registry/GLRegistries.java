package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.generallogistics.blockentity.FluidPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.ItemPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blockentity.UniversalPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.blocks.FluidPipeBlock;
import com.tqls.starplan.generallogistics.blocks.GasPipeBlock;
import com.tqls.starplan.generallogistics.blocks.ItemPipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBlock;
import com.tqls.starplan.generallogistics.blocks.RouterEnergyBlock;
import com.tqls.starplan.generallogistics.blocks.UniversalPipeBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import com.tqls.starplan.generallogistics.items.GhostWrenchItem;
import com.tqls.starplan.generallogistics.items.LogisticsCoreItem;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * General Logistics 注册器聚合门面（starplan 命名空间）。
 *
 * <p>实际定义已按类别拆分到 {@link ModBlocks} / {@link ModItems} / {@link ModBlockEntities} /
 * {@link ModMenuTypes} / {@link ModCreativeTabs}；本类只保留同名的静态别名（指向各 Mod*），
 * 以零改动地维持既有 {@code GLRegistries.XXX} 引用。新代码建议直接引用对应 Mod* 类。</p>
 *
 * <p>约定：方块 / 物品 / 方块实体三组必须同 ns、同 path，否则 BlockItem 关联与 loot table 会错位。</p>
 */
public final class GLRegistries {
    private GLRegistries() {
    }

    // ---- DeferredRegister 别名 ----
    public static final DeferredRegister.Blocks BLOCKS = ModBlocks.BLOCKS;
    public static final DeferredRegister.Items ITEMS = ModItems.ITEMS;
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = ModBlockEntities.BLOCK_ENTITIES;
    public static final DeferredRegister<MenuType<?>> MENUS = ModMenuTypes.MENUS;
    public static final DeferredRegister<CreativeModeTab> CREATIVE = ModCreativeTabs.CREATIVE;
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GL_CREATIVE_TAB = ModCreativeTabs.GL_CREATIVE_TAB;

    // ---- 方块 ----
    public static final DeferredBlock<ItemPipeBlock> ITEM_PIPE = ModBlocks.ITEM_PIPE;
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE = ModBlocks.FLUID_PIPE;
    public static final DeferredBlock<GasPipeBlock> GAS_PIPE = ModBlocks.GAS_PIPE;
    public static final DeferredBlock<UniversalPipeBlock> UNIVERSAL_PIPE = ModBlocks.UNIVERSAL_PIPE;
    public static final DeferredBlock<RouterBlock> ROUTER = ModBlocks.ROUTER;
    public static final DeferredBlock<RouterEnergyBlock> ENERGY_ROUTER = ModBlocks.ENERGY_ROUTER;
    public static final DeferredBlock<WirelessConnectorBlock> WIRELESS_CONNECTOR = ModBlocks.WIRELESS_CONNECTOR;
    public static final DeferredBlock<WirelessManagerBlock> WIRELESS_MANAGER = ModBlocks.WIRELESS_MANAGER;

    // ---- 物品（BlockItem + 扳手/核心）----
    public static final DeferredItem<BlockItem> ITEM_PIPE_ITEM = ModItems.ITEM_PIPE_ITEM;
    public static final DeferredItem<BlockItem> FLUID_PIPE_ITEM = ModItems.FLUID_PIPE_ITEM;
    public static final DeferredItem<BlockItem> GAS_PIPE_ITEM = ModItems.GAS_PIPE_ITEM;
    public static final DeferredItem<BlockItem> UNIVERSAL_PIPE_ITEM = ModItems.UNIVERSAL_PIPE_ITEM;
    public static final DeferredItem<BlockItem> ROUTER_ITEM = ModItems.ROUTER_ITEM;
    public static final DeferredItem<BlockItem> ENERGY_ROUTER_ITEM = ModItems.ENERGY_ROUTER_ITEM;
    public static final DeferredItem<BlockItem> WIRELESS_CONNECTOR_ITEM = ModItems.WIRELESS_CONNECTOR_ITEM;
    public static final DeferredItem<BlockItem> WIRELESS_MANAGER_ITEM = ModItems.WIRELESS_MANAGER_ITEM;
    public static final DeferredItem<WrenchItem> WRENCH = ModItems.WRENCH;
    public static final DeferredItem<GhostWrenchItem> GHOST_WRENCH = ModItems.GHOST_WRENCH;
    public static final DeferredItem<LogisticsCoreItem> LOGISTICS_CORE = ModItems.LOGISTICS_CORE;
    public static final DeferredItem<FactoryWrenchItem> FACTORY_WRENCH = ModItems.FACTORY_WRENCH;

    // ---- 方块实体 ----
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPipeTileEntity>> ITEM_PIPE_BE = ModBlockEntities.ITEM_PIPE_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeTileEntity>> FLUID_PIPE_BE = ModBlockEntities.FLUID_PIPE_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasPipeTileEntity>> GAS_PIPE_BE = ModBlockEntities.GAS_PIPE_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UniversalPipeTileEntity>> UNIVERSAL_PIPE_BE = ModBlockEntities.UNIVERSAL_PIPE_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterTileEntity>> ROUTER_BE = ModBlockEntities.ROUTER_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterEnergyTileEntity>> ENERGY_ROUTER_BE = ModBlockEntities.ENERGY_ROUTER_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessConnectorTileEntity>> WIRELESS_CONNECTOR_BE = ModBlockEntities.WIRELESS_CONNECTOR_BE;
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessManagerTileEntity>> WIRELESS_MANAGER_BE = ModBlockEntities.WIRELESS_MANAGER_BE;

    // ---- 菜单类型 ----
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_PIPE = ModMenuTypes.MENU_PIPE;
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_ROUTER = ModMenuTypes.MENU_ROUTER;
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_UNIVERSAL_PIPE = ModMenuTypes.MENU_UNIVERSAL_PIPE;
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CONNECTOR = ModMenuTypes.MENU_WIRELESS_CONNECTOR;
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CHANNEL = ModMenuTypes.MENU_WIRELESS_CHANNEL;

    /**
     * 把全部注册器挂到 mod 事件总线。<b>必须在构造器内调用</b>（早于 NeoForge 的 RegisterEvent）。
     */
    public static void registerAll(IEventBus modBus) {
        ModBlocks.register(modBus);
        ModItems.register(modBus);
        ModBlockEntities.register(modBus);
        ModMenuTypes.register(modBus);
        ModCreativeTabs.register(modBus);
    }
}
