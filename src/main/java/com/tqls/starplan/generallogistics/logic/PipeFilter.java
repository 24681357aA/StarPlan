package com.tqls.starplan.generallogistics.logic;

import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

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
    /**
     * ghost 槽上限（2026-11-28：27 → 128）。
     *
     * <p>与 {@code PipeMenu.SLOT_COUNT} 对齐（16 行 × 8 列 = 128）。管道/通用管道/路由器
     * 共用本常量；无线频道仍只挂 16 格，用前 16 个条目。</p>
     *
     * <p><b>旧存档兼容</b>：读取侧全部是 {@code i < ghostsTag.size() && i < MAX_SLOTS}，
     * 旧档 27 条 → 只填前 27，其余为空，不崩。</p>
     */
    public static final int MAX_SLOTS = 128;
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

    /**
     * 是否存有过滤内容（P-2 / RC-9：{@code PipeTileEntity.hasReasonToStay} 据此保留 BE，
     * 防关抽取后配置丢失）。tags 非空或任一 ghost 非空即 true；模式位/黑白名单不算内容。
     */
    public boolean hasContent() {
        if (tags != null && !tags.isEmpty()) {
            return true;
        }
        if (ghosts != null) {
            for (Object ghost : ghosts) {
                switch (ghost) {
                    case null -> {
                        continue;
                    }
                    case ItemStack g when g.isEmpty() -> {
                        continue;
                    }
                    case FluidStack f when f.isEmpty() -> {
                        continue;
                    }
                    default -> {
                    }
                }
                return true;
            }
        }
        return false;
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
            // 1.21 组件模型：ignoreDurability 时剥离 DAMAGE 组件后再比（参考版 withoutDamage 语义）
            if (ignoreDurability) {
                DataComponentPatch g = ghost.getComponentsPatch().forget(t -> t == DataComponents.DAMAGE);
                DataComponentPatch s = stack.getComponentsPatch().forget(t -> t == DataComponents.DAMAGE);
                return g.equals(s);
            }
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
        // 参考版语义：任一 tag 命中即通过（OR）。旧实现要求全部命中（AND），多 tag 时行为反转。
        for (String tag : tags) {
            if (itemHasTag(stack, tag)) {
                return !blacklist;
            }
        }
        return blacklist;
    }

    private boolean matchesFluidTag(FluidStack stack) {
        if (tags.isEmpty()) {
            return blacklist;
        }
        // 参考版语义：任一 tag 命中即通过（OR）。
        for (String tag : tags) {
            if (fluidHasTag(stack, tag)) {
                return !blacklist;
            }
        }
        return blacklist;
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
        int lastNonEmpty = -1;
        for (int i = 0; i < MAX_SLOTS; i++) {
            CompoundTag entry = new CompoundTag();
            writeGhost(ghosts[i], entry, lookupProvider);
            ghostsTag.add(entry);
            if (!entry.isEmpty()) {
                lastNonEmpty = i;
            }
        }
        // M-1：只保留到最后一个非空槽 + 1（空 filter 存 0 条），避免每 filter 写 128 条空占位；
        // 读侧按 i < size 截断，天然向后兼容。
        while (ghostsTag.size() > lastNonEmpty + 1) {
            ghostsTag.removeLast();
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

    /**
     * 问题12（P-12 / RC-15 止血）：GUI 回传专用<b>部分加载</b>——与 {@link #load} 的语义差异：
     * <ul>
     *   <li>4 开关 {@code contains} 才写（缺键 = 无意图，现值不动）；</li>
     *   <li>Tags/Ghosts <b>键存在才 clear+读</b>——空列表 = 故意清空的合法表达，缺键 = 现值保留；</li>
     *   <li>{@code load} 是 BE 主档全量加载（读档时完整 schema 是不变式），<b>仅 GUI 回传路径
     *       走本方法</b>——两处调用点注释交叉指明，防将来误换（误换 = RC-15 关窗清数据复发）。</li>
     * </ul>
     */
    public void loadPartial(CompoundTag tag, @Nullable HolderLookup.Provider lookupProvider) {
        if (tag.contains("FilterMode")) {
            setMode(tag.getInt("FilterMode"));
        }
        if (tag.contains("Blacklist")) {
            blacklist = tag.getBoolean("Blacklist");
        }
        if (tag.contains("IgnoreNbt")) {
            ignoreNbt = tag.getBoolean("IgnoreNbt");
        }
        if (tag.contains("IgnoreDurability")) {
            ignoreDurability = tag.getBoolean("IgnoreDurability");
        }
        if (tag.contains("Tags", Tag.TAG_LIST)) {
            tags.clear();
            ListTag tagsTag = tag.getList("Tags", 8);
            for (int i = 0; i < tagsTag.size() && i < MAX_TAGS; i++) {
                tags.add(tagsTag.getString(i));
            }
        }
        if (tag.contains("Ghosts", Tag.TAG_LIST)) {
            Arrays.fill(ghosts, null);
            ListTag ghostsTag = tag.getList("Ghosts", 10);
            for (int i = 0; i < ghostsTag.size() && i < MAX_SLOTS; i++) {
                ghosts[i] = readGhost(ghostsTag.getCompound(i), lookupProvider);
            }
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
            return;
        }
        if (ghost instanceof ChemicalStack chem && !chem.isEmpty()) {
            // 化学分支（Mekanism，PipeFilter 既有 mek 引用状态）：save 经 CODEC
            // 产物实际是 CompoundTag（签名 Tag，instanceof 防御非 map 形态）。
            out.putString("T", "c");
            Tag saved = chem.save(lookupProvider);
            if (saved instanceof CompoundTag ct) {
                out.put("S", ct);
            }
        }
    }

    public static Object readGhost(CompoundTag in, HolderLookup.Provider lookupProvider) {
        String type = in.getString("T");
        return switch (type) {
            case "i" -> ItemStack.parseOptional(lookupProvider, in.getCompound("S"));
            case "f" -> FluidStack.parseOptional(lookupProvider, in.getCompound("S"));
            case "c" -> ChemicalStack.parseOptional(lookupProvider, in.getCompound("S"));
            default -> null;
        };
    }

    /**
     * 软依赖助手（供 menu 包在<b>不 import mekanism 类型</b>的前提下载入化学 ghost）：
     * 仅当 {@code ghost} 为非空 Mek ChemicalStack 时返回其副本，否则 null。
     */
    public static Object copyChemicalGhost(Object ghost) {
        if (ghost instanceof ChemicalStack chem && !chem.isEmpty()) {
            return chem.copy();
        }
        return null;
    }
}
