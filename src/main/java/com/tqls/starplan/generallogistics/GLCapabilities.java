package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.tileentity.GasPipeTileEntity;
import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * GL 自定义能力注册（命名空间 {@code starplan}，Q4）。GL 常开，无配置门控。
 *
 * <p>{@link #GAS_HANDLER} 暴露 Mekanism {@link IChemicalHandler}（sided），供
 * {@code CapabilityCache} / {@code GasUtils} 读取；{@link #registerGasHandlers} 把
 * 气体管道 / 路由器方块实体挂到该能力。仅按 Mekanism 是否安装守卫：无 Mekanism 时
 * 气类能力不注册、不崩（纯 vanilla 环境安全）。</p>
 */
public final class GLCapabilities {
    private GLCapabilities() {
    }

    /** 气体/化学方块能力（Mekanism {@link IChemicalHandler}），sided。 */
    public static final BlockCapability<IChemicalHandler, Direction> GAS_HANDLER =
            BlockCapability.createSided(StarPlan.id("gas_handler"), IChemicalHandler.class);

    /**
     * 把气体管道 / 路由器方块实体注册到 {@link #GAS_HANDLER}。
     * 挂到 mod 总线（{@code RegisterCapabilitiesEvent}，早于 CommonSetup）。
     * GL 常开：只按 Mekanism 是否安装守卫，无配置开关。
     */
    public static void registerGasHandlers(RegisterCapabilitiesEvent event) {
        if (!MekanismUtils.isMekanismInstalled()) {
            return;
        }
        // S3 气体管道：实体本身即 IChemicalHandler
        event.registerBlockEntity(GAS_HANDLER, GLRegistries.GAS_PIPE_BE.get(),
                (te, side) -> ((GasPipeTileEntity) te) instanceof IChemicalHandler ch ? ch : null);
        // C 方案：S5 路由器方块暂摘除注册（GLRegistries.ROUTER_BE 已删），路由器气体能力行一并暂省；
        // 治本（A/B）恢复 4 路由方块注册后再加回下面两行：
        // event.registerBlockEntity(GAS_HANDLER, GLRegistries.ROUTER_BE.get(),
        //         (te, side) -> ((RouterTileEntity) te).getChemicalHandler());
    }
}
