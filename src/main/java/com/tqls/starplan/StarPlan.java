package com.tqls.starplan;

import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.neoecoaeaddon.ANeoEcoAE;
import com.tqls.starplan.neoecoaeaddon.all.*;
import com.tqls.starplan.compat.CompatInitializer;
import net.minecraft.resources.ResourceLocation;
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
    public static final NERegistrate REGISTRATE = NERegistrate.create(MODID);

    // 模组类的构造函数是模组加载时运行的第一段代码。
    // FML 会识别某些参数类型（如 IEventBus 或 ModContainer）并自动传入。
    public StarPlan(IEventBus modEventBus, ModContainer modContainer) {
        MOD_BUS = modEventBus;

        ANeoEcoAE.register();
        ANeoEcoAE.register_IM();
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(CompatInitializer::onLoadComplete);
        modEventBus.addListener(ANeoEcoAE::initUpgrades);
        /*
        // 将延迟注册表注册到模组事件总线，以便注册方块
        BLOCKS.register(modEventBus);
        // 将延迟注册表注册到模组事件总线，以便注册物品
        ITEMS.register(modEventBus);
        // 将册表注延迟注册到模组事件总线，以便注册标签页
        CREATIVE_MODE_TABS.register(modEventBus);
         */

        // 为我们感兴趣的服务器和其他游戏事件注册自身。
        // 注意：仅当我们希望*本*类（ExampleMod）直接响应事件时才需要这样做。
        // 如果此类中没有 @SubscribeEvent 注解的函数（如下面的 onServerStarting()），则不要添加此行。
        NeoForge.EVENT_BUS.register(this);

        // 将物品注册到创造模式标签页
        modEventBus.addListener(this::addCreative);

        // 注册模组的 ModConfigSpec，以便 FML 为我们创建并加载配置文件
        modContainer.registerConfig(ModConfig.Type.COMMON, StarPlanConfig.SPEC);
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
        // 服务器启动时执行一些操作
        LOGGER.info("HELLO from server starting");

        // 在 ServerStartingEvent 中触发 ANEMultiBlocks 类加载。
        //
        // 必须使用 ServerStartingEvent 而非 FMLCommonSetupEvent 或 FMLLoadCompleteEvent：
        //
        // NeoECOAE 将配置注册为 ModConfig.Type.SERVER（NeoECOAE.java:78），
        // SERVER 类型配置仅在服务器启动时加载，远在 FMLLoadCompleteEvent 之后。
        //
        // NeoForge 加载顺序：
        //   @Mod 构造函数 → FMLCommonSetupEvent → FMLLoadCompleteEvent
        //   → 玩家进入世界 → 服务器启动 → ModConfigEvent.Loading(SERVER) → ServerStartingEvent
        //
        // 若在 FMLCommonSetupEvent 或 FMLLoadCompleteEvent 触发 ANEMultiBlocks.register()，
        // 会通过 import static NEMultiBlocks.* 触发 NEMultiBlocks 类加载，
        // 此时 NEConfig.computationSystemMaxLength 仍为 Java 默认值 0，
        // 导致原版 L4/L6/L9 定义的 expandMax = 0 - 4 = -4（final 字段，永久固化），
        // 而 expandMin = 1，Math.clamp(value, 1, -4) 抛出 IllegalArgumentException("1 > -4")。
        //
        // ServerStartingEvent 在 ModConfigEvent.Loading(SERVER) 之后触发，
        // 此时 NEConfig.computationSystemMaxLength 已被赋值为配置值（默认 15），
        // 原版定义的 expandMax = 15 - 4 = 11，附属定义的 expandMax = MaxLength - 4 = 19。
        LOGGER.info("Starplan: loading ANEMultiBlocks to register multiblock definitions");
        ANEMultiBlocks.register();
    }
}