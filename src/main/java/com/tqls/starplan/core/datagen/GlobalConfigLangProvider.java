package com.tqls.starplan.core.datagen;

import com.tqls.starplan.datagen.LangSink;

/**
 * 主体级（全局配置 / 配置界面总标题）英文翻译，经 {@link LangSink} 出口写入 datagen 的 en_us.json。
 * <p>
 * 归属：{@code starplan-common.toml} 的配置文件名键、mod 配置屏总标题、全局 {@code [debug]} 段标题。
 * 模块专属的配置界面键不放这里（GL → GLLangProvider，ae2ltaddon → LTALangProvider）。
 */
public final class GlobalConfigLangProvider {
    private GlobalConfigLangProvider() {}

    public static void accept(LangSink provider) {
        provider.add("starplan.configuration.title", "StarPlan Configuration");
        provider.add("starplan.configuration.section.starplan.common.toml", "StarPlan Global Settings");
        provider.add("starplan.configuration.section.starplan.common.toml.title", "StarPlan Global Settings");
        provider.add("starplan.configuration.debug", "Debug");
    }
}
