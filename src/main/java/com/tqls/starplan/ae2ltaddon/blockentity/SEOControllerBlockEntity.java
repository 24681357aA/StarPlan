package com.tqls.starplan.ae2ltaddon.blockentity;

import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.moakiee.ae2lt.logic.PassiveAeCharger;
import com.moakiee.ae2lt.registry.ModBlocks;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import appeng.api.networking.IGrid;
import appeng.api.networking.IManagedGridNode;
import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.moakiee.ae2lt.config.AE2LTCommonConfig;
import com.moakiee.ae2lt.logic.PassiveAeCharger;
import com.moakiee.ae2lt.registry.ModBlocks;
import com.moakiee.thunderbolt.ae2.channel.OverloadedChannelOwnerHelper;

@Getter
public class SEOControllerBlockEntity extends OverloadedControllerBlockEntity {

    public static final double CHANNEL_MULT_T1 = 2.0;
    public static final double CHANNEL_MULT_T2 = 4.0;
    public static final double CHANNEL_MULT_T3 = 8.0;

    public static final double AE_MULT_T1 = 2.0;
    public static final double AE_MULT_T2 = 4.0;
    public static final double AE_MULT_T3 = 7.0;

    private final double channelMultiplier;
    private final double aeMultiplier;

    protected SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState,
                                       double channelMultiplier, double aeMultiplier) {
        super(type, pos, blockState);
        this.channelMultiplier = channelMultiplier;
        this.aeMultiplier = aeMultiplier;
    }

    @Override
    protected IManagedGridNode createMainNode() {
        return super.createMainNode()
                .setTagName("special_overloaded_controller")
                .setVisualRepresentation(ModBlocks.OVERLOADED_CONTROLLER.get());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SEOControllerBlockEntity be) {
        if (level.isClientSide) {
            return;
        }
        double baseCharge = AE2LTCommonConfig.overloadedControllerPassiveAePerTick();

        IGrid grid = be.getMainNode().getGrid();
        double multiplier = be.aeMultiplier; // 默认按自身倍率

        if (grid != null) {
            // 统计特殊过载控制器的数量
            int specialCount = 0;
            double maxMultiplier = 0.0;
            boolean isHighest = false;

            for (var node : OverloadedChannelOwnerHelper.getAllControllerNodes(grid)) {
                var owner = node.getOwner();
                if (owner instanceof SEOControllerBlockEntity special) {
                    specialCount++;
                    maxMultiplier = Math.max(maxMultiplier, special.getChannelMultiplier());
                    if (special == be) {
                        isHighest = true;
                    }
                }
            }

            if (specialCount > 1) {
                // 存在多个特殊过载控制器共存时：
                // - 最高倍率的那个享受加成
                // - 其余降级为 1x
                multiplier = isHighest ? maxMultiplier : 1.0;
            }
            // 只有单个特殊过载控制器或没有特殊过载控制器时，保持自身倍率
        }

        PassiveAeCharger.charge(be, baseCharge * multiplier);
    }
}
