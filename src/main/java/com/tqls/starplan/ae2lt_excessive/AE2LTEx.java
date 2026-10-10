package com.tqls.starplan.ae2lt_excessive;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2lt_excessive.registry.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;

public class AE2LTEx {
    public static final String ModuleID = "ae2lt_excessive";

    public AE2LTEx(IEventBus modEventBus, ModContainer modContainer) {
        ModItems.ITEMS.register(modEventBus);
        StarPlan.moduleLoaded(ModuleID);
    }

    public static ResourceLocation id(String path) {
        return StarPlan.id(path);
    }
}
