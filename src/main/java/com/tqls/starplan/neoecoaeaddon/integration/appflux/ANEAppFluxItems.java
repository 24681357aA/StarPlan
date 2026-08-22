package com.tqls.starplan.neoecoaeaddon.integration.appflux;

import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.integration.appflux.NEAppFluxCellTypes;
import cn.dancingsnow.neoecoae.integration.appflux.NEAppFluxItems;
import cn.dancingsnow.neoecoae.integration.appflux.item.ECOFeStorageCellItem;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.tqls.starplan.neoecoaeaddon.all.ANECreativeTabs;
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

public class ANEAppFluxItems {
    public static final ItemEntry<ECOFeStorageCellItem> ECO_FE_CELL_1G, ECO_FE_CELL_4G, ECO_FE_CELL_16G, ECO_FE_CELL_64G;

    public static void register() {
    }

    static {
        REGISTRATE.defaultCreativeTab(ANECreativeTabs.AECO);
        ECO_FE_CELL_1G = REGISTRATE
                .item("eco_fe_storage_cell_1g", p -> new ECOFeStorageCellItem(
                        p,
                        AECOTier.L13,
                        NEAppFluxCellTypes.FLUX
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appFluxInstalled = prov.withConditions(new ModLoadedCondition("appflux"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppFluxItems.ECO_FE_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_1G)
                            .unlockedBy("has_1g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_1G))
                            .save(appFluxInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEAppFluxItems.ECO_FE_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_1G.asStack()));
                    appFluxInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE13 Storage Matrix (FE)")
                .model(ItemModelUtil.cellModel("fe", "1g"))
                .register();
        ECO_FE_CELL_4G = REGISTRATE
                .item("eco_fe_storage_cell_4g", p -> new ECOFeStorageCellItem(
                        p,
                        AECOTier.L18,
                        NEAppFluxCellTypes.FLUX
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appFluxInstalled = prov.withConditions(new ModLoadedCondition("appflux"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppFluxItems.ECO_FE_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_4G)
                            .unlockedBy("has_4g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_4G))
                            .save(appFluxInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEAppFluxItems.ECO_FE_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_4G.asStack()));
                    appFluxInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE18 Storage Matrix (FE)")
                .model(ItemModelUtil.cellModel("fe", "4g"))
                .register();
        ECO_FE_CELL_16G = REGISTRATE
                .item("eco_fe_storage_cell_16g", p -> new ECOFeStorageCellItem(
                        p,
                        AECOTier.L24,
                        NEAppFluxCellTypes.FLUX
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appFluxInstalled = prov.withConditions(new ModLoadedCondition("appflux"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppFluxItems.ECO_FE_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_16G)
                            .unlockedBy("has_16g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_16G))
                            .save(appFluxInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEAppFluxItems.ECO_FE_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_16G.asStack()));
                    appFluxInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE24 Storage Matrix (FE)")
                .model(ItemModelUtil.cellModel("fe", "16g"))
                .register();
        ECO_FE_CELL_64G = REGISTRATE
                .item("eco_fe_storage_cell_64g", p -> new ECOFeStorageCellItem(
                        p,
                        AECOTier.L31,
                        NEAppFluxCellTypes.FLUX
                ))
                .properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))
                .recipe((ctx, prov) -> {
                    RecipeOutput appFluxInstalled = prov.withConditions(new ModLoadedCondition("appflux"));
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEAppFluxItems.ECO_FE_CELL_HOUSING)
                            .requires(ANEItems.ECO_CELL_COMPONENT_64G)
                            .unlockedBy("has_64g_component", RegistrateRecipeProvider.has(ANEItems.ECO_CELL_COMPONENT_64G))
                            .save(appFluxInstalled);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEAppFluxItems.ECO_FE_CELL_HOUSING.asStack(), ANEItems.ECO_CELL_COMPONENT_64G.asStack()));
                    appFluxInstalled.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE31 Storage Matrix (FE)")
                .model(ItemModelUtil.cellModel("fe", "64g"))
                .register();
    }
}
