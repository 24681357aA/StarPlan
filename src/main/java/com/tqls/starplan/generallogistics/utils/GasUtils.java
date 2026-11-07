package com.tqls.starplan.generallogistics.utils;

import com.tqls.starplan.generallogistics.api.GLCapabilities;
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
    /**
     * 异常 warn 节流（用户实测：扳手操作气体管道后游戏卡住/日志疑似刷屏）。
     * 主查 {@code Capabilities.CHEMICAL.block()} 在部分方块（如 Mek 创造气体储罐）上
     * 可能抛异常；该查询处于邻居更新/能力解析热路径（每次 getState/neighborChanged 都调），
     * 无节流时每个位置每 tick 打一条带完整堆栈的 warn → 磁盘 IO 阻塞主线程。
     * 按 {@code pos|face} 限流：同一位置 30s 内只打首条，其余静默；表过大自动清空。
     */
    private static final java.util.Map<String, Long> WARN_THROTTLE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long WARN_THROTTLE_MS = 30_000L;
    private static final int WARN_THROTTLE_MAX = 2048;

    private GasUtils() {
    }

    // ---- Mekanism 长整能量（IStrictEnergyHandler, long J）读取：供路由器 long 运输/显示的下游聚合 ----

    /** 解析该面的 Mekanism 长整能量 handler；无 Mekanism / 无能力 / 异常返回 null。 */
    @Nullable
    private static Object strict(BlockEntity be, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled() || be == null || be.getLevel() == null) {
            return null;
        }
        try {
            return be.getLevel().getCapability(
                    mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(),
                    be.getBlockPos(),
                    be.getLevel().getBlockState(be.getBlockPos()),
                    be,
                    facing);
        } catch (Throwable e) {
            return null;
        }
    }

    /** 下游 Mekanism 长整能量 stored（J）；无能力返回 -1（哨兵）。 */
    public static long strictEnergyStored(BlockEntity be, Direction facing) {
        Object o = strict(be, facing);
        if (!(o instanceof mekanism.api.energy.IStrictEnergyHandler h)) {
            return -1L;
        }
        try {
            long total = 0L;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) {
                total += h.getEnergy(i);
            }
            return total;
        } catch (Throwable e) {
            return -1L;
        }
    }

    /** 下游 Mekanism 长整能量总容量（J）；无能力返回 -1（哨兵）。 */
    public static long strictEnergyCapacity(BlockEntity be, Direction facing) {
        Object o = strict(be, facing);
        if (!(o instanceof mekanism.api.energy.IStrictEnergyHandler h)) {
            return -1L;
        }
        try {
            long total = 0L;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) {
                total += h.getMaxEnergy(i);
            }
            return total;
        } catch (Throwable e) {
            return -1L;
        }
    }

    /** 向下游 Mekanism 长整能量注入，返回实际插入量；无能力返回 -1（哨兵）。 */
    public static long insertStrictEnergy(BlockEntity be, Direction facing, long amount, boolean simulate) {
        Object o = strict(be, facing);
        if (!(o instanceof mekanism.api.energy.IStrictEnergyHandler h)) {
            return -1L;
        }
        try {
            mekanism.api.Action action = simulate ? mekanism.api.Action.SIMULATE : mekanism.api.Action.EXECUTE;
            long remaining = h.insertEnergy(amount, action); // Mek 语义：返回未插入的剩余
            return amount - remaining;
        } catch (Throwable e) {
            return -1L;
        }
    }

    /**
     * 从下游 Mekanism 长整能量抽取（SIMULATE 探测用），返回实际可抽量；无能力返回 -1（哨兵）。
     * strict 层反映方块的输入/输出模式（如感应矩阵端口 input 模式拒抽→0），供角色判定下探真实模式。
     */
    public static long extractStrictEnergy(BlockEntity be, Direction facing, long amount, boolean simulate) {
        Object o = strict(be, facing);
        if (!(o instanceof mekanism.api.energy.IStrictEnergyHandler h)) {
            return -1L;
        }
        try {
            mekanism.api.Action action = simulate ? mekanism.api.Action.SIMULATE : mekanism.api.Action.EXECUTE;
            long total = 0L;
            for (int i = 0; i < h.getEnergyContainerCount(); i++) {
                long extracted = h.extractEnergy(i, amount, action);
                if (extracted > 0L) {
                    total += extracted;
                    amount -= extracted;
                    if (amount <= 0L) break;
                }
            }
            return total;
        } catch (Throwable e) {
            return -1L;
        }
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
            // 问题13（P-13 / RC-2）：主查抛异常 ≠「无能力」。旧实现 catch 后直接
            // return null，把「官方抛异常」与「官方正常返回 null」合并短路——导致
            // GL 自有 gas_handler 桥兜底永远不落，GL 管道/路由器自连失效。
            // 三态显式化：官方非 null → 官方；官方正常 null → 兜底；官方抛异常 → warn 后兜底。
            // 用户实测卡死修正：warn 必须节流（此路径在邻居更新热循环里，见 WARN_THROTTLE 注释）。
            String key = be.getBlockPos().asLong() + "|" + facing;
            long now = System.currentTimeMillis();
            Long last = WARN_THROTTLE.get(key);
            if (last == null || now - last >= WARN_THROTTLE_MS) {
                if (WARN_THROTTLE.size() > WARN_THROTTLE_MAX) {
                    WARN_THROTTLE.clear();
                }
                WARN_THROTTLE.put(key, now);
                ModLog.LOGGER.warn("[GL] mekanism chemical capability probe threw at {} {} — falling back to gas_handler bridge (throttled: same pos/face <=1/{}s)",
                        be.getBlockPos(), facing, WARN_THROTTLE_MS / 1000L, e);
            }
        }
        try {
            // 兜底：GL 自有桥（gas_handler）——历史行为保留（GL 管道/路由器实体即 handler，
            // 部分场景未挂 Mekanism 官方能力时仍可自连）。
            return be.getLevel().getCapability(
                    GLCapabilities.gasHandler(),
                    be.getBlockPos(),
                    be.getLevel().getBlockState(be.getBlockPos()),
                    be,
                    facing);
        } catch (Throwable e) {
            return null;
        }
    }
}
