package com.tqls.starplan.ecoextra.integration.appflux;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.integration.appflux.item.ECOFeStorageCellItem;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("appflux")
public class AppFluxIntegration {
    public void apply() {
        NEEAppFluxItems.register();
        ECOECellModels.register(NEEAppFluxItems.ECO_FE_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_fe"));
        ECOECellModels.register(NEEAppFluxItems.ECO_FE_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_fe"));
        ECOECellModels.register(NEEAppFluxItems.ECO_FE_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_fe"));
        ECOECellModels.register(NEEAppFluxItems.ECO_FE_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_fe"));

        ECOExtra.MOD_BUS.addListener(this::initUpgrades);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();
            List<ItemEntry<ECOFeStorageCellItem>> cells = List.of(
                    NEEAppFluxItems.ECO_FE_CELL_1G,
                    NEEAppFluxItems.ECO_FE_CELL_4G,
                    NEEAppFluxItems.ECO_FE_CELL_16G,
                    NEEAppFluxItems.ECO_FE_CELL_64G
            );
            for (ItemEntry<ECOFeStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }
}
