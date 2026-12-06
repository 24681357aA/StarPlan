package com.tqls.starplan.ae2ltaddon.registry;

import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T1SEOControllerBlock;
import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T2SEOControllerBlock;
import com.tqls.starplan.ae2ltaddon.block.SEOCBlock.T3SEOControllerBlock;
import com.tqls.starplan.register.SPBlocks;
import com.tqls.starplan.register.SPItems;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * 特殊过载控制器方块注册器。
 * <p>复用 StarPlan 的共享方块注册器 {@link SPBlocks#BLOCK}（只由 ae2ltaddon 注册一次，避免重复注册崩溃）。
 * BlockItem 注册进 StarPlan 自己的物品注册器，保持 {@code starplan:} 命名空间。
 */
public class ModABlocks {

    public static final DeferredRegister.Blocks BLOCKS = SPBlocks.BLOCK;
    public static final DeferredRegister.Items ITEMS = SPItems.ITEMS;

    public static final DeferredBlock<T1SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T1 =
            registerBlock("special_overloaded_controller_t1", T1SEOControllerBlock::new);
    public static final DeferredBlock<T2SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T2 =
            registerBlock("special_overloaded_controller_t2", T2SEOControllerBlock::new);
    public static final DeferredBlock<T3SEOControllerBlock> SPECIAL_OVERLOADED_CONTROLLER_T3 =
            registerBlock("special_overloaded_controller_t3", T3SEOControllerBlock::new);

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> sup) {
        DeferredBlock<T> block = BLOCKS.register(name, sup);
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    public static void register() {
        // 触发静态初始化即可；实际 register(modEventBus) 由 AE2LTAddon 统一发起。
    }
}
