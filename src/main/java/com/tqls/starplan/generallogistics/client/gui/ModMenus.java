package com.tqls.starplan.generallogistics.client.gui;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, "general_logistics");

    public static final DeferredHolder<MenuType<?>, MenuType<?>> PIPE =
            MENUS.register("pipe", () -> IMenuTypeExtension.create(PipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<?>> ROUTER =
            MENUS.register("router", () -> IMenuTypeExtension.create(RouterMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<?>> UNIVERSAL_PIPE =
            MENUS.register("universal_pipe", () -> IMenuTypeExtension.create(UniversalPipeMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<?>> WIRELESS_CONNECTOR =
            MENUS.register("wireless_connector", () -> IMenuTypeExtension.create(WirelessConnectorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<?>> WIRELESS_CHANNEL =
            MENUS.register("wireless_channel", () -> IMenuTypeExtension.create(WirelessChannelMenu::new));

    public static void init(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
