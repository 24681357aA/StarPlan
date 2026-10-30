package com.tqls.starplan.generallogistics.tags;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * GL 物品 tag 键（阶段 2 步骤 2.5，X21：命名空间 {@code forge:} → {@code c:}）。
 *
 * <p>NeoForge 21.1 官方常量 {@code Tags.Items.TOOLS_WRENCH} 解析为 {@code c:tools/wrench}，
 * 外部模组接入路径走 {@code c:}；datagen 产物（GLItemTagsProvider）与键位对齐：</p>
 * <ul>
 *   <li>{@code c:tools/wrench}（官方通用扳手 tag）；</li>
 *   <li>{@code c:wrenches}（GL 自有第二判定键）。</li>
 * </ul>
 * <p>历史：1fc6b34 基线用 {@code forge:wrenches}/{@code forge:tools/wrench}，tag 数据文件
 * 不存在（判定恒 false，P1c）；阶段 1 isWrench 改"类判定+tag 判定并存"后 tag 才有真实
 * 消费意义，阶段 2 起 tag 文件与键位一并落到 {@code c:}。</p>
 */
public class ModItemTags {
    /** {@code c:wrenches}（GL 自有；数据文件由 GLItemTagsProvider 生成）。 */
    public static final TagKey<Item> WRENCHES_TAG = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "wrenches"));
    /** {@code c:tools/wrench}（官方 {@code Tags.Items.TOOLS_WRENCH} 同位；数据文件由 GLItemTagsProvider 生成）。 */
    public static final TagKey<Item> WRENCH_TAG = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));
}
