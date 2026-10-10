package com.tqls.starplan.ecoextra.integration.ae2lt;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.NeoECOAE;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.api.integration.Integration;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.List;

@Integration("ae2lt")
public class AE2LightningTechIntegration {
    public void apply() {
        NEELightningItems.register();
        ECOECellModels.register(NEELightningItems.ECO_LIGHTNING_CELL_1G, NeoECOAE.id("block/cell/storage_cell_l13_lightning"));
        ECOECellModels.register(NEELightningItems.ECO_LIGHTNING_CELL_4G, NeoECOAE.id("block/cell/storage_cell_l18_lightning"));
        ECOECellModels.register(NEELightningItems.ECO_LIGHTNING_CELL_16G, NeoECOAE.id("block/cell/storage_cell_l24_lightning"));
        ECOECellModels.register(NEELightningItems.ECO_LIGHTNING_CELL_64G, NeoECOAE.id("block/cell/storage_cell_l31_lightning"));
        ECOExtra.MOD_BUS.addListener(this::commonSetup);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String group = GuiText.StorageCells.getTranslationKey();

            for(ItemEntry<ECOStorageCellItem> cell : List.of(NEELightningItems.ECO_LIGHTNING_CELL_1G, NEELightningItems.ECO_LIGHTNING_CELL_4G, NEELightningItems.ECO_LIGHTNING_CELL_16G, NEELightningItems.ECO_LIGHTNING_CELL_64G)) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, group);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, group);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, group);
            }

        });
    }
}
