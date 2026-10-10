package com.tqls.starplan.ecoextra.integration.ae2omnicells;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.integration.ae2omnicells.item.ECOUniversalStorageCellItem;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("ae2omnicells")
public class AE2OmniCellsIntegration {
    public void apply() {
        NEEOmniItems.register();
        registerModels("omni", NEEOmniItems.ECO_OMNI_CELL_1G, NEEOmniItems.ECO_OMNI_CELL_4G, NEEOmniItems.ECO_OMNI_CELL_16G, NEEOmniItems.ECO_OMNI_CELL_64G);
        registerModels("complex_omni", NEEOmniItems.ECO_COMPLEX_OMNI_CELL_1G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_4G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_16G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_64G);
        registerModels("quantum_omni", NEEOmniItems.ECO_QUANTUM_OMNI_CELL_1G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_4G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_16G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_64G);
        ECOExtra.MOD_BUS.addListener(this::commonSetup);
    }

    public void applyClient() {
        registerResolvedModels("omni", NEEOmniItems.ECO_OMNI_CELL_1G, NEEOmniItems.ECO_OMNI_CELL_4G, NEEOmniItems.ECO_OMNI_CELL_16G, NEEOmniItems.ECO_OMNI_CELL_64G);
        registerResolvedModels("complex_omni", NEEOmniItems.ECO_COMPLEX_OMNI_CELL_1G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_4G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_16G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_64G);
        registerResolvedModels("quantum_omni", NEEOmniItems.ECO_QUANTUM_OMNI_CELL_1G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_4G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_16G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_64G);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String group = GuiText.StorageCells.getTranslationKey();

            for(ItemEntry<ECOUniversalStorageCellItem> cell : allCells()) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, group);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, group);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, group);
            }

        });
    }

    private static List<ItemEntry<ECOUniversalStorageCellItem>> allCells() {
        return List.of(
                NEEOmniItems.ECO_OMNI_CELL_1G, NEEOmniItems.ECO_OMNI_CELL_4G, NEEOmniItems.ECO_OMNI_CELL_16G, NEEOmniItems.ECO_OMNI_CELL_64G,
                NEEOmniItems.ECO_COMPLEX_OMNI_CELL_1G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_4G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_16G, NEEOmniItems.ECO_COMPLEX_OMNI_CELL_64G,
                NEEOmniItems.ECO_QUANTUM_OMNI_CELL_1G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_4G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_16G, NEEOmniItems.ECO_QUANTUM_OMNI_CELL_64G
        );
    }

    private static void registerModels(String family, ItemEntry<ECOUniversalStorageCellItem> l13, ItemEntry<ECOUniversalStorageCellItem> l18, ItemEntry<ECOUniversalStorageCellItem> l24, ItemEntry<ECOUniversalStorageCellItem> l31) {
        ECOECellModels.register(l13, ECOExtra.id("block/cell/storage_cell_l13_" + family));
        ECOECellModels.register(l18, ECOExtra.id("block/cell/storage_cell_l18_" + family));
        ECOECellModels.register(l24, ECOExtra.id("block/cell/storage_cell_l24_" + family));
        ECOECellModels.register(l31, ECOExtra.id("block/cell/storage_cell_l31_" + family));
    }

    private static void registerResolvedModels(String family, ItemEntry<ECOUniversalStorageCellItem> l13, ItemEntry<ECOUniversalStorageCellItem> l18, ItemEntry<ECOUniversalStorageCellItem> l24, ItemEntry<ECOUniversalStorageCellItem> l31) {
        ECOECellModels.register(l13.get(), ECOExtra.id("block/cell/storage_cell_l13_" + family));
        ECOECellModels.register(l18.get(), ECOExtra.id("block/cell/storage_cell_l18_" + family));
        ECOECellModels.register(l24.get(), ECOExtra.id("block/cell/storage_cell_l24_" + family));
        ECOECellModels.register(l31.get(), ECOExtra.id("block/cell/storage_cell_l31_" + family));
    }
}
