package com.tqls.starplan.ae2ltaddon.mixin;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.pathing.ChannelMode;
import com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity;
import com.moakiee.ae2lt.blockentity.WirelessOverloadedControllerBlockEntity;
import com.moakiee.thunderbolt.core.channel.HighCapacityChannelSupport;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.util.ChannelBoostLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 显示层修复：让「网络频道 X / Y」的 <b>上限 Y</b>（`getGridMaxChannels()`）与真实容量同源同公式。
 *
 * <p>背景：AE2LT 的 {@code WirelessOverloadedControllerBlockEntity.getGridMaxChannels()} 原生公式为
 * {@code overloadedCount × channelsPerController × factor + vanillaCount × 32 × factor}，它把所有
 * {@code OverloadedControllerBlockEntity} 子类（含我们的 T1/T2/T3 特殊控制器）一律按 1× base 累加，
 * 不认识「特殊控制器倍率」，导致显示上限停在旧值（如 T2 场景 256），与真实容量（1024）不一致。
 *
 * <p>本 Mixin 以 {@code @Inject HEAD cancellable} 整体替换该方法，用与容量侧
 * {@link ChannelBoostMixin}/{@link ChannelBoostLogic} **完全相同的公式**重算上限：
 * <pre>
 *   有特殊控制器：(regularCount + 1) × channelsPerController × factor × maxMult
 *   无特殊控制器：regularCount × channelsPerController × factor（+ vanillaCount × 32 × factor）
 * </pre>
 * 判别顺序：先判 SEOControllerBlockEntity（最具体）再判普通（含无线进阶版）。
 *
 * <p>稳健性：AE2LT 为外部依赖，方法签名/内部调用随版本可能变化；本 mixin 以 {@code required=false}
 * 注册，升级 AE2LT 时须重新核对 {@code getGridMaxChannels()} 仍存在且无参。
 */
@Mixin(value = WirelessOverloadedControllerBlockEntity.class, priority = 1000)
public abstract class WirelessOverloadedControllerGridMixin {

    @Inject(method = "getGridMaxChannels", at = @At("HEAD"), cancellable = true)
    private void starplan$overrideGridMaxChannels(CallbackInfoReturnable<Integer> cir) {
        WirelessOverloadedControllerBlockEntity self =
                (WirelessOverloadedControllerBlockEntity) (Object) this;

        IGrid grid = self.getMainNode().getGrid();
        if (grid == null) {
            cir.setReturnValue(0);
            return;
        }

        ChannelMode channelMode = grid.getPathingService().getChannelMode();
        if (channelMode == ChannelMode.INFINITE) {
            cir.setReturnValue(-1);
            return;
        }

        // 枚举网络内全部控制器节点，按「先 SEO 后普通」统计。
        List<IGridNode> controllerNodes = HighCapacityChannelSupport.getAllControllerNodes(grid);
        ChannelBoostLogic.Analysis analysis = ChannelBoostLogic.analyze(controllerNodes);

        // 原版 AE2 控制器（vanilla）——虽然与过载控制器网络不共存，仍稳妥保留其 32×factor 贡献。
        int vanillaCount = 0;
        for (IGridNode node : controllerNodes) {
            Object owner = node.getOwner();
            if (!(owner instanceof SEOControllerBlockEntity)
                    && !(owner instanceof OverloadedControllerBlockEntity)) {
                vanillaCount++;
            }
        }

        int channelsPerController = HighCapacityChannelSupport.channelsPerController();
        int factor = Math.max(1, channelMode.getCableCapacityFactor());

        long cap = ChannelBoostLogic.computeCapacity(analysis, channelsPerController, factor);
        cap += (long) vanillaCount * 32L * factor;

        cir.setReturnValue((int) Math.min(Integer.MAX_VALUE, cap));
    }
}
