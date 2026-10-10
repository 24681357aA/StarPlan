package com.tqls.starplan.generallogistics.client.gui;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.MenuType.MenuSupplier;
import net.minecraft.world.flag.FeatureFlags;

public class MenuTypeBuilder {
    public static <M extends AbstractContainerMenu> MenuType<M> create(MenuSupplier<M> factory) {
        return new MenuType<>(factory, FeatureFlags.VANILLA_SET);
    }
}
