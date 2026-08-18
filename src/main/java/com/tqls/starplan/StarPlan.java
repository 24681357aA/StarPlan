package com.tqls.starplan;

import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.neoecoaeaddon.all.*;
import com.tqls.starplan.compat.CompatInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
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
    /*
        // 创建一个延迟注册表来存放方块，所有方块都将在 "starplan" 命名空间下注册
        public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
        // 创建一个延迟注册表来存放物品，所有物品都将在 "starplan" 命名空间下注册
        public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
        // 创建一个延迟注册表来存放创造模式标签页，所有标签页都将在 "starplan" 命名空间下注册
        public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

        // 创建一个 ID 为 "starplan:example_block" 的新方块，组合了命名空间和路径
        public static final DeferredBlock<Block> EXAMPLE_BLOCK = BLOCKS.registerSimpleBlock("example_block", BlockBehaviour.Properties.of().mapColor(MapColor.STONE));
        // 创建一个 ID 为 "starplan:example_block" 的新方块物品，组合了命名空间和路径
        public static final DeferredItem<BlockItem> EXAMPLE_BLOCK_ITEM = ITEMS.registerSimpleBlockItem("example_block", EXAMPLE_BLOCK);

        // 创建一个 ID 为 "starplan:example_id" 的新食物物品，营养值为 1，饱和度为 2
        public static final DeferredItem<Item> EXAMPLE_ITEM = ITEMS.registerSimpleItem("example_item", new Item.Properties().food(new FoodProperties.Builder()
                .alwaysEdible().nutrition(1).saturationModifier(2f).build()));

        // 为示例物品创建一个 ID 为 "starplan:example_tab" 的创造模式标签页，放置在战斗标签页之后
        public static final DeferredHolder<CreativeModeTab, CreativeModeTab> EXAMPLE_TAB = CREATIVE_MODE_TABS.register("example_tab", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.examplemod")) // 你的创造模式标签页标题的语言键
                .withTabsBefore(CreativeModeTabs.COMBAT)
                .icon(() -> EXAMPLE_ITEM.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    output.accept(EXAMPLE_ITEM.get()); // 将示例物品添加到标签页中。对于自定义标签页，此方法优于事件方式
                }).build());

        /**
         * 附属模组自己的 NERegistrate 实例，命名空间为 "starplan"。
         * 通过它可以注册方块、方块实体、等级等，并自动获得 NERegistrate 提供的
         * onCommonSetup / onRegisterCapabilities 钩子。
         */
    public static final NERegistrate REGISTRATE = NERegistrate.create(MODID);

    // 模组类的构造函数是模组加载时运行的第一段代码。
    // FML 会识别某些参数类型（如 IEventBus 或 ModContainer）并自动传入。
    public StarPlan(IEventBus modEventBus, ModContainer modContainer) {
        // 注册 commonSetup 方法以进行模组加载
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(CompatInitializer::onLoadComplete);

        addonNECreativeTabs.register();
        addonNEItems.register();
        addonNEBlocks.register();
        addonNEBlockEntities.register();
        addonNEEcoTiers.register();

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

    private void commonSetup(final FMLCommonSetupEvent event) {
        // 一些通用设置代码
        LOGGER.info("HELLO FROM COMMON SETUP");

        if (StarPlanConfig.LOG_DIRT_BLOCK.getAsBoolean()) {
            LOGGER.info("DIRT BLOCK >> {}", BuiltInRegistries.BLOCK.getKey(Blocks.DIRT));
        }

        LOGGER.info("{}{}", StarPlanConfig.MAGIC_NUMBER_INTRODUCTION.get(), StarPlanConfig.MAGIC_NUMBER.getAsInt());

        StarPlanConfig.ITEM_STRINGS.get().forEach((item) -> LOGGER.info("ITEM >> {}", item));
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

        // 在 ServerStartingEvent 中触发 addonNEMultiBlocks 类加载。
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
        // 若在 FMLCommonSetupEvent 或 FMLLoadCompleteEvent 触发 addonNEMultiBlocks.register()，
        // 会通过 import static NEMultiBlocks.* 触发 NEMultiBlocks 类加载，
        // 此时 NEConfig.computationSystemMaxLength 仍为 Java 默认值 0，
        // 导致原版 L4/L6/L9 定义的 expandMax = 0 - 4 = -4（final 字段，永久固化），
        // 而 expandMin = 1，Math.clamp(value, 1, -4) 抛出 IllegalArgumentException("1 > -4")。
        //
        // ServerStartingEvent 在 ModConfigEvent.Loading(SERVER) 之后触发，
        // 此时 NEConfig.computationSystemMaxLength 已被赋值为配置值（默认 15），
        // 原版定义的 expandMax = 15 - 4 = 11，附属定义的 expandMax = MaxLength - 4 = 19。
        LOGGER.info("Starplan: loading addonNEMultiBlocks to register multiblock definitions");
        addonNEMultiBlocks.register();
    }
}