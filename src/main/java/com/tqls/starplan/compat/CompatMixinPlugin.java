package com.tqls.starplan.compat;

import com.tqls.starplan.StarPlan;
import net.neoforged.fml.ModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class CompatMixinPlugin implements IMixinConfigPlugin {

    private static final String THUNDERBOLT = "thunderbolt";
    private static final String DATA_ENERGISTICS = "data_energistics";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        // 仅当 Thunderbolt + dataEnergistics 同时存在时，才应用嫁接 Mixin
        if (mixinClassName.endsWith("ThunderboltGraftMixin")) {
            boolean ok = ModList.get().isLoaded(THUNDERBOLT)
                    && ModList.get().isLoaded(DATA_ENERGISTICS);
            if (!ok) {
                StarPlan.LOGGER.info("跳过 ThunderboltGraftMixin：依赖模组未同时存在");
            }
            return ok;
        }
        return true;
    }

    // 其余接口方法保留默认空实现
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}