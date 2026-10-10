package com.tqls.starplan.ecoextra.integration.dataenergistics;

import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.integration.dataenergistics.ECODataStorageCellItem;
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
    public static final ItemEntry<ECODataStorageCellItem> ECO_DATA_CELL_1G, ECO_DATA_CELL_4G, ECO_DATA_CELL_16G, ECO_DATA_CELL_64G;

    public static void register() {}

    private static int energyFor(ECOETier tier) {
        int var10000;
        switch (tier) {
            case L4 -> var10000 = 1000;
            case L6 -> var10000 = 12000;
            case L9 -> var10000 = 144000;
            case L13 -> var10000 = 192000;
            case L18 -> var10000 = 256000;
            case L24 -> var10000 = 288000;
            case L31 -> var10000 = 320000;
            default -> throw new MatchException(null, null);
        }

        return var10000;
    }

    static {
        ECO_DATA_CELL_1G = ECOExtra.REGISTRATE.item(
                "eco_data_storage_cell_1g",
                (p) -> new ECODataStorageCellItem(p, ECOETier.L13))
                .properties((p) -> p.stacksTo(1)
                        .rarity(Rarity.EPIC)).recipe((ctx, prov) -> {
                            RecipeOutput dataenergisticsInstalled = prov.withConditions(new ModLoadedCondition("data_energistics"));
                            IntegratedWorkingStationRecipe.builder().require(NEEItems.ECO_CELL_COMPONENT_1G, 10)
                                    .require(NEDataItems.ECO_DATA_CELL_HOUSING).energy(energyFor(ECOETier.L13))
                                    .itemOutput(ctx.get()).save(dataenergisticsInstalled, ctx.getId()
                                            .withPrefix("integrated_working_station/"));
                            StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                                    ctx.get(), List.of(NEDataItems.ECO_DATA_CELL_HOUSING.asStack(),
                                    NEEItems.ECO_CELL_COMPONENT_1G.asStack(10)));
                            dataenergisticsInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                        })
                .lang("ECO - LE13 Storage Matrix (Data)").model(ItemModelUtil.cellModel("data", "1g")).register();
        ECO_DATA_CELL_4G = ECOExtra.REGISTRATE.item(
                        "eco_data_storage_cell_4g",
                        (p) -> new ECODataStorageCellItem(p, ECOETier.L18))
                .properties((p) -> p.stacksTo(1)
                        .rarity(Rarity.EPIC)).recipe((ctx, prov) -> {
                    RecipeOutput dataenergisticsInstalled = prov.withConditions(new ModLoadedCondition("data_energistics"));
                    IntegratedWorkingStationRecipe.builder().require(NEEItems.ECO_CELL_COMPONENT_4G, 10)
                            .require(NEDataItems.ECO_DATA_CELL_HOUSING).energy(energyFor(ECOETier.L18))
                            .itemOutput(ctx.get()).save(dataenergisticsInstalled, ctx.getId()
                                    .withPrefix("integrated_working_station/"));
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEDataItems.ECO_DATA_CELL_HOUSING.asStack(),
                            NEEItems.ECO_CELL_COMPONENT_4G.asStack(10)));
                    dataenergisticsInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE18 Storage Matrix (Data)").model(ItemModelUtil.cellModel("data", "4g")).register();
        ECO_DATA_CELL_16G = ECOExtra.REGISTRATE.item(
                        "eco_data_storage_cell_16g",
                        (p) -> new ECODataStorageCellItem(p, ECOETier.L24))
                .properties((p) -> p.stacksTo(1)
                        .rarity(Rarity.EPIC)).recipe((ctx, prov) -> {
                    RecipeOutput dataenergisticsInstalled = prov.withConditions(new ModLoadedCondition("data_energistics"));
                    IntegratedWorkingStationRecipe.builder().require(NEEItems.ECO_CELL_COMPONENT_16G, 10)
                            .require(NEDataItems.ECO_DATA_CELL_HOUSING).energy(energyFor(ECOETier.L24))
                            .itemOutput(ctx.get()).save(dataenergisticsInstalled, ctx.getId()
                                    .withPrefix("integrated_working_station/"));
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEDataItems.ECO_DATA_CELL_HOUSING.asStack(),
                            NEEItems.ECO_CELL_COMPONENT_16G.asStack(10)));
                    dataenergisticsInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE24 Storage Matrix (Data)").model(ItemModelUtil.cellModel("data", "16g")).register();
        ECO_DATA_CELL_64G = ECOExtra.REGISTRATE.item(
                        "eco_data_storage_cell_64g",
                        (p) -> new ECODataStorageCellItem(p, ECOETier.L31))
                .properties((p) -> p.stacksTo(1)
                        .rarity(Rarity.EPIC)).recipe((ctx, prov) -> {
                    RecipeOutput dataenergisticsInstalled = prov.withConditions(new ModLoadedCondition("data_energistics"));
                    IntegratedWorkingStationRecipe.builder().require(NEEItems.ECO_CELL_COMPONENT_64G, 10)
                            .require(NEDataItems.ECO_DATA_CELL_HOUSING).energy(energyFor(ECOETier.L31))
                            .itemOutput(ctx.get()).save(dataenergisticsInstalled, ctx.getId()
                                    .withPrefix("integrated_working_station/"));
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEDataItems.ECO_DATA_CELL_HOUSING.asStack(),
                            NEEItems.ECO_CELL_COMPONENT_64G.asStack(10)));
                    dataenergisticsInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE31 Storage Matrix (Data)").model(ItemModelUtil.cellModel("data", "64g")).register();
    }
}
