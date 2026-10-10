package com.tqls.starplan.ae2ltaddon;

import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T1SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T2SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T3SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

public class AE2LTAddon {
    public static final String ModuleID = "ae2ltaddon";
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = StarPlan.CREATIVE_MODE_TABS;
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AE2LTA_TAB;
    public static final Logger LOGGER = StarPlan.LOGGER;

    public AE2LTAddon(IEventBus modEventBus, ModContainer modContainer) {
        ModABlocks.BLOCKS.register(modEventBus);
        ModABlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::commonSetup);
        StarPlan.moduleLoaded(ModuleID);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                OverloadedControllerBlockEntity::getEnergyStorageCapability);
        event.registerBlockEntity(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                (blockEntity, context) -> (IInWorldGridNodeHost) blockEntity);
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                OverloadedControllerBlockEntity::getEnergyStorageCapability);
        event.registerBlockEntity(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                (blockEntity, context) -> (IInWorldGridNodeHost) blockEntity);
        event.registerBlockEntity(
                Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                OverloadedControllerBlockEntity::getEnergyStorageCapability);
        event.registerBlockEntity(
                AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                (blockEntity, context) -> (IInWorldGridNodeHost) blockEntity);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // 绑定 BlockEntityType 到 Block（类似 AE2LT 的做法）
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                    T1SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (T1SEOControllerBlockEntity) be)
            );
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                    T2SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (T2SEOControllerBlockEntity) be)
            );
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                    T3SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (T3SEOControllerBlockEntity) be)
            );
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void setupSEOControllerBlock(
            AEBaseEntityBlock block,
            BlockEntityType beType,
            Class beClass,
            BlockEntityTicker serverTicker) {
        block.setBlockEntity(beClass, beType, null, serverTicker);
        AEBaseBlockEntity.registerBlockEntityItem(beType, block.asItem());
    }

    static {
        AE2LTA_TAB = CREATIVE_MODE_TABS.register("ae2ltaddon", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.starplan.ae2ltaddon"))
                .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
                .icon(() -> ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.asItem().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1);
                    output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2);
                    output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3);
                }).build()
        );
    }
}
