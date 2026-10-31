package com.tqls.starplan.generallogistics.logic;

import java.util.List;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.tags.TagKey;

/**
 * 化学（Mekanism）过滤支持，供 {@link PipeFilter#matchesChemical} 委托。
 *
 * <p>仅在 Tag 模式（{@code mode == MODE_TAG}）下按 tag 匹配；List 模式下
 * 沿用黑白名单兜底。Mekanism 相关方法（{@code getChemicalHolder().getRegisteredName()}、
 * {@code getTags()}）与旧 NeoForge 基座一致，仅在存在 Mekanism 时被调用
 * （由 {@link PipeFilter#matchesChemical} 前的守卫链保证）。</p>
 */
public final class ChemicalFilterSupport {
    private ChemicalFilterSupport() {
    }

    public static boolean matches(PipeFilter filter, ChemicalStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (filter.getMode() != PipeFilter.MODE_TAG) {
            return filter.isBlacklist();
        }
        List<String> tags = filter.getTags();
        if (tags.isEmpty()) {
            return filter.isBlacklist();
        }
        String name = stack.getChemicalHolder().getRegisteredName();
        // 参考版语义：任一 tag 命中即通过（OR）；旧实现要求全部命中（AND），多 tag 时行为反转。
        for (String tag : tags) {
            boolean hit = name.equals(tag) || stack.getTags().anyMatch((tk) -> {
                if (tk instanceof TagKey) {
                    return tk.location().toString().equals(tag);
                }
                return false;
            });
            if (hit) {
                return !filter.isBlacklist();
            }
        }
        return filter.isBlacklist();
    }
}
