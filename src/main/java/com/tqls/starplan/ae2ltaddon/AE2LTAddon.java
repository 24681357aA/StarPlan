package com.tqls.starplan.ae2ltaddon;

import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import com.tqls.starplan.StarPlan;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

public class AE2LTAddon {
    public static final String ModuleID = "ae2ltaddon";
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = StarPlan.CREATIVE_MODE_TABS;
    public static final Logger LOGGER = StarPlan.LOGGER;

    public AE2LTAddon(IEventBus modEventBus, ModContainer modContainer) {

    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {

    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {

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

    }
}
