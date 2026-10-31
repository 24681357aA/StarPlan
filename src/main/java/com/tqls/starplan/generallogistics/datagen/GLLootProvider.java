package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.generallogistics.registry.GLRegistries;
import net.minecraft.core.WritableRegistry;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * 阶段 2 步骤 2.2：8 个 GL 方块自掉落 loot table（X12）。
 *
 * <p>GL 方块未调 {@code noLootTable()}，走默认 loot key {@code starplan:blocks/<path>}
 * （data.md §3 实测：缺失 → 解析为空 → 挖掉不掉落）。覆盖 4 管道 + 4 路由/无线
 * （方案 §4.2 步骤 2.2 "loot_table×8"；路由 4 方块已由阶段 3.2 恢复注册）。</p>
 *
 * <p>骨架沿用 {@link net.minecraft.data.loot.LootTableProvider} 标准三件套：
 * SubProviderEntry(LootContextParamSets.BLOCK) + BlockLootSubProvider 子类 +
 * 全表注册校验（表 key 与方块 getLootTable() 一一对应，防 path 错位）。
 * 投递语义：基类 {@code generate(BiConsumer)} 按 {@link #getKnownBlocks()} 从
 * 内部 map 取走 builder（{@code this.generate()} 钩子先填表），子类只填表不投递。</p>
 */
public class GLLootProvider extends net.minecraft.data.loot.LootTableProvider {
    public GLLootProvider(PackOutput output, CompletableFuture<net.minecraft.core.HolderLookup.Provider> lookup) {
        super(output, loadableTables(), List.of(
                new SubProviderEntry(GLBlockLoot::new, LootContextParamSets.BLOCK)), lookup);
    }

    @Override
    protected void validate(WritableRegistry<LootTable> writableRegistry,
                            ValidationContext context,
                            net.minecraft.util.ProblemReporter.Collector reporter) {
        // 标准 block loot 校验：每张已生成表必须能解析；再校验 8 方块全部覆盖。
        super.validate(writableRegistry, context, reporter);
        for (Block block : GLBlockLoot.BLOCKS) {
            if (!writableRegistry.containsKey(block.getLootTable())) {
                context.reportProblem("Missing GL block loot table: " + block.getLootTable().location());
            }
        }
    }

    private static Set<ResourceKey<LootTable>> loadableTables() {
        // 8 个 GL 表全部进 requiredTables：validate 的 difference 检查会兜底
        // "required 但未生成"（防 provider 清单与方块清单漂移）。
        return GLBlockLoot.BLOCKS.stream()
                .map(Block::getLootTable)
                .collect(Collectors.toUnmodifiableSet());
    }

    static class GLBlockLoot extends net.minecraft.data.loot.BlockLootSubProvider {
        static final List<Block> BLOCKS = List.of(
                GLRegistries.ITEM_PIPE.get(),
                GLRegistries.FLUID_PIPE.get(),
                GLRegistries.GAS_PIPE.get(),
                GLRegistries.UNIVERSAL_PIPE.get(),
                GLRegistries.ROUTER.get(),
                GLRegistries.ENERGY_ROUTER.get(),
                GLRegistries.WIRELESS_CONNECTOR.get(),
                GLRegistries.WIRELESS_MANAGER.get()
        );

        GLBlockLoot(net.minecraft.core.HolderLookup.Provider lookup) {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), lookup);
        }

        @Override
        protected void generate() {
            for (Block block : BLOCKS) {
                dropSelf(block);
            }
        }

        @Override
        protected Iterable<Block> getKnownBlocks() {
            return BLOCKS;
        }
    }
}
