package com.tqls.starplan.mixin;

import appeng.crafting.CraftingPlan;
import com.fish_dan_.data_energistics.accessor.CraftingPlanTiming;
import com.moakiee.thunderbolt.ae2.crafting.LoopCraftingPlan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * 【嫁接核心】Thunderbolt LoopCraftingPlan → dataEnergistics CraftingPlanTiming.Mutable 桥接
 * 解决问题：
 *   Thunderbolt 用 LoopCraftingPlan（record，组合 delegate）替换了 AE2 原生 CraftingPlan，
 *   但 LoopCraftingPlan 未实现 dataEnergistics 的 CraftingPlanTiming.Mutable 接口，
 *   导致 dataEnergistics 中 ((Mutable) plan) 强转抛出 ClassCastException。
 * 解决方案：
 *   LoopCraftingPlan.delegate 字段本身就是那个已被 dataEnergistics Mixin 过的 CraftingPlan
 *   实例，已经持有 dataEnergistics$calculationNanos 字段。因此此处不做"新建状态"，
 *   而是把接口方法直接委托给 delegate，保证耗时状态唯一、语义一致。
 * 关于强转：
 *   CraftingPlan 实现 CraftingPlanTiming.Mutable 是通过 dataEnergistics 的 Mixin
 *   在类加载阶段注入的，编译期 CraftingPlan.class 中并无该声明，所以 IDEA / javac
 *   会把直接强转 (CraftingPlanTiming) delegate() 判定为不可能。
 *   解决方案是先通过 (Object) 中转断开静态类型链路，运行时 Mixin 已生效，强转必成功。
 * 激活前提：
 *   - Thunderbolt 已安装（提供 LoopCraftingPlan 目标类）
 *   - dataEnergistics 已安装（提供 CraftingPlanTiming 接口 + CraftingPlan 上的 Mixin）
 *   缺一不可，否则 Mixin 配置应被跳过（见 CompatMixinPlugin）。
 */
@Mixin(value = LoopCraftingPlan.class, remap = false)
public abstract class ThunderboltGraftMixin implements CraftingPlanTiming.Mutable {

    /**
     * Shadow record 自动生成的 delegate() 访问器。
     * LoopCraftingPlan 的紧凑构造函数已保证 delegate 非空。
     */
    @Shadow
    public abstract CraftingPlan delegate();

    /**
     * 读：委托给 delegate（运行时已是 CraftingPlanTiming）。
     */
    @Override
    @Unique
    public long dataEnergistics$calculationNanos() {
        return ((CraftingPlanTiming) (Object) delegate()).dataEnergistics$calculationNanos();
    }

    /**
     * 写：委托给 delegate（运行时已是 CraftingPlanTiming.Mutable）。
     */
    @Override
    @Unique
    public void dataEnergistics$setCalculationNanos(long calculationNanos) {
        ((CraftingPlanTiming.Mutable) (Object) delegate()).dataEnergistics$setCalculationNanos(calculationNanos);
    }
}
