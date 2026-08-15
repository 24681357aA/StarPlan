package com.tqls.starplan.compat;

import com.tqls.starplan.StarPlan;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.InterModEnqueueEvent;
import net.neoforged.fml.event.lifecycle.InterModProcessEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;

/**
 * 兼容性初始化器
 * 负责检测依赖模组是否存在，并执行对应的嫁接逻辑
 */
public class CompatInitializer {

    // 模组 ID 常量
    public static final String THUNDERBOLT_MOD_ID = "thunderbolt";
    public static final String DATA_ENERGISTICS_MOD_ID = "data_energistics";
    public static final String AE2LT_MOD_ID = "ae2lt";

    /**
     * 在模组加载完成后检测兼容性状态
     */
    public static void onLoadComplete(FMLLoadCompleteEvent event) {
        boolean thunderboltLoaded = isModLoaded(THUNDERBOLT_MOD_ID);
        boolean dataEnergisticsLoaded = isModLoaded(DATA_ENERGISTICS_MOD_ID);
        boolean ae2ltLoaded = isModLoaded(AE2LT_MOD_ID);

        StarPlan.LOGGER.info("=== StarPlan 兼容性检测 ===");
        StarPlan.LOGGER.info("Thunderbolt: {}", thunderboltLoaded ? "已安装" : "未安装");
        StarPlan.LOGGER.info("dataEnergistics: {}", dataEnergisticsLoaded ? "已安装" : "未安装");
        StarPlan.LOGGER.info("ae2lt: {}", ae2ltLoaded ? "已安装" : "未安装");

        // 检测是否需要嫁接
        if (thunderboltLoaded && dataEnergisticsLoaded && !ae2ltLoaded) {
            StarPlan.LOGGER.info("检测到 Thunderbolt + dataEnergistics 组合，嫁接 Mixin 已激活");
            StarPlan.LOGGER.info("LoopCraftingPlan → CraftingPlanTiming$Mutable 桥接已建立");
        }

        if (thunderboltLoaded && dataEnergisticsLoaded && ae2ltLoaded) {
            StarPlan.LOGGER.info("三个模组同时存在，ae2lt 的 Canceller 可能已处理兼容");
        }
    }

    /**
     * 安全检测模组是否已加载
     */
    private static boolean isModLoaded(String modId) {
        try {
            return net.neoforged.fml.ModList.get().isLoaded(modId);
        } catch (Exception e) {
            return false;
        }
    }
}