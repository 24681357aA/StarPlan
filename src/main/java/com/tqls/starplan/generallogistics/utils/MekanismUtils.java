package com.tqls.starplan.generallogistics.utils;

import net.neoforged.fml.ModList;

/**
 * Mekanism 存在性检查。气体/化学通道在 S3 才真正搬运；本工具让能力注册与
 * {@link GasUtils} 在"无 Mekanism"环境下安全退化（不崩、自动禁用气类）。
 */
public class MekanismUtils {
    private static Boolean isLoaded;

    private MekanismUtils() {
    }

    public static boolean isMekanismInstalled() {
        if (isLoaded == null) {
            isLoaded = ModList.get().isLoaded("mekanism");
        }
        return isLoaded;
    }
}
