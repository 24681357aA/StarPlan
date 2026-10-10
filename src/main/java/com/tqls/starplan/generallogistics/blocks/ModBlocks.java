package com.tqls.starplan.generallogistics.blocks;

import com.tqls.starplan.StarPlan;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCK_REGISTER =
            DeferredRegister.createBlocks(StarPlan.MODID);

    public static final DeferredBlock<ItemPipeBlock> ITEM_PIPE =
            BLOCK_REGISTER.register("item_pipe", ItemPipeBlock::new);
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE =
            BLOCK_REGISTER.register("fluid_pipe", FluidPipeBlock::new);
    public static final DeferredBlock<GasPipeBlock> GAS_PIPE =
            BLOCK_REGISTER.register("gas_pipe", GasPipeBlock::new);
    public static final DeferredBlock<RouterBlock> ROUTER =
            BLOCK_REGISTER.register("router", RouterBlock::new);
    public static final DeferredBlock<UniversalPipeBlock> UNIVERSAL_PIPE =
            BLOCK_REGISTER.register("universal_pipe", UniversalPipeBlock::new);
    public static final DeferredBlock<RouterEnergyBlock> ENERGY_ROUTER =
            BLOCK_REGISTER.register("energy_router", RouterEnergyBlock::new);
    public static final DeferredBlock<WirelessConnectorBlock> WIRELESS_CONNECTOR =
            BLOCK_REGISTER.register("wireless_connector", WirelessConnectorBlock::new);
    public static final DeferredBlock<WirelessManagerBlock> WIRELESS_MANAGER =
            BLOCK_REGISTER.register("wireless_manager", WirelessManagerBlock::new);
}
