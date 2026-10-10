package com.tqls.starplan.ecoextra.integration.dataenergistics;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.integration.dataenergistics.ECODataStorageCellItem;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

//@Integration("data_energistics")
public class DataEnergisticsIntegration {
    public void apply() {
        NEEDataItems.register();
        ECOECellModels.register(NEEDataItems.ECO_DATA_CELL_1G, NeoECOAE.id("block/cell/storage_cell_l13_data"));
        ECOECellModels.register(NEEDataItems.ECO_DATA_CELL_4G, NeoECOAE.id("block/cell/storage_cell_l18_data"));
        ECOECellModels.register(NEEDataItems.ECO_DATA_CELL_16G, NeoECOAE.id("block/cell/storage_cell_l24_data"));
        ECOECellModels.register(NEEDataItems.ECO_DATA_CELL_64G, NeoECOAE.id("block/cell/storage_cell_l31_data"));
        ECOExtra.MOD_BUS.addListener(this::initUpgrades);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();

            for(ItemEntry<ECODataStorageCellItem> cell : List.of(NEEDataItems.ECO_DATA_CELL_1G, NEEDataItems.ECO_DATA_CELL_4G, NEEDataItems.ECO_DATA_CELL_16G, NEEDataItems.ECO_DATA_CELL_64G)) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }

        });
    }
}
