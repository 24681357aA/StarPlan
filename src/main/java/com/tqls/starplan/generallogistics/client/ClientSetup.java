package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.GLRegistries;
import com.tqls.starplan.generallogistics.client.gui.*;
import com.tqls.starplan.generallogistics.client.model.RouterCoreLoader;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

public class ClientSetup {
    public static void init(IEventBus modEventBus) {
        // mod bus：几何加载器（router_core 模型；ModelEvent.RegisterGeometryLoaders 是 IModBusEvent）
        modEventBus.addListener(ClientSetup::onRegisterGeometryLoaders);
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
        if (GLRegistries.ITEM_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                GLRegistries.ITEM_PIPE_BE.get(),
                ItemPipeRenderer::new
            );
        }
        if (GLRegistries.FLUID_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                GLRegistries.FLUID_PIPE_BE.get(),
                FluidPipeRenderer::new
            );
        }
        if (GLRegistries.GAS_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                GLRegistries.GAS_PIPE_BE.get(),
                GasPipeRenderer::new
            );
        }
        if (GLRegistries.UNIVERSAL_PIPE_BE.isBound()) {
            event.registerBlockEntityRenderer(
                GLRegistries.UNIVERSAL_PIPE_BE.get(),
                UniversalPipeRenderer::new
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

    @SubscribeEvent
    public static void onRegisterGeometryLoaders(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath("starplan", "router_core"), RouterCoreLoader.INSTANCE);
    }
}
