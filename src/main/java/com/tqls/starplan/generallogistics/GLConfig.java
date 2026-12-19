package com.tqls.starplan.generallogistics;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * General Logistics（GL）管道引擎配置，独立文件 {@code config/starplan-gl-common.toml}，由 GLModule 注册。
 * <p>
 * 本类自持 {@link ModConfigSpec.Builder}/{@link #SPEC}，静态初始化即完成定义与构建。
 */
public final class GLConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** 独立 SPEC（本类静态初始化即构建）。 */
    public static final ModConfigSpec SPEC;

    /** 对抽语义：true=旧玩法双向对抽（默认）；false=strict 单向（抽取面只出不进）。 */
    public static final ModConfigSpec.BooleanValue PIPE_BIDIRECTIONAL;

    /** 每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass）。 */
    public static final ModConfigSpec.IntValue PIPE_PASS_SOURCES;

    /** 探针量上限（= 单 pass 最大搬运量；不是性能参数，是吞吐上限）。 */
    public static final ModConfigSpec.IntValue PIPE_PROBE_CAP;

    /** pass 间隔（tick），吞吐与间隔成反比。 */
    public static final ModConfigSpec.IntValue PIPE_ACTIVE_INTERVAL;

    /** 角色分表分帧构建的单 tick 处理量上限基准 N。 */
    public static final ModConfigSpec.IntValue PIPE_ROLE_TABLE_BATCH_N;

    /** 管道引擎诊断日志（[GL diag]）独立开关，需全局 debug 同时为 true 才输出。 */
    public static final ModConfigSpec.BooleanValue PIPE_DIAG_LOG;

    static {
        PIPE_BIDIRECTIONAL = BUILDER
                .translation("starplan.config.pipeBidirectional")
                .comment("Pipe extract-face directionality. true = legacy bidirectional (extract faces may push into other extract faces, tug-of-war allowed, v1.0.3 behavior); false = strict one-way (extract faces only output).")
                .define("basic.pipeBidirectional", false);

        PIPE_PASS_SOURCES = BUILDER
                .translation("starplan.config.pipePassSources")
                .comment("Max extraction sources processed per pipe engine pass (round-robin resumes next pass). Legacy no-budget setup: 256.")
                .defineInRange("basic.pipePassSources", 8, 1, 256);

        PIPE_PROBE_CAP = BUILDER
                .translation("starplan.config.pipeProbeCap")
                .comment("Probe amount cap = max items moved per pipe pass. Throughput = min(probeCap, sourceSupply, targetSpace) / activeInterval. 1024=conservative, 4096=recommended, 16384=aggressive.")
                .defineInRange("performance.pipeProbeCap", 67108864, 64, 67108864);

        PIPE_ACTIVE_INTERVAL = BUILDER
                .translation("starplan.config.pipeActiveInterval")
                .comment("Pipe engine pass interval in ticks. Throughput is inversely proportional. 4=conservative (200ms), 2=recommended (100ms), 1=aggressive (50ms).")
                .defineInRange("performance.pipeActiveInterval", 4, 1, 20);

        PIPE_ROLE_TABLE_BATCH_N = BUILDER
                .translation("starplan.config.pipeRoleTableBatchN")
                .comment("Role-table incremental build: max machines processed per tick (base N).",
                        "Actual limit = item N / fluid 1.5N / chemical 1.5N / energy 3N (inverse of slot cost).",
                        "Larger = builds faster but heavier per tick; smaller = smoother but slower.",
                        "WARNING: non-professionals should NOT modify this value.")
                .defineInRange("performance.pipeRoleTableBatchN", 64, 8, 256);

        PIPE_DIAG_LOG = BUILDER
                .translation("starplan.config.pipeDiagLog")
                .comment("Verbose pipe-engine diagnostic logs ([GL diag] ...). Takes effect only when 'debug' is also true. Default true so enabling 'debug' alone turns diagnostics on.")
                .define("performance.pipeDiagLog", true);

        SPEC = BUILDER.build();
    }

    private GLConfig() {}
}
