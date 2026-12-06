package com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity;

import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** T3 特殊过载控制器 BlockEntity：频道 8x / 充能 7x（刻意不对称）。 */
public class T3SEOControllerBlockEntity extends SEOControllerBlockEntity {

    public T3SEOControllerBlockEntity(BlockPos pos, BlockState blockState) {
        this(ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(), pos, blockState);
    }

    protected T3SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, cfgChannelT3(), cfgAeT3());
    }

    @Override
    protected Item getItemFromBlockEntity() {
        return ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get().asItem();
    }
}
