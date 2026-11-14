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
    /** 对抽语义：true=旧玩法双向对抽（默认，主选）；false=strict 单向（抽取面只出不进，X24 原裁决）。 */
    public static final ModConfigSpec.BooleanValue PIPE_BIDIRECTIONAL = BUILDER
            .comment("Pipe extract-face directionality. true = legacy bidirectional (extract faces may push into other extract faces, tug-of-war allowed, v1.0.3 behavior); false = strict one-way (extract faces only output).")
            .define("pipeBidirectional", true);

    /** 每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass）。 */
    public static final ModConfigSpec.IntValue PIPE_PASS_SOURCES = BUILDER
            .comment("Max extraction sources processed per pipe engine pass (round-robin resumes next pass). Legacy no-budget setup: 256.")
            .defineInRange("pipePassSources", 8, 1, 256);

    /**
     * 管道引擎诊断日志（[GL diag] ...）独立开关（P0-2 后续，2026-11-14）。
     * <p>
     * 诊断输出需要 <b>两个开关同时打开</b>：{@code debug} 与 {@code pipeDiagLog}。
     * 默认 true——即"debug 打开了，这个开关也是打开的"时输出诊断日志；
     * debug=false 时无论本项如何都不输出（诊断日志曾占 debug.log 98%，每小时 113MB）。
     */
    public static final ModConfigSpec.BooleanValue PIPE_DIAG_LOG = BUILDER
            .comment("Verbose pipe-engine diagnostic logs ([GL diag] ...). Takes effect only when 'debug' is also true. Default true so enabling 'debug' alone turns diagnostics on.")
            .define("pipeDiagLog", true);

    // 时间预算改造（2026-11-13）：原 pipePassBudget（每 pass 物品数量上限）已移除。
    // 原因：A+C 改造 + 聚合 handler 修复后，单次搬运量由「目标真实空位」决定，
    // 数量预算失去防失真作用，只剩防 TPS 尖峰——改用硬编码 4ms 时间预算
    // （PipeTransferHandler.PASS_TIME_BUDGET_NS），无需玩家调参。
    // 老存档的 pipePassBudget 键会被 NeoForge 报「未知配置项」警告，不影响运行。

    // ---- 调试开关（COMMON 段）：控制自研能量条强制显示 ----
    /** true = 自研能量条恒显示（与 Mekanism 条并存，对比调试）；false = 正常策略（有 Mekanism 时仅显示 Mekanism 条，无 Mekanism 才用自研条）。 */
    public static final ModConfigSpec.BooleanValue DEBUG_FORCE_SELF_BAR = BUILDER
            .comment("Debug mode: true = always show the self-rendered energy bar (side-by-side with Mekanism's bar for comparison); false = normal policy (only Mekanism's bar when Mekanism is installed).")
            .define("debug", false);

    /** P-4：public 化——GLModule 的 ModConfigEvent.Reloading 监听按 spec 判等过滤。 */
    public static final ModConfigSpec SPEC = BUILDER.build();

    private static boolean validateItemName(final Object obj) {
        return obj instanceof String itemName && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(itemName));
    }
}
