package com.tqls.starplan.ecoextra.all;

import appeng.api.stacks.AEKeyType;
import appeng.items.materials.MaterialItem;
import appeng.recipes.game.StorageCellDisassemblyRecipe;
import cn.dancingsnow.neoecoae.all.*;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.items.*;
import cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe;
import cn.dancingsnow.neoecoae.util.ItemModelUtil;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import com.tterrag.registrate.util.entry.ItemEntry;
import net.minecraft.data.recipes.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;

public class NEEItems {
    /**
     * 主动移出 AECO 创造页的物品（目前是 bulk 系列，见 {@link #bulkItemCell} 的
     * {@code removeTab}）。总览页（{@code StarPlan.MAIN_TAB}）聚合 ecoextra 物品时
     * 同样跳过它们，保证「总览页里 ecoextra 的部分」与「AECO 页」内容一致。
     */
    public static final Set<ResourceLocation> HIDDEN_FROM_TAB = new HashSet<>();
    public static final ItemEntry<MaterialItem> ECO_CELL_COMPONENT_1G, ECO_CELL_COMPONENT_4G, ECO_CELL_COMPONENT_16G, ECO_CELL_COMPONENT_64G;
    public static final ItemEntry<ECOStorageCellItem> ECO_ITEM_CELL_1G, ECO_ITEM_CELL_4G, ECO_ITEM_CELL_16G, ECO_ITEM_CELL_64G;
    public static final ItemEntry<ECOStorageCellItem> ECO_BULK_ITEM_CELL_1G, ECO_BULK_ITEM_CELL_4G, ECO_BULK_ITEM_CELL_16G, ECO_BULK_ITEM_CELL_64G;
    public static final ItemEntry<ECOStorageCellItem> ECO_FLUID_CELL_1G, ECO_FLUID_CELL_4G, ECO_FLUID_CELL_16G, ECO_FLUID_CELL_64G;
    public static final ItemEntry<ECOComputationCellItem> ECO_COMPUTATION_CELL_L13, ECO_COMPUTATION_CELL_L18, ECO_COMPUTATION_CELL_L24, ECO_COMPUTATION_CELL_L31;

    private static ItemEntry<ECOComputationCellItem> createComputationCell(String tierString, IECOTier tier) {
        return REGISTRATE.item("eco_computation_cell_" + tierString, p -> new ECOComputationCellItem(
                p.stacksTo(8).rarity(Rarity.EPIC), tier))
                .lang("ECO - %s Flash Crystal Matrix".formatted(tierString.replace("l", "CE")))
                .model((ctx, prov) -> {
        }).register();
    }

    private static ItemEntry<ECOStorageCellItem> bulkItemCell(String name, ECOETier tier, String size, ItemEntry<?> component) {
        long capacity = tier.getStorageTotalBytes();
        String level = tier.name().substring(1);
        ItemEntry<ECOStorageCellItem> entry = REGISTRATE.item(name, p -> new ECOStorageCellItem(p.stacksTo(1).rarity(Rarity.EPIC),
                        tier, AEKeyType.items(), NECellTypes.BULK_ITEM, capacity,
                        Math.toIntExact(Math.min(capacity, Integer.MAX_VALUE)), (double)capacity / 1048576.0F))
                .recipe((ctx, prov) -> {
                    ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ctx.get())
                            .requires(NEItems.ECO_ITEM_CELL_HOUSING).requires(component)
                            .unlockedBy("has_component", RegistrateRecipeProvider.has(component)).save(prov);
                    StorageCellDisassemblyRecipe recipe = new StorageCellDisassemblyRecipe(
                            ctx.get(), List.of(NEItems.ECO_ITEM_CELL_HOUSING.asStack(), component.asStack()));
                    prov.accept(ctx.getId().withPrefix("disassembly/"), recipe, null);})
                .lang("ECO - LE" + level + " Storage Matrix (Bulk Item)")
                .model(ItemModelUtil.cellModel("bulk_item", size))
                .removeTab(NEECreativeTabs.AECO.getKey()).register();
        // 记录「被移出 AECO 页」这一事实，供总览页聚合时保持一致
        HIDDEN_FROM_TAB.add(entry.getId());
        return entry;
    }

    public static void register() {
    }

    static {
        REGISTRATE.defaultCreativeTab(NEECreativeTabs.AECO);
        ECO_CELL_COMPONENT_1G = REGISTRATE
                .item("eco_cell_component_1g", MaterialItem::new)
                .recipe((ctx, prov) -> IntegratedWorkingStationRecipe.builder()
                        .require(NEItems.ECO_CELL_COMPONENT_256M, 3)
                        .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                        .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                        .require(NEItems.CRYSTAL_INGOT)
                        .itemOutput(ctx.get())
                        .energy(144000)
                        .save(prov))
                .lang("1G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_4G = REGISTRATE
                .item("eco_cell_component_4g", MaterialItem::new)
                .recipe((ctx, prov) -> IntegratedWorkingStationRecipe.builder()
                        .require(ECO_CELL_COMPONENT_1G, 3)
                        .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                        .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                        .require(NEItems.CRYSTAL_INGOT)
                        .itemOutput(ctx.get())
                        .energy(144000)
                        .save(prov))
                .lang("4G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_16G = REGISTRATE
                .item("eco_cell_component_16g", MaterialItem::new)
                .recipe((ctx, prov) -> IntegratedWorkingStationRecipe.builder()
                        .require(ECO_CELL_COMPONENT_4G, 3)
                        .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                        .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                        .require(NEItems.CRYSTAL_INGOT)
                        .itemOutput(ctx.get())
                        .energy(144000)
                        .save(prov))
                .lang("16G ECO Storage Component")
                .register();
        ECO_CELL_COMPONENT_64G = REGISTRATE
                .item("eco_cell_component_64g", MaterialItem::new)
                .recipe((ctx, prov) -> IntegratedWorkingStationRecipe.builder()
                        .require(ECO_CELL_COMPONENT_16G, 3)
                        .require(NEItems.ENERGIZED_SUPERCONDUCTIVE_INGOT, 64)
                        .require(NEItems.SUPERCONDUCTING_PROCESSOR, 64)
                        .require(NEItems.CRYSTAL_INGOT)
                        .itemOutput(ctx.get())
                        .energy(144000)
                        .save(prov))
                .lang("64G ECO Storage Component")
                .register();

        ECO_ITEM_CELL_1G = REGISTRATE
                .item("eco_item_storage_cell_1g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        ECOETier.L13,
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
                        ECOETier.L18,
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
                        ECOETier.L24,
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
                        ECOETier.L31,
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

        ECO_BULK_ITEM_CELL_1G = bulkItemCell("eco_bulk_item_cell_1g", ECOETier.L13, "1g", ECO_CELL_COMPONENT_1G);
        ECO_BULK_ITEM_CELL_4G = bulkItemCell("eco_bulk_item_cell_4g", ECOETier.L18, "4g", ECO_CELL_COMPONENT_4G);
        ECO_BULK_ITEM_CELL_16G = bulkItemCell("eco_bulk_item_cell_16g", ECOETier.L24, "16g", ECO_CELL_COMPONENT_16G);
        ECO_BULK_ITEM_CELL_64G = bulkItemCell("eco_bulk_item_cell_64g", ECOETier.L31, "64g", ECO_CELL_COMPONENT_64G);

        ECO_FLUID_CELL_1G = REGISTRATE
                .item("eco_fluid_storage_cell_1g", p -> new ECOStorageCellItem(
                        p.stacksTo(1).rarity(Rarity.EPIC),
                        ECOETier.L13,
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
                        ECOETier.L18,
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
                        ECOETier.L24,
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
                        ECOETier.L31,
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

        ECO_COMPUTATION_CELL_L13 = createComputationCell("l13", ECOETier.L13);
        ECO_COMPUTATION_CELL_L18 = createComputationCell("l18", ECOETier.L18);
        ECO_COMPUTATION_CELL_L24 = createComputationCell("l24", ECOETier.L24);
        ECO_COMPUTATION_CELL_L31 = createComputationCell("l31", ECOETier.L31);
    }

}
