package com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity;

import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** T1 特殊过载控制器 BlockEntity：频道 2x / 充能 2x。 */
public class T1SEOControllerBlockEntity extends SEOControllerBlockEntity {

    public T1SEOControllerBlockEntity(BlockPos pos, BlockState blockState) {
        this(ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(), pos, blockState);
    }

    protected T1SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState, cfgChannelT1(), cfgAeT1());
    }

    @Override
    protected Item getItemFromBlockEntity() {
        return ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get().asItem();
    }
}
