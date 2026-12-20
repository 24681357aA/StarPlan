package com.tqls.starplan.ae2ltaddon;

import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.block.AEBaseEntityBlock;
import appeng.blockentity.AEBaseBlockEntity;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T1SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T2SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T3SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.datagen.LTALangProvider;
import com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import com.tqls.starplan.register.NERegister;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;

import static com.tqls.starplan.StarPlan.CREATIVE_MODE_TABS;

/**
 * ae2ltaddon 模块入口：注册三档特殊过载 ME 控制器（T1/T2/T3）。
 *
 * <p>特殊控制器是网络内的「频道增益源」：自身不额外贡献频道台数，只让网络中
 * 普通过载控制器的频道产出乘以自身倍率。同网络只有最高等级一台生效——具体
 * 倍率加权在 {@code ChannelBoostMixin}（注入 Thunderbolt 最大流建源边）中实现。
 */
public class AE2LTAddon {
    public static final String ModuleID = "ae2ltaddon";
    public static final Logger LOGGER = StarPlan.LOGGER;

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AE2LTA_TAB;

    public AE2LTAddon(IEventBus modEventBus, ModContainer modContainer) {
        ModABlocks.register();
        ModABlockEntities.register();
        // 独立配置文件（仅装了 ae2lt 时本模块才实例化，未装则此文件不生成）
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, AE2LTConfig.SPEC, "starplan-ae2ltaddon-common.toml");
        if (ModList.get().isLoaded("neoecoae")) {
            NERegister.addLang(LTALangProvider::accept);
        }
        StarPlan.addMainTabItems(() -> new ItemStack(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get()),
                AE2LTAddon::acceptItems);
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::commonSetup);

        StarPlan.moduleLoaded(ModuleID);
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        // T1
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                (be, side) -> be.getEnergyStorageCapability(side));
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                (be, ctx) -> (IInWorldGridNodeHost) be);
        // T2
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                (be, side) -> be.getEnergyStorageCapability(side));
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                (be, ctx) -> (IInWorldGridNodeHost) be);
        // T3
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                (be, side) -> be.getEnergyStorageCapability(side));
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                (be, ctx) -> (IInWorldGridNodeHost) be);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get(),
                    T1SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (SEOControllerBlockEntity) be));
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T2.get(),
                    T2SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (SEOControllerBlockEntity) be));
            setupSEOControllerBlock(
                    ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                    ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T3.get(),
                    T3SEOControllerBlockEntity.class,
                    (level, pos, state, be) -> SEOControllerBlockEntity.serverTick(
                            level, pos, state, (SEOControllerBlockEntity) be));
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void setupSEOControllerBlock(
            AEBaseEntityBlock block,
            BlockEntityType beType,
            Class beClass,
            BlockEntityTicker serverTicker) {
        block.setBlockEntity(beClass, beType, null, serverTicker);
        AEBaseBlockEntity.registerBlockEntityItem(beType, block.asItem());
    }

    /** ae2ltaddon 的全部创造物品清单；模块标签页与总览页（MAIN_TAB）共用这一份。 */
    public static void acceptItems(CreativeModeTab.Output output) {
        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get());
        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2.get());
        output.accept(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get());
    }

    static {
        AE2LTA_TAB = CREATIVE_MODE_TABS.register("ae2ltaddon", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.starplan.ae2ltaddon"))
                .icon(() -> new ItemStack(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get()))
                .displayItems((params, output) -> acceptItems(output))
                .build());
    }
}
