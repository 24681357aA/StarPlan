package com.tqls.starplan.neoecoaeaddon.all;

import cn.dancingsnow.neoecoae.api.IECOTier;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.neoecoaeaddon.api.AECOTier;
import com.tterrag.registrate.util.entry.RegistryEntry;

public class ANEEcoTiers extends cn.dancingsnow.neoecoae.all.NEEcoTiers {
    public static final RegistryEntry<IECOTier, AECOTier> L13;
    public static final RegistryEntry<IECOTier, AECOTier> L18;
    public static final RegistryEntry<IECOTier, AECOTier> L24;
    public static final RegistryEntry<IECOTier, AECOTier> L31;

    public ANEEcoTiers() {
    }

    public static void register() {
    }

    static {
        L13 = StarPlan.REGISTRATE.ecoTier("l13", () -> AECOTier.L13).register();
        L18 = StarPlan.REGISTRATE.ecoTier("l18", () -> AECOTier.L18).register();
        L24 = StarPlan.REGISTRATE.ecoTier("l24", () -> AECOTier.L24).register();
        L31 = StarPlan.REGISTRATE.ecoTier("l31", () -> AECOTier.L31).register();
    }
}
