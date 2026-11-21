package com.tqls.starplan.generallogistics.api;

/**
 * 聚合型物品 handler 标记接口。
 *
 * <p>背景（2026-11-13 诊断实证）：{@code RouterItemHandler} 这类「聚合 handler」的
 * {@code getSlots()} 返回的是「下游机器数量」（如 69 台），但它的
 * {@code insertItem(slot, stack, simulate)} <b>忽略 slot 参数</b>——每次调用都会对
 * <b>全部下游机器</b>做一次完整的容量探测与分配。</p>
 *
 * <p>如果调用方按 IItemHandler 惯例「遍历 slot 逐个插入」（如
 * {@code PipeTransferHandler.insertInto}），就会对同一个聚合目标重复执行 N 次：</p>
 * <pre>
 * 第 1 次：remaining=832 in=1024 totalCap=192   ← 塞 192
 * 第 2 次：remaining=640 in=832  totalCap=192   ← 又塞 192（SIMULATE 不改状态！）
 * ...
 * 第 6 次：remaining=0   in=64   totalCap=192
 * </pre>
 * <p>结果：探测函数误判「目标能收 1024」（实际只能收 192），导致
 * {@code extracted=640 / inserted=123 / returned=517}——81% 白搬，且每次
 * 重复调用都要探测全部下游机器（69×69 次 handler 调用），是 CPU 打满的直接原因。</p>
 *
 * <p>读方法语义（A-2）：本接口的<b>读方法同样偏离</b> IItemHandler 标准契约，调用方须知——</p>
 * <ul>
 *   <li>{@code getSlots()} 返回<b>下游机器数量</b>，不是物品槽数；</li>
 *   <li>{@code getStackInSlot(slot)} 返回第 {@code slot} 台机器的<b>首个非空槽</b>只读视图
 *       （超界返回空堆栈）；</li>
 *   <li>{@code getSlotLimit(slot)} 返回第 {@code slot} 台机器全部下游槽的<b>容量 Σ</b>
 *       （饱和钳制；超界返回 0）。因此 {@code Σ getSlotLimit(0..getSlots()-1)} = 全网理论容量，
 *       标准容量估算惯例成立。注意其成本为跨 mod O(下游槽数)，勿高频循环调用。</li>
 * </ul>
 *
 * <p>对照：只读展示类聚合视图（如 {@code RouterFluidHandler.getTankCapacity}，P2-3）不承载写路径，
 * 可选「返回 0 + 注释声明」的轻路线，无需真实容量；本接口承载真实写路径且第三方对物品容量的
 * 消费远多于流体，故 {@code getSlotLimit} 取真实容量路线。</p>
 *
 * <p>约定：实现本接口的 handler，{@code insertItem}/{@code extractItem} 的
 * {@code slot} 参数无实际意义，<b>调用方只应调用一次</b>（推荐 slot=0）。</p>
 */
public interface AggregatedItemHandler {
}
