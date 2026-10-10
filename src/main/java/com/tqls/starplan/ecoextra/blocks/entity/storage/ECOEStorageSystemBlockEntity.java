package com.tqls.starplan.ecoextra.blocks.entity.storage;

import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity;
import com.tqls.starplan.ecoextra.api.ECOETier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class ECOEStorageSystemBlockEntity extends ECOStorageSystemBlockEntity {

    public ECOEStorageSystemBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState, IECOTier tier) {
        super(type, pos, blockState, tier);
    }

    public static ECOStorageSystemBlockEntity createL13(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, ECOETier.L13);
    }

    public static ECOStorageSystemBlockEntity createL18(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, ECOETier.L18);
    }

    public static ECOStorageSystemBlockEntity createL24(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, ECOETier.L24);
    }

    public static ECOStorageSystemBlockEntity createL31(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        return new ECOStorageSystemBlockEntity(type, pos, blockState, ECOETier.L31);
    }

}
