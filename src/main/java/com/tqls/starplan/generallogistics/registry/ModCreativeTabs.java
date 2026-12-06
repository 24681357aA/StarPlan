package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.StarPlan;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * GL 创造模式标签页（1 页，含 8 方块物品 + 3 扳手 + logistics_core）。
 * 字段初始化器 lambda 里自引用其它类的字段必须用限定名（{@code ModItems.XXX}）。
 */
public final class ModCreativeTabs {
    private ModCreativeTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> CREATIVE =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StarPlan.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GL_CREATIVE_TAB =
            CREATIVE.register("general_logistics", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.starplan.general_logistics"))
                    .icon(() -> new ItemStack(ModItems.WRENCH.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.ITEM_PIPE_ITEM.get());
                        output.accept(ModItems.FLUID_PIPE_ITEM.get());
                        output.accept(ModItems.GAS_PIPE_ITEM.get());
                        output.accept(ModItems.UNIVERSAL_PIPE_ITEM.get());
                        output.accept(ModItems.ROUTER_ITEM.get());
                        output.accept(ModItems.ENERGY_ROUTER_ITEM.get());
                        output.accept(ModItems.WIRELESS_CONNECTOR_ITEM.get());
                        output.accept(ModItems.WIRELESS_MANAGER_ITEM.get());
                        output.accept(ModItems.WRENCH.get());
                        output.accept(ModItems.GHOST_WRENCH.get());
                        output.accept(ModItems.FACTORY_WRENCH.get());
                        output.accept(ModItems.LOGISTICS_CORE.get());
                    })
                    .build());

    /** 仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线统一由 ModuleRegistry 负责。 */
    public static void init() {
    }
}
