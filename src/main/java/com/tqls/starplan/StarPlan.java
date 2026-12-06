package com.tqls.starplan;

import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.ae2lt_excessive.AE2LTEx;
import com.tqls.starplan.ae2ltaddon.AE2LTAddon;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.ecoextra.all.*;
import com.tqls.starplan.compat.CompatInitializer;
import com.tqls.starplan.generallogistics.GLModule;
import com.tqls.starplan.generallogistics.datagen.GLDataGen;
import com.tqls.starplan.register.SPBlockEntities;
import com.tqls.starplan.register.SPBlocks;
import com.tqls.starplan.register.SPItems;
import com.tqls.starplan.register.SPModMenuTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;

@Mod(StarPlan.MODID)
public class StarPlan {
    public static final String MODID = "starplan";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static IEventBus MOD_BUS = null;
    /**
     * 附属模组自己的 NERegistrate 实例，命名空间为 "starplan"。
     * 通过它可以注册方块、方块实体、等级等，并自动获得 NERegistrate 提供的
     * onCommonSetup / onRegisterCapabilities 钩子。
     */
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final NERegistrate REGISTRATE = NERegistrate.create(MODID);

    // FML 会识别某些参数类型（如 IEventBus 或 ModContainer）并自动传入。
    public StarPlan(IEventBus modEventBus, ModContainer modContainer) {
        MOD_BUS = modEventBus;

        new ECOExtra(modEventBus, modContainer);
        // ae2lt 为软依赖：未安装 ae2lt 时不得实例化该模块，否则其方块继承
        // ae2lt 的 OverloadedControllerBlock 会触发 NoClassDefFoundError 导致整体启动崩溃。
        if (ModList.get().isLoaded("ae2lt")) {
            new AE2LTAddon(modEventBus, modContainer);
        }
        //new AE2LTEx(modEventBus, modContainer);

        // General Logistics 模块（步骤 4.8：GL_ENABLED 死配置已删，注册无条件是既成事实）
        new GLModule(modEventBus, modContainer);

        // 阶段 2 步骤 2.1：GL 数据生成挂点（GatherDataEvent → loot/recipe/tags 4 provider）。
        // 挂 mod 总线；仅 ./gradlew runData 时触发，正常游戏启动零开销。
        GLDataGen.init(modEventBus);

        // ★ 统一注册入口：所有 DeferredRegister 在此各绑定事件总线一次，模块 registry 静态初始化也集中触发。
        // 必须在构造器内（早于 RegisterEvent）且在全部 new Xxx 模块之后执行。
        CREATIVE_MODE_TABS.register(modEventBus);
        SPBlocks.BLOCKS.register(modEventBus);
        SPItems.ITEMS.register(modEventBus);
        SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        SPModMenuTypes.MENUS.register(modEventBus);

        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(CompatInitializer::onLoadComplete);
        // 将册表注延迟注册到模组事件总线，以便注册标签页
        NeoForge.EVENT_BUS.register(this);
        // 将物品注册到创造模式标签页
        modEventBus.addListener(this::addCreative);
        // 注册模组的 ModConfigSpec，以便 FML 为我们创建并加载配置文件
        modContainer.registerConfig(ModConfig.Type.COMMON, StarPlanConfig.SPEC);

        outInfo();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        // 一些通用设置代码
    }

    // 将示例方块物品添加到建筑方块标签页
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        /*
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(EXAMPLE_BLOCK_ITEM);
        }
         */
    }

    // 你可以使用 SubscribeEvent 让事件总线发现要调用的方法
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("HELLO from server starting");
    }

    public static void moduleLoaded(String moduleID) {
        LOGGER.info("{}已加载成功", moduleID);
    }

    private void outInfo() {
        LOGGER.info("║---------------------------StarPlan---------------------------║");
        LOGGER.info("║                        StarPlan已加载                         ║");
        LOGGER.info("║--------------------------------------------------------------║");
        LOGGER.info("║1. 兼容补丁于模组v1.0.2后移除, 暂无其他办法                         ║");
        LOGGER.info("║2. 内置MOD: NeoECO AE Addon已加载                               ║");
        LOGGER.info("║--------------------------------------------------------------║");
    }
}
