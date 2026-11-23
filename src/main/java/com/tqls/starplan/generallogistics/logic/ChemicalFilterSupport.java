package com.tqls.starplan.generallogistics.logic;

import java.util.List;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.tags.TagKey;

/**
 * 化学（Mekanism）过滤支持，供 {@link PipeFilter#matchesChemical} 委托。
 *
 * <p>Tag 模式（{@code mode == MODE_TAG}）按 tag 匹配；List 模式按 ghost 槽里的
 * 化学条目匹配（同 {@code PipeFilter.matchesFluidList} 语义：介质种类相同即命中，
 * 不比数量）。Mekanism 相关方法（{@code getChemicalHolder().getRegisteredName()}、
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
            return matchesList(filter, stack);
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

    /** List 模式：ghost 槽里的化学条目按介质种类匹配（getGhost 经 PipeFilter 公开访问，不引 ghost 数组本体）。 */
    private static boolean matchesList(PipeFilter filter, ChemicalStack stack) {
        for (int i = 0; i < PipeFilter.MAX_SLOTS; i++) {
            Object ghost = filter.getGhost(i);
            if (ghost instanceof ChemicalStack g && !g.isEmpty() && g.getChemical() == stack.getChemical()) {
                return !filter.isBlacklist();
            }
        }
        return filter.isBlacklist();
    }
}
