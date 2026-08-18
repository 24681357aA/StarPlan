package com.tqls.starplan.neoecoaeaddon.all;

import appeng.api.stacks.AEKeyType;
import appeng.items.materials.MaterialItem;
import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.all.*;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.items.*;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.tqls.starplan.neoecoaeaddon.api.addonECOTier;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.*;
import net.minecraft.world.item.Rarity;

import java.util.List;

import static com.tqls.starplan.StarPlan.REGISTRATE;

public class addonNEItems {
    public static final ItemEntry<MaterialItem> ECO_CELL_COMPONENT_1G, ECO_CELL_COMPONENT_4G, ECO_CELL_COMPONENT_16G, ECO_CELL_COMPONENT_64G;
    public static final ItemEntry<ECOStorageCellItem> ECO_ITEM_CELL_1G, ECO_ITEM_CELL_4G, ECO_ITEM_CELL_16G, ECO_ITEM_CELL_64G;
    public static final ItemEntry<ECOStorageCellItem> ECO_FLUID_CELL_1G, ECO_FLUID_CELL_4G, ECO_FLUID_CELL_16G, ECO_FLUID_CELL_64G;
    public static final ItemEntry<ECOComputationCellItem> ECO_COMPUTATION_CELL_L13, ECO_COMPUTATION_CELL_L18, ECO_COMPUTATION_CELL_L24, ECO_COMPUTATION_CELL_L31;

    public addonNEItems() {
    }

    private static ItemEntry<ECOComputationCellItem> createComputationCell(String tierString, IECOTier tier, Rarity rarity) {
        return REGISTRATE.item("eco_computation_cell_" + tierString, (p) -> new ECOComputationCellItem(p.stacksTo(1).rarity(rarity), tier)).lang("ECO - %s Flash Crystal Matrix".formatted(tierString.replace("l", "CE"))).model((ctx, prov) -> {
        }).register();
    }

    public static void register() {
    }

    static {
        REGISTRATE.defaultCreativeTab(addonNECreativeTabs.AECO);
        ECO_CELL_COMPONENT_1G = REGISTRATE
                .item("eco_cell_component_1g", MaterialItem::new)
                .recipe((ctx, prov) -> {
                    IntegratedWorkingStationRecipe.builder()
                            .require(NEItems.ECO_CELL_COMPONENT_256M, 3)
                            .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                            .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                            .require(NEItems.CRYSTAL_INGOT)
                            .itemOutput(ctx.get())
                            .energy(144000)
                            .save(prov);
                })
                .lang("1G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_4G = REGISTRATE
                .item("eco_cell_component_4g", MaterialItem::new)
                .recipe((ctx, prov) -> {
                    IntegratedWorkingStationRecipe.builder()
                            .require(ECO_CELL_COMPONENT_1G, 3)
                            .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                            .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                            .require(NEItems.CRYSTAL_INGOT)
                            .itemOutput(ctx.get())
                            .energy(144000)
                            .save(prov);
                })
                .lang("4G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_16G = REGISTRATE
                .item("eco_cell_component_16g", MaterialItem::new)
                .recipe((ctx, prov) -> {
                    IntegratedWorkingStationRecipe.builder()
                            .require(ECO_CELL_COMPONENT_4G, 3)
                            .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                            .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                            .require(NEItems.CRYSTAL_INGOT)
                            .itemOutput(ctx.get())
                            .energy(144000)
                            .save(prov);
                })
                .lang("16G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_64G = REGISTRATE
                .item("eco_cell_component_64g", MaterialItem::new)
                .recipe((ctx, prov) -> {
                    IntegratedWorkingStationRecipe.builder()
                            .require(ECO_CELL_COMPONENT_16G, 3)
                            .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                            .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                            .require(NEItems.CRYSTAL_INGOT)
                            .itemOutput(ctx.get())
                            .energy(144000)
                            .save(prov);
                })
                .lang("64G ECO Storage Component")
                .register();

        ECO_ITEM_CELL_1G = REGISTRATE
                .item("eco_item_storage_cell_1g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L13,
                        AEKeyType.items(),
                        NECellTypes.ITEM
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_ITEM_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_1G)
                            .unlockedBy("has_1g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_1G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_ITEM_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_1G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE13 Storage Matrix (Item)")
                .model(ItemModelUtil.cellModel("item", "1g"))
                .register();
        ECO_ITEM_CELL_4G = REGISTRATE
                .item("eco_item_storage_cell_4g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L18,
                        AEKeyType.items(),
                        NECellTypes.ITEM
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_ITEM_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_4G)
                            .unlockedBy("has_4g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_4G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_ITEM_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_4G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE18 Storage Matrix (Item)")
                .model(ItemModelUtil.cellModel("item", "4g"))
                .register();
        ECO_ITEM_CELL_16G = REGISTRATE
                .item("eco_item_storage_cell_16g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L24,
                        AEKeyType.items(),
                        NECellTypes.ITEM
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_ITEM_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_16G)
                            .unlockedBy("has_16g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_16G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_ITEM_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_16G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE24 Storage Matrix (Item)")
                .model(ItemModelUtil.cellModel("item", "16g"))
                .register();
        ECO_ITEM_CELL_64G = REGISTRATE
                .item("eco_item_storage_cell_64g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L31,
                        AEKeyType.items(),
                        NECellTypes.ITEM
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_ITEM_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_64G)
                            .unlockedBy("has_64g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_64G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_ITEM_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_64G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE31 Storage Matrix (Item)")
                .model(ItemModelUtil.cellModel("item", "64g"))
                .register();

        ECO_FLUID_CELL_1G = REGISTRATE
                .item("eco_fluid_storage_cell_1g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L13,
                        AEKeyType.fluids(),
                        NECellTypes.FLUID
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_FLUID_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_1G)
                            .unlockedBy("has_1g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_1G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_FLUID_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_1G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE13 Storage Matrix (Fluid)")
                .model(ItemModelUtil.cellModel("fluid", "1g"))
                .register();
        ECO_FLUID_CELL_4G = REGISTRATE
                .item("eco_fluid_storage_cell_4g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L18,
                        AEKeyType.fluids(),
                        NECellTypes.FLUID
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_FLUID_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_4G)
                            .unlockedBy("has_4g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_4G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_FLUID_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_4G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE18 Storage Matrix (Fluid)")
                .model(ItemModelUtil.cellModel("fluid", "4g"))
                .register();
        ECO_FLUID_CELL_16G = REGISTRATE
                .item("eco_fluid_storage_cell_16g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L24,
                        AEKeyType.fluids(),
                        NECellTypes.FLUID
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_FLUID_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_16G)
                            .unlockedBy("has_16g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_16G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_FLUID_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_16G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE24 Storage Matrix (Fluid)")
                .model(ItemModelUtil.cellModel("fluid", "16g"))
                .register();
        ECO_FLUID_CELL_64G = REGISTRATE
                .item("eco_fluid_storage_cell_64g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        addonECOTier.L31,
                        AEKeyType.fluids(),
                        NECellTypes.FLUID
                ))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_FLUID_CELL_HOUSING)
                            .requires(ECO_CELL_COMPONENT_64G)
                            .unlockedBy("has_64g_component", RegistrateRecipeProvider.has(ECO_CELL_COMPONENT_64G))
                            .save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(ctx.get(), List.of(NEItems.ECO_FLUID_CELL_HOUSING.asStack(), ECO_CELL_COMPONENT_64G.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);
                })
                .lang("ECO - LE31 Storage Matrix (Fluid)")
                .model(ItemModelUtil.cellModel("fluid", "64g"))
                .register();

        ECO_COMPUTATION_CELL_L13 = createComputationCell("l13", addonECOTier.L13, Rarity.EPIC);
        ECO_COMPUTATION_CELL_L18 = createComputationCell("l18", addonECOTier.L18, Rarity.EPIC);
        ECO_COMPUTATION_CELL_L24 = createComputationCell("l24", addonECOTier.L24, Rarity.EPIC);
        ECO_COMPUTATION_CELL_L31 = createComputationCell("l31", addonECOTier.L31, Rarity.EPIC);
    }

}
