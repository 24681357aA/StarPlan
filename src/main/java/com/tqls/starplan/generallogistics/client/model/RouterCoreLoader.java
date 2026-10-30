package com.tqls.starplan.generallogistics.client.model;

/**
 * @deprecated 已废弃（2026-10-25）：本类曾把整份 JSON 反序列化为 {@link net.minecraft.client.renderer.block.model.BlockModel}
 * 委托烘焙（阶段 3 的 X22 改造）。由于 {@code *_core.json} 顶层保留
 * {@code "loader":"starplan:router_core"}，而 NeoForge 的 {@code ExtendedBlockModelDeserializer}
 * 会读顶层 {@code "loader"} 并路由回本加载器自身，形成
 * {@code read → context.deserialize(BlockModel) → deserializeGeometry → read} 的无限递归，
 * 模型加载阶段即 {@code StackOverflowError} → mod 被标记 broken → 卡启动屏
 * （run/logs/debug.log:5770-5829，分析见 trae/GL_卡住不加载_问题分析_2026-10-25.md §4.1）。
 *
 * <p>修复：三个 {@code *_core.json} 已还原为纯 vanilla 模型（去掉 loader/type/connections），
 * 几何注册已从 {@code ClientSetup} 移除。本类保留仅为编译兼容（javadoc 记录根因），
 * 全仓无任何注册点/调用点，后续可安全删除。</p>
 *
 * @deprecated 无引用，可删除。勿再注册为几何加载器。
 */
@Deprecated(forRemoval = true)
public final class RouterCoreLoader {
    private RouterCoreLoader() {
    }
}