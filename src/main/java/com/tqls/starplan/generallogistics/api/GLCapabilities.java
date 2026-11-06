package com.tqls.starplan.generallogistics.api;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blockentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * GL 自定义能力注册（命名空间 {@code starplan}，Q4）。GL 常开，无配置门控。
 *
 * <p>{@link #GAS_HANDLER} 暴露 Mekanism {@link IChemicalHandler}（sided），供
 * {@code CapabilityCache} / {@code GasUtils} 读取；{@link #registerGasHandlers} 把
 * 气体管道 / 路由器方块实体挂到该能力。仅按 Mekanism 是否安装守卫：无 Mekanism 时
 * 气类能力不注册、不崩（纯 vanilla 环境安全）。</p>
 *
 * <p><b>步骤 4.4（X15）</b>：{@code GAS_HANDLER} 由"化学能力唯一真源"降为
 * <b>内部转发桥</b>——{@code GasUtils.resolveChemicalHandler} 主查 Mekanism 官方
 * {@code Capabilities.CHEMICAL.block()}（覆盖第三方机器），查不到时才回退本桥
 * （GL 管道/路由器自连兜底）。注册逻辑不变。</p>
 */
public final class GLCapabilities {
    private GLCapabilities() {
    }

    /**
     * 气体/化学方块能力（Mekanism {@link IChemicalHandler}），sided。
     * 步骤 4.4（X15）：内部转发桥（GasUtils 主查 Mekanism 官方能力，此处兜底），
     * 不再是化学能力唯一真源。
     */
    // 软依赖 Mekanism：不在类初始化里触碰 IChemicalHandler（否则无 Mekanism 时类加载 <clinit> 即崩）。
    // 首次 gasHandler() 时懒创建（仅 isMekanismInstalled() 通过时执行 IChemicalHandler.class）；无 Mekanism 返回 null。
    private static BlockCapability<IChemicalHandler, Direction> GAS_HANDLER;
    private static boolean gasHandlerInited;

    /** 气体/化学方块能力桥（Mekanism IChemicalHandler），sided；无 Mekanism 时返回 null。 */
    public static BlockCapability<IChemicalHandler, Direction> gasHandler() {
        if (!gasHandlerInited) {
            gasHandlerInited = true;
            if (MekanismUtils.isMekanismInstalled()) {
                GAS_HANDLER = BlockCapability.createSided(StarPlan.id("gas_handler"), IChemicalHandler.class);
            }
        }
        return GAS_HANDLER;
    }

    /**
     * GL 自定义长整能量能力（{@link GLLongEnergyHandler}，long）——突破 Forge IEnergyStorage
     * 的 int 上限（2.14G），到 {@link Long#MAX_VALUE}。纯 GL 定义、无外部依赖（不依赖 Mekanism），
     * 无 Mekanism 时 GL 设备间仍可 long 搬运。首次访问懒创建（与 {@link #gasHandler()} 同风格）。
     */
    private static BlockCapability<GLLongEnergyHandler, Direction> LONG_ENERGY;

    /** GL 长整能量能力（{@link GLLongEnergyHandler}），sided；无条件可用（无 Mekanism 依赖）。 */
    public static BlockCapability<GLLongEnergyHandler, Direction> longEnergy() {
        if (LONG_ENERGY == null) {
            LONG_ENERGY = BlockCapability.createSided(StarPlan.id("long_energy"), GLLongEnergyHandler.class);
        }
        return LONG_ENERGY;
    }

    /**
     * 把气体管道 / 路由器方块实体注册到 {@link #GAS_HANDLER}。
     * 挂到 mod 总线（{@code RegisterCapabilitiesEvent}，早于 CommonSetup）。
     * GL 常开：只按 Mekanism 是否安装守卫，无配置开关。
     */
    public static void registerGasHandlers(RegisterCapabilitiesEvent event) {
        if (!MekanismUtils.isMekanismInstalled()) {
            return;
        }
        BlockCapability<IChemicalHandler, Direction> gas = gasHandler();
        if (gas == null) {
            return;
        }
        // S3 气体管道：实体本身即 IChemicalHandler
        event.registerBlockEntity(gas, ModBlockEntities.GAS_PIPE_BE.get(),
                (te, side) -> ((GasPipeTileEntity) te).getChemicalHandler());
        // S5 路由器（步骤 3.2 恢复注册）：暴露路由器的三介质聚合 handler
        event.registerBlockEntity(gas, ModBlockEntities.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getChemicalHandler());
        // 审计 P1#4：同步注册到 Mekanism 官方 Capabilities.CHEMICAL.block()——
        // 此前只有自定义 starplan:gas_handler 桥，第三方 Mekanism 管道/机器
        // 查我们的路由器/气体管时拿不到 handler，无法直接交换化学品。
        // GasUtils 主查官方能力（X15）已就绪，这里补上"被查"侧。
        var officialChemical = mekanism.common.capabilities.Capabilities.CHEMICAL.block();
        event.registerBlockEntity(officialChemical, ModBlockEntities.GAS_PIPE_BE.get(),
                (te, side) -> ((GasPipeTileEntity) te).getChemicalHandler());
        event.registerBlockEntity(officialChemical, ModBlockEntities.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getChemicalHandler());
    }

    /**
     * 问题1（P-1 / RC-1 + LP-1）：把路由器 / 能量路由器暴露为<b>官方</b>物流能力。
     *
     * <p>此前仅有自定义 {@link #GAS_HANDLER} 注册，官方 {@code ItemHandler/FluidHandler/
     * EnergyStorage .BLOCK} 对四个路由类 BE 零注册 → 管道子类 {@code canConnectTo}
     * 查官方能力恒 null → 连接位不亮、管嘴不画、引擎无 conn、第三方（漏斗/其他管道）
     * 无法与路由器交互。</p>
     *
     * <p>只按 BE 实况注册（防「连接位亮但永不搬运」假活性）：</p>
     * <ul>
     *   <li>ROUTER_BE：内部三介质 handler 已实装（{@link RouterTileEntity#getItemHandler}/
     *       {@link RouterTileEntity#getFluidHandler}/getChemicalHandler），暴露 item/fluid 官方能力；</li>
     *   <li>ENERGY_ROUTER_BE：仅能量（该 BE 无 item/fluid 实现，不注册空壳）；</li>
     *   <li>WIRELESS_CONNECTOR_BE / WIRELESS_MANAGER_BE：不注册——频道终端与登记簿语义，
     *       货物不物理经过；若未来要「管道直插管理器」应先设计聚合 handler 再补注册。</li>
     * </ul>
     *
     * <p>无 Mekanism 依赖，无需安装守卫。挂 mod 总线（{@code RegisterCapabilitiesEvent}）。</p>
     */
    public static void registerLogisticsHandlers(RegisterCapabilitiesEvent event) {
        // 路由器：item + fluid（chemical 已由 registerGasHandlers 覆盖）
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ModBlockEntities.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getItemHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ModBlockEntities.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getFluidHandler());
        // 能量路由器：不再暴露 Forge Capabilities.EnergyStorage(int)——否则 Jade 内置 int 能量条
        // （读 IEnergyStorage，int 上限 2.14G）会与自研 long 能量条并存误导。能量交互改走下方
        // GL 自定义 long 能力（无 Mekanism 亦可用）与 Mekanism STRICT_ENERGY(long)。
        // RouterEnergyStorage 类保留（内部/兼容用），只是不注册为对外 Forge 能力。
        // 能量路由器：GL 自定义长整能量能力（long，到 Long.MAX≈9.22E；无 Mekanism 也可用）
        event.registerBlockEntity(longEnergy(), ModBlockEntities.ENERGY_ROUTER_BE.get(),
                (te, side) -> {
                    if (side != null && te.getBlockState().getBlock() instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock router
                            && router.isBlocked(te.getBlockState(), side)) {
                        return null;
                    }
                    return ((com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity) te).getLongEnergyStorage();
                });
        // 能量路由器：Mekanism 长整能量能力（STRICT_ENERGY，long J）。软依赖：有 Mekanism 时让 Mek
        // 源/管道以 long 与路由器直接交互（可达 9.22E）；无 Mekanism 时跳过，不影响 GL long 通道。
        if (MekanismUtils.isMekanismInstalled()) {
            var strictEnergy = mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block();
            event.registerBlockEntity(strictEnergy, ModBlockEntities.ENERGY_ROUTER_BE.get(),
                    (te, side) -> {
                        if (side != null && te.getBlockState().getBlock() instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock router
                                && router.isBlocked(te.getBlockState(), side)) {
                            return null;
                        }
                        return (mekanism.api.energy.IStrictEnergyHandler)
                                ((com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity) te).getStrictEnergyHandler();
                    });
        }
    }
}
