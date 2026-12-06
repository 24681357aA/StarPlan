package com.tqls.starplan.ecoextra.all;

import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.all.NEItems;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationCoolingController;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationParallelCore;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationThreadingCore;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingParallelCore;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingSystem;
import cn.dancingsnow.neoecoae.blocks.storage.ECOEnergyCellBlock;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageSystemBlock;
import cn.dancingsnow.neoecoae.grid.storage.transfer.ECOStorageInterfaceMode;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.ModelFile;

import java.util.Locale;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;

public class NEEBlocks {
    //存储子系统
    public static final BlockEntry<ECOStorageSystemBlock> STORAGE_SYSTEM_L13, STORAGE_SYSTEM_L18, STORAGE_SYSTEM_L24, STORAGE_SYSTEM_L31;
    public static final BlockEntry<ECOEnergyCellBlock> ENERGY_CELL_L13, ENERGY_CELL_L18, ENERGY_CELL_L24, ENERGY_CELL_L31;
    //计算子系统
    public static final BlockEntry<ECOComputationSystem> COMPUTATION_SYSTEM_L13, COMPUTATION_SYSTEM_L18, COMPUTATION_SYSTEM_L24, COMPUTATION_SYSTEM_L31;
    public static final BlockEntry<ECOComputationThreadingCore> COMPUTATION_THREADING_CORE_L13, COMPUTATION_THREADING_CORE_L18, COMPUTATION_THREADING_CORE_L24, COMPUTATION_THREADING_CORE_L31;
    public static final BlockEntry<ECOComputationParallelCore> COMPUTATION_PARALLEL_CORE_L13, COMPUTATION_PARALLEL_CORE_L18, COMPUTATION_PARALLEL_CORE_L24, COMPUTATION_PARALLEL_CORE_L31;
    public static final BlockEntry<ECOComputationCoolingController> COMPUTATION_COOLING_CONTROLLER_L13, COMPUTATION_COOLING_CONTROLLER_L18, COMPUTATION_COOLING_CONTROLLER_L24, COMPUTATION_COOLING_CONTROLLER_L31;
    //合成子系统
    public static final BlockEntry<ECOCraftingSystem> CRAFTING_SYSTEM_L13, CRAFTING_SYSTEM_L18, CRAFTING_SYSTEM_L24, CRAFTING_SYSTEM_L31;
    public static final BlockEntry<ECOCraftingParallelCore> CRAFTING_PARALLEL_CORE_L13, CRAFTING_PARALLEL_CORE_L18, CRAFTING_PARALLEL_CORE_L24, CRAFTING_PARALLEL_CORE_L31;

    private static BlockEntry<ECOStorageSystemBlock> createStorageSystem(String level, Rarity rarity) {
        return REGISTRATE
            .block("storage_system_" + level, ECOStorageSystemBlock::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_off"));
                ModelFile formedModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed"));
                ModelFile mirroredFormedModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed_mirrored"));
                ModelFile inputModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed_input"));
                ModelFile mirroredInputModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed_input_mirrored"));
                ModelFile outputModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed_output"));
                ModelFile mirroredOutputModel = prov.models().getExistingFile(prov.modLoc("block/storage_controller/controller_" + level + "_formed_output_mirrored"));
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s ->
                        ConfiguredModel.builder()
                            .modelFile(s.getValue(ECOStorageSystemBlock.FORMED)
                                ? (s.getValue(ECOStorageSystemBlock.STORAGE_MODE) == ECOStorageInterfaceMode.INPUT
                                    ? (s.getValue(ECOStorageSystemBlock.MIRRORED) ? mirroredInputModel : inputModel)
                                    : s.getValue(ECOStorageSystemBlock.STORAGE_MODE) == ECOStorageInterfaceMode.OUTPUT
                                    ? (s.getValue(ECOStorageSystemBlock.MIRRORED) ? mirroredOutputModel : outputModel)
                                    : (s.getValue(ECOStorageSystemBlock.MIRRORED) ? mirroredFormedModel : formedModel))
                                : modelFile)
                            .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                            .build()
                    );
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> {
                prov.withExistingParent(ctx.getName(), prov.modLoc("block/storage_controller/controller_" + level + "_off"));
            })
            .build()
            .lang("ECO - %s Extensible Storage Subsystem Controller".formatted(level.toUpperCase(Locale.ROOT)))
            .register();
    }

    private static BlockEntry<ECOEnergyCellBlock> createEnergyCell(String tierLevel, BlockEntry<ECOEnergyCellBlock> stapleA) {
        return REGISTRATE
                .block("energy_cell_" + tierLevel, ECOEnergyCellBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
                .blockstate((ctx, provider) -> provider.getVariantBuilder(ctx.get())
                        .forAllStatesExcept(state -> {
                            int level = state.getValue(ECOEnergyCellBlock.LEVEL);
                            return ConfiguredModel.builder()
                                    .modelFile(provider.models().getExistingFile(
                                            provider.modLoc("block/storage_energy_cell/cell_%s_%d".formatted(tierLevel, level))
                                    ))
                                    .rotationY(((int) state.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                                    .build();
                        }, ECOEnergyCellBlock.FORMED))
                .recipe((ctx, prov) -> ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ctx.get())
                        .pattern("AAA")
                        .pattern("ABA")
                        .pattern("AAA")
                        .define('A', stapleA)
                        .define('B', NEItems.SUPERCONDUCTING_PROCESSOR)
                        .unlockedBy("has_energy_cell_" + getTierLevel(tierLevel), RegistrateRecipeProvider.has(stapleA))
                        .save(prov))
                .item()
                .properties(p -> p.rarity(Rarity.EPIC))
                .model((ctx, provider) -> provider.withExistingParent(
                        ctx.getName(), provider.modLoc("block/storage_energy_cell/cell_%s_4".formatted(tierLevel))))
                .build()
                .lang("ECO - %s High Density Energy Cell".formatted(tierLevel.toUpperCase(Locale.ROOT)))
                .register();
    }

    private static BlockEntry<ECOCraftingParallelCore> createParallelCore(String level, IECOTier tier, Rarity rarity) {
        return REGISTRATE
            .block("crafting_parallel_core_" + level, p -> new ECOCraftingParallelCore(p, tier))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/crafting_core/parallel_core_" + level));
                ModelFile modelFileFormed = prov.models().getExistingFile(prov.modLoc("block/crafting_core/parallel_core_" + level + "_formed"));
                prov.getVariantBuilder(ctx.get())
                    .forAllStatesExcept(
                        s -> {
                            Boolean formed = s.getValue(ECOCraftingParallelCore.FORMED);
                            return ConfiguredModel.builder()
                                .modelFile(formed ? modelFileFormed : modelFile)
                                .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                                .build();
                        }
                    );
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> {
                prov.withExistingParent(ctx.getName(), prov.modLoc("block/crafting_core/parallel_core_" + level));
            })
            .build()
            .lang("ECO - %s Parallel Core"
                .formatted(level.toUpperCase(Locale.ROOT)).replace("L", "FT")
            )
            .register();
    }

    private static BlockEntry<ECOCraftingSystem> createCraftingSystem(String level, Rarity rarity) {
        return REGISTRATE
            .block("crafting_system_" + level, ECOCraftingSystem::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_" + level + "_off"));
                ModelFile formedModel = prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_" + level + "_formed"));
                ModelFile mirroredFormedModel = prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_" + level + "_formed_mirrored"));
                ModelFile networkFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_l9_network_switch_formed")) : formedModel;
                ModelFile networkMirroredFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_l9_network_switch_formed_mirrored")) : mirroredFormedModel;
                ModelFile powerNetworkFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_l9_power_network_switch_formed")) : formedModel;
                ModelFile powerNetworkMirroredFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/crafting_controller/controller_l9_power_network_switch_formed_mirrored")) : mirroredFormedModel;
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s ->
                        ConfiguredModel.builder()
                            .modelFile(s.getValue(ECOCraftingSystem.FORMED)
                                ? (s.getValue(ECOCraftingSystem.MIRRORED)
                                    ? (s.getValue(ECOCraftingSystem.HIGH_ENERGY_NETWORK_SWITCH) ? powerNetworkMirroredFormedModel
                                        : s.getValue(ECOCraftingSystem.NETWORK_SWITCH) ? networkMirroredFormedModel : mirroredFormedModel)
                                    : (s.getValue(ECOCraftingSystem.HIGH_ENERGY_NETWORK_SWITCH) ? powerNetworkFormedModel
                                        : s.getValue(ECOCraftingSystem.NETWORK_SWITCH) ? networkFormedModel : formedModel))
                                : modelFile)
                            .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                            .build()
                    );
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> {
                prov.withExistingParent(ctx.getName(), prov.modLoc("block/crafting_controller/controller_" + level + "_off"));
            })
            .build()
            .lang("ECO - %s Extensible Crafting Controller".formatted(
                level.toUpperCase(Locale.ROOT)).replace("L", "F"
            ))
            .register();
    }

    private static BlockEntry<ECOComputationSystem> createComputationSystem(String level, Rarity rarity) {
        return REGISTRATE
            .block("computation_system_" + level, ECOComputationSystem::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(BlockBehaviour.Properties::noOcclusion)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_" + level + "_off"));
                ModelFile formedModel = prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_" + level + "_formed"));
                ModelFile mirroredFormedModel = prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_" + level + "_formed_mirrored"));
                ModelFile networkFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_l9_network_switch_formed")) : formedModel;
                ModelFile networkMirroredFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_l9_network_switch_formed_mirrored")) : mirroredFormedModel;
                ModelFile powerNetworkFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_l9_power_network_switch_formed")) : formedModel;
                ModelFile powerNetworkMirroredFormedModel = level.equals("l9") ? prov.models().getExistingFile(prov.modLoc("block/computation_controller/controller_l9_power_network_switch_formed_mirrored")) : mirroredFormedModel;
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s ->
                        ConfiguredModel.builder()
                            .modelFile(s.getValue(ECOComputationSystem.FORMED)
                                ? (s.getValue(ECOComputationSystem.MIRRORED)
                                    ? (s.getValue(ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH) ? powerNetworkMirroredFormedModel
                                        : s.getValue(ECOComputationSystem.NETWORK_SWITCH) ? networkMirroredFormedModel : mirroredFormedModel)
                                    : (s.getValue(ECOComputationSystem.HIGH_ENERGY_NETWORK_SWITCH) ? powerNetworkFormedModel
                                        : s.getValue(ECOComputationSystem.NETWORK_SWITCH) ? networkFormedModel : formedModel))
                                : modelFile)
                            .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                            .build()
                    );
            })
            .item()
            .model((ctx, prov) -> {
                prov.withExistingParent(ctx.getName(), prov.modLoc("block/computation_controller/controller_" + level + "_off"));
            })
            .properties(p -> p.rarity(rarity))
            .build()
            .lang("ECO - %s Extensible Computation Subsystem Controller".formatted(
                level.toUpperCase(Locale.ROOT)).replace("L", "C"
            ))
            .register();
    }

    private static BlockEntry<ECOComputationParallelCore> createComputationParallelCore(String level, IECOTier tier, Rarity rarity) {
        return REGISTRATE
            .block("computation_parallel_core_" + level, p -> new ECOComputationParallelCore(p, tier))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/computation_core/parallel_core_" + level));
                ModelFile modelFileFormed = prov.models().getExistingFile(prov.modLoc("block/computation_core/parallel_core_" + level + "_formed"));
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s ->
                        ConfiguredModel.builder()
                            .modelFile(s.getValue(ECOStorageSystemBlock.FORMED) ? modelFileFormed : modelFile)
                            .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360)
                            .build()
                    );
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> prov.withExistingParent(ctx.getName(), prov.modLoc("block/computation_core/parallel_core_" + level)))
            .build()
            .lang("ECO - %s Parallel Core"
                .formatted(level.toUpperCase(Locale.ROOT)).replace("L", "CT")
            )
            .register();
    }

    private static BlockEntry<ECOComputationThreadingCore> createComputationThreadingCore(String level, IECOTier tier, Rarity rarity) {
        return REGISTRATE
            .block("computation_threading_core_" + level, p -> new ECOComputationThreadingCore(p, tier))
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/computation_core/threading_core_" + level));
                ModelFile modelFileFormed = prov.models().getExistingFile(prov.modLoc("block/computation_core/threading_core_" + level + "_formed"));
                ModelFile modelFileWorking = prov.models().getExistingFile(prov.modLoc("block/computation_core/threading_core_" + level + "_working"));
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s -> {
                        boolean formed = s.getValue(ECOComputationThreadingCore.FORMED);
                        boolean working = s.getValue(ECOComputationThreadingCore.WORKING);
                        ConfiguredModel.Builder<?> builder = ConfiguredModel.builder()
                            .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360);
                        if (working) {
                            builder.modelFile(modelFileWorking);
                        } else {
                            if (formed) {
                                builder.modelFile(modelFileFormed);
                            } else {
                                builder.modelFile(modelFile);
                            }
                        }
                        return builder.build();
                    });
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> prov.withExistingParent(ctx.getName(), prov.modLoc("block/computation_core/threading_core_" + level)))
            .build()
            .lang("ECO - %sA Threading Core"
                .formatted(level.toUpperCase(Locale.ROOT)).replace("L", "CM")
            )
            .register();
    }

    private static BlockEntry<ECOComputationCoolingController> createComputationCoolingController(String level, Rarity rarity) {
        return REGISTRATE
            .block("computation_cooling_controller_" + level, ECOComputationCoolingController::new)
            .initialProperties(() -> Blocks.IRON_BLOCK)
            .properties(BlockBehaviour.Properties::noOcclusion)
            .tag(BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.NEEDS_STONE_TOOL)
            .blockstate((ctx, prov) -> {
                ModelFile modelFile = prov.models().getExistingFile(prov.modLoc("block/computation_cooling_controller/controller_" + level + "_off"));
                ModelFile modelFileFormed = prov.models().getExistingFile(prov.modLoc("block/computation_cooling_controller/controller_" + level + "_formed"));
                ModelFile modelFileFormedMirrored = prov.models().getExistingFile(prov.modLoc("block/computation_cooling_controller/controller_" + level + "_formed_mirrored"));
                prov.getVariantBuilder(ctx.get())
                    .forAllStates(s -> {
                        boolean formed = s.getValue(ECOComputationThreadingCore.FORMED);
                        boolean mirrored = s.getValue(ECOComputationCoolingController.MIRRORED);
                        ConfiguredModel.Builder<?> builder = ConfiguredModel.builder();
                        if (formed) {
                            builder.modelFile(mirrored ? modelFileFormedMirrored : modelFileFormed)
                                .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 270) % 360);
                        } else {
                            builder.modelFile(modelFile)
                                .rotationY(((int) s.getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot() + 180) % 360);
                        }
                        return builder.build();
                    });
            })
            .item()
            .properties(p -> p.rarity(rarity))
            .model((ctx, prov) -> prov.withExistingParent(ctx.getName(), prov.modLoc("block/computation_cooling_controller/controller_" + level + "_off")))
            .build()
            .lang("Cooling System Controller - %s".formatted(level.toUpperCase(Locale.ROOT).replace("L", "C")))
            .register();
    }

    static {
        REGISTRATE.defaultCreativeTab(NEECreativeTabs.AECO);
        //存储子系统
        //控制器
        STORAGE_SYSTEM_L13 = createStorageSystem("l13", Rarity.EPIC);
        STORAGE_SYSTEM_L18 = createStorageSystem("l18", Rarity.EPIC);
        STORAGE_SYSTEM_L24 = createStorageSystem("l24", Rarity.EPIC);
        STORAGE_SYSTEM_L31 = createStorageSystem("l31", Rarity.EPIC);
        //能量单元
        ENERGY_CELL_L13 = createEnergyCell("l13", NEBlocks.ENERGY_CELL_L9);
        ENERGY_CELL_L18 = createEnergyCell("l18", ENERGY_CELL_L13);
        ENERGY_CELL_L24 = createEnergyCell("l24", ENERGY_CELL_L18);
        ENERGY_CELL_L31 = createEnergyCell("l31", ENERGY_CELL_L24);
        //计算子系统
        //控制器
        COMPUTATION_SYSTEM_L13 = createComputationSystem("l13", Rarity.EPIC);
        COMPUTATION_SYSTEM_L18 = createComputationSystem("l18", Rarity.EPIC);
        COMPUTATION_SYSTEM_L24 = createComputationSystem("l24", Rarity.EPIC);
        COMPUTATION_SYSTEM_L31 = createComputationSystem("l31", Rarity.EPIC);
        //线程核心
        COMPUTATION_THREADING_CORE_L13 = createComputationThreadingCore("l13", ECOETier.L13, Rarity.EPIC);
        COMPUTATION_THREADING_CORE_L18 = createComputationThreadingCore("l18", ECOETier.L18, Rarity.EPIC);
        COMPUTATION_THREADING_CORE_L24 = createComputationThreadingCore("l24", ECOETier.L24, Rarity.EPIC);
        COMPUTATION_THREADING_CORE_L31 = createComputationThreadingCore("l31", ECOETier.L31, Rarity.EPIC);
        //并行核心
        COMPUTATION_PARALLEL_CORE_L13 = createComputationParallelCore("l13", ECOETier.L13, Rarity.EPIC);
        COMPUTATION_PARALLEL_CORE_L18 = createComputationParallelCore("l18", ECOETier.L18, Rarity.EPIC);
        COMPUTATION_PARALLEL_CORE_L24 = createComputationParallelCore("l24", ECOETier.L24, Rarity.EPIC);
        COMPUTATION_PARALLEL_CORE_L31 = createComputationParallelCore("l31", ECOETier.L31, Rarity.EPIC);
        //冷却子系统
        COMPUTATION_COOLING_CONTROLLER_L13 = createComputationCoolingController("l13", Rarity.EPIC);
        COMPUTATION_COOLING_CONTROLLER_L18 = createComputationCoolingController("l18", Rarity.EPIC);
        COMPUTATION_COOLING_CONTROLLER_L24 = createComputationCoolingController("l24", Rarity.EPIC);
        COMPUTATION_COOLING_CONTROLLER_L31 = createComputationCoolingController("l31", Rarity.EPIC);
        //合成子系统
        //控制器
        CRAFTING_SYSTEM_L13 = createCraftingSystem("l13", Rarity.EPIC);
        CRAFTING_SYSTEM_L18 = createCraftingSystem("l18", Rarity.EPIC);
        CRAFTING_SYSTEM_L24 = createCraftingSystem("l24", Rarity.EPIC);
        CRAFTING_SYSTEM_L31 = createCraftingSystem("l31", Rarity.EPIC);
        //并行核心
        CRAFTING_PARALLEL_CORE_L13 = createParallelCore("l13", ECOETier.L13, Rarity.EPIC);
        CRAFTING_PARALLEL_CORE_L18 = createParallelCore("l18", ECOETier.L18, Rarity.EPIC);
        CRAFTING_PARALLEL_CORE_L24 = createParallelCore("l24", ECOETier.L24, Rarity.EPIC);
        CRAFTING_PARALLEL_CORE_L31 = createParallelCore("l31", ECOETier.L31, Rarity.EPIC);
    }

    private static String getTierLevel(String tierLevel) {
        return switch (tierLevel) {
            case "l13" -> "l9";
            case "l18" -> "l13";
            case "l24" -> "l18";
            case "l31" -> "l31";
            default -> tierLevel.toUpperCase(Locale.ROOT);
        };
    }

    public static void register() {
    }
}
