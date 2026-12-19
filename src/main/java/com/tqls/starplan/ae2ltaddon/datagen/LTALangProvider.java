package com.tqls.starplan.ae2ltaddon.datagen;

import com.tqls.starplan.datagen.LangSink;

public class LTALangProvider {
    public static void accept(LangSink provider) {
        provider.add("block.starplan.special_overloaded_controller_t1", "Special Overloaded ME Controller - T1");
        provider.add("block.starplan.special_overloaded_controller_t2", "Special Overloaded ME Controller - T2");
        provider.add("block.starplan.special_overloaded_controller_t3", "Special Overloaded ME Controller - T3");
        provider.add("itemGroup.starplan.ae2ltaddon", "Special Overloaded Controllers");
        // ---- ConfigurationScreen 的 ae2ltaddon 配置文件名键 / 段标题（归本模块）----
        provider.add("starplan.configuration.section.starplan.ae2ltaddon.common.toml", "StarPlan AE2LT Addon Settings");
        provider.add("starplan.configuration.section.starplan.ae2ltaddon.common.toml.title", "StarPlan AE2LT Addon Settings");
        provider.add("starplan.configuration.ae2ltaddon", "AE2LT Addon");
        // ---- 配置项（ConfigurationScreen 显示名 + tooltip）----
        provider.add("starplan.config.seo.channel_mult_t1", "SEO Controller T1: Channel Multiplier");
        provider.add("starplan.config.seo.channel_mult_t1.tooltip", "Channel multiplier applied to regular overloaded controllers in the network.");
        provider.add("starplan.config.seo.channel_mult_t2", "SEO Controller T2: Channel Multiplier");
        provider.add("starplan.config.seo.channel_mult_t2.tooltip", "Channel multiplier applied to regular overloaded controllers in the network.");
        provider.add("starplan.config.seo.channel_mult_t3", "SEO Controller T3: Channel Multiplier");
        provider.add("starplan.config.seo.channel_mult_t3.tooltip", "Channel multiplier applied to regular overloaded controllers in the network.");
        provider.add("starplan.config.seo.ae_mult_t1", "SEO Controller T1: AE Charge Multiplier");
        provider.add("starplan.config.seo.ae_mult_t1.tooltip", "Passive AE charge rate multiplier (charge speed, not capacity).");
        provider.add("starplan.config.seo.ae_mult_t2", "SEO Controller T2: AE Charge Multiplier");
        provider.add("starplan.config.seo.ae_mult_t2.tooltip", "Passive AE charge rate multiplier (charge speed, not capacity).");
        provider.add("starplan.config.seo.ae_mult_t3", "SEO Controller T3: AE Charge Multiplier");
        provider.add("starplan.config.seo.ae_mult_t3.tooltip", "Passive AE charge rate multiplier (charge speed, not capacity).");
    }
}
