package com.tqls.starplan.register;

import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.datagen.LangSink;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.providers.RegistrateLangProvider;

import java.util.function.Consumer;

import static com.tqls.starplan.StarPlan.MODID;

/**
 * 语言写入入口 —— NEOECO LANG provider 的唯一桥接点。
 *
 * <p><b>用途</b>：本类持有全项目唯一的 {@code NERegistrate} 实例，并把它包装成
 * {@link #addLang(java.util.function.Consumer)} 一个入口，让<b>不硬依赖 NEOECO 的模块</b>
 * 也能往 {@code assets/starplan/lang/en_us.json} 追加语言条目，而模块源码<b>零</b>
 * {@code cn.dancingsnow.neoecoae} / {@code com.tterrag.registrate} import。</p>
 *
 * <h2>使用范围（按使用者分类，先读这段）</h2>
 * <p><b>本类持有的是全项目唯一、且本来就是 ecoextra 主力注册器的 {@code NERegistrate}。
 * 能不能用 {@link #REGISTRATE} 注册方块/物品/方块实体/创造标签页，取决于模块是否硬依赖 NEOECO：</b></p>
 * <ul>
 *   <li><b>硬依赖 NEOECO 的模块（如 ecoextra）</b>：✅ {@link #REGISTRATE} 就是它的主力注册器，
 *       可正常 {@code .item(...)} / {@code .blockEntityBlockLinked(...)} / {@code .defaultCreativeTab(...)}
 *       注册。ecoextra 的方块、物品、BE、创造标签页全部经由它注册——这是正常且主要的用法，
 *       不受下面任何限制。</li>
 *   <li><b>不硬依赖 NEOECO 的模块（本注释的目标读者：GL、ae2ltaddon 这类附属）</b>：
 *       ❌ <b>禁止</b>触碰 {@link #REGISTRATE} 做任何注册；✅ 只允许调用
 *       {@link #addLang(java.util.function.Consumer)} 写语言。两条原因：
 *       ① {@link #REGISTRATE} 是 NEOECO 类型，未装 NEOECO 时本类根本无法安全初始化；
 *       ② 这类模块的注册应统一走 {@code register} 包里的<b>共享 DeferredRegister</b>
 *       （{@code SPBlocks.BLOCKS} / {@code SPItems.ITEMS} / {@code SPBlockEntities.BLOCK_ENTITY_TYPES}
 *       / {@code SPModMenuTypes.MENUS} / {@code StarPlan.CREATIVE_MODE_TABS}），
 *       绕过它改用 Registrate 会形成第二套注册机制，破坏既有体系。</li>
 * </ul>
 * <p><b>一句话</b>：<i>软依赖模块只借本类「写语言」，别借它「注册」；硬依赖模块（ecoextra）
 * 本来就该用它注册。</i></p>
 *
 * <h2>非硬依赖模块的使用方法（三步）</h2>
 * <ol>
 *   <li>模块内定义一个语言提供者，签名用 {@link LangSink}，方法体只用 {@code sink.add(key, value)}：
 *       <pre>{@code
 *       public static void accept(LangSink sink) {
 *           sink.add("block.starplan.foo", "Foo");
 *       }
 *       }</pre></li>
 *   <li>在模块入口（构造器内）调用，且<b>必须</b>置于 {@code ModList.get().isLoaded("neoecoae")} 守卫内：
 *       <pre>{@code
 *       if (ModList.get().isLoaded("neoecoae")) {
 *           NERegister.addLang(MyLangProvider::accept);
 *       }
 *       }</pre></li>
 *   <li><b>不要</b>自建 {@code DeferredRegister} / {@code LanguageProvider} 去写 en_us.json
 *       —— 会双 writer 静默覆盖（{@code DataGenerator} 判重只看 provider 名、不看输出路径）。</li>
 * </ol>
 *
 * <h2>硬约束（仅针对「不硬依赖 NEOECO 的模块」调用 addLang 时；硬依赖模块如 ecoextra 不受此限）</h2>
 * <ul>
 *   <li><b>必须</b>{@code isLoaded("neoecoae")} 守卫：{@link #REGISTRATE} 字段是 NEOECO 类型，
 *       {@code NERegister} 类一旦初始化就要求 NEOECO 存在；未装时触发即
 *       {@code NoClassDefFoundError}。</li>
 *   <li><b>必须</b>在 StarPlan 构造器内、Registrate 根 provider 构造前调用，否则
 *       {@code addDataGenerator} 抛
 *       {@code IllegalStateException("Cannot add data generator after construction of root generator")}。</li>
 *   <li>软依赖模块侧<b>禁止</b> import {@code NERegistrate} / {@code RegistrateLangProvider} /
 *       {@code ProviderType}，只允许用 {@link LangSink}（硬依赖模块如 ecoextra 则不受此限）。</li>
 * </ul>
 *
 * <p><b>谁会用到本类</b>：本身硬依赖 NEOECO 的模块（如 ecoextra）直接用
 * {@link #REGISTRATE} 的 {@code .lang()} 即可，不必走本出口；本类主要服务
 * <b>想保持 NEOECO 软依赖</b>的附属模块（GL、ae2ltaddon 这一类）。</p>
 */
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
     * 主类这一处，GL 侧只用 {@link LangSink} 抽象出口，为将来 neoecoae 变软依赖铺路。</p>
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
    public static void addLang(Consumer<LangSink> consumer) {
        REGISTRATE.addDataGenerator(
                ProviderType.LANG,
                (RegistrateLangProvider provider) -> consumer.accept(provider::add)
        );
    }
}
