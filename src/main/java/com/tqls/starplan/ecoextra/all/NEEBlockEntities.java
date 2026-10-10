package com.tqls.starplan.ecoextra.all;

import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationCoolingControllerBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationParallelCoreBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.computation.ECOComputationThreadingCoreBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingParallelCoreBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.crafting.ECOCraftingSystemBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOEnergyCellBlockEntity;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import cn.dancingsnow.neoecoae.registration.NEBlockEntityEntry;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tqls.starplan.ecoextra.blocks.entity.storage.ECOEStorageSystemBlockEntity;
import com.tterrag.registrate.util.entry.BlockEntry;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;

public class NEEBlockEntities {
    public static final NEBlockEntityEntry<ECOStorageSystemBlockEntity> STORAGE_SYSTEM_L13, STORAGE_SYSTEM_L18, STORAGE_SYSTEM_L24, STORAGE_SYSTEM_L31;
    public static final NEBlockEntityEntry<ECOEnergyCellBlockEntity> ENERGY_CELL_L13, ENERGY_CELL_L18, ENERGY_CELL_L24, ENERGY_CELL_L31;

    public static final NEBlockEntityEntry<ECOCraftingSystemBlockEntity> CRAFTING_SYSTEM_L13, CRAFTING_SYSTEM_L18, CRAFTING_SYSTEM_L24, CRAFTING_SYSTEM_L31;
    public static final NEBlockEntityEntry<ECOCraftingParallelCoreBlockEntity> CRAFTING_PARALLEL_CORE_L13, CRAFTING_PARALLEL_CORE_L18, CRAFTING_PARALLEL_CORE_L24, CRAFTING_PARALLEL_CORE_L31;

    public static final NEBlockEntityEntry<ECOComputationSystemBlockEntity> COMPUTATION_SYSTEM_L13, COMPUTATION_SYSTEM_L18, COMPUTATION_SYSTEM_L24, COMPUTATION_SYSTEM_L31;
    public static final NEBlockEntityEntry<ECOComputationThreadingCoreBlockEntity> COMPUTATION_THREADING_CORE_L13, COMPUTATION_THREADING_CORE_L18, COMPUTATION_THREADING_CORE_L24, COMPUTATION_THREADING_CORE_L31;
    public static final NEBlockEntityEntry<ECOComputationParallelCoreBlockEntity> COMPUTATION_PARALLEL_CORE_L13, COMPUTATION_PARALLEL_CORE_L18, COMPUTATION_PARALLEL_CORE_L24, COMPUTATION_PARALLEL_CORE_L31;
    public static final NEBlockEntityEntry<ECOComputationCoolingControllerBlockEntity> COMPUTATION_COOLING_CONTROLLER_L13, COMPUTATION_COOLING_CONTROLLER_L18, COMPUTATION_COOLING_CONTROLLER_L24, COMPUTATION_COOLING_CONTROLLER_L31;

    public void NEBlockEntities() {
    }

    private static NEBlockEntityEntry<ECOCraftingSystemBlockEntity> createCraftingSystem(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOCraftingSystemBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("crafting_system_" + tierString, tier, ECOCraftingSystemBlockEntity::new).forBlock(block).validBlock(block).serverTicker(ECOCraftingSystemBlockEntity::tick).register();
    }

    private static NEBlockEntityEntry<ECOCraftingParallelCoreBlockEntity> createCraftingParallelCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOCraftingParallelCoreBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("crafting_parallel_core_" + tierString, tier, ECOCraftingParallelCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationParallelCoreBlockEntity> createComputationParallelCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationParallelCoreBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("computation_parallel_core_" + tierString, tier, ECOComputationParallelCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationThreadingCoreBlockEntity> createComputationThreadingCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationThreadingCoreBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("computation_threading_core_" + tierString, tier, ECOComputationThreadingCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationCoolingControllerBlockEntity> createComputationCoolingController(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationCoolingControllerBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("computation_cooling_controller_" + tierString, tier, ECOComputationCoolingControllerBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationSystemBlockEntity> createComputationSystem(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationSystemBlockEntity>> block) {
        return REGISTRATE.tierBlockEntityBlockLinked("computation_system_" + tierString, tier, ECOComputationSystemBlockEntity::new).forBlock(block).validBlock(block).serverTicker(ECOComputationSystemBlockEntity::tick).register();
    }

    public static void register() {
    }

    static {
        STORAGE_SYSTEM_L13 = REGISTRATE.blockEntityBlockLinked("storage_system_l13", ECOEStorageSystemBlockEntity::createL13).forBlock(NEEBlocks.STORAGE_SYSTEM_L13).validBlock(NEEBlocks.STORAGE_SYSTEM_L13).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L18 = REGISTRATE.blockEntityBlockLinked("storage_system_l18", ECOEStorageSystemBlockEntity::createL18).forBlock(NEEBlocks.STORAGE_SYSTEM_L18).validBlock(NEEBlocks.STORAGE_SYSTEM_L18).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L24 = REGISTRATE.blockEntityBlockLinked("storage_system_l24", ECOEStorageSystemBlockEntity::createL24).forBlock(NEEBlocks.STORAGE_SYSTEM_L24).validBlock(NEEBlocks.STORAGE_SYSTEM_L24).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L31 = REGISTRATE.blockEntityBlockLinked("storage_system_l31", ECOEStorageSystemBlockEntity::createL31).forBlock(NEEBlocks.STORAGE_SYSTEM_L31).validBlock(NEEBlocks.STORAGE_SYSTEM_L31).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        ENERGY_CELL_L13 = REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l13", ECOETier.L13, ECOEnergyCellBlockEntity::new).forBlock(NEEBlocks.ENERGY_CELL_L13).validBlock(NEEBlocks.ENERGY_CELL_L13).register();
        ENERGY_CELL_L18 = REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l18", ECOETier.L18, ECOEnergyCellBlockEntity::new).forBlock(NEEBlocks.ENERGY_CELL_L18).validBlock(NEEBlocks.ENERGY_CELL_L18).register();
        ENERGY_CELL_L24 = REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l24", ECOETier.L24, ECOEnergyCellBlockEntity::new).forBlock(NEEBlocks.ENERGY_CELL_L24).validBlock(NEEBlocks.ENERGY_CELL_L24).register();
        ENERGY_CELL_L31 = REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l31", ECOETier.L31, ECOEnergyCellBlockEntity::new).forBlock(NEEBlocks.ENERGY_CELL_L31).validBlock(NEEBlocks.ENERGY_CELL_L31).register();
        CRAFTING_SYSTEM_L13 = createCraftingSystem(ECOETier.L13, "l13", NEEBlocks.CRAFTING_SYSTEM_L13);
        CRAFTING_SYSTEM_L18 = createCraftingSystem(ECOETier.L18, "l18", NEEBlocks.CRAFTING_SYSTEM_L18);
        CRAFTING_SYSTEM_L24 = createCraftingSystem(ECOETier.L24, "l24", NEEBlocks.CRAFTING_SYSTEM_L24);
        CRAFTING_SYSTEM_L31 = createCraftingSystem(ECOETier.L31, "l31", NEEBlocks.CRAFTING_SYSTEM_L31);
        CRAFTING_PARALLEL_CORE_L13 = createCraftingParallelCore(ECOETier.L13, "l13", NEEBlocks.CRAFTING_PARALLEL_CORE_L13);
        CRAFTING_PARALLEL_CORE_L18 = createCraftingParallelCore(ECOETier.L18, "l18", NEEBlocks.CRAFTING_PARALLEL_CORE_L18);
        CRAFTING_PARALLEL_CORE_L24 = createCraftingParallelCore(ECOETier.L24, "l24", NEEBlocks.CRAFTING_PARALLEL_CORE_L24);
        CRAFTING_PARALLEL_CORE_L31 = createCraftingParallelCore(ECOETier.L31, "l31", NEEBlocks.CRAFTING_PARALLEL_CORE_L31);
        COMPUTATION_SYSTEM_L13 = createComputationSystem(ECOETier.L13, "l13", NEEBlocks.COMPUTATION_SYSTEM_L13);
        COMPUTATION_SYSTEM_L18 = createComputationSystem(ECOETier.L18, "l18", NEEBlocks.COMPUTATION_SYSTEM_L18);
        COMPUTATION_SYSTEM_L24 = createComputationSystem(ECOETier.L24, "l24", NEEBlocks.COMPUTATION_SYSTEM_L24);
        COMPUTATION_SYSTEM_L31 = createComputationSystem(ECOETier.L31, "l31", NEEBlocks.COMPUTATION_SYSTEM_L31);
        COMPUTATION_THREADING_CORE_L13 = createComputationThreadingCore(ECOETier.L13, "l13", NEEBlocks.COMPUTATION_THREADING_CORE_L13);
        COMPUTATION_THREADING_CORE_L18 = createComputationThreadingCore(ECOETier.L18, "l18", NEEBlocks.COMPUTATION_THREADING_CORE_L18);
        COMPUTATION_THREADING_CORE_L24 = createComputationThreadingCore(ECOETier.L24, "l24", NEEBlocks.COMPUTATION_THREADING_CORE_L24);
        COMPUTATION_THREADING_CORE_L31 = createComputationThreadingCore(ECOETier.L31, "l31", NEEBlocks.COMPUTATION_THREADING_CORE_L31);
        COMPUTATION_PARALLEL_CORE_L13 = createComputationParallelCore(ECOETier.L13, "l13", NEEBlocks.COMPUTATION_PARALLEL_CORE_L13);
        COMPUTATION_PARALLEL_CORE_L18 = createComputationParallelCore(ECOETier.L18, "l18", NEEBlocks.COMPUTATION_PARALLEL_CORE_L18);
        COMPUTATION_PARALLEL_CORE_L24 = createComputationParallelCore(ECOETier.L24, "l24", NEEBlocks.COMPUTATION_PARALLEL_CORE_L24);
        COMPUTATION_PARALLEL_CORE_L31 = createComputationParallelCore(ECOETier.L31, "l31", NEEBlocks.COMPUTATION_PARALLEL_CORE_L31);
        COMPUTATION_COOLING_CONTROLLER_L13 = createComputationCoolingController(ECOETier.L13, "l13", NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L13);
        COMPUTATION_COOLING_CONTROLLER_L18 = createComputationCoolingController(ECOETier.L18, "l18", NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L18);
        COMPUTATION_COOLING_CONTROLLER_L24 = createComputationCoolingController(ECOETier.L24, "l24", NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L24);
        COMPUTATION_COOLING_CONTROLLER_L31 = createComputationCoolingController(ECOETier.L31, "l31", NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L31);
    }

}
