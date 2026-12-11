package com.tqls.starplan.generallogistics.datagen;

/**
 * GL 英文翻译写入出口（路线 1：语言出口抽象化）。
 *
 * <p><b>存在理由</b>：GL 的英文条目必须与 ecoextra 的 {@code .lang()} 条目合写进
 * 同一份 {@code assets/starplan/lang/en_us.json}。{@code DataGenerator} 判重只看
 * provider 名、不看输出路径，因此同一路径被两个 provider 写时不会报错，只会
 * <b>后写静默覆盖先写</b>——GL 的 136 条会被吞掉。所以 GL 不能自建
 * {@code LanguageProvider}，只能往「已有的那一个」追加。</p>
 *
 * <p><b>为什么用接口而不是直接用 Registrate</b>：Registrate 的 LANG provider 由
 * {@code ecoextra} 侧持有（{@code StarPlan.REGISTRATE} 实为 neoecoae 的
 * {@code NERegistrate}）。若 GL 直接引用 {@code RegistrateLangProvider}，GL 源码就
 * 绑死了 registrate + neoecoae 的类。本接口把这层依赖收敛成「一个只有 add 方法的
 * 出口」，GL 侧不再出现任何 {@code com.tterrag.registrate} import；具体由谁实现
 * （Registrate 适配器 / 原生 LanguageProvider 适配器）由 {@link com.tqls.starplan.StarPlan}
 * 决定，为将来 neoecoae 变软依赖铺路。</p>
 *
 * <p><b>单一 writer 保证</b>：{@code StarPlan.addGLLang} 每次调用都从「当前唯一
 * 活跃的 Registrate 实例」现取 provider，因此永远只有一个 sink、一份输出，不会
 * 出现双 writer。</p>
 */
@FunctionalInterface
public interface GLLangSink {

    /**
     * 追加一条翻译。语义与 {@code LanguageProvider.add(String, String)} 一致：
     * 同一 key 重复 add 会由底层 provider 抛 {@code IllegalStateException}
     * （重复键属于代码错误，应当暴露而非静默覆盖）。
     *
     * @param key   翻译键，如 {@code gui.general_logistics.title}
     * @param value 英文文本
     */
    void add(String key, String value);
}
