package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.generallogistics.registry.ModItems;
import com.tqls.starplan.StarPlan;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.ItemTagsProvider;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

/**
 * 阶段 2 步骤 2.5：wrench tag×2——{@code c:tools/wrench} 与 {@code c:wrenches}
 * （X21：NeoForge 21.1 官方常量 {@code Tags.Items.TOOLS_WRENCH} 解析为
 * {@code c:tools/wrench}，外部模组接入路径走 {@code c:}；{@code forge:} 命名空间
 * 已非推荐。方案兼容期允许双写，此处只产 {@code c:}，ModItemTags 同步切 {@code c:}）。
 *
 * <p>产物：</p>
 * <ul>
 *   <li>{@code data/c/tags/item/tools/wrench.json}：starplan:wrench（外部模组按
 *       {@code Tags.Items.TOOLS_WRENCH} 探测 GL 扳手的入口）；</li>
 *   <li>{@code data/c/tags/item/wrenches.json}：同内容（GL 自有第二判定键；
 *       两 tag 无父子关系，同值并列、互不引用）。</li>
 * </ul>
 *
 * <p>ghost_wrench / factory_wrench <b>不入</b>通用 tag：三扳手语义分派是
 * "管道=WrenchItem、无线=FactoryWrench、路由幽灵=GhostWrench"（方案 §5.6），
 * 通用 tag 只包含通用管道扳手，防止外部模组把三把扳手全吞。</p>
 */
public class GLItemTagsProvider extends ItemTagsProvider {
    /** {@code c:wrenches}（GL 自有第二判定键；tools/wrench 直接用官方常量）。 */
    private static final TagKey<Item> WRENCHES = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "wrenches"));

    public GLItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookup,
                              CompletableFuture<TagsProvider.TagLookup<Block>> blockTags,
                              ExistingFileHelper existingFileHelper) {
        super(output, lookup, blockTags, StarPlan.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.@NotNull Provider provider) {
        tag(Tags.Items.TOOLS_WRENCH).add(TagEntry.element(ModItems.WRENCH.getId()));
        tag(WRENCHES).add(TagEntry.element(ModItems.WRENCH.getId()));
    }

    @Override
    public @NotNull String getName() {
        return "GL Item Tags";
    }
}
