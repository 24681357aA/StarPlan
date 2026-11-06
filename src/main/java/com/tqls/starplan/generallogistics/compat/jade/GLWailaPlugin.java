package com.tqls.starplan.generallogistics.compat.jade;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import com.tqls.starplan.generallogistics.blocks.WirelessConnectorBlock;
import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade（玉）兼容入口：为无线连接器提供「频道 + 网络物品」悬浮信息。
 *
 * <p>软依赖说明：本类只在 Jade 在场时由 Jade 的 {@code @WailaPlugin} 扫描实例化；
 * 未安装 Jade 的环境不会加载本包任何类（也不会有 Jade 类型引用被解析），故"可选兼容"成立，
 * 无需改动 build.gradle 依赖类型。</p>
 */
@WailaPlugin(StarPlan.MODID)
public final class GLWailaPlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        // 服务端：为无线连接器 BE 收集数据（频道 + 网络物品清单）。
        registration.registerBlockDataProvider(WirelessConnectorServerData.INSTANCE, WirelessConnectorTileEntity.class);
        // 服务端：为路由器收集网络中的流体/气体数据（物品由 Jade 自带容器组件显示）。
        registration.registerBlockDataProvider(RouterNetworkServerData.INSTANCE, RouterTileEntity.class);
        // T-D1b：电力路由器诊断（接收端/预算/份额）走 ServerData 通道（客户端字段恒 0）。
        registration.registerBlockDataProvider(EnergyRouterServerData.INSTANCE,
                com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        // 客户端：为其方块渲染 tooltip。
        registration.registerBlockComponent(WirelessConnectorTooltip.INSTANCE, WirelessConnectorBlock.class);
        registration.registerBlockComponent(RouterNetworkTooltip.INSTANCE, RouterBaseBlock.class);
    }
}
