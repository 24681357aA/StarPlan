package com.tqls.starplan.generallogistics.api;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.registry.GLRegistries;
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
        event.registerBlockEntity(gas, GLRegistries.GAS_PIPE_BE.get(),
                (te, side) -> ((GasPipeTileEntity) te).getChemicalHandler());
        // S5 路由器（步骤 3.2 恢复注册）：暴露路由器的三介质聚合 handler
        event.registerBlockEntity(gas, GLRegistries.ROUTER_BE.get(),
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
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, GLRegistries.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getItemHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, GLRegistries.ROUTER_BE.get(),
                (te, side) -> ((RouterTileEntity) te).getFluidHandler());
        // 能量路由器：仅能量
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, GLRegistries.ENERGY_ROUTER_BE.get(),
                (te, side) -> ((RouterEnergyTileEntity) te).getEnergyStorage());
    }
}
