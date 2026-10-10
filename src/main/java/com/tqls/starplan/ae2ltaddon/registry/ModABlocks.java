package com.tqls.starplan.ae2ltaddon.registry;

import com.moakiee.ae2lt.registry.ModItems;
import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T1SEOControllerBlock;
import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T2SEOControllerBlock;
import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T3SEOControllerBlock;
import com.tqls.starplan.register.SPBlocks;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModABlocks {

    public static final DeferredRegister.Blocks BLOCKS = SPBlocks.BLOCK;

    public static final DeferredBlock<T1SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T1;
    public static final DeferredBlock<T2SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T2;
    public static final DeferredBlock<T3SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T3;

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> blockFactory) {
        return registerBlock(name, blockFactory, () -> true);
    }

    private static <T extends Block> DeferredBlock<T> registerBlock(
            String name,
            Supplier<T> blockFactory,
            Supplier<Boolean> shouldRegisterItem) {
        return registerBlock(name, blockFactory, shouldRegisterItem, shouldRegisterItem);
    }

    private static <T extends Block> DeferredBlock<T> registerBlock(
            String name,
            Supplier<T> blockFactory,
            Supplier<Boolean> shouldRegisterBlock,
            Supplier<Boolean> shouldRegisterItem) {
        if (!shouldRegisterBlock.get()) {
            return null;
        }

        var registered = BLOCKS.register(name, blockFactory);
        if (shouldRegisterItem.get()) {
            ModItems.ITEMS.register(name, () -> new BlockItem(registered.get(), new Item.Properties()));
        }
        return registered;
    }

    static {
        SPECIAL_OVERLOADED_CONTROLLER_T1 = registerBlock("special_overloaded_controller_t1", T1SEOControllerBlock::new);
        SPECIAL_OVERLOADED_CONTROLLER_T2 = registerBlock("special_overloaded_controller_t2", T2SEOControllerBlock::new);
        SPECIAL_OVERLOADED_CONTROLLER_T3 = registerBlock("special_overloaded_controller_t3", T3SEOControllerBlock::new);
    }
}