package com.tqls.starplan.ae2ltoverlimit.datagen;

import com.tqls.starplan.datagen.LangSink;

/**
 * ae2ltoverlimit 模块英文翻译，经 {@link LangSink} 出口写入 datagen 的 en_us.json
 * （与 GL / ae2ltaddon 的 LangProvider 同一写法，不 import Registrate）。
 */
public class OverlimitLangProvider {
    public static void accept(LangSink provider) {
        provider.add("itemGroup.starplan.ae2ltoverlimit", "AE2LT Overlimit Tech");
        provider.add("item.starplan.overlimit_crystal", "Overlimit Crystal");
        provider.add("item.starplan.overlimit_crystal_dust", "Overlimit Crystal Dust");
        provider.add("block.starplan.flawless_budding_overlimit_crystal", "Flawless Budding Overlimit Crystal");
        provider.add("block.starplan.flawed_budding_overlimit_crystal", "Flawed Budding Overlimit Crystal");
        provider.add("block.starplan.cracked_budding_overlimit_crystal", "Cracked Budding Overlimit Crystal");
        provider.add("block.starplan.damaged_budding_overlimit_crystal", "Damaged Budding Overlimit Crystal");
        provider.add("block.starplan.small_overlimit_crystal_bud", "Small Overlimit Crystal Bud");
        provider.add("block.starplan.medium_overlimit_crystal_bud", "Medium Overlimit Crystal Bud");
        provider.add("block.starplan.large_overlimit_crystal_bud", "Large Overlimit Crystal Bud");
        provider.add("block.starplan.overlimit_crystal_cluster", "Overlimit Crystal Cluster");
        provider.add("block.starplan.overlimit_crystal_block", "Overlimit Crystal Block");
        provider.add("death.attack.overlimit_explosion", "%1$s was killed by an overlimit crystal");
        provider.add("death.attack.overlimit_explosion.player", "%1$s was killed by %2$s using an overlimit crystal");
    }
}
