package com.tqls.starplan.generallogistics.capabilities;

import com.tqls.starplan.generallogistics.blocks.tileentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.ModTileEntities;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class ModCapabilities {
    private ModCapabilities() {}

    public static final BlockCapability<IChemicalHandler, Direction> GAS_HANDLER =
        BlockCapability.createSided(
            ResourceLocation.fromNamespaceAndPath("general_logistics", "gas_handler"),
            IChemicalHandler.class
        );

    public static void registerGasHandlers(RegisterCapabilitiesEvent event) {
        if (!ModTileEntities.GAS_PIPE.isBound() || !ModTileEntities.ROUTER.isBound()) {
            return;
        }
        event.registerBlockEntity(
            GAS_HANDLER,
            ModTileEntities.GAS_PIPE.get(),
            (te, side) -> ((GasPipeTileEntity) te).getChemicalHandler()
        );
        event.registerBlockEntity(
            GAS_HANDLER,
            ModTileEntities.ROUTER.get(),
            (te, side) -> ((RouterTileEntity) te).getChemicalHandler()
        );
    }
}
