package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.client.gui.*;
import com.tqls.starplan.generallogistics.menu.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

public class ClientSetup {
    public static void init(IEventBus modEventBus) {
        // mod bus：渲染器（EntityRenderersEvent.RegisterRenderers 是 IModBusEvent，必须挂 mod bus；
        // 挂 NeoForge common bus 会被守卫拒绝 "IModBusEvent events are not allowed on the common bus"）
        modEventBus.addListener(ClientSetup::onRegisterRenderers);
        // mod bus：屏幕（RegisterMenuScreensEvent 也是 IModBusEvent，必须挂 mod bus；
        // 挂 NeoForge common bus 同样被守卫拒绝 "IModBusEvent events are not allowed on the common bus"）
        modEventBus.addListener(ClientSetup::registerScreens);
        // game bus：方块高亮 / 扳手滚轮 / 路由器组轮廓
        NeoForge.EVENT_BUS.register(RouterGroupOutlineRenderer.class);
        NeoForge.EVENT_BUS.register(ClientBlockEvents.class);
        NeoForge.EVENT_BUS.register(WrenchClientEvents.class);
        NeoForge.EVENT_BUS.register(WrenchHighlightRenderer.class);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // 使用 isBound() 检查确保 DeferredHolder 已绑定
        if (ModBlockEntities.ITEM_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                ModBlockEntities.ITEM_PIPE_BE.get(),
                ItemPipeRenderer::new
            );
        }
        if (ModBlockEntities.FLUID_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                ModBlockEntities.FLUID_PIPE_BE.get(),
                FluidPipeRenderer::new
            );
        }
        if (ModBlockEntities.GAS_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                ModBlockEntities.GAS_PIPE_BE.get(),
                GasPipeRenderer::new
            );
        }
        if (ModBlockEntities.UNIVERSAL_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                ModBlockEntities.UNIVERSAL_PIPE_BE.get(),
                UniversalPipeRenderer::new
            );
        }
        // 问题11（P-11b/RC-16）：无线连接器连线 BER（此前 WIRELESS_CONNECTOR_BE 无 BER）。
        if (ModBlockEntities.WIRELESS_CONNECTOR_BE.isBound()) {
            event.registerBlockEntityRenderer(
                ModBlockEntities.WIRELESS_CONNECTOR_BE.get(),
                WirelessConnectorRenderer::new
            );
        }
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(PipeMenu.TYPE, PipeScreen::new);
        event.register(RouterMenu.TYPE, RouterScreen::new);
        event.register(UniversalPipeMenu.TYPE, UniversalPipeScreen::new);
        event.register(WirelessConnectorMenu.TYPE, WirelessConnectorScreen::new);
        event.register(WirelessChannelMenu.TYPE, WirelessChannelScreen::new);
    }

    }
