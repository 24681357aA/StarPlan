package com.tqls.starplan.ecoextra.integration.dataenergistics;

import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.integration.dataenergistics.NEDataItems;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.all.NEEItems;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;

import java.util.List;

public class NEEDataItems {
    public static final ItemEntry<ECOEDataStorageCellItem> ECO_DATA_CELL_1G, ECO_DATA_CELL_4G, ECO_DATA_CELL_16G, ECO_DATA_CELL_64G;

    public static void register() {}

    private static ItemEntry<ECOEDataStorageCellItem> registerCell(String name, ECOETier tier, String size,
                                                                   String langLevel, ItemEntry<?> component, int energy) {
        return ECOExtra.REGISTRATE.item(name, p -> new ECOEDataStorageCellItem(p, tier))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput dataenergisticsInstalled = prov.withConditions(new ModLoadedCondition("data_energistics"));
                    IntegratedWorkingStationRecipe.builder()
                            .require(component, 10)
                            .require(NEDataItems.ECO_DATA_CELL_HOUSING)
                            .energy(energy)
                            .itemOutput(ctx.get())
                            .save(dataenergisticsInstalled, ctx.getId().withPrefix("integrated_working_station/"));
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEDataItems.ECO_DATA_CELL_HOUSING.asStack(),
                            component.asStack(10)));
                    dataenergisticsInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE" + langLevel + " Storage Matrix (Data)")
                .model(ItemModelUtil.cellModel("data", size))
                .register();
    }

    static {
        ECO_DATA_CELL_1G = registerCell("eco_data_storage_cell_1g", ECOETier.L13, "1g", "13", NEEItems.ECO_CELL_COMPONENT_1G, 192000);
        ECO_DATA_CELL_4G = registerCell("eco_data_storage_cell_4g", ECOETier.L18, "4g", "18", NEEItems.ECO_CELL_COMPONENT_4G, 256000);
        ECO_DATA_CELL_16G = registerCell("eco_data_storage_cell_16g", ECOETier.L24, "16g", "24", NEEItems.ECO_CELL_COMPONENT_16G, 288000);
        ECO_DATA_CELL_64G = registerCell("eco_data_storage_cell_64g", ECOETier.L31, "64g", "31", NEEItems.ECO_CELL_COMPONENT_64G, 320000);
    }
}
