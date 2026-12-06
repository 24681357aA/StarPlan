package com.tqls.starplan.ae2ltaddon.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.moakiee.thunderbolt.core.channel.BorrowedCapacityCalculator;
import com.moakiee.thunderbolt.core.channel.HighCapacityChannelSupport;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * 特殊过载控制器「频道增益」Mixin —— 注入 Thunderbolt 最大流频道分配引擎。
 *
 * <p>语义（用户定稿）：特殊控制器自身不额外贡献频道台数，只让网络中普通过载控制器的
 * 频道产出乘以自身倍率；同一网络只有等级最高的一台特殊控制器生效，其余特殊控制器
 * 等同于不存在。生效那台「顶替 1 台普通过载控制器」后整体乘倍率，因此「只有特殊控制器、
 * 没有普通过载控制器」的网络也仍有 {@code 1 × base × 倍率} 容量。
 *
 * <p>最终公式：
 * <pre>
 *   有特殊控制器：capacity = (regularCount + 1) × base × maxMult
 *   无特殊控制器：capacity = regularCount × base
 * </pre>
 * {@code base = supplyPerController(factor) = channelsPerController × max(1, factor)}。
 *
 * <p>实现（只做两处定点注入，不重写 Thunderbolt 求解本体）：
 * <ol>
 *   <li>{@link #starplan$reduceSpecialSources}：{@code assignChannels} 入口，把
 *       {@code capacitySources} 中特殊控制器「削到只剩 1 台最高倍率代表」，其余移除，
 *       并把 maxMult 记入 ThreadLocal。→ solve 建源循环遍历到 regularCount + 1 个源。</li>
 *   <li>{@link #starplan$boostSupply}：把 solve 内唯一一处 {@code supplyPerController(factor)}
 *       返回值乘以 maxMult。→ 每条源边容量 = base × maxMult。</li>
 * </ol>
 * 合起来即精确复现公式。
 *
 * <p>继承陷阱铁律：{@link SEOControllerBlockEntity} 继承自 {@code OverloadedControllerBlockEntity}，
 * 判别必须**先判 SEOControllerBlockEntity**，否则特殊控制器会被当普通控制器。
 *
 * <p>稳健性：Thunderbolt 为外部依赖，注入点随版本可能变化；本 mixin 以 {@code required=false}
 * 注册，升级 Thunderbolt 时须重新核对。ThreadLocal 保存 maxMult，避免跨网络污染。
 */
@Mixin(value = BorrowedCapacityCalculator.class, priority = 1000)
public abstract class ChannelBoostMixin {

    @Unique
    private static final ThreadLocal<Double> starplan$maxMult = ThreadLocal.withInitial(() -> 1.0);

    /** assignChannels 入口：整理 capacitySources（特殊控制器削到剩 1 台代表）+ 记 maxMult。 */
    @Inject(method = "assignChannels", at = @At("HEAD"))
    private static void starplan$reduceSpecialSources(IGrid grid, List<IGridNode> capacitySources,
                                                      CallbackInfoReturnable<?> cir) {
        // INFINITE 频道模式由上游 AE2 原生无限容量接管，本 mixin 不介入、不污染列表。
        try {
            if (grid != null
                    && grid.getPathingService().getChannelMode()
                        == appeng.api.networking.pathing.ChannelMode.INFINITE) {
                starplan$maxMult.set(1.0);
                return;
            }
        } catch (Throwable ignored) {
            // 读 ChannelMode 失败则保守按非 INFINITE 继续。
        }

        if (capacitySources == null || capacitySources.isEmpty()) {
            starplan$maxMult.set(1.0);
            return;
        }

        double maxMult = 0.0;
        IGridNode representativeNode = null;
        int specialCount = 0;

        // 先统计特殊控制器，找出最高倍率代表（不改动列表）。判别顺序：先 SEO 后普通。
        for (IGridNode node : capacitySources) {
            Object owner = node.getOwner();
            if (owner instanceof SEOControllerBlockEntity special) {   // 先判特殊（最具体）
                specialCount++;
                double mult = special.getChannelMultiplier();
                if (mult > maxMult) {
                    maxMult = mult;
                    representativeNode = node;
                }
            }
        }

        if (specialCount == 0) {
            starplan$maxMult.set(1.0);
            return;
        }

        // 只有一个特殊控制器：无需削减，直接记倍率。
        if (specialCount == 1) {
            starplan$maxMult.set(maxMult > 0.0 ? maxMult : 1.0);
            return;
        }

        // 多个特殊控制器：只保留最高倍率那台代表，其余移除（其余"和没生效一样"）。
        List<IGridNode> toRemove = new ArrayList<>();
        for (IGridNode node : capacitySources) {
            if (node == representativeNode) {
                continue;
            }
            if (node.getOwner() instanceof SEOControllerBlockEntity) {
                toRemove.add(node);
            }
        }
        capacitySources.removeAll(toRemove);

        starplan$maxMult.set(maxMult > 0.0 ? maxMult : 1.0);
    }

    /**
     * 把 solve 内唯一一处 {@code supplyPerController(factor)} 的返回值乘以当前 maxMult。
     * solve 里该方法只被调用一次（建源边前），故此处即为每条源边的单边容量。
     */
    @ModifyExpressionValue(
            method = "solve",
            at = @At(value = "INVOKE",
                    target = "Lcom/moakiee/thunderbolt/core/channel/HighCapacityChannelSupport;supplyPerController(I)I"))
    private static int starplan$boostSupply(int original) {
        double mult = starplan$maxMult.get();
        if (mult <= 1.0) {
            return original;
        }
        long boosted = (long) Math.ceil(original * mult);
        if (boosted > Integer.MAX_VALUE / 2) {
            boosted = Integer.MAX_VALUE / 2;
        }
        return (int) boosted;
    }
}
