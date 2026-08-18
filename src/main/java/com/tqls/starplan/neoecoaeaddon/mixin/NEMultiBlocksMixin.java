package com.tqls.starplan.neoecoaeaddon.mixin;

import cn.dancingsnow.neoecoae.all.NEMultiBlocks;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.multiblock.definition.MultiBlockDefinition;
import com.tqls.starplan.neoecoaeaddon.all.addonNEMultiBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin 补丁：在 NEMultiBlocks 的三个 switch 方法中，当 tier=4 (L13) 且
 * 原方法返回 null 时，触发懒加载初始化并返回 L13 多方块定义。
 * ensureInitialized() 确保多方块定义在运行时（方块已注册后）才创建，
 * 避免 static block 在构造阶段因 DeferredHolder unbound 而 NPE。
 */
@Mixin(NEMultiBlocks.class)
public class NEMultiBlocksMixin {

    @Inject(method = "getStorageSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getStorageSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(addonNEMultiBlocks.getStorageSystemDefinition(tier));
    }

    @Inject(method = "getComputationSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getComputationSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(addonNEMultiBlocks.getComputationSystemDefinition(tier));
    }

    @Inject(method = "getCraftingSystemDefinition", at = @At("RETURN"), cancellable = true)
    private static void starplan$getCraftingSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir) {
        cir.setReturnValue(addonNEMultiBlocks.getCraftingSystemDefinition(tier));
    }
}