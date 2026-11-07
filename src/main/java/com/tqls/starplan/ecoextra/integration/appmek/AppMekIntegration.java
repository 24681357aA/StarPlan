package com.tqls.starplan.ecoextra.integration.appmek;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.integration.appmek.item.ECOChemicalStorageCellItem;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("appmek")
public class AppMekIntegration {
    public void apply() {
        NEEAppMekItems.register();

        ECOECellModels.register(NEEAppMekItems.ECO_CHEMICAL_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_chemical"));
        ECOECellModels.register(NEEAppMekItems.ECO_CHEMICAL_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_chemical"));
        ECOECellModels.register(NEEAppMekItems.ECO_CHEMICAL_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_chemical"));
        ECOECellModels.register(NEEAppMekItems.ECO_CHEMICAL_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_chemical"));

        ECOExtra.MOD_BUS.addListener(this::initUpgrades);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();

            List<ItemEntry<ECOChemicalStorageCellItem>> cells = List.of(
                    NEEAppMekItems.ECO_CHEMICAL_CELL_1G
            );
            for (ItemEntry<ECOChemicalStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }}
