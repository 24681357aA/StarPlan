package com.tqls.starplan.ae2ltaddon.blockentity;

import appeng.api.networking.IManagedGridNode;
import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.moakiee.ae2lt.logic.energy.PassiveAeCharger;
import com.tqls.starplan.StarPlanConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 特殊过载 ME 控制器 BlockEntity 基类。
 *
 * <p>设计定位：特殊控制器是网络内的「频道增益源」，本身不额外贡献频道台数，
 * 而是让网络中普通过载控制器的频道产出乘以自身倍率；同一网络只有等级最高的
 * 一台特殊控制器生效（判别逻辑在 {@code ChannelBoostMixin} 中实现）。
 *
 * <p>本类承担两件事：
 * <ul>
 *   <li>提供 {@link #getChannelMultiplier()} 供 Mixin 读取倍率（这个是子类锚点，Mixin 用
 *       {@code instanceof SEOControllerBlockEntity} 判别并取值）；</li>
 *   <li>服务端每 tick 自产 AE（充能倍率，独立于频道倍率，只读 {@code aeMultiplier}）。</li>
 * </ul>
 */
public class SEOControllerBlockEntity extends OverloadedControllerBlockEntity {

    /** 频道倍率（作用范围 = 网络内普通过载控制器的频道产出）。 */
    private final double channelMultiplier;
    /** 自产 AE 充能倍率（放大充速，不放大容量上限）。 */
    private final double aeMultiplier;

    protected SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                                       double channelMultiplier, double aeMultiplier) {
        super(type, pos, state);
        this.channelMultiplier = channelMultiplier;
        this.aeMultiplier = aeMultiplier;
    }

    public double getChannelMultiplier() {
        return this.channelMultiplier;
    }

    public double getAeMultiplier() {
        return this.aeMultiplier;
    }

    @Override
    protected IManagedGridNode createMainNode() {
        return super.createMainNode()
                .setTagName("special_overloaded_controller");
    }

    /**
     * 服务端每 tick 自产 AE。只使用 {@code aeMultiplier}，绝不复用频道倍率
     * （旧实现多台共存时误把频道倍率当充能倍率用的缺陷不得复刻）。
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, SEOControllerBlockEntity be) {
        if (level.isClientSide) {
            return;
        }
        double baseCharge = com.moakiee.ae2lt.config.AE2LTCommonConfig.overloadedControllerPassiveAePerTick();
        PassiveAeCharger.charge(be, baseCharge * be.aeMultiplier);
    }

    // ---- 配置读取辅助（供子类构造时取默认倍率；运行时通过 getter 暴露） ----

    protected static double cfgChannelT1() { return StarPlanConfig.SEO_CHANNEL_MULT_T1.get(); }
    protected static double cfgChannelT2() { return StarPlanConfig.SEO_CHANNEL_MULT_T2.get(); }
    protected static double cfgChannelT3() { return StarPlanConfig.SEO_CHANNEL_MULT_T3.get(); }
    protected static double cfgAeT1() { return StarPlanConfig.SEO_AE_MULT_T1.get(); }
    protected static double cfgAeT2() { return StarPlanConfig.SEO_AE_MULT_T2.get(); }
    protected static double cfgAeT3() { return StarPlanConfig.SEO_AE_MULT_T3.get(); }
}
