package com.tqls.starplan.generallogistics.registry;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.FluidPipeBlock;
import com.tqls.starplan.generallogistics.blocks.GasPipeBlock;
import com.tqls.starplan.generallogistics.blocks.ItemPipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBlock;
import com.tqls.starplan.generallogistics.blocks.RouterEnergyBlock;
import com.tqls.starplan.generallogistics.blocks.UniversalPipeBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** GL 方块注册（starplan 命名空间）。方块/物品/方块实体须同 ns、同 path（与 ModItems/ModBlockEntities 的约定）。 */
public final class ModBlocks {
    private ModBlocks() {
    }

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(StarPlan.MODID);

    public static final DeferredBlock<ItemPipeBlock> ITEM_PIPE = BLOCKS.register("item_pipe", ItemPipeBlock::new);
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE = BLOCKS.register("fluid_pipe", FluidPipeBlock::new);
    public static final DeferredBlock<GasPipeBlock> GAS_PIPE = BLOCKS.register("gas_pipe", GasPipeBlock::new);
    public static final DeferredBlock<UniversalPipeBlock> UNIVERSAL_PIPE = BLOCKS.register("universal_pipe", UniversalPipeBlock::new);
    public static final DeferredBlock<RouterBlock> ROUTER = BLOCKS.register("router", RouterBlock::new);
    public static final DeferredBlock<RouterEnergyBlock> ENERGY_ROUTER = BLOCKS.register("energy_router", RouterEnergyBlock::new);
    public static final DeferredBlock<WirelessConnectorBlock> WIRELESS_CONNECTOR = BLOCKS.register("wireless_connector", WirelessConnectorBlock::new);
    public static final DeferredBlock<WirelessManagerBlock> WIRELESS_MANAGER = BLOCKS.register("wireless_manager", WirelessManagerBlock::new);

    /** 仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线统一由 ModuleRegistry 负责。 */
    public static void init() {
    }
}
