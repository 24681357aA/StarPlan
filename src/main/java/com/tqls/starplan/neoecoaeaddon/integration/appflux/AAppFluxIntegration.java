package com.tqls.starplan.neoecoaeaddon.integration.appflux;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.integration.appflux.item.ECOFeStorageCellItem;
import com.tqls.starplan.neoecoaeaddon.ANeoEcoAE;
import com.tqls.starplan.neoecoaeaddon.api.AECOCellModels;
import com.tqls.starplan.neoecoaeaddon.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("appflux")
public class AAppFluxIntegration {
    public void apply() {
        ANEAppFluxItems.register();
        AECOCellModels.register(ANEAppFluxItems.ECO_FE_CELL_1G, ANeoEcoAE.id("block/cell/storage_cell_l13_fe"));
        AECOCellModels.register(ANEAppFluxItems.ECO_FE_CELL_4G, ANeoEcoAE.id("block/cell/storage_cell_l18_fe"));
        AECOCellModels.register(ANEAppFluxItems.ECO_FE_CELL_16G, ANeoEcoAE.id("block/cell/storage_cell_l24_fe"));
        AECOCellModels.register(ANEAppFluxItems.ECO_FE_CELL_64G, ANeoEcoAE.id("block/cell/storage_cell_l31_fe"));

        ANeoEcoAE.MOD_BUS.addListener(this::initUpgrades);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();
            List<ItemEntry<ECOFeStorageCellItem>> cells = List.of(
                    ANEAppFluxItems.ECO_FE_CELL_1G,
                    ANEAppFluxItems.ECO_FE_CELL_4G,
                    ANEAppFluxItems.ECO_FE_CELL_16G,
                    ANEAppFluxItems.ECO_FE_CELL_64G
            );
            for (ItemEntry<ECOFeStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }
}
