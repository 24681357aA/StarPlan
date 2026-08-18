package com.tqls.starplan.neoecoaeaddon.all;

import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.ECOMachineCasing;
import cn.dancingsnow.neoecoae.blocks.NEBlock;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationCoolingController;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationParallelCore;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationSystem;
import cn.dancingsnow.neoecoae.blocks.computation.ECOComputationThreadingCore;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingParallelCore;
import cn.dancingsnow.neoecoae.blocks.crafting.ECOCraftingSystem;
import cn.dancingsnow.neoecoae.blocks.storage.ECOEnergyCellBlock;
import cn.dancingsnow.neoecoae.blocks.storage.ECOStorageVentBlock;
import cn.dancingsnow.neoecoae.config.NEConfig;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import static cn.dancingsnow.neoecoae.all.NEMultiBlocks.*;

public class addonNEMultiBlocks {
    public static int SSMaxLength = NEConfig.storageSystemMaxLength;
    public static int CoSMaxLength = NEConfig.computationSystemMaxLength;
    public static int CrSMaxLength = NEConfig.craftingSystemMaxLength;
    public static final MultiBlockDefinition STORAGE_SYSTEM_L13, STORAGE_SYSTEM_L18, STORAGE_SYSTEM_L24, STORAGE_SYSTEM_L31;
    public static final MultiBlockDefinition COMPUTATION_SYSTEM_L13, COMPUTATION_SYSTEM_L18, COMPUTATION_SYSTEM_L24, COMPUTATION_SYSTEM_L31;
    public static final MultiBlockDefinition CRAFTING_SYSTEM_L13, CRAFTING_SYSTEM_L18, CRAFTING_SYSTEM_L24, CRAFTING_SYSTEM_L31;

    private static MultiBlockDefinition createCraftingSystem(BlockEntry<ECOCraftingSystem> main, BlockEntry<ECOCraftingParallelCore> parallelCore) {
        BlockState casing = NEBlocks.CRAFTING_CASING.getDefaultState();
        return MultiBlockDefinition.builder(main)
            .setBlock(pos(1, 1, 0), main.getDefaultState())
            .setBlock(pos(1, 0, 0), casing)
            .setBlock(pos(2, 0, 0), casing)
            .setBlock(pos(2, 1, 0), casing)
            .setBlock(pos(1, 2, 0), casing)
            .setBlock(pos(2, 2, 0), casing)
            .setBlock(pos(1, 0, 1), casing)
            .setBlock(pos(2, 0, 1), NEBlocks.OUTPUT_HATCH.getDefaultState())
            .setBlock(pos(2, 1, 1), NEBlocks.CRAFTING_INTERFACE.getDefaultState())
            .setBlock(pos(1, 1, 1), casing)
            .setBlock(pos(1, 2, 1), casing)
            .setBlock(pos(2, 2, 1), NEBlocks.INPUT_HATCH.getDefaultState())
            .setBlock(pos(0, 0, 0), casing)
            .setBlock(pos(0, 1, 0), casing)
            .setBlock(pos(0, 2, 0), casing)
            .setBlock(pos(0, 0, 1), casing)
            .setBlock(pos(0, 1, 1), casing)
            .setBlock(pos(0, 2, 1), casing)
            .setBlockRepeatable(pos(-1, 1, 0), Direction.WEST, NEBlocks.CRAFTING_WORKER.getDefaultState())
            .setBlockRepeatable(pos(-1, 2, 0), Direction.WEST, parallelCore.getDefaultState())
            .setBlockRepeatable(pos(-1, 0, 0), Direction.WEST, parallelCore.getDefaultState())
            .setBlockRepeatable(pos(-1, 0, 1), Direction.WEST, NEBlocks.CRAFTING_PATTERN_BUS.getDefaultState().setValue(ECOComputationParallelCore.FACING, Direction.SOUTH))
            .setBlockRepeatable(pos(-1, 1, 1), Direction.WEST, NEBlocks.CRAFTING_VENT.getDefaultState().setValue(ECOComputationThreadingCore.FACING, Direction.SOUTH))
            .setBlockRepeatable(pos(-1, 2, 1), Direction.WEST, NEBlocks.CRAFTING_PATTERN_BUS.getDefaultState().setValue(ECOComputationParallelCore.FACING, Direction.SOUTH))
            .setBlockWithRepeatShifted(pos(-1, 1, 0), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 2, 0), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 0, 0), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 0, 1), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 1, 1), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 2, 1), Direction.WEST, 0, casing)
            .expandMin(1)
            .expandMax(CrSMaxLength - 4)
            .onFormed((pos, level) -> {
                BlockState state = level.getBlockState(pos);
                BlockState newState = state;
                if (state.hasProperty(NEBlock.FORMED)) {
                    newState = newState.setValue(NEBlock.FORMED, true);
                }
                if (newState.hasProperty(ECOMachineCasing.INVISIBLE)) {
                    Vec3 myPos = pos.getCenter();
                    Vec3 controllerPos = new Vec3(1.5, 1.5, 0.5);
                    newState = newState.setValue(ECOMachineCasing.INVISIBLE, myPos.distanceToSqr(controllerPos) <= 3);
                }
                if (newState != state) {
                    level.setBlockAndUpdate(pos, newState);
                }
            })
            .create(DEFINITIONS::add);
    }

    private static MultiBlockDefinition createComputationSystem(BlockEntry<ECOComputationSystem> main, BlockEntry<ECOComputationThreadingCore> threadingCore, BlockEntry<ECOComputationParallelCore> parallelCore, BlockEntry<ECOComputationCoolingController> cooler) {
        BlockState casing = NEBlocks.COMPUTATION_CASING.getDefaultState();
        return MultiBlockDefinition.builder(main)
            .setBlock(pos(1, 1, 0), main.getDefaultState())
            .setBlock(pos(1, 0, 0), casing)
            .setBlock(pos(2, 0, 0), casing)
            .setBlock(pos(2, 1, 0), casing)
            .setBlock(pos(1, 2, 0), casing)
            .setBlock(pos(2, 2, 0), casing)
            .setBlock(pos(1, 0, 1), casing)
            .setBlock(pos(2, 0, 1), casing)
            .setBlock(pos(2, 1, 1), NEBlocks.COMPUTATION_INTERFACE.getDefaultState())
            .setBlock(pos(1, 1, 1), casing)
            .setBlock(pos(1, 2, 1), casing)
            .setBlock(pos(2, 2, 1), casing)
            .setBlock(pos(0, 0, 0), casing)
            .setBlock(pos(0, 1, 0), casing)
            .setBlock(pos(0, 2, 0), casing)
            .setBlock(pos(0, 0, 1), casing)
            .setBlock(pos(0, 1, 1), casing)
            .setBlock(pos(0, 2, 1), casing)
            .setBlockRepeatable(pos(-1, 1, 0), Direction.WEST, NEBlocks.COMPUTATION_TRANSMITTER.getDefaultState())
            .setBlockRepeatable(pos(-1, 2, 0), Direction.WEST, NEBlocks.COMPUTATION_DRIVE.getDefaultState())
            .setBlockRepeatable(pos(-1, 0, 0), Direction.WEST, NEBlocks.COMPUTATION_DRIVE.getDefaultState())
            .setBlockRepeatable(pos(-1, 0, 1), Direction.WEST, parallelCore.getDefaultState().setValue(ECOComputationParallelCore.FACING, Direction.SOUTH))
            .setBlockRepeatable(pos(-1, 1, 1), Direction.WEST, threadingCore.getDefaultState().setValue(ECOComputationThreadingCore.FACING, Direction.SOUTH))
            .setBlockRepeatable(pos(-1, 2, 1), Direction.WEST, parallelCore.getDefaultState().setValue(ECOComputationParallelCore.FACING, Direction.SOUTH))
            .setBlockWithRepeatShifted(pos(-1, 1, 0), Direction.WEST, 0, cooler.getDefaultState().setValue(ECOComputationCoolingController.FACING, Direction.WEST))
            .setBlockWithRepeatShifted(pos(-1, 2, 0), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 0, 0), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 0, 1), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 1, 1), Direction.WEST, 0, casing)
            .setBlockWithRepeatShifted(pos(-1, 2, 1), Direction.WEST, 0, casing)
            .expandMin(1)
            .expandMax(CoSMaxLength - 4)
            .onFormed((pos, level) -> {
                BlockState state = level.getBlockState(pos);
                BlockState newState = state;
                if (state.hasProperty(NEBlock.FORMED)) {
                    newState = newState.setValue(NEBlock.FORMED, true);
                }
                if (newState.hasProperty(ECOMachineCasing.INVISIBLE)) {
                    newState = newState.setValue(ECOMachineCasing.INVISIBLE, true);
                }
                if (newState != state) {
                    BlockEntity be = level.getBlockEntity(pos);
                    level.setBlockAndUpdate(pos, newState);
                    if (be != null) level.setBlockEntity(be);
                }
            })
            .create(DEFINITIONS::add);
    }

    private static MultiBlockDefinition storageSystem(Holder<Block> owner, BlockState system, BlockState energyCell) {
        MultiBlockDefinition.Builder builder = MultiBlockDefinition.builder(owner)
            .setBlock(pos(1, 1, 0), system)
            .setBlock(pos(1, 0, 0), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 0, 0), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 1, 0), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(1, 2, 0), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 2, 0), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(1, 0, 1), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 0, 1), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 1, 1), NEBlocks.STORAGE_INTERFACE.getDefaultState())
            .setBlock(pos(1, 1, 1), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(1, 2, 1), NEBlocks.STORAGE_CASING.getDefaultState())
            .setBlock(pos(2, 2, 1), NEBlocks.STORAGE_CASING.getDefaultState());

        BlockState casing = NEBlocks.STORAGE_CASING.getDefaultState();
        for (int y = 0; y < 3; y++) {
            builder.setBlock(pos(0, y, 0), casing);
            builder.setBlock(pos(0, y, 1), casing);
        }

        return builder
            .setBlockRepeatable(pos(-1, 0, 0), Direction.WEST, NEBlocks.ECO_DRIVE.getDefaultState())
            .setBlockRepeatable(pos(-1, 1, 0), Direction.WEST, NEBlocks.ECO_DRIVE.getDefaultState())
            .setBlockRepeatable(pos(-1, 2, 0), Direction.WEST, NEBlocks.ECO_DRIVE.getDefaultState())
            .setBlockRepeatable(pos(-1, 0, 1), Direction.WEST, energyCell)
            .setBlockRepeatable(pos(-1, 1, 1), Direction.WEST, NEBlocks.STORAGE_VENT.getDefaultState().setValue(ECOStorageVentBlock.FACING, Direction.SOUTH))
            .setBlockRepeatable(pos(-1, 2, 1), Direction.WEST, energyCell)
            .setBlockWithRepeatShifted(pos(0, 0, 0), Direction.WEST, 1, casing)
            .setBlockWithRepeatShifted(pos(0, 0, 1), Direction.WEST, 1, casing)
            .setBlockWithRepeatShifted(pos(0, 1, 0), Direction.WEST, 1, casing)
            .setBlockWithRepeatShifted(pos(0, 1, 1), Direction.WEST, 1, casing)
            .setBlockWithRepeatShifted(pos(0, 2, 0), Direction.WEST, 1, casing)
            .setBlockWithRepeatShifted(pos(0, 2, 1), Direction.WEST, 1, casing)
            .expandMin(1)
            .expandMax(SSMaxLength - 4)
            .onFormed((pos, level) -> {
                BlockState state = level.getBlockState(pos);
                BlockState newState = state;
                if (state.hasProperty(NEBlock.FORMED)) {
                    newState = newState.setValue(NEBlock.FORMED, true);
                }
                if (newState.hasProperty(ECOMachineCasing.INVISIBLE)) {
                    Vec3 myPos = pos.getCenter();
                    Vec3 controllerPos = new Vec3(1.5, 1.5, 0.5);
                    newState = newState.setValue(
                        ECOMachineCasing.INVISIBLE,
                        myPos.distanceToSqr(controllerPos) <= 3
                    );
                }
                if (newState != state) {
                    level.setBlockAndUpdate(pos, newState);
                }
            })
            .create(DEFINITIONS::add);
    }

    private static BlockPos pos(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    public static MultiBlockDefinition getComputationSystemDefinition(IECOTier tier) {
        MultiBlockDefinition var10000;
        switch (tier.getTier()) {
            case 1 -> var10000 = COMPUTATION_SYSTEM_L4;
            case 2 -> var10000 = COMPUTATION_SYSTEM_L6;
            case 3 -> var10000 = COMPUTATION_SYSTEM_L9;
            case 4 -> var10000 = COMPUTATION_SYSTEM_L13;
            case 5 -> var10000 = COMPUTATION_SYSTEM_L18;
            case 6 -> var10000 = COMPUTATION_SYSTEM_L24;
            case 7 -> var10000 = COMPUTATION_SYSTEM_L31;
            default -> var10000 = null;
        }

        return var10000;
    }

    public static MultiBlockDefinition getStorageSystemDefinition(IECOTier tier) {
        MultiBlockDefinition var10000;
        switch (tier.getTier()) {
            case 1 -> var10000 = STORAGE_SYSTEM_L4;
            case 2 -> var10000 = STORAGE_SYSTEM_L6;
            case 3 -> var10000 = STORAGE_SYSTEM_L9;
            case 4 -> var10000 = STORAGE_SYSTEM_L13;
            case 5 -> var10000 = STORAGE_SYSTEM_L18;
            case 6 -> var10000 = STORAGE_SYSTEM_L24;
            case 7 -> var10000 = STORAGE_SYSTEM_L31;
            default -> var10000 = null;
        }

        return var10000;
    }

    public static MultiBlockDefinition getCraftingSystemDefinition(IECOTier tier) {
        MultiBlockDefinition var10000;
        switch (tier.getTier()) {
            case 1 -> var10000 = CRAFTING_SYSTEM_L4;
            case 2 -> var10000 = CRAFTING_SYSTEM_L6;
            case 3 -> var10000 = CRAFTING_SYSTEM_L9;
            case 4 -> var10000 = CRAFTING_SYSTEM_L13;
            case 5 -> var10000 = CRAFTING_SYSTEM_L18;
            case 6 -> var10000 = CRAFTING_SYSTEM_L24;
            case 7 -> var10000 = CRAFTING_SYSTEM_L31;
            default -> var10000 = null;
        }

        return var10000;
    }

    public static void register() {
    }

    static {
        //存储子系统
        STORAGE_SYSTEM_L13 = storageSystem(addonNEBlocks.STORAGE_SYSTEM_L13, addonNEBlocks.STORAGE_SYSTEM_L13.getDefaultState(), addonNEBlocks.ENERGY_CELL_L13.getDefaultState().setValue(ECOEnergyCellBlock.FACING, Direction.SOUTH));
        STORAGE_SYSTEM_L18 = storageSystem(addonNEBlocks.STORAGE_SYSTEM_L18, addonNEBlocks.STORAGE_SYSTEM_L18.getDefaultState(), addonNEBlocks.ENERGY_CELL_L18.getDefaultState().setValue(ECOEnergyCellBlock.FACING, Direction.SOUTH));
        STORAGE_SYSTEM_L24 = storageSystem(addonNEBlocks.STORAGE_SYSTEM_L24, addonNEBlocks.STORAGE_SYSTEM_L24.getDefaultState(), addonNEBlocks.ENERGY_CELL_L24.getDefaultState().setValue(ECOEnergyCellBlock.FACING, Direction.SOUTH));
        STORAGE_SYSTEM_L31 = storageSystem(addonNEBlocks.STORAGE_SYSTEM_L31, addonNEBlocks.STORAGE_SYSTEM_L31.getDefaultState(), addonNEBlocks.ENERGY_CELL_L31.getDefaultState().setValue(ECOEnergyCellBlock.FACING, Direction.SOUTH));
        //计算子系统
        COMPUTATION_SYSTEM_L13 = createComputationSystem(addonNEBlocks.COMPUTATION_SYSTEM_L13, addonNEBlocks.COMPUTATION_THREADING_CORE_L13, addonNEBlocks.COMPUTATION_PARALLEL_CORE_L13, addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L13);
        COMPUTATION_SYSTEM_L18 = createComputationSystem(addonNEBlocks.COMPUTATION_SYSTEM_L18, addonNEBlocks.COMPUTATION_THREADING_CORE_L18, addonNEBlocks.COMPUTATION_PARALLEL_CORE_L18, addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L18);
        COMPUTATION_SYSTEM_L24 = createComputationSystem(addonNEBlocks.COMPUTATION_SYSTEM_L24, addonNEBlocks.COMPUTATION_THREADING_CORE_L24, addonNEBlocks.COMPUTATION_PARALLEL_CORE_L24, addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L24);
        COMPUTATION_SYSTEM_L31 = createComputationSystem(addonNEBlocks.COMPUTATION_SYSTEM_L31, addonNEBlocks.COMPUTATION_THREADING_CORE_L31, addonNEBlocks.COMPUTATION_PARALLEL_CORE_L31, addonNEBlocks.COMPUTATION_COOLING_CONTROLLER_L31);
        //合成子系统
        CRAFTING_SYSTEM_L13 = createCraftingSystem(addonNEBlocks.CRAFTING_SYSTEM_L13, addonNEBlocks.CRAFTING_PARALLEL_CORE_L13);
        CRAFTING_SYSTEM_L18 = createCraftingSystem(addonNEBlocks.CRAFTING_SYSTEM_L18, addonNEBlocks.CRAFTING_PARALLEL_CORE_L18);
        CRAFTING_SYSTEM_L24 = createCraftingSystem(addonNEBlocks.CRAFTING_SYSTEM_L24, addonNEBlocks.CRAFTING_PARALLEL_CORE_L24);
        CRAFTING_SYSTEM_L31 = createCraftingSystem(addonNEBlocks.CRAFTING_SYSTEM_L31, addonNEBlocks.CRAFTING_PARALLEL_CORE_L31);
    }

}