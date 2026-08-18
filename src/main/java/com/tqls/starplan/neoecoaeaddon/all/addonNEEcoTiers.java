package com.tqls.starplan.neoecoaeaddon.all;

import cn.dancingsnow.neoecoae.all.NEEcoTiers;
import cn.dancingsnow.neoecoae.api.IECOTier;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.neoecoaeaddon.api.addonECOTier;
import com.tterrag.registrate.util.entry.RegistryEntry;

public class addonNEEcoTiers extends NEEcoTiers {
    public static final RegistryEntry<IECOTier, addonECOTier> L13;
    public static final RegistryEntry<IECOTier, addonECOTier> L18;
    public static final RegistryEntry<IECOTier, addonECOTier> L24;
    public static final RegistryEntry<IECOTier, addonECOTier> L31;

    public addonNEEcoTiers() {
    }

    public static void register() {
    }

    static {
        L13 = StarPlan.REGISTRATE.ecoTier("l13", () -> addonECOTier.L13).register();
        L18 = StarPlan.REGISTRATE.ecoTier("l18", () -> addonECOTier.L18).register();
        L24 = StarPlan.REGISTRATE.ecoTier("l24", () -> addonECOTier.L24).register();
        L31 = StarPlan.REGISTRATE.ecoTier("l31", () -> addonECOTier.L31).register();
    }
}
