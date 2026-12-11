package com.tqls.starplan;

import com.tqls.starplan.ecoextra.client.ECOEClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = StarPlan.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = StarPlan.MODID, value = Dist.CLIENT)
public class StarPlanClient {
    public StarPlanClient(ModContainer container) {
        // 允许 NeoForge 为此模组的配置创建一个配置界面。
        // 配置界面可通过以下方式访问：进入模组界面 > 点击你的模组 > 点击配置。
        // 不要忘记在 en_us.json 文件中为你的配置选项添加翻译。
        if (ModList.get().isLoaded("neoecoae")) {
            ECOEClient.register(container);
        }
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // 一些客户端设置代码
        if (ModList.get().isLoaded("neoecoae")) {
            ECOEClient.onClientSetup();
        }
    }
}