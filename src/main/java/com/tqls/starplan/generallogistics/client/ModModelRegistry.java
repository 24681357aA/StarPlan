package com.tqls.starplan.generallogistics.client;

/**
 * 已废弃（2026-10-25）：原用于注册 {@code starplan:router_core} 自定义几何加载器。
 *
 * <p>阶段 3 的 X22 改造让 {@code RouterCoreLoader.read} 委托 {@code BlockModel} 反序列化，与
 * {@code *_core.json} 顶层的 {@code "loader":"starplan:router_core"} 自引用构成无限递归 →
 * {@code StackOverflowError} → mod broken state → 卡启动（见 trae/GL_卡住不加载_问题分析_2026-10-25.md）。
 * 修复为：三个 {@code *_core.json} 还原为纯 vanilla 模型（去掉 loader/type/connections 遗留字段），
 * 几何加载器注册全部移除。本类保留空壳仅作占位，误用即无注册。
 */
public final class ModModelRegistry {
    private ModModelRegistry() {
    }
}