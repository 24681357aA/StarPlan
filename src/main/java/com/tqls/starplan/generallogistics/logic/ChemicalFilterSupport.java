package com.tqls.starplan.generallogistics.logic;

import java.util.List;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.tags.TagKey;

public final class ChemicalFilterSupport {
    private ChemicalFilterSupport() {
    }

    public static boolean matches(PipeFilter filter, ChemicalStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (filter.getMode() != 1) {
            return filter.isBlacklist();
        }
        List<String> tags = filter.getTags();
        if (tags.isEmpty()) {
            return filter.isBlacklist();
        }
        String name = stack.getChemicalHolder().getRegisteredName();
        for (String tag : tags) {
            boolean hit = name.equals(tag) || stack.getTags().anyMatch((tk) -> {
                if (tk instanceof TagKey) {
                    return tk.location().toString().equals(tag);
                }
                return false;
            });
            if (!hit) return filter.isBlacklist();
        }
        return !filter.isBlacklist();
    }
}
