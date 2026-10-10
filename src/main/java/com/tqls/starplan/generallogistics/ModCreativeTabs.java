package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.ModBlocks;
import com.tqls.starplan.generallogistics.items.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TAB_REGISTER =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StarPlan.MODID);

    public static final net.neoforged.neoforge.registries.DeferredHolder<CreativeModeTab, CreativeModeTab> TAB_GENERAL_LOGISTICS =
            TAB_REGISTER.register("general_logistics", () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(ModBlocks.ITEM_PIPE.get()))
                    .title(Component.translatable("itemGroup.starplan.general_logistics"))
                    .displayItems((parameters, output) -> {
                        output.accept(new ItemStack(ModBlocks.ITEM_PIPE.get()));
                        output.accept(new ItemStack(ModBlocks.FLUID_PIPE.get()));
                        output.accept(new ItemStack(ModBlocks.GAS_PIPE.get()));
                        output.accept(new ItemStack(ModBlocks.ROUTER.get()));
                        output.accept(new ItemStack(ModBlocks.UNIVERSAL_PIPE.get()));
                        output.accept(new ItemStack(ModBlocks.ENERGY_ROUTER.get()));
                        output.accept(new ItemStack(ModBlocks.WIRELESS_CONNECTOR.get()));
                        output.accept(new ItemStack(ModBlocks.WIRELESS_MANAGER.get()));
                        output.accept(new ItemStack(ModItems.WRENCH.get()));
                        output.accept(new ItemStack(ModItems.GHOST_WRENCH.get()));
                        output.accept(new ItemStack(ModItems.FACTORY_WRENCH.get()));
                        output.accept(new ItemStack(ModItems.LOGISTICS_CORE.get()));
                    })
                    .build()
            );

    public static void init(IEventBus modEventBus) {
        TAB_REGISTER.register(modEventBus);
    }
}
