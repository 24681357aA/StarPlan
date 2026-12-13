package com.tqls.starplan.ecoextra;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.all.*;
import com.tqls.starplan.ecoextra.api.integration.IntegrationManager;
import com.tqls.starplan.ecoextra.data.NEEDataGen;
import com.tqls.starplan.register.NERegister;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.NewRegistryEvent;

import java.util.List;

public class ECOExtra {
    public static final String ModuleID = "ecoextra";
    private static final IntegrationManager integrationManager = new IntegrationManager();
    public static final IEventBus MOD_BUS = StarPlan.MOD_BUS;
    public static final NERegistrate REGISTRATE = NERegister.REGISTRATE;

    public ECOExtra(IEventBus modEventBus, ModContainer modContainer) {
        NEECreativeTabs.register();
        NEEItems.register();
        NEEBlocks.register();
        NEEBlockEntities.register();
        NEEDataGen.configureDataGen();
        NEEECOTiers.register();
        StartupNotificationManager.addModMessage("[Neo ECO AE Extra] Loading Integrations");
        integrationManager.compileContent();
        integrationManager.loadAllIntegrations();
        StartupNotificationManager.addModMessage("[Neo ECO AE Extra] Integrations Load Complete");
        modEventBus.addListener(this::initUpgrades);
        modEventBus.addListener(this::newRegistrate);
        NeoForge.EVENT_BUS.addListener(NEETooltips::register);
        StarPlan.moduleLoaded(ModuleID);
    }

    public static ResourceLocation id(String path) {
        return StarPlan.id(path);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();
            Upgrades.add(AEItems.SPEED_CARD, NEBlocks.INTEGRATED_WORKING_STATION.get(), 4);
            List<ItemEntry<ECOStorageCellItem>> cells = List.of(
                    NEEItems.ECO_ITEM_CELL_1G,
                    NEEItems.ECO_ITEM_CELL_4G,
                    NEEItems.ECO_ITEM_CELL_16G,
                    NEEItems.ECO_ITEM_CELL_64G,
                    NEEItems.ECO_BULK_ITEM_CELL_1G,
                    NEEItems.ECO_BULK_ITEM_CELL_4G,
                    NEEItems.ECO_BULK_ITEM_CELL_16G,
                    NEEItems.ECO_BULK_ITEM_CELL_64G,
                    NEEItems.ECO_FLUID_CELL_1G,
                    NEEItems.ECO_FLUID_CELL_4G,
                    NEEItems.ECO_FLUID_CELL_16G,
                    NEEItems.ECO_FLUID_CELL_64G
            );
            for (ItemEntry<ECOStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }

    private void newRegistrate(NewRegistryEvent event) {
        event.register(NEERegistries.ECO_TIER);
    }
}
