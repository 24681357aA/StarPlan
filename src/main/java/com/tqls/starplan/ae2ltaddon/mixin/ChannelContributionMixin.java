package com.tqls.starplan.ae2ltaddon.mixin;

import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.moakiee.ae2lt.blockentity.WirelessOverloadedControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.networking.IGrid;
import appeng.api.networking.pathing.ChannelMode;
import com.moakiee.thunderbolt.ae2.channel.OverloadedChannelOwnerHelper;

/**
 * Mixin 注入到 WirelessOverloadedControllerBlockEntity.getGridMaxChannels()，
 * 使特殊过载控制器（SEOControllerBlockEntity）的频道贡献
 * 按其 multiplier 放大，而非按普通控制器的 1x 计算。
 */
@Mixin(WirelessOverloadedControllerBlockEntity.class)
public class ChannelContributionMixin {

    @Inject(method = "getGridMaxChannels", at = @At("HEAD"), cancellable = true)
    private void starplan$calculateCustomChannels(CallbackInfoReturnable<Integer> cir) {
        IGrid grid = ((WirelessOverloadedControllerBlockEntity) (Object) this).getMainNode().getGrid();
        if (grid == null) {
            cir.setReturnValue(0);
            return;
        }

        ChannelMode channelMode = grid.getPathingService().getChannelMode();
        if (channelMode == ChannelMode.INFINITE) {
            cir.setReturnValue(-1);
            return;
        }

        int regularOverloadedCount = 0;
        int specialOverloadedCount = 0;
        int vanillaCount = 0;
        double activeMultiplier = 0.0;

        for (var node : OverloadedChannelOwnerHelper.getAllControllerNodes(grid)) {
            var owner = node.getOwner();
            if (owner instanceof SEOControllerBlockEntity special) {
                specialOverloadedCount++;
                activeMultiplier = Math.max(activeMultiplier, special.getChannelMultiplier());
            } else if (owner instanceof OverloadedControllerBlockEntity) {
                regularOverloadedCount++;
            } else {
                vanillaCount++;
            }
        }

        int baseChannels = OverloadedChannelOwnerHelper.channelsPerController();
        int factor = Math.max(1, channelMode.getCableCapacityFactor());
        long cap;

        if (specialOverloadedCount > 1) {
            // 存在多个特殊过载控制器共存时：
            // 普通过载控制器 + 1个生效的特殊过载控制器 享受最高倍率
            // 其余 N-1 个特殊过载控制器降级为 1x
            long boostedCount = regularOverloadedCount + 1L;
            long degradedCount = specialOverloadedCount - 1L;
            long boostedChannels = (long) (boostedCount * baseChannels * activeMultiplier);
            long degradedChannels = degradedCount * baseChannels;
            long vanillaChannels = (long) vanillaCount * 32L;
            cap = (boostedChannels + degradedChannels + vanillaChannels) * (long) factor;
        } else {
            // 只有单个特殊过载控制器或没有特殊过载控制器时：
            // 所有控制器按自身倍率工作
            long totalChannels = (long) regularOverloadedCount * baseChannels;
            for (var node : OverloadedChannelOwnerHelper.getAllControllerNodes(grid)) {
                var owner = node.getOwner();
                if (owner instanceof SEOControllerBlockEntity special) {
                    totalChannels += (long) baseChannels * special.getChannelMultiplier();
                }
            }
            totalChannels += (long) vanillaCount * 32L;
            cap = totalChannels * factor;
        }

        cir.setReturnValue((int) Math.min(cap, (long) Integer.MAX_VALUE));
    }
}
