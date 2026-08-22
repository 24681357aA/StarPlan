package com.tqls.starplan.neoecoaeaddon.all;

import com.tqls.starplan.StarPlan;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.world.item.CreativeModeTab;

import static com.tqls.starplan.StarPlan.REGISTRATE;

public class ANECreativeTabs {
    public static final RegistryEntry<CreativeModeTab, CreativeModeTab> AECO;

    public ANECreativeTabs() {
    }

    public static void register() {
    }

    static {
        AECO = REGISTRATE.defaultCreativeTab("main", CreativeModeTab.builder()
                .icon(
                        () -> ANEBlocks.STORAGE_SYSTEM_L31.asStack()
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
