package com.tqls.starplan.ae2ltaddon;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * AE2LT Addon（特殊过载 ME 控制器）配置，独立文件 {@code config/starplan-ae2ltaddon-common.toml}，由 AE2LTAddon 注册。
 * <p>
 * 仅在装了 {@code ae2lt} 时注册（未装则整个文件不生成）。本类自持 Builder/SPEC，静态初始化即完成定义与构建。
 */
public final class AE2LTConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** 独立 SPEC（本类静态初始化即构建）。 */
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T1;
    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T2;
    public static final ModConfigSpec.DoubleValue SEO_CHANNEL_MULT_T3;
    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T1;
    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T2;
    public static final ModConfigSpec.DoubleValue SEO_AE_MULT_T3;

    static {
        SEO_CHANNEL_MULT_T1 = BUILDER
                .translation("starplan.config.seo.channel_mult_t1")
                .comment("Special Overloaded Controller T1: channel multiplier applied to regular overloaded controllers in the network.")
                .defineInRange("ae2ltaddon.channelMultiplierT1", 2.0, 1.0, 1024.0);
        SEO_CHANNEL_MULT_T2 = BUILDER
                .translation("starplan.config.seo.channel_mult_t2")
                .comment("Special Overloaded Controller T2: channel multiplier applied to regular overloaded controllers in the network.")
                .defineInRange("ae2ltaddon.channelMultiplierT2", 4.0, 1.0, 1024.0);
        SEO_CHANNEL_MULT_T3 = BUILDER
                .translation("starplan.config.seo.channel_mult_t3")
                .comment("Special Overloaded Controller T3: channel multiplier applied to regular overloaded controllers in the network.")
                .defineInRange("ae2ltaddon.channelMultiplierT3", 8.0, 1.0, 1024.0);
        SEO_AE_MULT_T1 = BUILDER
                .translation("starplan.config.seo.ae_mult_t1")
                .comment("Special Overloaded Controller T1: passive AE charge rate multiplier (charge speed, not capacity).")
                .defineInRange("ae2ltaddon.aeMultiplierT1", 2.0, 1.0, 1024.0);
        SEO_AE_MULT_T2 = BUILDER
                .translation("starplan.config.seo.ae_mult_t2")
                .comment("Special Overloaded Controller T2: passive AE charge rate multiplier (charge speed, not capacity).")
                .defineInRange("ae2ltaddon.aeMultiplierT2", 4.0, 1.0, 1024.0);
        SEO_AE_MULT_T3 = BUILDER
                .translation("starplan.config.seo.ae_mult_t3")
                .comment("Special Overloaded Controller T3: passive AE charge rate multiplier (charge speed, not capacity). Default 7x, intentionally below the 8x channel multiplier.")
                .defineInRange("ae2ltaddon.aeMultiplierT3", 7.0, 1.0, 1024.0);
        SPEC = BUILDER.build();
    }

    private AE2LTConfig() {}
}
