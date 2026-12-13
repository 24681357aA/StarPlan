package com.tqls.starplan.core;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 全项目「调试」相关配置（全局段），独立文件 {@code config/starplan-common.toml}，由 StarPlan 主类注册。
 * <p>
 * 这里只放<b>跨模块的全局开关</b>；任何某个模块专用的配置项请放进该模块自己的 Config 类
 * （如 {@code generallogistics.GLConfig}、{@code ae2ltaddon.AE2LTConfig}），各自独立 toml 文件。
 */
public final class GlobalConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** 独立 SPEC（本类静态初始化即构建）。 */
    public static final ModConfigSpec SPEC;

    /**
     * 全局调试总开关（toml 路径 {@code [debug] debug}）。
     * <p>
     * true = 强制显示自研能量条（与 Mekanism 条并存对比）+ 开放实验性传输模式与管道诊断日志。
     * 语义是 <b>mod 级调试总开关</b>，被 GL 的诊断（{@code pipeDiagLog} 需它同时为 true）与实验传输模式门禁共同依赖，
     * 并非某个模块专用，故留全局段。键路径保持 {@code debug.debug} 以兼容旧 {@code starplan-common.toml}。
     */
    public static final ModConfigSpec.BooleanValue DEBUG;

    static {
        DEBUG = BUILDER
                .translation("starplan.config.debug")
                .comment("Debug mode: true = always show the self-rendered energy bar (side-by-side with Mekanism's bar for comparison); false = normal policy (only Mekanism's bar when Mekanism is installed).")
                .define("debug.debug", false);
        SPEC = BUILDER.build();
    }

    private GlobalConfig() {}
}
