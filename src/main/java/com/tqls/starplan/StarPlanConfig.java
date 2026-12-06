package com.tqls.starplan;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

// An example config class. This is not required, but it's a good idea to have one to keep your config organized.
// Demonstrates how to use Neo's config APIs
public class StarPlanConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // 步骤 4.8（X23）：GL_ENABLED 死配置已删除（开放项 5 默认案）——
    // GLModule 构造器无条件注册（GL 常开是既成事实），配置项从未被读取。
    // 注意：Toml 文件里的 generallogistics.enabled 旧键由 NeoForge 静默忽略，无需迁移。

    // ---- 问题4（P-4 / 决策 B）：GL 管道引擎配置（COMMON 段，config/starplan-common.toml）----
    // 2026-11-23：`.translation(...)` 指定游戏内配置界面（ConfigurationScreen）的显示名；
    // 中文/英文说明由 lang 的 `<translationKey>.tooltip` 提供（NeoForge 优先取 tooltip 键，
    // 缺失时回退到 comment 原文——所以 comment 保留英文作为兜底）。
    // ============================================================
    // 段 1「基础」：玩法相关
    // ============================================================
    static {
        BUILDER.push("basic");
    }

    /** 对抽语义：true=旧玩法双向对抽（默认，主选）；false=strict 单向（抽取面只出不进，X24 原裁决）。 */
    public static final ModConfigSpec.BooleanValue PIPE_BIDIRECTIONAL = BUILDER
            .translation("starplan.config.pipeBidirectional")
            .comment("Pipe extract-face directionality. true = legacy bidirectional (extract faces may push into other extract faces, tug-of-war allowed, v1.0.3 behavior); false = strict one-way (extract faces only output).")
            .define("pipeBidirectional", true);

    /** 每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass）。 */
    public static final ModConfigSpec.IntValue PIPE_PASS_SOURCES = BUILDER
            .translation("starplan.config.pipePassSources")
            .comment("Max extraction sources processed per pipe engine pass (round-robin resumes next pass). Legacy no-budget setup: 256.")
            .defineInRange("pipePassSources", 8, 1, 256);

    // ============================================================
    // 段 2「性能调参」：探针量 / 引擎间隔 / 角色分表批量
    // ============================================================
    static {
        BUILDER.pop();
        BUILDER.push("performance");
    }

    // 时间预算改造（2026-11-13）：原 pipePassBudget（每 pass 物品数量上限）已移除。
    // 原因：A+C 改造 + 聚合 handler 修复后，单次搬运量由「目标真实空位」决定，
    // 数量预算失去防失真作用，只剩防 TPS 尖峰——改用硬编码 4ms 时间预算
    // （PipeTransferHandler.PASS_TIME_BUDGET_NS），无需玩家调参。
    // 老存档的 pipePassBudget 键会被 NeoForge 报「未知配置项」警告，不影响运行。

    // ---- 吞吐调参（2026-11-15，借鉴 Pipez 的升级系统）----
    /**
     * 探针量上限（决定单 pass 最大搬运量）。
     * <p>
     * 吞吐 = min(探针量, 源供给, 目标空位) ÷ pass 间隔。探针量是「探测的发现能力」，
     * 也是单 pass 的搬运上限——<b>它不是性能参数，是吞吐上限</b>。
     * <p>
     * 参考值（256 台终极粉碎工厂，9 输入槽 × 64 = 576/台容量）：
     * <ul>
     *   <li>1024（默认）：每台 4 个/pass，配合间隔 4t = 256/t</li>
     *   <li>4096：每台 16 个，配合间隔 2t = 2048/t</li>
     *   <li>16384：每台 64 个（刚好单槽满），配合间隔 1t = 16384/t</li>
     * </ul>
     * 注意：探针量放大后单 pass 搬运量同步放大，{@code PASS_TIME_BUDGET_NS}（4ms）
     * 可能成为截断瓶颈——必要时同步放宽。
     */
    public static final ModConfigSpec.IntValue PIPE_PROBE_CAP = BUILDER
            .translation("starplan.config.pipeProbeCap")
            .comment("Probe amount cap = max items moved per pipe pass. Throughput = min(probeCap, sourceSupply, targetSpace) / activeInterval. 1024=conservative, 4096=recommended, 16384=aggressive.")
            .defineInRange("pipeProbeCap", 1024, 64, 67108864);

    /**
     * pass 间隔（tick）。吞吐与间隔成反比。
     * <p>
     * 4（默认）= 每 200ms 一轮（保守，MSPT 低）；2 = 每 100ms（推荐）；
     * 1 = 每 50ms（激进，MSPT 约翻倍）。
     * <p>
     * 注意：间隔缩短会让单 pass 成本按比例摊到每 tick——单 pass 3.42ms 时，
     * 间隔 1t 的每 tick 开销 = 3.42ms（TPS 仍满，但遇其他 mod 峰值时余量变小）。
     */
    public static final ModConfigSpec.IntValue PIPE_ACTIVE_INTERVAL = BUILDER
            .translation("starplan.config.pipeActiveInterval")
            .comment("Pipe engine pass interval in ticks. Throughput is inversely proportional. 4=conservative (200ms), 2=recommended (100ms), 1=aggressive (50ms).")
            .defineInRange("pipeActiveInterval", 4, 1, 20);

    /**
     * P3-2：角色分表分帧构建的单 tick 处理量上限基准 N。
     * <p>
     * 实际上限按资源系数分配（槽数成本反比）：物品 N / 流体 1.5N / 化学 1.5N / 能量 3N。
     * N 是「上限」而非固定批量——不足则提前结束，建完即停。
     * <p>
     * 调大 = 建表更快但单 tick 更重；调小 = 更平滑但建表更慢。
     * 构建期间旧表继续服务，不影响正确性。
     */
    public static final ModConfigSpec.IntValue PIPE_ROLE_TABLE_BATCH_N = BUILDER
            .translation("starplan.config.pipeRoleTableBatchN")
            .comment("Role-table incremental build: max machines processed per tick (base N).",
                    "Actual limit = item N / fluid 1.5N / chemical 1.5N / energy 3N (inverse of slot cost).",
                    "Larger = builds faster but heavier per tick; smaller = smoother but slower.",
                    "WARNING: non-professionals should NOT modify this value.")
            .defineInRange("pipeRoleTableBatchN", 64, 8, 256);

    // ============================================================
    // 段 3「调试」：调试模式 + 管道诊断日志
    // ============================================================
    static {
        BUILDER.pop();
        BUILDER.push("debug");
    }

    /**
     * 管道引擎诊断日志（[GL diag] ...）独立开关（P0-2 后续，2026-11-14）。
     * <p>
     * 诊断输出需要 <b>两个开关同时打开</b>：{@code debug} 与 {@code pipeDiagLog}。
     * 默认 true——即"debug 打开了，这个开关也是打开的"时输出诊断日志；
     * debug=false 时无论本项如何都不输出（诊断日志曾占 debug.log 98%，每小时 113MB）。
     */
    public static final ModConfigSpec.BooleanValue PIPE_DIAG_LOG = BUILDER
            .translation("starplan.config.pipeDiagLog")
            .comment("Verbose pipe-engine diagnostic logs ([GL diag] ...). Takes effect only when 'debug' is also true. Default true so enabling 'debug' alone turns diagnostics on.")
            .define("pipeDiagLog", true);

    // ---- 调试开关（COMMON 段）：控制自研能量条强制显示 ----
    /** true = 自研能量条恒显示（与 Mekanism 条并存，对比调试）；false = 正常策略（有 Mekanism 时仅显示 Mekanism 条，无 Mekanism 才用自研条）。 */
    public static final ModConfigSpec.BooleanValue DEBUG_FORCE_SELF_BAR = BUILDER
            .translation("starplan.config.debug")
            .comment("Debug mode: true = always show the self-rendered energy bar (side-by-side with Mekanism's bar for comparison); false = normal policy (only Mekanism's bar when Mekanism is installed).")
            .define("debug", false);

    static {
        BUILDER.pop();
    }

    // ============================================================
    // ae2ltaddon: 特殊过载 ME 控制器（T1/T2/T3）倍率
    // ============================================================
    static {
        BUILDER.push("ae2ltaddon");
    }

    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T1 = BUILDER
            .translation("starplan.config.seo.channel_mult_t1")
            .comment("Special Overloaded Controller T1: channel multiplier applied to regular overloaded controllers in the network.")
            .defineInRange("channelMultiplierT1", 2.0, 1.0, 1024.0);

    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T2 = BUILDER
            .translation("starplan.config.seo.channel_mult_t2")
            .comment("Special Overloaded Controller T2: channel multiplier applied to regular overloaded controllers in the network.")
            .defineInRange("channelMultiplierT2", 4.0, 1.0, 1024.0);

    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T3 = BUILDER
            .translation("starplan.config.seo.channel_mult_t3")
            .comment("Special Overloaded Controller T3: channel multiplier applied to regular overloaded controllers in the network.")
            .defineInRange("channelMultiplierT3", 8.0, 1.0, 1024.0);

    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T1 = BUILDER
            .translation("starplan.config.seo.ae_mult_t1")
            .comment("Special Overloaded Controller T1: passive AE charge rate multiplier (charge speed, not capacity).")
            .defineInRange("aeMultiplierT1", 2.0, 1.0, 1024.0);

    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T2 = BUILDER
            .translation("starplan.config.seo.ae_mult_t2")
            .comment("Special Overloaded Controller T2: passive AE charge rate multiplier (charge speed, not capacity).")
            .defineInRange("aeMultiplierT2", 4.0, 1.0, 1024.0);

    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T3 = BUILDER
            .translation("starplan.config.seo.ae_mult_t3")
            .comment("Special Overloaded Controller T3: passive AE charge rate multiplier (charge speed, not capacity). Default 7x, intentionally below the 8x channel multiplier.")
            .defineInRange("aeMultiplierT3", 7.0, 1.0, 1024.0);

    static {
        BUILDER.pop();
    }

    /** P-4：public 化——GLModule 的 ModConfigEvent.Reloading 监听按 spec 判等过滤。 */
    public static final ModConfigSpec SPEC = BUILDER.build();

    private static boolean validateItemName(final Object obj) {
        return obj instanceof String itemName && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(itemName));
    }
}
