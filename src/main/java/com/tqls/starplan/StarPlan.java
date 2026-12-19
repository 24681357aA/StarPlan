package com.tqls.starplan;

import com.mojang.logging.LogUtils;
import com.tqls.starplan.ae2ltaddon.AE2LTAddon;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import com.tqls.starplan.ae2ltoverlimit.AE2LTOverlimit;
import com.tqls.starplan.ae2ltoverlimit.registry.ModItems;
import com.tqls.starplan.ecoextra.ECOExtra;
import com.tqls.starplan.core.datagen.GlobalConfigLangProvider;
import com.tqls.starplan.generallogistics.GLModule;
import com.tqls.starplan.register.NERegister;
import com.tqls.starplan.register.SPBlockEntities;
import com.tqls.starplan.register.SPBlocks;
import com.tqls.starplan.register.SPItems;
import com.tqls.starplan.register.SPModMenuTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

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

    public static final DeferredHolder <CreativeModeTab, CreativeModeTab> MAIN_TAB;

    // FML 会识别某些参数类型（如 IEventBus 或 ModContainer）并自动传入。
    public StarPlan(IEventBus modEventBus, ModContainer modContainer) {
        MOD_BUS = modEventBus;

        // 主体级（全局配置 / 配置屏总标题）英文翻译：走 LangSink 出口，同 GL/ae2ltaddon 的写法。
        if (ModList.get().isLoaded("neoecoae")) {
            NERegister.addLang(GlobalConfigLangProvider::accept);
        }

        if (ModList.get().isLoaded("neoecoae")) {
            new ECOExtra(modEventBus, modContainer);
        }
        if (ModList.get().isLoaded("ae2lt")) {
            new AE2LTAddon(modEventBus, modContainer);
            new AE2LTOverlimit(modEventBus, modContainer);
        }
        new GLModule(modEventBus, modContainer);

        // ★ 统一注册入口：所有 DeferredRegister 在此各绑定事件总线一次，模块 registry 静态初始化也集中触发。
        // 必须在构造器内（早于 RegisterEvent）且在全部 new Xxx 模块之后执行。
        CREATIVE_MODE_TABS.register(modEventBus);
        SPBlocks.BLOCKS.register(modEventBus);
        SPItems.ITEMS.register(modEventBus);
        SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
        SPModMenuTypes.MENUS.register(modEventBus);

        modEventBus.addListener(this::commonSetup);

        // 将册表注延迟注册到模组事件总线，以便注册标签页
        NeoForge.EVENT_BUS.register(this);
        // 将物品注册到创造模式标签页
        modEventBus.addListener(this::addCreative);
        // 注册模组的 ModConfigSpec，以便 FML 为我们创建并加载配置文件
        modContainer.registerConfig(ModConfig.Type.COMMON, com.tqls.starplan.core.GlobalConfig.SPEC, "starplan-common.toml");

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

    static {
        MAIN_TAB = CREATIVE_MODE_TABS.register("starplan", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.starplan"))
                .icon(() -> new ItemStack(ModItems.OVERLIMIT_CRYSTAL.get()))
                .displayItems((params, output) -> {
                    if (ModList.get().isLoaded("ae2lt")){
                        output.accept(ModItems.OVERLIMIT_CRYSTAL.get());

                        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get());
                        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2.get());
                        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get());
                    }
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.ITEM_PIPE_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.FLUID_PIPE_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.GAS_PIPE_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.UNIVERSAL_PIPE_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.ROUTER_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.ENERGY_ROUTER_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.WIRELESS_CONNECTOR_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.WIRELESS_MANAGER_ITEM.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.WRENCH.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.GHOST_WRENCH.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.FACTORY_WRENCH.get());
                    output.accept(com.tqls.starplan.generallogistics.registry.ModItems.LOGISTICS_CORE.get());
                        })
                        .build());
    }
}
