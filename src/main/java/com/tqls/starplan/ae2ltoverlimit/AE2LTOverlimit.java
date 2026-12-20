package com.tqls.starplan.ae2ltoverlimit;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2ltoverlimit.datagen.OverlimitLangProvider;
import com.tqls.starplan.register.NERegister;
import com.tqls.starplan.ae2ltaddon.registry.ModABlocks;
import com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks;
import com.tqls.starplan.ae2ltoverlimit.registry.ModItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.registries.DeferredHolder;

import static com.tqls.starplan.StarPlan.CREATIVE_MODE_TABS;

public class AE2LTOverlimit {
    public static final String ModuleID = "ae2ltoverlimit";

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> AE2LTOL_TAB =
            CREATIVE_MODE_TABS.register("ae2ltoverlimit", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.starplan.ae2ltoverlimit"))
                    .icon(() -> new ItemStack(ModItems.OVERLIMIT_CRYSTAL.get()))
                    .displayItems((params, output) -> acceptItems(output))
                    .build());

    /** ae2ltoverlimit 的全部创造物品清单；模块标签页与总览页（MAIN_TAB）共用这一份。 */
    public static void acceptItems(CreativeModeTab.Output output) {
        output.accept(ModItems.OVERLIMIT_CRYSTAL.get());
        output.accept(ModItems.OVERLIMIT_CRYSTAL_DUST.get());
        output.accept(ModBlocks.FLAWLESS_BUDDING_OVERLIMIT_CRYSTAL.get());
        output.accept(ModBlocks.FLAWED_BUDDING_OVERLIMIT_CRYSTAL.get());
        output.accept(ModBlocks.CRACKED_BUDDING_OVERLIMIT_CRYSTAL.get());
        output.accept(ModBlocks.DAMAGED_BUDDING_OVERLIMIT_CRYSTAL.get());
        output.accept(ModBlocks.SMALL_OVERLIMIT_CRYSTAL_BUD.get());
        output.accept(ModBlocks.MEDIUM_OVERLIMIT_CRYSTAL_BUD.get());
        output.accept(ModBlocks.LARGE_OVERLIMIT_CRYSTAL_BUD.get());
        output.accept(ModBlocks.OVERLIMIT_CRYSTAL_CLUSTER.get());
        output.accept(ModBlocks.OVERLIMIT_CRYSTAL_BLOCK.get());
    }

    public AE2LTOverlimit(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.register();
        ModBlocks.register();
        // 英文翻译：经 LangSink 出口写入 datagen 的 en_us.json（照 GL / ae2ltaddon 的写法）。
        // NERegister.addLang 走 Registrate 的 LANG writer，需 neoecoae 存在。
        if (ModList.get().isLoaded("neoecoae")) {
            NERegister.addLang(OverlimitLangProvider::accept);
        }
        StarPlan.addMainTabItems(() -> new ItemStack(ModItems.OVERLIMIT_CRYSTAL.get()),
                AE2LTOverlimit::acceptItems);

        StarPlan.moduleLoaded(ModuleID);
    }

    public static ResourceLocation id(String path) {
        return StarPlan.id(path);
    }
}
