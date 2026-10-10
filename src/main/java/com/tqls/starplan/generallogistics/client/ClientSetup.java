package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.blocks.tileentity.ModTileEntities;
import com.tqls.starplan.generallogistics.client.gui.*;
import com.tqls.starplan.generallogistics.client.model.RouterCoreLoader;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = "starplan", value = net.neoforged.api.distmarker.Dist.CLIENT)
public class ClientSetup {
    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ClientSetup::onRegisterGeometryLoaders);

        NeoForge.EVENT_BUS.register(RouterGroupOutlineRenderer.class);
        NeoForge.EVENT_BUS.register(ClientBlockEvents.class);
        NeoForge.EVENT_BUS.register(WrenchClientEvents.class);
        NeoForge.EVENT_BUS.register(WrenchHighlightRenderer.class);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        // 使用 isBound() 检查确保 DeferredHolder 已绑定
        if (ModTileEntities.ITEM_PIPE.isBound()) {
            event.registerBlockEntityRenderer(
                ModTileEntities.ITEM_PIPE.get(),
                ItemPipeRenderer::new
            );
        }
        if (ModTileEntities.FLUID_PIPE.isBound()) {
            event.registerBlockEntityRenderer(
                ModTileEntities.FLUID_PIPE.get(),
                FluidPipeRenderer::new
            );
        }
        if (ModTileEntities.GAS_PIPE.isBound()) {
            event.registerBlockEntityRenderer(
                ModTileEntities.GAS_PIPE.get(),
                GasPipeRenderer::new
            );
        }
        if (ModTileEntities.UNIVERSAL_PIPE.isBound()) {
            event.registerBlockEntityRenderer(
                ModTileEntities.UNIVERSAL_PIPE.get(),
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
        event.register(ResourceLocation.fromNamespaceAndPath("general_logistics", "router_core"), RouterCoreLoader.INSTANCE);
    }
}
