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
 * <p>约定：实现本接口的 handler，{@code insertItem}/{@code extractItem} 的
 * {@code slot} 参数无实际意义，<b>调用方只应调用一次</b>（推荐 slot=0）。</p>
 */
public interface AggregatedItemHandler {
}
