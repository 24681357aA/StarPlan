package com.tqls.starplan.neoecoaeaddon.all;

import com.tqls.starplan.StarPlan;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.world.item.CreativeModeTab;

import static com.tqls.starplan.StarPlan.REGISTRATE;

public class addonNECreativeTabs {
    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> AECO;

    public addonNECreativeTabs() {
    }

    public static void register() {
    }

    static {
        AECO = REGISTRATE.defaultCreativeTab("main", CreativeModeTab.builder()
                .icon(
                        () -> addonNEBlocks.STORAGE_SYSTEM_L31.asStack()
                )
                .title(
                        REGISTRATE.addLang(
                                "itemGroup", StarPlan.id("main"),
                                "Neo ECO AE Addon"
                        )
                )
        ).register();
    }

}
