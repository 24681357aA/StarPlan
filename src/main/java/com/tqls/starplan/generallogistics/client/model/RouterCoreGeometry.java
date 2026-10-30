package com.tqls.starplan.generallogistics.client.model;

/**
 * @deprecated 已废弃（2026-10-25）：原 {@code IUnbakedGeometry} 委托实现随
 * {@link RouterCoreLoader} 一并废弃（自引用递归导致 StackOverflowError → mod broken state，
 * 见 trae/GL_卡住不加载_问题分析_2026-10-25.md §4.1）。三个 {@code *_core.json} 已还原为
 * 纯 vanilla 模型，无需自定义几何。全仓无引用，可安全删除。
 */
@Deprecated(forRemoval = true)
public final class RouterCoreGeometry {
    private RouterCoreGeometry() {
    }
}