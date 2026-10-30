package com.tqls.starplan.generallogistics.items;

import com.tqls.starplan.generallogistics.tags.ModItemTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class WrenchItem extends Item {
    public WrenchItem() {
        super(new Item.Properties().stacksTo(1));
    }

    /**
     * 扳手判定（步骤 1.1，"并存"）：类判定不依赖 tag 数据即可生效（{@code starplan:wrench} 恒真，
     * 修复 P1c 的 isWrench 恒 false），tag 判定保留给外部模组接入路径（c:/forge: 双 tag）。
     *
     * <p><b>注意</b>：{@code WrenchItem}/{@code GhostWrenchItem}/{@code FactoryWrenchItem} 三个扳手类
     * 互不继承（均直接 {@code extends Item}），{@code instanceof} 不会误吞 ghost/factory 扳手；
     * 若将来某类改为继承 {@code WrenchItem}，需在此显式排除（三扳手语义分派见方案 §5.6）。</p>
     */
    public static boolean isWrench(ItemStack stack) {
        return stack.getItem() instanceof WrenchItem
                || stack.is(ModItemTags.WRENCH_TAG) || stack.is(ModItemTags.WRENCHES_TAG);
    }

    public static boolean isHoldingWrench(Player player) {
        for (ItemStack stack : player.getHandSlots()) {
            if (isWrench(stack)) return true;
        }
        return false;
    }
}