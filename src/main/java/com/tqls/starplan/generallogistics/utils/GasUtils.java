package com.tqls.starplan.generallogistics.utils;

import com.tqls.starplan.generallogistics.GLCapabilities;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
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
 *
 * <h2>步骤 4.4（X15，Mekanism 桥）</h2>
 * 旧版只查 GL 自有能力 {@code starplan:gas_handler}（GLCapabilities 注册的 GL 方块专属
 * 桥）——第三方 Mekanism 机器（数字采矿机/化学罐等）不在其上，气体管道/路由器永远
 * 连不上它们。本版按 Mekanism 官方姿势直查 {@code Capabilities.CHEMICAL.block()}
 * （MultiTypeCapability 的 BlockCapability 视图，sided），再回退 GL 自有能力；
 * {@code CapabilityCache.TYPE_CHEMICAL} 因此能同时命中 GL 方块与第三方机器。
 *
 * <p><b>待运行时验证</b>（方案标注）：Mekanism 1.21.1 的 {@code CHEMICAL} 常量在
 * 第三方机器上的实际暴露面（各机器对 side 的 null/方向敏感性）需 runClient 冒烟；
 * 静态签名已按 mekanism-268560 javap 核实。</p>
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
            // 步骤 4.4（X15）主查：Mekanism 官方 BlockCapability（sided）——
            // 覆盖所有原生 Mekanism 机器（GL 自有 gas_handler 桥之外的真实接入面）。
            IChemicalHandler mekanism = be.getLevel().getCapability(
                    Capabilities.CHEMICAL.block(),
                    be.getBlockPos(),
                    be.getLevel().getBlockState(be.getBlockPos()),
                    be,
                    facing);
            if (mekanism != null) {
                return mekanism;
            }
        } catch (Throwable e) {
            return null;
        }
        try {
            // 兜底：GL 自有桥（gas_handler）——历史行为保留（GL 管道/路由器实体即 handler，
            // 部分场景未挂 Mekanism 官方能力时仍可自连）。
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
