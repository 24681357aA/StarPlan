package com.tqls.starplan.neoecoaeaddon.blocks.entity.storage;

import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import com.tqls.starplan.neoecoaeaddon.api.AECOTier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class AEcoStorageSystemBlockEntity extends ECOStorageSystemBlockEntity {

    public AEcoStorageSystemBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState, IECOTier tier) {
        super(type, pos, blockState, tier);
    }

    public static ECOStorageSystemBlockEntity createL13(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, AECOTier.L13);
    }

    public static ECOStorageSystemBlockEntity createL18(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, AECOTier.L18);
    }

    public static ECOStorageSystemBlockEntity createL24(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, AECOTier.L24);
    }

    public static ECOStorageSystemBlockEntity createL31(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, AECOTier.L31);
    }

}
