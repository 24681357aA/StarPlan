package com.tqls.starplan.generallogistics.compat.mek;

import java.util.List;

import mekanism.api.inventory.IInventorySlot;
import mekanism.api.inventory.IMekanismInventory;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Mekanism 槽位适配器（软依赖隔离类）。
 *
 * <p>
 * <b>为什么需要这个类</b>：GL 的聚合路由器在探测/插入时遍历目标机器的全部槽位
 * （{@code IItemHandler.getSlots()}，例如终极粉碎工厂 = 9 输入 + 9 输出 = 18 槽），
 * 但 <b>只有输入槽能插入物品</b>——9 个输出槽的 {@code insertItem} 调用必然被拒，
 * 纯属浪费（256 台 × 9 = 2304 次跨 mod 调用/次探测，占总量的 50%）。
 *
 * <p>
 * <b>Mekanism 提供的精准 API</b>（源码核实 trae/Mekanism-1.21.1-10.7.19.85）：
 * {@link IInventorySlot#isItemValid(ItemStack)} —— 官方 Javadoc 语义：
 * <ul>
 *   <li>{@code false}：该物品<b>永远</b>无法插入此槽（即输出槽/类型不符的输入槽）</li>
 *   <li>{@code true}：不能假设任何事，必须逐例 SIMULATE</li>
 *   <li><b>不考虑</b>库存当前内容、满度等状态（纯 validator 判定，极廉价）</li>
 * </ul>
 *
 * <p>
 * <b>收益</b>：用 9 次 {@code isItemValid}（纯 {@code validator.test}）替代 9 次
 * {@code insertItem}（跨 mod 容器遍历）——筛选成本降低一个数量级，且输出槽零调用。
 *
 * <p>
 * <b>软依赖隔离</b>：本类直接 import Mekanism API，因此<b>只能</b>在
 * {@code MekanismUtils.isMekanismInstalled()} 返回 true 时被加载/调用
 * （调用方必须做守卫，参照 {@code GLCapabilities} 的现有模式）。
 * 无 Mekanism 环境绝不会触发本类加载，不会 {@code NoClassDefFoundError}。
 */
public final class GLMekSlotAdapter {

    private GLMekSlotAdapter() {
    }

    /**
     * 筛出「能插入指定物品」的槽索引（Mekanism 专用，零试探）。
     *
     * <p>
     * 调用方必须先确认 {@code MekanismUtils.isMekanismInstalled()}，否则本类加载失败。
     *
     * @param handler 目标 handler（非 Mekanism 实现时返回 null，调用方回退通用路径）
     * @param side    访问面（null = 任意面；GL 传机器面）
     * @param stack   待插入物品（isItemValid 依赖物品类型——粉碎工厂只收矿石）
     * @return 可插入槽的索引数组；非 {@link IMekanismInventory} 返回 {@code null}
     */
    public static int[] insertableSlots(Object handler, Direction side, ItemStack stack) {
        if (!(handler instanceof IMekanismInventory mek)) {
            return null;
        }
        List<IInventorySlot> slots = mek.getInventorySlots(side);
        if (slots.isEmpty()) {
            return new int[0];
        }
        int[] buf = new int[slots.size()];
        int count = 0;
        for (int i = 0; i < slots.size(); i++) {
            // isItemValid 语义：false = 永远不能插入（输出槽）→ 直接跳过，不产生 insertItem 调用
            if (slots.get(i).isItemValid(stack)) {
                buf[count++] = i;
            }
        }
        if (count == 0) {
            return new int[0];
        }
        int[] out = new int[count];
        System.arraycopy(buf, 0, out, 0, count);
        return out;
    }
}
