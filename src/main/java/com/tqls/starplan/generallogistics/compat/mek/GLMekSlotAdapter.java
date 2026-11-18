package com.tqls.starplan.generallogistics.compat.mek;

import java.util.List;

import mekanism.api.Action;
import mekanism.api.AutomationType;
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
 * <b>历史教训（2026-11-15 事故）</b>：初版用 {@link IInventorySlot#isItemValid(ItemStack)}
 * 筛槽——但它<b>只查 validator，不查 canInsert（面配置）</b>。
 * Mek 输出槽的定义（{@code ItemSlotsBuilder.OUTPUT_SLOT_CREATOR}）是
 * {@code validator = alwaysTrue, canInsert = internalOnly}，因此
 * {@code isItemValid(输出槽, 物品)} 返回 <b>true</b> → 输出槽被误判为可插入 →
 * 容量虚高 → 管道多抽 → 白搬 94%（实测事故）。
 *
 * <p>
 * <b>正确做法</b>：用 {@link IInventorySlot#insertItem(ItemStack, Action, AutomationType)}
 * 做 SIMULATE 探测——它的内部实现（{@code ComponentBackedInventorySlot:96}）走
 * {@code isItemValidForInsertion}（{@code validator.test && canInsert.test}），
 * <b>与真实插入判定完全一致</b>，输出槽会被正确拒绝。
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
     * 筛出「能插入指定物品」的槽索引（Mekanism 专用，真实 SIMULATE 判定）。
     *
     * <p>
     * 调用方必须先确认 {@code MekanismUtils.isMekanismInstalled()}，否则本类加载失败。
     *
     * @param handler 目标 handler（非 Mekanism 实现时返回 null，调用方回退通用路径）
     * @param side    访问面（null = 任意面；GL 传机器面，推导为 EXTERNAL）
     * @param stack   待插入物品（判定依赖物品类型——粉碎工厂只收矿石）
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
        // 与 Mek 内部 insertItem 的 AutomationType 推导一致：
        // side != null → EXTERNAL（第三方/管道交互）；side == null → INTERNAL
        AutomationType automation = AutomationType.handler(side);
        // 用 1 个物品探测（最小成本），真实 insertItem(SIMULATE) 内部含 canInsert 判定
        ItemStack probe = stack.copyWithCount(1);
        int[] buf = new int[slots.size()];
        int count = 0;
        for (int i = 0; i < slots.size(); i++) {
            // ✅ 关键：真实 SIMULATE 判定（含 canInsert）——输出槽（internalOnly）会被拒
            ItemStack rest = slots.get(i).insertItem(probe, Action.SIMULATE, automation);
            if (rest.getCount() < probe.getCount()) {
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
