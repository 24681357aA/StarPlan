package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.blocks.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModTileEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "general_logistics");

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPipeTileEntity>> ITEM_PIPE =
            BLOCK_ENTITIES.register("item_pipe", () -> BlockEntityType.Builder.of(
                    ItemPipeTileEntity::new,
                    ModBlocks.ITEM_PIPE.get(),
                    ModBlocks.FLUID_PIPE.get(),
                    ModBlocks.GAS_PIPE.get(),
                    ModBlocks.UNIVERSAL_PIPE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeTileEntity>> FLUID_PIPE =
            BLOCK_ENTITIES.register("fluid_pipe", () -> BlockEntityType.Builder.of(
                    FluidPipeTileEntity::new,
                    ModBlocks.FLUID_PIPE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasPipeTileEntity>> GAS_PIPE =
            BLOCK_ENTITIES.register("gas_pipe", () -> BlockEntityType.Builder.of(
                    GasPipeTileEntity::new,
                    ModBlocks.GAS_PIPE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterTileEntity>> ROUTER =
            BLOCK_ENTITIES.register("router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterTileEntity(null, pos, state),
                    ModBlocks.ROUTER.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UniversalPipeTileEntity>> UNIVERSAL_PIPE =
            BLOCK_ENTITIES.register("universal_pipe", () -> BlockEntityType.Builder.of(
                    UniversalPipeTileEntity::new,
                    ModBlocks.UNIVERSAL_PIPE.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterEnergyTileEntity>> ENERGY_ROUTER =
            BLOCK_ENTITIES.register("energy_router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterEnergyTileEntity(null, pos, state),
                    ModBlocks.ENERGY_ROUTER.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessConnectorTileEntity>> WIRELESS_CONNECTOR =
            BLOCK_ENTITIES.register("wireless_connector", () -> BlockEntityType.Builder.of(
                    WirelessConnectorTileEntity::new,
                    ModBlocks.WIRELESS_CONNECTOR.get()
            ).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessManagerTileEntity>> WIRELESS_MANAGER =
            BLOCK_ENTITIES.register("wireless_manager", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WirelessManagerTileEntity(null, pos, state),
                    ModBlocks.WIRELESS_MANAGER.get()
            ).build(null));

    public static void init(IEventBus modEventBus) {
        BLOCK_ENTITIES.register(modEventBus);
    }
}