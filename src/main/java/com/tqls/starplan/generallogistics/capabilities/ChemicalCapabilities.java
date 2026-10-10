package com.tqls.starplan.generallogistics.capabilities;

import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.minecraft.resources.ResourceLocation;

public final class ChemicalCapabilities {
    public static final BlockCapability<?, net.minecraft.core.Direction> GAS_HANDLER =
            BlockCapability.createSided(ResourceLocation.fromNamespaceAndPath("general_logistics", "gas_handler"), Object.class);

    public static final EntityCapability<?, Void> GAS_HANDLER_ENTITY =
            EntityCapability.createVoid(ResourceLocation.fromNamespaceAndPath("general_logistics", "gas_handler"), Object.class);

    public static final ItemCapability<?, Void> GAS_HANDLER_ITEM =
            ItemCapability.createVoid(ResourceLocation.fromNamespaceAndPath("general_logistics", "gas_handler"), Object.class);

    private ChemicalCapabilities() {
    }
}
