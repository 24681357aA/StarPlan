package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.FluidPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.ItemPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blockentity.UniversalPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * GL 方块实体注册。带真实类型构造器的 BE（Router 等）在 lambda 内用限定名自引用
 * （{@code ModBlockEntities.XXX_BE}，JLS 禁止字段初始化器 lambda 里的简单名自引用）。
 */
public final class ModBlockEntities {
    private ModBlockEntities() {
    }

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, StarPlan.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPipeTileEntity>> ITEM_PIPE_BE =
            BLOCK_ENTITIES.register("item_pipe", () -> BlockEntityType.Builder.of(ItemPipeTileEntity::new, ModBlocks.ITEM_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeTileEntity>> FLUID_PIPE_BE =
            BLOCK_ENTITIES.register("fluid_pipe", () -> BlockEntityType.Builder.of(FluidPipeTileEntity::new, ModBlocks.FLUID_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasPipeTileEntity>> GAS_PIPE_BE =
            BLOCK_ENTITIES.register("gas_pipe", () -> BlockEntityType.Builder.of(GasPipeTileEntity::new, ModBlocks.GAS_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UniversalPipeTileEntity>> UNIVERSAL_PIPE_BE =
            BLOCK_ENTITIES.register("universal_pipe", () -> BlockEntityType.Builder.of(UniversalPipeTileEntity::new, ModBlocks.UNIVERSAL_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterTileEntity>> ROUTER_BE =
            BLOCK_ENTITIES.register("router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterTileEntity(ModBlockEntities.ROUTER_BE.get(), pos, state), ModBlocks.ROUTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterEnergyTileEntity>> ENERGY_ROUTER_BE =
            BLOCK_ENTITIES.register("energy_router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterEnergyTileEntity(ModBlockEntities.ENERGY_ROUTER_BE.get(), pos, state), ModBlocks.ENERGY_ROUTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessConnectorTileEntity>> WIRELESS_CONNECTOR_BE =
            BLOCK_ENTITIES.register("wireless_connector", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WirelessConnectorTileEntity(ModBlockEntities.WIRELESS_CONNECTOR_BE.get(), pos, state), ModBlocks.WIRELESS_CONNECTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessManagerTileEntity>> WIRELESS_MANAGER_BE =
            BLOCK_ENTITIES.register("wireless_manager", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WirelessManagerTileEntity(ModBlockEntities.WIRELESS_MANAGER_BE.get(), pos, state), ModBlocks.WIRELESS_MANAGER.get()).build(null));

    /** 仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线统一由 ModuleRegistry 负责。 */
    public static void init() {
    }
}
