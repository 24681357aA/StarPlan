package com.tqls.starplan.ae2ltoverlimit.registry;

import com.moakiee.ae2lt.block.OverloadCrystalClusterBlock;
import com.tqls.starplan.ae2ltoverlimit.block.OverlimitBuddingCrystalBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

import java.util.function.Supplier;

import static com.tqls.starplan.register.SPBlocks.BLOCKS;
import static com.tqls.starplan.register.SPItems.ITEMS;

/**
 * 超限水晶母岩家族方块注册器（4 档母岩 + 3 级芽 + 簇 + 普通块）。
 * <p>走共享 {@link com.tqls.starplan.register.SPBlocks#BLOCKS} 与 {@link com.tqls.starplan.register.SPItems#ITEMS}；
 * 芽/簇直接实例化 AE2LT 的 {@link OverloadCrystalClusterBlock}（参数照 AE2LT：3/4/5/7 高，光 1/2/4/5）。
 */
public class ModBlocks {
    private static final BlockBehaviour.Properties BUDDING_PROPERTIES = BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN)
            .strength(3.0F, 5.0F)
            .sound(SoundType.AMETHYST)
            .randomTicks()
            .requiresCorrectToolForDrops();

    private static final BlockBehaviour.Properties CLUSTER_PROPERTIES = BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN)
            .strength(1.5F)
            .sound(SoundType.AMETHYST_CLUSTER)
            .forceSolidOn()
            .requiresCorrectToolForDrops();

    private static final BlockBehaviour.Properties OVERLIMIT_CRYSTAL_BLOCK_PROPERTIES = BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_CYAN)
            .strength(3.0F, 5.0F)
            .sound(SoundType.STONE)
            .forceSolidOn()
            .requiresCorrectToolForDrops();

    public static final DeferredBlock<OverlimitBuddingCrystalBlock> FLAWLESS_BUDDING_OVERLIMIT_CRYSTAL =
            registerBlock("flawless_budding_overlimit_crystal", () ->
                    new OverlimitBuddingCrystalBlock(BUDDING_PROPERTIES));
    public static final DeferredBlock<OverlimitBuddingCrystalBlock> FLAWED_BUDDING_OVERLIMIT_CRYSTAL =
            registerBlock("flawed_budding_overlimit_crystal", () ->
                    new OverlimitBuddingCrystalBlock(BUDDING_PROPERTIES));
    public static final DeferredBlock<OverlimitBuddingCrystalBlock> CRACKED_BUDDING_OVERLIMIT_CRYSTAL =
            registerBlock("cracked_budding_overlimit_crystal", () ->
                    new OverlimitBuddingCrystalBlock(BUDDING_PROPERTIES));
    public static final DeferredBlock<OverlimitBuddingCrystalBlock> DAMAGED_BUDDING_OVERLIMIT_CRYSTAL =
            registerBlock("damaged_budding_overlimit_crystal", () ->
                    new OverlimitBuddingCrystalBlock(BUDDING_PROPERTIES));

    public static final DeferredBlock<OverloadCrystalClusterBlock> SMALL_OVERLIMIT_CRYSTAL_BUD =
            registerBlock("small_overlimit_crystal_bud", () ->
                    new OverloadCrystalClusterBlock(3, 4, CLUSTER_PROPERTIES.sound(SoundType.SMALL_AMETHYST_BUD).lightLevel(s -> 1)));
    public static final DeferredBlock<OverloadCrystalClusterBlock> MEDIUM_OVERLIMIT_CRYSTAL_BUD =
            registerBlock("medium_overlimit_crystal_bud", () ->
                    new OverloadCrystalClusterBlock(4, 3, CLUSTER_PROPERTIES.sound(SoundType.MEDIUM_AMETHYST_BUD).lightLevel(s -> 2)));
    public static final DeferredBlock<OverloadCrystalClusterBlock> LARGE_OVERLIMIT_CRYSTAL_BUD =
            registerBlock("large_overlimit_crystal_bud", () ->
                    new OverloadCrystalClusterBlock(5, 3, CLUSTER_PROPERTIES.sound(SoundType.LARGE_AMETHYST_BUD).lightLevel(s -> 4)));
    public static final DeferredBlock<OverloadCrystalClusterBlock> OVERLIMIT_CRYSTAL_CLUSTER =
            registerBlock("overlimit_crystal_cluster", () ->
                    new OverloadCrystalClusterBlock(7, 3, CLUSTER_PROPERTIES.sound(SoundType.AMETHYST_CLUSTER).lightLevel(s -> 5)));

    public static final DeferredBlock<Block> OVERLIMIT_CRYSTAL_BLOCK =
            registerBlock("overlimit_crystal_block", () -> new Block(OVERLIMIT_CRYSTAL_BLOCK_PROPERTIES));

    private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> sup) {
        DeferredBlock<T> block = BLOCKS.register(name, sup);
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    /** 触发静态初始化即可；实际 register(modEventBus) 由 StarPlan 主类统一发起。 */
    public static void register() {
    }
}
