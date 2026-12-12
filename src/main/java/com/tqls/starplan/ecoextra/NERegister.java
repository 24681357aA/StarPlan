package com.tqls.starplan.ecoextra;

import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.generallogistics.datagen.GLLangSink;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.providers.RegistrateLangProvider;

import java.util.function.Consumer;

import static com.tqls.starplan.StarPlan.MODID;

public class NERegister {
    public static final NERegistrate REGISTRATE = NERegistrate.create(MODID);

    /**
     * 把 GL 的语言条目桥接进「当前唯一活跃的 Registrate LANG provider」。
     *
     * <p><b>为什么需要这层桥接（路线 1，2026-12-10）</b>：{@code en_us.json} 只有一份，
     * 由 Registrate 的 LANG provider 持有（ecoextra 的 {@code .lang()} 条目绑在注册链上，
     * 无法单独导出）。GL 若自建 {@code LanguageProvider} 会写同一路径，
     * {@code DataGenerator} 判重只看 provider 名不看路径 → 两个 provider 都能注册成功、
     * 后写静默覆盖先写，GL 的 136 条会被吞掉。所以 GL 只能往已有的那一个追加。</p>
     *
     * <p><b>为什么不直接让 GL 调 Registrate</b>：那会让 GL 源码 import
     * {@code com.tterrag.registrate} 与 {@code neoecoae} 的类型。本方法把依赖收敛到
     * 主类这一处，GL 侧只用 {@link GLLangSink} 抽象出口，为将来 neoecoae 变软依赖铺路。</p>
     *
     * <p><b>时序约束</b>：{@code addDataGenerator} 必须在 Registrate 根 provider 构造前调用，
     * 否则 {@code AbstractRegistrate.addDataGenerator} 会抛
     * {@code IllegalStateException("Cannot add data generator after construction of root generator")}。
     * 本方法由 {@code GLDataGen.init} 在 StarPlan 构造器内调用，满足该约束。</p>
     *
     * <p><b>泛型注意</b>：{@code addDataGenerator} 的形参是
     * {@code NonNullConsumer<? extends T>}，通配符下 lambda 无法推断参数类型，
     * 因此此处显式标注 {@code RegistrateLangProvider}。</p>
     *
     * @param consumer 接收语言写入出口的回调，通常为 {@code GLLangProvider::accept}
     */
    public static void addGLLang(Consumer<GLLangSink> consumer) {
        REGISTRATE.addDataGenerator(
                ProviderType.LANG,
                (RegistrateLangProvider provider) -> consumer.accept(provider::add)
        );
    }

    public static void addLTALang(Consumer<GLLangSink> consumer) {
        REGISTRATE.addDataGenerator(
                ProviderType.LANG,
                (RegistrateLangProvider provider) -> consumer.accept(provider::add)
        );
    }
}
