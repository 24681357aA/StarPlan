package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.generallogistics.menu.PipeMenu;
import com.tqls.starplan.generallogistics.menu.RouterMenu;
import com.tqls.starplan.generallogistics.menu.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;
import com.tqls.starplan.generallogistics.menu.WirelessConnectorMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;

import static com.tqls.starplan.register.SPModMenuTypes.MENUS;

/** GL 菜单类型注册（复用各 Menu 类的 TYPE，注册进 Registries.MENU）。 */
public final class ModMenuTypes {
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_PIPE = MENUS.register("pipe", () -> PipeMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_ROUTER = MENUS.register("router", () -> RouterMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_UNIVERSAL_PIPE = MENUS.register("universal_pipe", () -> UniversalPipeMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CONNECTOR = MENUS.register("wireless_connector", () -> WirelessConnectorMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CHANNEL = MENUS.register("wireless_channel", () -> WirelessChannelMenu.TYPE);

    /** 仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线统一由 ModuleRegistry 负责。 */
    public static void init() {
    }
}
