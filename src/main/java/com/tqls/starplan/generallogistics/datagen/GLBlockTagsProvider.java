package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.generallogistics.registry.ModBlocks;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.all.NEEBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * 阶段 2 步骤 2.4：mineable/pickaxe×8（data.md D10：此前 GL 方块不在工具标签）。
 *
 * <p><b>合并策略（关键）</b>：{@code data/minecraft/tags/block/mineable/pickaxe.json}
 * 现由 ecoextra 的 Registrate BlockTagsProvider 生成（32 条）。同文件 datagen 是
 * last-writer-wins——本 provider 与其同场运行（GatherDataEvent 监听顺序：ECOExtra
 * 构造早于 GLModule，Registrate provider 先跑、本 provider 后跑），因此本 provider
 * <b>必须合并</b> ecoextra 全部方块再写入，否则会吞掉它们的 32 条 tag。合并源直接
 * 引用 {@link NEEBlocks} 字段（编译期校验，杜绝字符串漂移）。</p>
 *
 * <p>命名注意：{@link #getName()} 覆写为 {@code "GL Block Tags"}（区别于 Registrate
 * 的 {@code "Block Tags"}），两个 provider 都进 DataGenerator 的 providersToRun，
 * 顺序=监听注册顺序，GL 后写胜出（StarPlan 构造顺序保证）。</p>
 *
 * <p>GL 侧不写 {@code needs_stone_tool}（管道 0.5 强度徒手可挖，无工具等级要求，
 * 与 {@code PipeBlock.java:90} 现状一致；该文件继续由 ecoextra provider 独占）。</p>
 */
public class GLBlockTagsProvider extends BlockTagsProvider {
    public GLBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                               ExistingFileHelper existingFileHelper) {
        super(output, lookup, StarPlan.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(@NotNull HolderLookup.Provider provider) {
        // mineable/pickaxe：ecoextra 32 条（合并保留）+ GL 8 方块
        var pickaxe = tag(BlockTags.MINEABLE_WITH_PICKAXE);
        pickaxe.add(
                NEEBlocks.STORAGE_SYSTEM_L13.get(), NEEBlocks.STORAGE_SYSTEM_L18.get(),
                NEEBlocks.STORAGE_SYSTEM_L24.get(), NEEBlocks.STORAGE_SYSTEM_L31.get(),
                NEEBlocks.ENERGY_CELL_L13.get(), NEEBlocks.ENERGY_CELL_L18.get(),
                NEEBlocks.ENERGY_CELL_L24.get(), NEEBlocks.ENERGY_CELL_L31.get(),
                NEEBlocks.COMPUTATION_SYSTEM_L13.get(), NEEBlocks.COMPUTATION_SYSTEM_L18.get(),
                NEEBlocks.COMPUTATION_SYSTEM_L24.get(), NEEBlocks.COMPUTATION_SYSTEM_L31.get(),
                NEEBlocks.COMPUTATION_THREADING_CORE_L13.get(), NEEBlocks.COMPUTATION_THREADING_CORE_L18.get(),
                NEEBlocks.COMPUTATION_THREADING_CORE_L24.get(), NEEBlocks.COMPUTATION_THREADING_CORE_L31.get(),
                NEEBlocks.COMPUTATION_PARALLEL_CORE_L13.get(), NEEBlocks.COMPUTATION_PARALLEL_CORE_L18.get(),
                NEEBlocks.COMPUTATION_PARALLEL_CORE_L24.get(), NEEBlocks.COMPUTATION_PARALLEL_CORE_L31.get(),
                NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L13.get(), NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L18.get(),
                NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L24.get(), NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L31.get(),
                NEEBlocks.CRAFTING_SYSTEM_L13.get(), NEEBlocks.CRAFTING_SYSTEM_L18.get(),
                NEEBlocks.CRAFTING_SYSTEM_L24.get(), NEEBlocks.CRAFTING_SYSTEM_L31.get(),
                NEEBlocks.CRAFTING_PARALLEL_CORE_L13.get(), NEEBlocks.CRAFTING_PARALLEL_CORE_L18.get(),
                NEEBlocks.CRAFTING_PARALLEL_CORE_L24.get(), NEEBlocks.CRAFTING_PARALLEL_CORE_L31.get()
        );
        pickaxe.add(
                ModBlocks.ITEM_PIPE.get(),
                ModBlocks.FLUID_PIPE.get(),
                ModBlocks.GAS_PIPE.get(),
                ModBlocks.UNIVERSAL_PIPE.get(),
                ModBlocks.ROUTER.get(),
                ModBlocks.ENERGY_ROUTER.get(),
                ModBlocks.WIRELESS_CONNECTOR.get(),
                ModBlocks.WIRELESS_MANAGER.get()
        );
        // 超限水晶母岩家族（ae2ltoverlimit）9 方块
        pickaxe.add(
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.FLAWLESS_BUDDING_OVERLIMIT_CRYSTAL.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.FLAWED_BUDDING_OVERLIMIT_CRYSTAL.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.CRACKED_BUDDING_OVERLIMIT_CRYSTAL.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.DAMAGED_BUDDING_OVERLIMIT_CRYSTAL.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.SMALL_OVERLIMIT_CRYSTAL_BUD.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.MEDIUM_OVERLIMIT_CRYSTAL_BUD.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.LARGE_OVERLIMIT_CRYSTAL_BUD.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.OVERLIMIT_CRYSTAL_CLUSTER.get(),
                com.tqls.starplan.ae2ltoverlimit.registry.ModBlocks.OVERLIMIT_CRYSTAL_BLOCK.get()
        );
    }

    @Override
    public @NotNull String getName() {
        return "GL Block Tags";
    }
}
