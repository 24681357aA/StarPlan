package com.tqls.starplan.generallogistics.logic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import lombok.Getter;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public class PipeFilter {
    public static final int MODE_LIST = 0;
    public static final int MODE_TAG = 1;
    public static final int MAX_SLOTS = 27;
    public static final int MAX_TAGS = 5;

    @Getter
    private int mode = 0;
    @Getter
    private boolean blacklist = true;
    @Getter
    private boolean ignoreNbt = true;
    @Getter
    private boolean ignoreDurability = true;
    @Getter
    private final List<String> tags = new ArrayList<>();
    private final Object[] ghosts = new Object[27];

    public Object getGhost(int index) { return ghosts[index]; }

    public void setGhost(int index, Object ghost) {
        ghosts[index] = ghost;
    }

    public boolean matchesItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return mode == 1 ? matchesItemTag(stack) : matchesItemList(stack);
    }

    public boolean matchesFluid(FluidStack stack) {
        if (stack.isEmpty()) return false;
        return mode == 1 ? matchesFluidTag(stack) : matchesFluidList(stack);
    }

    public boolean matchesChemical(ChemicalStack stack) {
        return ChemicalFilterSupport.matches(this, stack);
    }

    private boolean matchesItemList(ItemStack stack) {
        for (Object ghost : ghosts) {
            if (ghost instanceof ItemStack g) {
                if (!g.isEmpty() && itemEquals(g, stack)) {
                    return !blacklist;
                }
            }
        }
        return blacklist;
    }

    private boolean itemEquals(ItemStack ghost, ItemStack stack) {
        if (ghost.getItem() != stack.getItem()) return false;
        if (!ignoreNbt) {
            return ghost.getComponentsPatch().equals(stack.getComponentsPatch());
        }
        return true;
    }

    private boolean matchesFluidList(FluidStack stack) {
        for (Object ghost : ghosts) {
            if (ghost instanceof FluidStack g) {
                if (!g.isEmpty() && g.getFluid() == stack.getFluid()) {
                    return !blacklist;
                }
            }
        }
        return blacklist;
    }

    private boolean matchesItemTag(ItemStack stack) {
        if (tags.isEmpty()) return blacklist;
        for (String tag : tags) {
            if (!itemHasTag(stack, tag)) return blacklist;
        }
        return !blacklist;
    }

    private boolean matchesFluidTag(FluidStack stack) {
        if (tags.isEmpty()) return blacklist;
        for (String tag : tags) {
            if (!fluidHasTag(stack, tag)) return blacklist;
        }
        return !blacklist;
    }

    private static boolean itemHasTag(ItemStack stack, String tag) {
        ResourceLocation rl = ResourceLocation.tryParse(tag);
        return rl != null && stack.is(TagKey.create(Registries.ITEM, rl));
    }

    private static boolean fluidHasTag(FluidStack stack, String tag) {
        ResourceLocation rl = ResourceLocation.tryParse(tag);
        return rl != null && stack.getFluid().builtInRegistryHolder().is(TagKey.create(Registries.FLUID, rl));
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        tag.putInt("FilterMode", mode);
        tag.putBoolean("Blacklist", blacklist);
        tag.putBoolean("IgnoreNbt", ignoreNbt);
        tag.putBoolean("IgnoreDurability", ignoreDurability);

        ListTag tagsTag = new ListTag();
        for (String s : tags) {
            tagsTag.add(StringTag.valueOf(s));
        }
        tag.put("Tags", tagsTag);

        ListTag ghostsTag = new ListTag();
        for (int i = 0; i < 27; i++) {
            CompoundTag entry = new CompoundTag();
            writeGhost(ghosts[i], entry, lookupProvider);
            ghostsTag.add(entry);
        }
        tag.put("Ghosts", ghostsTag);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        mode = tag.getInt("FilterMode");
        blacklist = !tag.contains("Blacklist") || tag.getBoolean("Blacklist");
        ignoreNbt = !tag.contains("IgnoreNbt") || tag.getBoolean("IgnoreNbt");
        ignoreDurability = !tag.contains("IgnoreDurability") || tag.getBoolean("IgnoreDurability");

        tags.clear();
        ListTag tagsTag = tag.getList("Tags", 8);
        for (int i = 0; i < tagsTag.size() && i < 5; i++) {
            tags.add(tagsTag.getString(i));
        }

        Arrays.fill(ghosts, null);
        ListTag ghostsTag = tag.getList("Ghosts", 10);
        for (int i = 0; i < ghostsTag.size() && i < 27; i++) {
            ghosts[i] = readGhost(ghostsTag.getCompound(i), lookupProvider);
        }
    }

    public static void writeGhost(Object ghost, CompoundTag out, HolderLookup.Provider lookupProvider) {
        if (ghost instanceof ItemStack stack) {
            if (!stack.isEmpty()) {
                out.putString("T", "i");
                out.put("S", stack.save(lookupProvider));
                return;
            }
        }
        if (ghost instanceof FluidStack fluid) {
            if (!fluid.isEmpty()) {
                out.putString("T", "f");
                out.put("S", fluid.save(lookupProvider));
            }
        }
    }

    public static Object readGhost(CompoundTag in, HolderLookup.Provider lookupProvider) {
        String type = in.getString("T");
        if ("i".equals(type)) {
            return ItemStack.parseOptional(lookupProvider, in.getCompound("S"));
        } else if ("f".equals(type)) {
            return FluidStack.parseOptional(lookupProvider, in.getCompound("S"));
        }
        return null;
    }
}
