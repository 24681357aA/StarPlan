package com.tqls.starplan.gl.register;

import com.tqls.starplan.register.SPBlocks;
import com.tqls.starplan.register.SPItems;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCK = SPBlocks.BLOCK;
    public static final DeferredRegister.Items ITEMS = SPItems.ITEMS;
    //public static final DeferredBlock<ItemPipeBlock> ITEM_PIPE;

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

        var registered = BLOCK.register(name, blockFactory);
        if (shouldRegisterItem.get()) {
            ITEMS.register(name, () -> new BlockItem(registered.get(), new Item.Properties()));
        }
        return registered;
    }

    static {
        //ITEM_PIPE = registerBlock("item_pipe", ItemPipeBlock::new);
    }
}
