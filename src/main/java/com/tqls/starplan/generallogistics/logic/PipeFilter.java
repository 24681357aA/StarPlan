package com.tqls.starplan.generallogistics.logic;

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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * 过滤系统（List / Tag 双模式 + 黑白名单 + NBT/耐久忽略）。
 *
 * <ul>
 *   <li>List 模式：最多 {@value #MAX_SLOTS} 个 ghost 槽（{@link ItemStack}/{@link FluidStack}），
 *       命中 → 结果 {@code !blacklist}；未命中 → {@code blacklist}。</li>
 *   <li>Tag 模式：最多 {@value #MAX_TAGS} 个 tag 字符串，按 {@link TagKey} 判定。</li>
 *   <li>化学（Mekanism）委托 {@link ChemicalFilterSupport}。</li>
 * </ul>
 *
 * <p>NBT 键（沿用既有）：{@code FilterMode/Blacklist/IgnoreNbt/IgnoreDurability/Tags/Ghosts}；
 * ghost 条目 {@code {T:"i"|"f", S:...}}。1.21 用 {@code ItemStack.save/parseOptional(lookup)} 与
 * {@code FluidStack.save/parseOptional(lookup)}（NeoForge 扩展）。</p>
 */
public class PipeFilter {
    public static final int MODE_LIST = 0;
    public static final int MODE_TAG = 1;
    public static final int MAX_SLOTS = 27;
    public static final int MAX_TAGS = 5;

    private int mode = MODE_LIST;
    private boolean blacklist = true;
    private boolean ignoreNbt = true;
    private boolean ignoreDurability = true;
    private final List<String> tags = new ArrayList<>();
    private final Object[] ghosts = new Object[MAX_SLOTS];

    public int getMode() {
        return mode;
    }

    public void setMode(int mode) {
        // 步骤 4.9（X32）：FilterMode 钳位到 [0,1]——非法值（损坏 NBT/越权包）落到 LIST。
        this.mode = (mode == MODE_TAG) ? MODE_TAG : MODE_LIST;
    }

    public boolean isBlacklist() {
        return blacklist;
    }

    public void setBlacklist(boolean blacklist) {
        this.blacklist = blacklist;
    }

    public boolean isIgnoreNbt() {
        return ignoreNbt;
    }

    public void setIgnoreNbt(boolean ignoreNbt) {
        this.ignoreNbt = ignoreNbt;
    }

    public boolean isIgnoreDurability() {
        return ignoreDurability;
    }

    public void setIgnoreDurability(boolean ignoreDurability) {
        this.ignoreDurability = ignoreDurability;
    }

    public List<String> getTags() {
        return tags;
    }

    public Object getGhost(int index) {
        return ghosts[index];
    }

    public void setGhost(int index, Object ghost) {
        ghosts[index] = ghost;
    }

    // ---- 匹配 ----

    public boolean matchesItem(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return mode == MODE_TAG ? matchesItemTag(stack) : matchesItemList(stack);
    }

    public boolean matchesFluid(FluidStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return mode == MODE_TAG ? matchesFluidTag(stack) : matchesFluidList(stack);
    }

    public boolean matchesChemical(ChemicalStack stack) {
        return ChemicalFilterSupport.matches(this, stack);
    }

    private boolean matchesItemList(ItemStack stack) {
        for (Object ghost : ghosts) {
            if (ghost instanceof ItemStack g && !g.isEmpty() && itemEquals(g, stack)) {
                return !blacklist;
            }
        }
        return blacklist;
    }

    private boolean itemEquals(ItemStack ghost, ItemStack stack) {
        if (ghost.getItem() != stack.getItem()) {
            return false;
        }
        if (!ignoreNbt) {
            // 1.21 组件模型：直接比较组件 patch（与旧 NeoForge 基座一致，不引用 DataComponents）
            return ghost.getComponentsPatch().equals(stack.getComponentsPatch());
        }
        return true;
    }
    private boolean matchesFluidList(FluidStack stack) {
        for (Object ghost : ghosts) {
            if (ghost instanceof FluidStack g && !g.isEmpty() && g.getFluid() == stack.getFluid()
                    && (ignoreNbt || Objects.equals(g.getComponentsPatch(), stack.getComponentsPatch()))) {
                return !blacklist;
            }
        }
        return blacklist;
    }

    private boolean matchesItemTag(ItemStack stack) {
        if (tags.isEmpty()) {
            return blacklist;
        }
        for (String tag : tags) {
            if (!itemHasTag(stack, tag)) {
                return blacklist;
            }
        }
        return !blacklist;
    }

    private boolean matchesFluidTag(FluidStack stack) {
        if (tags.isEmpty()) {
            return blacklist;
        }
        for (String tag : tags) {
            if (!fluidHasTag(stack, tag)) {
                return blacklist;
            }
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

    // ---- NBT（1.21 带 HolderLookup.Provider）----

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
        for (int i = 0; i < MAX_SLOTS; i++) {
            CompoundTag entry = new CompoundTag();
            writeGhost(ghosts[i], entry, lookupProvider);
            ghostsTag.add(entry);
        }
        tag.put("Ghosts", ghostsTag);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider lookupProvider) {
        // 步骤 4.9（X32）：读档钳位——getInt 缺键返回 0（LIST，兼容旧档），
        // 损坏/越权值经 setMode 落回 LIST。
        setMode(tag.getInt("FilterMode"));
        blacklist = !tag.contains("Blacklist") || tag.getBoolean("Blacklist");
        ignoreNbt = !tag.contains("IgnoreNbt") || tag.getBoolean("IgnoreNbt");
        ignoreDurability = !tag.contains("IgnoreDurability") || tag.getBoolean("IgnoreDurability");

        tags.clear();
        ListTag tagsTag = tag.getList("Tags", 8);
        for (int i = 0; i < tagsTag.size() && i < MAX_TAGS; i++) {
            tags.add(tagsTag.getString(i));
        }

        Arrays.fill(ghosts, null);
        ListTag ghostsTag = tag.getList("Ghosts", 10);
        for (int i = 0; i < ghostsTag.size() && i < MAX_SLOTS; i++) {
            ghosts[i] = readGhost(ghostsTag.getCompound(i), lookupProvider);
        }
    }

    public static void writeGhost(Object ghost, CompoundTag out, HolderLookup.Provider lookupProvider) {
        if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
            out.putString("T", "i");
            out.put("S", stack.save(lookupProvider));
            return;
        }
        if (ghost instanceof FluidStack fluid && !fluid.isEmpty()) {
            out.putString("T", "f");
            out.put("S", fluid.save(lookupProvider));
        }
    }

    public static Object readGhost(CompoundTag in, HolderLookup.Provider lookupProvider) {
        String type = in.getString("T");
        if ("i".equals(type)) {
            return ItemStack.parseOptional(lookupProvider, in.getCompound("S"));
        }
        if ("f".equals(type)) {
            return FluidStack.parseOptional(lookupProvider, in.getCompound("S"));
        }
        return null;
    }
}
