package com.tqls.starplan.neoecoaeaddon.integration.appmek;

import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.integration.appmek.NEAppMekItems;
import cn.dancingsnow.neoecoae.integration.appmek.item.ECOChemicalStorageCellItem;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.tqls.starplan.neoecoaeaddon.all.ANEItems;
import com.tqls.starplan.neoecoaeaddon.api.AECOTier;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;

import java.util.List;

import static com.tqls.starplan.neoecoaeaddon.ANeoEcoAE.REGISTRATE;

public class ANEAppMekItems {
    public static final ItemEntry<ECOChemicalStorageCellItem> ECO_CHEMICAL_CELL_1G, ECO_CHEMICAL_CELL_4G, ECO_CHEMICAL_CELL_16G, ECO_CHEMICAL_CELL_64G;

    public static void register() {
    }

    static {
        ECO_CHEMICAL_CELL_1G = REGISTRATE
                .item("eco_chemical_storage_cell_1g", p -> new ECOChemicalStorageCellItem(
                        p,
                        AECOTier.L13
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appmekInstalled = prov.withConditions(new ModLoadedCondition("appmek"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_1G)
                            .unlockedBy("has_1g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_1G))
                            .save(appmekInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_1G.asStack()));
                    appmekInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE13 Storage Matrix (Chemical)")
                .model(ItemModelUtil.cellModel("chemical", "1g"))
                .register();
        ECO_CHEMICAL_CELL_4G = REGISTRATE
                .item("eco_chemical_storage_cell_4g", p -> new ECOChemicalStorageCellItem(
                        p,
                        AECOTier.L18
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appmekInstalled = prov.withConditions(new ModLoadedCondition("appmek"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_4G)
                            .unlockedBy("has_4g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_4G))
                            .save(appmekInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_4G.asStack()));
                    appmekInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE18 Storage Matrix (Chemical)")
                .model(ItemModelUtil.cellModel("chemical", "4g"))
                .register();
        ECO_CHEMICAL_CELL_16G = REGISTRATE
                .item("eco_chemical_storage_cell_16g", p -> new ECOChemicalStorageCellItem(
                        p,
                        AECOTier.L24
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appmekInstalled = prov.withConditions(new ModLoadedCondition("appmek"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_16G)
                            .unlockedBy("has_16g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_16G))
                            .save(appmekInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_16G.asStack()));
                    appmekInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE24 Storage Matrix (Chemical)")
                .model(ItemModelUtil.cellModel("chemical", "16g"))
                .register();
        ECO_CHEMICAL_CELL_64G = REGISTRATE
                .item("eco_chemical_storage_cell_64g", p -> new ECOChemicalStorageCellItem(
                        p,
                        AECOTier.L31
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appmekInstalled = prov.withConditions(new ModLoadedCondition("appmek"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_64G)
                            .unlockedBy("has_64g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_64G))
                            .save(appmekInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_64G.asStack()));
                    appmekInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE31 Storage Matrix (Chemical)")
                .model(ItemModelUtil.cellModel("chemical", "64g"))
                .register();
    }
}
