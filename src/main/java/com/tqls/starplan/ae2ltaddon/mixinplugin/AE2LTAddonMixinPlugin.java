package com.tqls.starplan.ae2ltaddon.mixinplugin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * ae2ltaddon 的 Mixin 配置插件：实现「mixin 层软依赖」。
 *
 * <p>背景：ae2ltaddon 的两个 Mixin 以 {@code @Mixin(value = Xxx.class)} 形式硬引用
 * AE2LT / Thunderbolt 的类（类字面量）。即使 mixin config 为 {@code required:false}，
 * 当 AE2LT 缺失时，mixin 类在加载/验证阶段解析 .class 字面量仍会抛
 * {@code NoClassDefFoundError}——{@code required:false} 只降级「注入失败」，不豁免类字面量解析。
 *
 * <p>本插件在 {@link #shouldApplyMixin} 里探测目标前置是否存在，未装时**不应用**本包内所有
 * mixin，从而彻底不触发对 AE2LT/Thunderbolt 类的解析，实现真正的软依赖。
 *
 * <p>探测方式：用 {@code Class.forName(name, false, loader)} 判类是否存在于 classpath。
 * 这比 {@code ModList.get().isLoaded(...)} 更可靠——Mixin 插件的 onLoad/shouldApplyMixin
 * 发生在 FML mod 发现/加载之前，此时 ModList 可能尚未构建，而 classpath 上的类已可探测。
 * 探测 ae2lt 主类即可（thunderbolt 是 ae2lt 的必需前置，随 ae2lt 必带）。
 */
public class AE2LTAddonMixinPlugin implements IMixinConfigPlugin {

    private static final String AE2LT_PROBE_CLASS =
            "com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity";

    /** 前置是否可用；onLoad 时计算一次。 */
    private boolean ae2ltPresent;

    @Override
    public void onLoad(String mixinPackage) {
        this.ae2ltPresent = isClassPresent(AE2LT_PROBE_CLASS);
        // 便于 dev 排查：有 ae2lt 时正常 apply；无 ae2lt 时整包跳过。
        org.slf4j.LoggerFactory.getLogger("starplan-ae2ltaddon-mixin")
                .info("[ae2ltaddon] mixin gate: ae2lt present = {}, mixins will {}be applied",
                        ae2ltPresent, ae2ltPresent ? "" : "NOT ");
    }

    private static boolean isClassPresent(String className) {
        try {
            Class<?> probe = Class.forName(className, false, AE2LTAddonMixinPlugin.class.getClassLoader());
            return probe != null;
        } catch (Throwable notPresent) {
            return false;
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // 未装 ae2lt（连带无 thunderbolt）时，本包全部 mixin 不应用，避免解析 .class 字面量。
        return ae2ltPresent;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {
    }
}
