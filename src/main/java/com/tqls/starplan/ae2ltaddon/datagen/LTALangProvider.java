package com.tqls.starplan.ae2ltaddon.datagen;

import com.tqls.starplan.datagen.LangSink;

public class LTALangProvider {
    public static void accept(LangSink provider) {
        provider.add("block.starplan.special_overloaded_controller_t1", "Special Overloaded ME Controller - T1");
        provider.add("block.starplan.special_overloaded_controller_t2", "Special Overloaded ME Controller - T2");
        provider.add("block.starplan.special_overloaded_controller_t3", "Special Overloaded ME Controller - T3");
    }
}
