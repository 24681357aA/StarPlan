package com.tqls.starplan;

import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

// An example config class. This is not required, but it's a good idea to have one to keep your config organized.
// Demonstrates how to use Neo's config APIs
public class StarPlanConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue LOG_DIRT_BLOCK = BUILDER
            .comment("Whether to log the dirt block on common setup")
            .define("logDirtBlock", true);

    // 步骤 4.8（X23）：GL_ENABLED 死配置已删除（开放项 5 默认案）——
    // GLModule 构造器无条件注册（GL 常开是既成事实），配置项从未被读取。
    // 注意：Toml 文件里的 generallogistics.enabled 旧键由 NeoForge 静默忽略，无需迁移。

    public static final ModConfigSpec.IntValue MAGIC_NUMBER = BUILDER
            .comment("A magic number")
            .defineInRange("magicNumber", 42, 0, Integer.MAX_VALUE);

    public static final ModConfigSpec.ConfigValue<String> MAGIC_NUMBER_INTRODUCTION = BUILDER
            .comment("What you want the introduction message to be for the magic number")
            .define("magicNumberIntroduction", "The magic number is... ");

    // a list of strings that are treated as resource locations for items
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ITEM_STRINGS = BUILDER
            .comment("A list of items to log on setup.")
            .defineListAllowEmpty("items", List.of("minecraft:iron_ingot"), () -> "", StarPlanConfig::validateItemName);

    // ---- 问题4（P-4 / 决策 B）：GL 管道引擎配置（COMMON 段，config/starplan-common.toml）----
    /** 对抽语义：true=旧玩法双向对抽（默认，主选）；false=strict 单向（抽取面只出不进，X24 原裁决）。 */
    public static final ModConfigSpec.BooleanValue PIPE_BIDIRECTIONAL = BUILDER
            .comment("Pipe extract-face directionality. true = legacy bidirectional (extract faces may push into other extract faces, tug-of-war allowed, v1.0.3 behavior); false = strict one-way (extract faces only output).")
            .define("pipeBidirectional", true);

    /** 每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass）。 */
    public static final ModConfigSpec.IntValue PIPE_PASS_SOURCES = BUILDER
            .comment("Max extraction sources processed per pipe engine pass (round-robin resumes next pass). Legacy no-budget setup: 256.")
            .defineInRange("pipePassSources", 8, 1, 256);

    /** 每 pass 物品预算（件）；流体按 1000mB/件折算、化学同数量级。 */
    public static final ModConfigSpec.IntValue PIPE_PASS_BUDGET = BUILDER
            .comment("Max items moved per pipe engine pass (fluids counted as 1000mB per item, chemicals equivalent). Legacy no-budget setup: 4096.")
            .defineInRange("pipePassBudget", 64, 1, 4096);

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
