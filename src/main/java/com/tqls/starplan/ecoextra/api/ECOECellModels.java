package com.tqls.starplan.ecoextra.api;

import com.tqls.starplan.ecoextra.ECOExtra;
import cn.dancingsnow.neoecoae.api.ECOCellModels;
import com.tqls.starplan.ecoextra.all.NEEItems;

public class ECOECellModels extends ECOCellModels {
    static {
        register(NEEItems.ECO_ITEM_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_item"));
        register(NEEItems.ECO_ITEM_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_item"));
        register(NEEItems.ECO_ITEM_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_item"));
        register(NEEItems.ECO_ITEM_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_item"));
        //register(NEEItems.ECO_BULK_ITEM_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_bulk"));
        //register(NEEItems.ECO_BULK_ITEM_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_bulk"));
        //register(NEEItems.ECO_BULK_ITEM_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_bulk"));
        //register(NEEItems.ECO_BULK_ITEM_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_bulk"));
        register(NEEItems.ECO_FLUID_CELL_1G, ECOExtra.id("block/cell/storage_cell_l13_fluid"));
        register(NEEItems.ECO_FLUID_CELL_4G, ECOExtra.id("block/cell/storage_cell_l18_fluid"));
        register(NEEItems.ECO_FLUID_CELL_16G, ECOExtra.id("block/cell/storage_cell_l24_fluid"));
        register(NEEItems.ECO_FLUID_CELL_64G, ECOExtra.id("block/cell/storage_cell_l31_fluid"));
    }

    public static void runDeferredRegistration() {
    }
}
