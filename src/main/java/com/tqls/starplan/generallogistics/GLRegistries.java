package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.FluidPipeBlock;
import com.tqls.starplan.generallogistics.blocks.GasPipeBlock;
import com.tqls.starplan.generallogistics.blocks.ItemPipeBlock;
import com.tqls.starplan.generallogistics.blocks.RouterBlock;
import com.tqls.starplan.generallogistics.blocks.RouterEnergyBlock;
import com.tqls.starplan.generallogistics.blocks.UniversalPipeBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessManagerBlock;
import com.tqls.starplan.generallogistics.blocks.tileentity.FluidPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.ItemPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterEnergyTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.UniversalPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.client.gui.PipeMenu;
import com.tqls.starplan.generallogistics.client.gui.RouterMenu;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.client.gui.WirelessChannelMenu;
import com.tqls.starplan.generallogistics.client.gui.WirelessConnectorMenu;
import com.tqls.starplan.generallogistics.items.FactoryWrenchItem;
import com.tqls.starplan.generallogistics.items.GhostWrenchItem;
import com.tqls.starplan.generallogistics.items.LogisticsCoreItem;
import com.tqls.starplan.generallogistics.items.WrenchItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * General Logistics 注册器汇总（全部使用 {@code starplan} 命名空间，Q4）。
 *
 * <p>P0 骨架阶段只建注册器容器（5 个空 {@link DeferredRegister}）；方块 / 物品 / 方块实体 /
 * 菜单 / 创造标签页的具体 {@code register(...)} 行，分别在 S1-S8 / P5 各步补充。</p>
 *
 * <p>约定：方块 / 物品 / 方块实体三组必须同 ns、同 path（如 {@code starplan:item_pipe}
 * 的方块 + 物品 + 实体），否则 BlockItem 关联与 loot table 会错位。</p>
 */
public final class GLRegistries {
    private GLRegistries() {
    }

    /** 方块（S1-S8 各步补 {@code register} 行）。 */
    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(StarPlan.MODID);

    /** 物品（BlockItem 跟随方块；扳手类为独立 Item，P5 补）。 */
    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(StarPlan.MODID);

    /** 方块实体（Builder.of(工厂, 关联方块...).build(null)）。 */
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, StarPlan.MODID);

    /** 菜单（P5）。 */
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, StarPlan.MODID);

    /** 创造模式标签页（P0 建壳，P5 填内容）。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StarPlan.MODID);

    // ---- S1 物品管道 ----
    public static final DeferredBlock<ItemPipeBlock> ITEM_PIPE = BLOCKS.register("item_pipe", ItemPipeBlock::new);
    public static final DeferredItem<BlockItem> ITEM_PIPE_ITEM = ITEMS.register("item_pipe", () -> new BlockItem(ITEM_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPipeTileEntity>> ITEM_PIPE_BE =
            BLOCK_ENTITIES.register("item_pipe", () -> BlockEntityType.Builder.of(ItemPipeTileEntity::new, ITEM_PIPE.get()).build(null));

    // ---- S2 流体管道 ----
    public static final DeferredBlock<FluidPipeBlock> FLUID_PIPE = BLOCKS.register("fluid_pipe", FluidPipeBlock::new);
    public static final DeferredItem<BlockItem> FLUID_PIPE_ITEM = ITEMS.register("fluid_pipe", () -> new BlockItem(FLUID_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPipeTileEntity>> FLUID_PIPE_BE =
            BLOCK_ENTITIES.register("fluid_pipe", () -> BlockEntityType.Builder.of(FluidPipeTileEntity::new, FLUID_PIPE.get()).build(null));

    // ---- S3 气体管道（Mekanism）----
    public static final DeferredBlock<GasPipeBlock> GAS_PIPE = BLOCKS.register("gas_pipe", GasPipeBlock::new);
    public static final DeferredItem<BlockItem> GAS_PIPE_ITEM = ITEMS.register("gas_pipe", () -> new BlockItem(GAS_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasPipeTileEntity>> GAS_PIPE_BE =
            BLOCK_ENTITIES.register("gas_pipe", () -> BlockEntityType.Builder.of(GasPipeTileEntity::new, GAS_PIPE.get()).build(null));

    // ---- S4 通用管道 ----
    public static final DeferredBlock<UniversalPipeBlock> UNIVERSAL_PIPE = BLOCKS.register("universal_pipe", UniversalPipeBlock::new);
    public static final DeferredItem<BlockItem> UNIVERSAL_PIPE_ITEM = ITEMS.register("universal_pipe", () -> new BlockItem(UNIVERSAL_PIPE.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UniversalPipeTileEntity>> UNIVERSAL_PIPE_BE =
            BLOCK_ENTITIES.register("universal_pipe", () -> BlockEntityType.Builder.of(UniversalPipeTileEntity::new, UNIVERSAL_PIPE.get()).build(null));

    // ---- S5–S8 路由/无线方块（C 方案：暂摘除注册）----
    // 根因：RouterBaseBlock 声明 19 个 BooleanProperty → 每方块 2^19=524288 个 block state，
    // 4 个继承它的方块（Router/RouterEnergy/WirelessConnector/WirelessManager）合计 ~200 万 state，
    // 注册时 vanilla StateDefinition + fastutil 枚举退化 → modloading-sync-worker 单核死转数分钟（挂起）。
    // 治本前（A 动态面进 NBT / B IntegerProperty 位掩码）先摘除这 4 个方块的注册，保留 4 管道。
    // 治本后再恢复下面 12 行 + GLCapabilities 的路由器气体能力行 + BlockEvents.revealRouter 逻辑。

    // ---- P5 扳手 / 核心物品（starplan ns，同旧 ModItems 的 path）----
    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.register("wrench", WrenchItem::new);
    public static final DeferredItem<GhostWrenchItem> GHOST_WRENCH = ITEMS.register("ghost_wrench", GhostWrenchItem::new);
    public static final DeferredItem<LogisticsCoreItem> LOGISTICS_CORE = ITEMS.register("logistics_core", LogisticsCoreItem::new);
    public static final DeferredItem<FactoryWrenchItem> FACTORY_WRENCH = ITEMS.register("factory_wrench", FactoryWrenchItem::new);

    // ---- P5 菜单（MenuType，starplan ns；复用各 Menu 类的 TYPE，注册进 Registries.MENU）----
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_PIPE =
            MENUS.register("pipe", () -> PipeMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_ROUTER =
            MENUS.register("router", () -> RouterMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_UNIVERSAL_PIPE =
            MENUS.register("universal_pipe", () -> UniversalPipeMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CONNECTOR =
            MENUS.register("wireless_connector", () -> WirelessConnectorMenu.TYPE);
    public static final DeferredHolder<MenuType<?>, MenuType<?>> MENU_WIRELESS_CHANNEL =
            MENUS.register("wireless_channel", () -> WirelessChannelMenu.TYPE);

    /**
     * 把全部注册器挂到 mod 事件总线。<b>必须在构造器内调用</b>（早于 NeoForge 的
     * {@code RegisterEvent}），这是根治"进游戏就崩"（Q3）的关键：注册不能在
     * {@code commonSetup.enqueueWork} 里做。
     */
    public static void registerAll(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        CREATIVE.register(modBus);
    }
}
