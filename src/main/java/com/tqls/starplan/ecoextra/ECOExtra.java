package com.tqls.starplan.ecoextra;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import appeng.core.localization.GuiText;
import cn.dancingsnow.neoecoae.all.NEBlocks;
import cn.dancingsnow.neoecoae.items.ECOStorageCellItem;
import cn.dancingsnow.neoecoae.registration.NERegistrate;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.all.*;
import com.tqls.starplan.ecoextra.api.integration.IntegrationManager;
import com.tqls.starplan.ecoextra.data.NEEDataGen;
import com.tqls.starplan.register.NERegister;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.NewRegistryEvent;

import java.util.Comparator;
import java.util.List;

public class ECOExtra {
    public static final String ModuleID = "ecoextra";
    private static final IntegrationManager integrationManager = new IntegrationManager();
    public static final IEventBus MOD_BUS = StarPlan.MOD_BUS;
    public static final NERegistrate REGISTRATE = NERegister.REGISTRATE;

    public ECOExtra(IEventBus modEventBus, ModContainer modContainer) {
        NEECreativeTabs.register();
        NEEItems.register();
        NEEBlocks.register();
        NEEBlockEntities.register();
        NEEDataGen.configureDataGen();
        NEEECOTiers.register();
        StartupNotificationManager.addModMessage("[Neo ECO AE Extra] Loading Integrations");
        integrationManager.compileContent();
        integrationManager.loadAllIntegrations();
        StartupNotificationManager.addModMessage("[Neo ECO AE Extra] Integrations Load Complete");
        modEventBus.addListener(this::initUpgrades);
        modEventBus.addListener(this::newRegistrate);
        NeoForge.EVENT_BUS.addListener(NEETooltips::register);
        // 总览页（MAIN_TAB）贡献：按注册表枚举本模块注册的全部物品
        StarPlan.addMainTabItems(() -> NEEBlocks.STORAGE_SYSTEM_L31.asStack(), ECOExtra::acceptItems);
        StarPlan.moduleLoaded(ModuleID);
    }

    /**
     * ecoextra 的创造物品清单：按注册表枚举本模块 Registrate 实例注册的全部物品。
     *
     * <p>为什么不写静态清单：ecoextra 的物品分散在 6 个类（{@code NEEItems} 与 5 个
     * integration 各自的 {@code NEE*Items}），且 integration 只在对应前置存在时才加载，
     * 手写清单必须逐处同步、易漏。{@link NERegistrate#getAll(net.minecraft.core.Registry)}
     * 只返回「本实例（命名空间 starplan）注册的条目」，不会混入前置模组的物品。
     *
     * <p>两条排序/过滤规则：
     * <ul>
     *   <li>按注册名排序——{@code getAll} 底层是 HashMap 表，顺序不稳定，直接输出会让
     *       创造页每次刷新物品位置乱跳。</li>
     *   <li>跳过 {@link NEEItems#HIDDEN_FROM_TAB}——bulk 系列用 {@code removeTab(AECO)}
     *       主动移出了 AECO 页，总览页跟随，避免「AECO 页没有、总览页却有」的不一致。</li>
     * </ul>
     *
     * <p><b>时序</b>：本方法只在创造菜单构建时被调用（{@code displayItems} 的 lambda），
     * 此时全部注册已完成，{@code getAll} 返回完整集合。
     */
    public static void acceptItems(CreativeModeTab.Output output) {
        List<RegistryEntry<Item, Item>> items = REGISTRATE.getAll(Registries.ITEM).stream()
                .filter(e -> !NEEItems.HIDDEN_FROM_TAB.contains(e.getId()))
                .sorted(Comparator.comparing(e -> e.getId().toString()))
                .toList();
        if (!contributedLogged && !items.isEmpty()) {
            contributedLogged = true;
            StarPlan.LOGGER.info("ecoextra: contributed {} items to MAIN_TAB ({} hidden by removeTab)",
                    items.size(), NEEItems.HIDDEN_FROM_TAB.size());
        }
        for (RegistryEntry<Item, Item> entry : items) {
            output.accept(entry.get());
        }
    }

    private static boolean contributedLogged = false;

    public static ResourceLocation id(String path) {
        return StarPlan.id(path);
    }

    private void initUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            String storageCellGroup = GuiText.StorageCells.getTranslationKey();
            Upgrades.add(AEItems.SPEED_CARD, NEBlocks.INTEGRATED_WORKING_STATION.get(), 4);
            List<ItemEntry<ECOStorageCellItem>> cells = List.of(
                    NEEItems.ECO_ITEM_CELL_1G,
                    NEEItems.ECO_ITEM_CELL_4G,
                    NEEItems.ECO_ITEM_CELL_16G,
                    NEEItems.ECO_ITEM_CELL_64G,
                    NEEItems.ECO_BULK_ITEM_CELL_1G,
                    NEEItems.ECO_BULK_ITEM_CELL_4G,
                    NEEItems.ECO_BULK_ITEM_CELL_16G,
                    NEEItems.ECO_BULK_ITEM_CELL_64G,
                    NEEItems.ECO_FLUID_CELL_1G,
                    NEEItems.ECO_FLUID_CELL_4G,
                    NEEItems.ECO_FLUID_CELL_16G,
                    NEEItems.ECO_FLUID_CELL_64G
            );
            for (ItemEntry<ECOStorageCellItem> cell : cells) {
                Upgrades.add(AEItems.FUZZY_CARD.get(), cell, 1, storageCellGroup);
                Upgrades.add(AEItems.INVERTER_CARD, cell, 1, storageCellGroup);
                Upgrades.add(AEItems.VOID_CARD, cell, 1, storageCellGroup);
            }
        });
    }

    private void newRegistrate(NewRegistryEvent event) {
        event.register(NEERegistries.ECO_TIER);
    }
}
