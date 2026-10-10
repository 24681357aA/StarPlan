package com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity;

import appeng.api.networking.IManagedGridNode;
import com.moakiee.ae2lt.registry.ModBlocks;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class T3SEOControllerBlockEntity extends SEOControllerBlockEntity {

    public T3SEOControllerBlockEntity(BlockPos pos, BlockState blockState) {
        super(ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(), pos, blockState, CHANNEL_MULT_T3, AE_MULT_T3);
    }

    @Override
    protected IManagedGridNode createMainNode() {
        return super.createMainNode()
                .setTagName("special_overloaded_controller_t3")
                .setVisualRepresentation(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get());
    }

    @Override
    protected Item getItemFromBlockEntity() {
        return ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get().asItem();
    }
}
