package com.tqls.starplan.generallogistics.utils;

import com.tqls.starplan.generallogistics.GLCapabilities;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 解析方块实体的化学（Mekanism {@link IChemicalHandler}）能力。
 *
 * <p>所有调用都先经 {@link MekanismUtils#isMekanismInstalled()} 守卫，
 * 无 Mekanism 时安全返回 {@code null}/{@code false}，不会触发
 * {@code NoClassDefFoundError}（{@code IChemicalHandler} 类型引用仅在方法体内、
 * 被 try/catch + 守卫包住的分支使用）。</p>
 */
public final class GasUtils {
    private GasUtils() {
    }

    /** 该面是否暴露化学能力。 */
    public static boolean hasChemicalCapability(BlockEntity be, Direction facing) {
        return resolveChemicalHandler(be, facing) != null;
    }

    /** 解析该面的化学 handler；无 Mekanism / 无该能力 / 异常时返回 null。 */
    @Nullable
    public static IChemicalHandler resolveChemicalHandler(BlockEntity be, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled() || be == null || be.getLevel() == null) {
            return null;
        }
        try {
            return be.getLevel().getCapability(
                    GLCapabilities.GAS_HANDLER,
                    be.getBlockPos(),
                    be.getLevel().getBlockState(be.getBlockPos()),
                    be,
                    facing);
        } catch (Throwable e) {
            return null;
        }
    }
}
