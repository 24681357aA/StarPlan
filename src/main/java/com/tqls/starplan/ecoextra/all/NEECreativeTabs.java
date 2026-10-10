package com.tqls.starplan.ecoextra.all;

import com.tqls.starplan.StarPlan;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.world.item.CreativeModeTab;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;

public class NEECreativeTabs {
    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> AECO;

    public NEECreativeTabs() {
    }

    public static void register() {
    }

    static {
        AECO = REGISTRATE.defaultCreativeTab(
                "main",
                CreativeModeTab.builder()
                        .icon(() -> NEEBlocks.STORAGE_SYSTEM_L31.asStack())
                        .title(REGISTRATE.addLang("itemGroup", StarPlan.id("main"), "Neo ECO AE Addon"))
                )
                .register();
    }

}
