package com.tqls.starplan.ecoextra.all;

import cn.dancingsnow.neoecoae.all.NEEcoTiers;
import cn.dancingsnow.neoecoae.api.IECOTier;
import com.tqls.starplan.ecoextra.api.ECOETier;
import com.tterrag.registrate.util.entry.RegistryEntry;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;

public class NEEECOTiers extends NEEcoTiers {
    public static final RegistryEntry<IECOTier, ECOETier> L13;
    public static final RegistryEntry<IECOTier, ECOETier> L18;
    public static final RegistryEntry<IECOTier, ECOETier> L24;
    public static final RegistryEntry<IECOTier, ECOETier> L31;

    public NEEECOTiers() {
    }

    public static void register() {
    }

    static {
        L13 = REGISTRATE.ecoTier("l13", () -> ECOETier.L13).register();
        L18 = REGISTRATE.ecoTier("l18", () -> ECOETier.L18).register();
        L24 = REGISTRATE.ecoTier("l24", () -> ECOETier.L24).register();
        L31 = REGISTRATE.ecoTier("l31", () -> ECOETier.L31).register();
    }
}
