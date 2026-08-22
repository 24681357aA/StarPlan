package com.tqls.starplan.neoecoaeaddon;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.neoecoaeaddon.all.*;
import com.tqls.starplan.neoecoaeaddon.api.integration.IntegrationManager;
import com.tqls.starplan.neoecoaeaddon.data.ANEDataGen;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.progress.StartupNotificationManager;

import java.util.List;

public class ANeoEcoAE {
    private static final IntegrationManager integrationManager = new IntegrationManager();
    public static IEventBus MOD_BUS = StarPlan.MOD_BUS;
    public static final NERegistrate REGISTRATE = StarPlan.REGISTRATE;

    public static void register(){
        ANECreativeTabs.register();
        ANEItems.register();
        ANEBlocks.register();
        ANEBlockEntities.register();
        ANEDataGen.configureDataGen();
        ANEEcoTiers.register();
    }

    public static void register_IM() {
        StartupNotificationManager.addModMessage("[Neo ECO AE Addon] Loading Integrations");
        integrationManager.compileContent();
        integrationManager.loadAllIntegrations();
        StartupNotificationManager.addModMessage("[Neo ECO AE Addon] Integrations Load Complete");
    }

    public static ResourceLocation id(String path) {
        return StarPlan.id(path);
    }

    public static void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();
            Upgrades.add(AEItems.SPEED_CARD, NEBlocks.INTEGRATED_WORKING_STATION.get(), 4);
            List<ItemEntry<ECOStorageCellItem>> cells = List.of(
                    ANEItems.ECO_ITEM_CELL_1G,
                    ANEItems.ECO_ITEM_CELL_4G,
                    ANEItems.ECO_ITEM_CELL_16G,
                    ANEItems.ECO_ITEM_CELL_64G,
                    ANEItems.ECO_FLUID_CELL_1G,
                    ANEItems.ECO_FLUID_CELL_4G,
                    ANEItems.ECO_FLUID_CELL_16G,
                    ANEItems.ECO_FLUID_CELL_64G
            );
            for (ItemEntry<ECOStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }
}
