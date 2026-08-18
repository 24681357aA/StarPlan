package com.tqls.starplan.neoecoaeaddon.all;

import cn.dancingsnow.neoecoae.NeoECOAE;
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
import com.tqls.starplan.neoecoaeaddon.api.addonECOTier;
import com.tqls.starplan.neoecoaeaddon.blocks.entity.storage.addonECOStorageSystemBlockEntity;
import com.tterrag.registrate.util.entry.BlockEntry;

public class addonNEBlockEntities {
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
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("crafting_system_" + tierString, tier, ECOCraftingSystemBlockEntity::new).forBlock(block).validBlock(block).serverTicker(ECOCraftingSystemBlockEntity::tick).register();
    }

    private static NEBlockEntityEntry<ECOCraftingParallelCoreBlockEntity> createCraftingParallelCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOCraftingParallelCoreBlockEntity>> block) {
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("crafting_parallel_core_" + tierString, tier, ECOCraftingParallelCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationParallelCoreBlockEntity> createComputationParallelCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationParallelCoreBlockEntity>> block) {
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("computation_parallel_core_" + tierString, tier, ECOComputationParallelCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationThreadingCoreBlockEntity> createComputationThreadingCore(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationThreadingCoreBlockEntity>> block) {
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("computation_threading_core_" + tierString, tier, ECOComputationThreadingCoreBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationCoolingControllerBlockEntity> createComputationCoolingController(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationCoolingControllerBlockEntity>> block) {
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("computation_cooling_controller_" + tierString, tier, ECOComputationCoolingControllerBlockEntity::new).forBlock(block).validBlock(block).register();
    }

    private static NEBlockEntityEntry<ECOComputationSystemBlockEntity> createComputationSystem(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationSystemBlockEntity>> block) {
        return NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("computation_system_" + tierString, tier, ECOComputationSystemBlockEntity::new).forBlock(block).validBlock(block).serverTicker(ECOComputationSystemBlockEntity::tick).register();
    }

    public static void register() {
    }

    static {
        STORAGE_SYSTEM_L13 = NeoECOAE.REGISTRATE.blockEntityBlockLinked("storage_system_l13", addonECOStorageSystemBlockEntity::createL13).forBlock(addonNEBlocks.STORAGE_SYSTEM_L13).validBlock(addonNEBlocks.STORAGE_SYSTEM_L13).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L18 = NeoECOAE.REGISTRATE.blockEntityBlockLinked("storage_system_l18", addonECOStorageSystemBlockEntity::createL18).forBlock(addonNEBlocks.STORAGE_SYSTEM_L18).validBlock(addonNEBlocks.STORAGE_SYSTEM_L18).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L24 = NeoECOAE.REGISTRATE.blockEntityBlockLinked("storage_system_l24", addonECOStorageSystemBlockEntity::createL24).forBlock(addonNEBlocks.STORAGE_SYSTEM_L24).validBlock(addonNEBlocks.STORAGE_SYSTEM_L24).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        STORAGE_SYSTEM_L31 = NeoECOAE.REGISTRATE.blockEntityBlockLinked("storage_system_l31", addonECOStorageSystemBlockEntity::createL31).forBlock(addonNEBlocks.STORAGE_SYSTEM_L31).validBlock(addonNEBlocks.STORAGE_SYSTEM_L31).serverTicker(ECOStorageSystemBlockEntity::tick).register();
        ENERGY_CELL_L13 = NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l13", addonECOTier.L13, ECOEnergyCellBlockEntity::new).forBlock(addonNEBlocks.ENERGY_CELL_L13).validBlock(addonNEBlocks.ENERGY_CELL_L13).register();
        ENERGY_CELL_L18 = NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l18", addonECOTier.L18, ECOEnergyCellBlockEntity::new).forBlock(addonNEBlocks.ENERGY_CELL_L18).validBlock(addonNEBlocks.ENERGY_CELL_L18).register();
        ENERGY_CELL_L24 = NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l24", addonECOTier.L24, ECOEnergyCellBlockEntity::new).forBlock(addonNEBlocks.ENERGY_CELL_L24).validBlock(addonNEBlocks.ENERGY_CELL_L24).register();
        ENERGY_CELL_L31 = NeoECOAE.REGISTRATE.tierBlockEntityBlockLinked("energy_cell_l31", addonECOTier.L31, ECOEnergyCellBlockEntity::new).forBlock(addonNEBlocks.ENERGY_CELL_L31).validBlock(addonNEBlocks.ENERGY_CELL_L31).register();
        CRAFTING_SYSTEM_L13 = createCraftingSystem(addonECOTier.L13, "l13", addonNEBlocks.CRAFTING_SYSTEM_L13);
        CRAFTING_SYSTEM_L18 = createCraftingSystem(addonECOTier.L18, "l18", addonNEBlocks.CRAFTING_SYSTEM_L18);
        CRAFTING_SYSTEM_L24 = createCraftingSystem(addonECOTier.L24, "l24", addonNEBlocks.CRAFTING_SYSTEM_L24);
        CRAFTING_SYSTEM_L31 = createCraftingSystem(addonECOTier.L31, "l31", addonNEBlocks.CRAFTING_SYSTEM_L31);
        CRAFTING_PARALLEL_CORE_L13 = createCraftingParallelCore(addonECOTier.L13, "l13", addonNEBlocks.CRAFTING_PARALLEL_CORE_L13);
        CRAFTING_PARALLEL_CORE_L18 = createCraftingParallelCore(addonECOTier.L18, "l18", addonNEBlocks.CRAFTING_PARALLEL_CORE_L18);
        CRAFTING_PARALLEL_CORE_L24 = createCraftingParallelCore(addonECOTier.L24, "l24", addonNEBlocks.CRAFTING_PARALLEL_CORE_L24);
        CRAFTING_PARALLEL_CORE_L31 = createCraftingParallelCore(addonECOTier.L31, "l31", addonNEBlocks.CRAFTING_PARALLEL_CORE_L31);
        COMPUTATION_SYSTEM_L13 = createComputationSystem(addonECOTier.L13, "l13", addonNEBlocks.COMPUTATION_SYSTEM_L13);
        COMPUTATION_SYSTEM_L18 = createComputationSystem(addonECOTier.L18, "l18", addonNEBlocks.COMPUTATION_SYSTEM_L18);
        COMPUTATION_SYSTEM_L24 = createComputationSystem(addonECOTier.L24, "l24", addonNEBlocks.COMPUTATION_SYSTEM_L24);
        COMPUTATION_SYSTEM_L31 = createComputationSystem(addonECOTier.L31, "l31", addonNEBlocks.COMPUTATION_SYSTEM_L31);
        COMPUTATION_THREADING_CORE_L13 = createComputationThreadingCore(addonECOTier.L13, "l13", addonNEBlocks.COMPUTATION_THREADING_CORE_L13);
        COMPUTATION_THREADING_CORE_L18 = createComputationThreadingCore(addonECOTier.L18, "l18", addonNEBlocks.COMPUTATION_THREADING_CORE_L18);
        COMPUTATION_THREADING_CORE_L24 = createComputationThreadingCore(addonECOTier.L24, "l24", addonNEBlocks.COMPUTATION_THREADING_CORE_L24);
        COMPUTATION_THREADING_CORE_L31 = createComputationThreadingCore(addonECOTier.L31, "l31", addonNEBlocks.COMPUTATION_THREADING_CORE_L31);
        COMPUTATION_PARALLEL_CORE_L13 = createComputationParallelCore(addonECOTier.L13, "l13", addonNEBlocks.COMPUTATION_PARALLEL_CORE_L13);
        COMPUTATION_PARALLEL_CORE_L18 = createComputationParallelCore(addonECOTier.L18, "l18", addonNEBlocks.COMPUTATION_PARALLEL_CORE_L18);
        COMPUTATION_PARALLEL_CORE_L24 = createComputationParallelCore(addonECOTier.L24, "l24", addonNEBlocks.COMPUTATION_PARALLEL_CORE_L24);
        COMPUTATION_PARALLEL_CORE_L31 = createComputationParallelCore(addonECOTier.L31, "l31", addonNEBlocks.COMPUTATION_PARALLEL_CORE_L31);
        COMPUTATION_COOLING_CONTROLLER_L13 = createComputationCoolingController(addonECOTier.L13, "l13", addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L13);
        COMPUTATION_COOLING_CONTROLLER_L18 = createComputationCoolingController(addonECOTier.L18, "l18", addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L18);
        COMPUTATION_COOLING_CONTROLLER_L24 = createComputationCoolingController(addonECOTier.L24, "l24", addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L24);
        COMPUTATION_COOLING_CONTROLLER_L31 = createComputationCoolingController(addonECOTier.L31, "l31", addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L31);
    }

}
