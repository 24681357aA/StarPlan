package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.client.model.RouterCoreLoader;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders;

public class ModModelRegistry {

    @SubscribeEvent
    public static void onRegisterGeometryLoaders(RegisterGeometryLoaders event) {
        event.register(ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "router_core"), RouterCoreLoader.INSTANCE);
    }
}
