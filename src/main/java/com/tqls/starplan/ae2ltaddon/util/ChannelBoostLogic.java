package com.tqls.starplan.ae2ltaddon.util;

import appeng.api.networking.IGridNode;
import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;

import java.util.List;

/**
 * 特殊过载控制器「频道增益」的共享判别内核（供容量侧 ChannelBoostMixin 与显示侧
 * WirelessOverloadedControllerGridMixin 复用，避免两份判别逻辑漂移）。
 *
 * <p><b>注意</b>：本类**故意不放在 {@code mixin} 包**——Mixin 框架把 mixin 包声明为专有包，
 * 包内非 Mixin 的普通类不能被直接 import 引用（会抛 IllegalClassLoadError）。故放在 util 包。
 *
 * <p>继承陷阱铁律：{@link SEOControllerBlockEntity} 继承自 {@code OverloadedControllerBlockEntity}，
 * 判别必须**先判 SEOControllerBlockEntity（最具体）**，再判 {@code OverloadedControllerBlockEntity}
 * （普通，含无线/高级无线进阶版），否则特殊控制器会被普通分支吞掉。
 *
 * <p>语义（用户定稿）：特殊控制器不额外贡献频道台数，只让网络中普通过载控制器的频道产出
 * 乘以自身倍率；同网络只有最高等级一台生效，其余特殊控制器作废、生效那台顶替 1 台普通过载。
 */
public final class ChannelBoostLogic {

    private ChannelBoostLogic() {
    }

    /**
     * 分析结果。
     *
     * @param regularCount 普通过载控制器台数（含无线/高级无线进阶版）
     * @param maxMult      特殊控制器最高倍率（无特殊控制器 = 0.0）
     * @param hasSpecial   是否存在特殊控制器
     */
    public record Analysis(int regularCount, double maxMult, boolean hasSpecial) {
    }

    /**
     * 按「先判 SEO、后判普通」的顺序，从给定节点列表统计普通过载台数与特殊控制器最高倍率。
     */
    public static Analysis analyze(List<? extends IGridNode> nodes) {
        int regular = 0;
        double maxMult = 0.0;
        if (nodes == null) {
            return new Analysis(0, 0.0, false);
        }
        for (IGridNode node : nodes) {
            if (node == null) {
                continue;
            }
            Object owner = node.getOwner();
            if (owner instanceof SEOControllerBlockEntity special) {   // 先判特殊（最具体）
                double m = special.getChannelMultiplier();
                if (m > maxMult) {
                    maxMult = m;
                }
            } else if (owner instanceof OverloadedControllerBlockEntity) { // 再判普通
                regular++;
            }
        }
        return new Analysis(regular, maxMult, maxMult > 0.0);
    }

    /**
     * 按最终公式计算网络频道上限：
     * <pre>
     *   有特殊控制器：(regularCount + 1) × base × maxMult
     *   无特殊控制器：regularCount × base
     * </pre>
     * {@code base = channelsPerController × max(1, factor)}。
     */
    public static long computeCapacity(Analysis a, int channelsPerController, int factor) {
        long base = (long) channelsPerController * Math.max(1, factor);
        long sourceCount;
        if (a.hasSpecial()) {
            sourceCount = (long) a.regularCount() + 1L;   // 生效特殊控制器顶替 1 台普通过载
        } else {
            sourceCount = Math.max(0, a.regularCount());
        }
        double scaled = (double) sourceCount * base * (a.hasSpecial() ? a.maxMult() : 1.0);
        if (scaled >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (long) Math.ceil(scaled);
    }
}
