package com.tqls.starplan.generallogistics.utils;

import net.neoforged.fml.ModList;

public class MekanismUtils {
    private static Boolean isLoaded;

    public static boolean isMekanismInstalled() {
        if (isLoaded == null) isLoaded = ModList.get().isLoaded("mekanism");
        return isLoaded;
    }
}
