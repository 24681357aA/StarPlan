package com.tqls.starplan.neoecoaeaddon.integration.appmek;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.integration.appmek.item.ECOChemicalStorageCellItem;
import com.tqls.starplan.neoecoaeaddon.ANeoEcoAE;
import com.tqls.starplan.neoecoaeaddon.api.AECOCellModels;
import com.tqls.starplan.neoecoaeaddon.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("appmek")
public class AAppMekIntegration {
    public void apply() {
        ANEAppMekItems.register();

        AECOCellModels.register(ANEAppMekItems.ECO_CHEMICAL_CELL_1G, ANeoEcoAE.id("block/cell/storage_cell_l13_chemical"));
        AECOCellModels.register(ANEAppMekItems.ECO_CHEMICAL_CELL_4G, ANeoEcoAE.id("block/cell/storage_cell_l18_chemical"));
        AECOCellModels.register(ANEAppMekItems.ECO_CHEMICAL_CELL_16G, ANeoEcoAE.id("block/cell/storage_cell_l24_chemical"));
        AECOCellModels.register(ANEAppMekItems.ECO_CHEMICAL_CELL_64G, ANeoEcoAE.id("block/cell/storage_cell_l31_chemical"));
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();

            List<ItemEntry<ECOChemicalStorageCellItem>> cells = List.of(
                    ANEAppMekItems.ECO_CHEMICAL_CELL_1G
            );
            for (ItemEntry<ECOChemicalStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }}
