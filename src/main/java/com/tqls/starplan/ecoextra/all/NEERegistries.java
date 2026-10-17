package com.tqls.starplan.ecoextra.all;

import cn.dancingsnow.neoecoae.api.IECOTier;
import com.tqls.starplan.ecoextra.ECOExtra;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.RegistryBuilder;

public class NEERegistries {
    public static final Registry<IECOTier> ECO_TIER;

    static {
        ECO_TIER = new RegistryBuilder<>(Keys.ECO_TIER).sync(true).maxId(256).create();
    }

    public static class Keys {
        public static final ResourceKey<Registry<IECOTier>> ECO_TIER;

        static {
            ECO_TIER = ResourceKey.createRegistryKey(ECOExtra.id("eco_tier"));
        }
    }
}
