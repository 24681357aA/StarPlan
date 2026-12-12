package com.tqls.starplan.ecoextra.mixin;

import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import com.tqls.starplan.ecoextra.all.NEEMultiBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin 补丁：在 NEMultiBlocks 的三个 getXxxSystemDefinition 方法 RETURN 处，
 * 无条件以 NEEMultiBlocks 的定义覆盖返回值——对 tier 1/2/3 复用原生多方块字段
 * （经 import static 原生 NEMultiBlocks.*），对 tier 4~7 返回本模块 L13~L31 定义。
 * 说明（以代码为准）：NEEMultiBlocks 的定义在 static 块中创建（类初始化时），
 * 非懒加载；本覆盖依赖「tier 1/2/3 返回与原生相同对象」这一前提。
 */
@Mixin(NEMultiBlocks.class)
public class NEMultiBlocksMixin {

    @Inject(method = "getStorageSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getStorageSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(NEEMultiBlocks.getStorageSystemDefinition(tier));
    }

    @Inject(method = "getComputationSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getComputationSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(NEEMultiBlocks.getComputationSystemDefinition(tier));
    }

    @Inject(method = "getCraftingSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getCraftingSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(NEEMultiBlocks.getCraftingSystemDefinition(tier));
    }
}