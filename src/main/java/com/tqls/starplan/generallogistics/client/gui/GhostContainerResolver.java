package com.tqls.starplan.generallogistics.client.gui;

import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * 手持容器 → ghost 过滤槽介质解析（问题2）：
 * 流体管道/气体管道 GUI 里，玩家手持装有流体/气体的容器（桶/罐）点击 ghost 槽时，
 * 原样录容器物品只会录出一叠"桶"——本类把 {@code carried} 解析成它承载的介质
 * （{@link FluidStack} 或 Mek ChemicalStack），供屏分发到
 * {@code menu.setGhostFluid}/{@code menu.setGhostChem}。
 *
 * <p>软依赖隔离：流体读取走 NeoForge 官方 capability（无第三方依赖）；化学读取
 * 收在本类的包私有 {@link GhostChemResolver}（方法体才 import mekanism 类型），
 * 仅在 {@link MekanismUtils#isMekanismInstalled()} 为 true 时被调用——本类与
 * 两个 Pipe 屏均不 import mekanism 类型。</p>
 *
 * <p>匹配语义注意：{@code PipeFilter.matchesFluidList/matchesChemicalList} 只比介质
 * 种类不比数量，录入量沿用 JEI ghost 惯例（流体原样录容器内 stack、化学统一
 * copyWithAmount(1000L)，对照 compat/jei/PipeGhostIngredientHandler）。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GhostContainerResolver {
    private GhostContainerResolver() {
    }

    /** 流体 ghost 写入目标（方法引用 {@code menu::setGhostFluid}）。 */
    public interface FluidSink {
        void accept(int slot, FluidStack fluid);
    }

    /** 化学 ghost 写入目标：Object 承载 Mek ChemicalStack（软依赖隔离）。 */
    public interface ChemSink {
        void accept(int slot, Object chemicalStack);
    }

    /**
     * 介质 ghost 的 toggle 支持（2026-11-28）。
     *
     * <p>让流体/化学路径也具备「已标记则清除、未标记则写入」的语义——
     * 否则手持流体罐左键点已标记格子只会覆盖，删不掉。</p>
     */
    public interface ToggleSink {
        /** 指定格子是否已有标记（物品/流体/化学都算）。 */
        boolean hasGhost(int realIndex);

        /** 清除指定格子（写 null/EMPTY，由 Menu 侧按介质落地）。 */
        void clearGhost(int realIndex);
    }

    /**
     * ghost 槽上的容器介质注入（仅左键）：命中槽位且 {@code carried} 承载介质时
     * 分发到对应 sink 并吞事件；右键/未命中/容器无内容 → false，
     * 调用方继续走 {@link GLTagEditor#handleGhostSlotClick}（物品 ghost 与清除不变）。
     *
     * <p>无滚动版：{@code scrollOffset} 按 0 处理（16 格固定屏用）。</p>
     */
    public static boolean handleGhostSlotClick(double mouseX, double mouseY, int button,
                                               int leftPos, int topPos,
                                               FluidSink fluidSink, ChemSink chemSink,
                                               ItemStack carried,
                                               int ghostY, int cols, int rows) {
        return handleGhostSlotClickScrolled(mouseX, mouseY, button, leftPos, topPos,
                fluidSink, chemSink, carried, ghostY, cols, rows, 0);
    }

    /**
     * 带滚动偏移版（2026-11-28）。
     *
     * <p>{@link GLTagEditor#ghostSlotAt} 返回的是<b>可视网格的局部序号</b>（0..cols*rows-1），
     * 不随滚动变化。数据索引必须换算成 {@code scrollOffset * cols + local}，
     * 否则滚到第 2 页之后，介质会全部写进第 1 页的前 cols*rows 格
     * （症状：除前 24 格外，其余格子标记后不显示在对应位置）。</p>
     *
     * @param scrollOffset 当前滚动偏移（首行索引）
     */
    public static boolean handleGhostSlotClickScrolled(double mouseX, double mouseY, int button,
                                                       int leftPos, int topPos,
                                                       FluidSink fluidSink, ChemSink chemSink,
                                                       ItemStack carried,
                                                       int ghostY, int cols, int rows,
                                                       int scrollOffset) {
        return handleGhostSlotClickScrolled(mouseX, mouseY, button, leftPos, topPos,
                fluidSink, chemSink, null, carried, ghostY, cols, rows, scrollOffset);
    }

    /**
     * 带 toggle 的完整版（2026-11-28）。
     *
     * <p>与上方的区别：传了 {@code toggle} 时先判「该格是否已标记」——
     * <ul>
     *   <li>已标记 → 清除（调 {@code toggle.clearGhost}），无论手持什么</li>
     *   <li>未标记 → 按手持容器介质写入</li>
     * </ul>
     * 与物品路径的 toggle 语义一致，避免「手持流体罐左键只能覆盖、删不掉」。</p>
     *
     * <p>{@code toggle} 传 null 时退回旧行为（只写入、不判已标记）。</p>
     */
    public static boolean handleGhostSlotClickScrolled(double mouseX, double mouseY, int button,
                                                       int leftPos, int topPos,
                                                       FluidSink fluidSink, ChemSink chemSink,
                                                       ToggleSink toggle,
                                                       ItemStack carried,
                                                       int ghostY, int cols, int rows,
                                                       int scrollOffset) {
        int local = GLTagEditor.ghostSlotAt(mouseX, mouseY, leftPos, topPos, ghostY, cols, rows);
        if (local < 0) {
            return false;
        }
        // 局部序号 → 真实数据索引（与物品路径 handleGhostSlotClickScrolled 同一口径）。
        int real = scrollOffset * cols + local;
        // toggle：已标记 → 任意键清除（含流体/化学标记）。
        if (toggle != null && toggle.hasGhost(real)) {
            toggle.clearGhost(real);
            return true;
        }
        // 未标记：只有左键才写入（右键留给物品路径处理，避免抢事件）。
        if (button != 0) {
            return false;
        }
        Object resolved = resolve(carried);
        if (resolved == null) {
            return false;
        }
        if (resolved instanceof FluidStack fluid) {
            fluidSink.accept(real, fluid);
        } else {
            // 化学栈经 Object 承载（本类不 import mekanism 类型）。
            chemSink.accept(real, resolved);
        }
        return true;
    }

    /**
     * 解析手持容器承载的介质：流体优先（一个容器不会同时承载两类内容），
     * 化学仅在 Mekanism 在场时读取。容器为空 / 无对应 capability / 罐空 → null。
     */
    public static Object resolve(ItemStack carried) {
        if (carried == null || carried.isEmpty()) {
            return null;
        }
        IFluidHandlerItem handler = carried.getCapability(Capabilities.FluidHandler.ITEM);
        if (handler != null) {
            FluidStack fluid = handler.getFluidInTank(0);
            if (!fluid.isEmpty()) {
                return fluid.copy();
            }
        }
        if (MekanismUtils.isMekanismInstalled()) {
            return GhostChemResolver.resolve(carried);
        }
        return null;
    }

    /**
     * Mekanism 化学读取隔离类（同 WirelessLedger.ChemicalOps 的软依赖策略）：
     * 仅在 {@code isMekanismInstalled()} 守卫后的调用路径使用；无 Mekanism 环境下
     * 本类不会被加载。
     */
    private static final class GhostChemResolver {
        static Object resolve(ItemStack carried) {
            mekanism.api.chemical.IChemicalHandler handler =
                    carried.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.item());
            if (handler != null) {
                mekanism.api.chemical.ChemicalStack chem = handler.getChemicalInTank(0);
                if (!chem.isEmpty()) {
                    return chem.copyWithAmount(1000L);
                }
            }
            return null;
        }
    }
}
