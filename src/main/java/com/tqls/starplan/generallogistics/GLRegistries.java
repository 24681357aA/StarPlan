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

    /** 创造模式标签页（步骤 2.6：P0 建壳，本版填 1 页 12 物品，见 GL_CREATIVE_TAB）。 */
    public static final DeferredRegister<CreativeModeTab> CREATIVE =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, StarPlan.MODID);

    /**
     * 步骤 2.6（P2，X12）：GL 创造页——此前 CREATIVE 空壳（0 条注册合法但 12 物品
     * 不可见，只能 /give）。open 创造页 1 个（方案 §8 开放项 3 默认项）：
     * 4 BlockItem + 3 扳手 + logistics_core 全入，路由 4 方块恢复注册后自动并入
     * displayItems（本页 id {@code starplan:general_logistics}；lang 键
     * {@code itemGroup.starplan.general_logistics} 双语已由阶段 2 补齐）。
     * 排在 NEE 的 {@code main} 页之后（withTabsBefore 走注册键）。
     */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GL_CREATIVE_TAB =
            CREATIVE.register("general_logistics", () -> CreativeModeTab.builder()
                    .title(net.minecraft.network.chat.Component.translatable("itemGroup.starplan.general_logistics"))
                    .icon(() -> new net.minecraft.world.item.ItemStack(GLRegistries.WRENCH.get()))
                    .displayItems((parameters, output) -> {
                        // JLS：字段初始化器 lambda 里的简单名自引用非法（t6 R22 同陷阱），
                        // 统一 GLRegistries. 限定名。
                        output.accept(GLRegistries.ITEM_PIPE_ITEM.get());
                        output.accept(GLRegistries.FLUID_PIPE_ITEM.get());
                        output.accept(GLRegistries.GAS_PIPE_ITEM.get());
                        output.accept(GLRegistries.UNIVERSAL_PIPE_ITEM.get());
                        output.accept(GLRegistries.ROUTER_ITEM.get());
                        output.accept(GLRegistries.ENERGY_ROUTER_ITEM.get());
                        output.accept(GLRegistries.WIRELESS_CONNECTOR_ITEM.get());
                        output.accept(GLRegistries.WIRELESS_MANAGER_ITEM.get());
                        output.accept(GLRegistries.WRENCH.get());
                        output.accept(GLRegistries.GHOST_WRENCH.get());
                        output.accept(GLRegistries.FACTORY_WRENCH.get());
                        output.accept(GLRegistries.LOGISTICS_CORE.get());
                    })
                    .build());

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

    // ---- S5 路由器（步骤 3.2 恢复注册；3.1 已删 6 个 conns 位 → 2^13=8192 状态/方块）----
    // BE 工厂必须带真实类型（R22 签名陷阱：RouterTileEntity 只有三参构造器，
    // Builder.of(RouterTileEntity::new,…) 编译不过）。lambda 内用限定名自引用
    // （JLS 禁止字段初始化器 lambda 里的简单名自引用，GLRegistries.ROUTER_BE 合法）。
    public static final DeferredBlock<RouterBlock> ROUTER = BLOCKS.register("router", RouterBlock::new);
    public static final DeferredItem<BlockItem> ROUTER_ITEM = ITEMS.register("router", () -> new BlockItem(ROUTER.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterTileEntity>> ROUTER_BE =
            BLOCK_ENTITIES.register("router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterTileEntity(GLRegistries.ROUTER_BE.get(), pos, state), ROUTER.get()).build(null));

    // ---- S6 能量路由器 ----
    public static final DeferredBlock<RouterEnergyBlock> ENERGY_ROUTER = BLOCKS.register("energy_router", RouterEnergyBlock::new);
    public static final DeferredItem<BlockItem> ENERGY_ROUTER_ITEM = ITEMS.register("energy_router", () -> new BlockItem(ENERGY_ROUTER.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterEnergyTileEntity>> ENERGY_ROUTER_BE =
            BLOCK_ENTITIES.register("energy_router", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new RouterEnergyTileEntity(GLRegistries.ENERGY_ROUTER_BE.get(), pos, state), ENERGY_ROUTER.get()).build(null));

    // ---- S7 无线连接器（同 ns/path 三表对齐；WirelessConnectorTileEntity 主构造器带真实 type）----
    public static final DeferredBlock<WirelessConnectorBlock> WIRELESS_CONNECTOR = BLOCKS.register("wireless_connector", WirelessConnectorBlock::new);
    public static final DeferredItem<BlockItem> WIRELESS_CONNECTOR_ITEM = ITEMS.register("wireless_connector", () -> new BlockItem(WIRELESS_CONNECTOR.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessConnectorTileEntity>> WIRELESS_CONNECTOR_BE =
            BLOCK_ENTITIES.register("wireless_connector", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WirelessConnectorTileEntity(GLRegistries.WIRELESS_CONNECTOR_BE.get(), pos, state), WIRELESS_CONNECTOR.get()).build(null));

    // ---- S8 无线管理器 ----
    public static final DeferredBlock<WirelessManagerBlock> WIRELESS_MANAGER = BLOCKS.register("wireless_manager", WirelessManagerBlock::new);
    public static final DeferredItem<BlockItem> WIRELESS_MANAGER_ITEM = ITEMS.register("wireless_manager", () -> new BlockItem(WIRELESS_MANAGER.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WirelessManagerTileEntity>> WIRELESS_MANAGER_BE =
            BLOCK_ENTITIES.register("wireless_manager", () -> BlockEntityType.Builder.of(
                    (pos, state) -> new WirelessManagerTileEntity(GLRegistries.WIRELESS_MANAGER_BE.get(), pos, state), WIRELESS_MANAGER.get()).build(null));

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
