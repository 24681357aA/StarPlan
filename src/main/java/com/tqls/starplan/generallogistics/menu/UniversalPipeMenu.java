package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.logic.PipeConfigSchema;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import org.jetbrains.annotations.NotNull;

/**
 * 通用管道 GUI（S4）。三套过滤器在统一 schema 下按下标 {@code Filters.0/1/2} 分组；
 * {@link #type} 表示 GUI 当前编辑的是哪一套（0 物品 / 1 流体 / 2 化学），由界面切换。
 * 构造时读取服务端现值（步骤 1.7c），{@link #stillValid} 同 {@link PipeMenu}（步骤 1.8）。
 */
public class UniversalPipeMenu extends AbstractContainerMenu {
    public static final int SLOT_COUNT = 27;
    /** GUI 介质页下标：0=物品 / 1=流体 / 2=化学（与统一 schema 的 Filters 下标一致）。 */
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_GAS = 2;
    public static final MenuType<UniversalPipeMenu> TYPE = IMenuTypeExtension.create(UniversalPipeMenu::new);

    private final BlockPos pos;
    private final Direction side;
    private final CompoundTag config;
    private final SimpleContainer filter;
    /** 当前介质页的 ghost 真相源（ItemStack/FluidStack），与镜像容器槽并存；流体 ghost 不进物品槽。 */
    private final Object[] ghosts = new Object[SLOT_COUNT];
    /** 双端构造菜单都可取到 player level 的注册表访问器（ghost 编解码需要，不能传 null）。 */
    private final net.minecraft.core.HolderLookup.Provider registryAccess;
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** 当前介质页的 Tag 模式过滤串（最多 {@link PipeFilter#MAX_TAGS} 个），随整包往返服务端。 */
    private final java.util.List<String> tags = new java.util.ArrayList<>();

    public UniversalPipeMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readEnum(Direction.class), GuiPayloads.readNbt(buf));
    }

    public UniversalPipeMenu(int windowId, Inventory inv, BlockPos pos, Direction side, CompoundTag config) {
        super(TYPE, windowId);
        this.pos = pos;
        this.side = side;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(27);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        // 步骤 1.7c：去掉对旧幽灵键 "Type" 的误读（那是 GUI 编辑中的介质下标，不是服务端数据），
        // 默认展示物品页（0）。
        this.type = 0;
        this.transferMode = PipeMenu.clampTransferMode(this.config.getInt(PipeConfigSchema.KEY_TRANSFER_MODE));
        // 从统一 schema 读当前介质页的过滤器现值
        loadFrom(this.config, this.type);

        // Filter slots (27)
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(filter, i, 8 + i % 9 * 18, 16 + i / 9 * 18) {
                @Override
                public boolean mayPlace(@NotNull ItemStack stack) { return false; }
                @Override
                public boolean mayPickup(@NotNull Player player) { return false; }
                @Override
                public boolean isActive() { return UniversalPipeMenu.this.filterMode == 0; }
            });
        }

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, 184 + row * 18));
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 240));
        }
    }

    /** 把 {@code Filters.<media>} 的现值载入菜单字段与槽位（缺失下标重置为默认，避免残留上一页的值）。 */
    private void loadFrom(CompoundTag cfg, int media) {
        CompoundTag filterTag = PipeConfigSchema.filter(cfg, media);
        this.filterMode = 0;
        this.blacklist = true;
        this.ignoreNbt = true;
        this.ignoreDurability = true;
        this.tags.clear();
        for (int i = 0; i < SLOT_COUNT; i++) {
            filter.setItem(i, ItemStack.EMPTY);
            this.ghosts[i] = null;
        }
        if (filterTag == null) {
            return;
        }
        this.filterMode = Math.max(0, Math.min(1, filterTag.getInt("FilterMode")));
        this.blacklist = !filterTag.contains("Blacklist") || filterTag.getBoolean("Blacklist");
        this.ignoreNbt = !filterTag.contains("IgnoreNbt") || filterTag.getBoolean("IgnoreNbt");
        this.ignoreDurability = !filterTag.contains("IgnoreDurability") || filterTag.getBoolean("IgnoreDurability");
        var tagsTag = filterTag.getList("Tags", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < tagsTag.size() && i < PipeFilter.MAX_TAGS; i++) {
            tags.add(tagsTag.getString(i));
        }
        var ghosts = filterTag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ghosts.size() && i < SLOT_COUNT; i++) {
            var ghost = PipeFilter.readGhost(ghosts.getCompound(i), registryAccess);
            if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                ItemStack copy = stack.copyWithCount(1);
                this.ghosts[i] = copy;
                filter.setItem(i, copy);
            } else if (ghost instanceof net.neoforged.neoforge.fluids.FluidStack fluid && !fluid.isEmpty()) {
                this.ghosts[i] = fluid.copy();
            }
        }
    }

    /** 界面切介质页时调用：先把当前页写回 config，再载入新介质页现值。 */
    public void switchType(int newType) {
        if (newType < PipeConfigSchema.MEDIA_ITEM || newType > PipeConfigSchema.MEDIA_CHEMICAL) {
            return;
        }
        if (newType == this.type) {
            return;
        }
        storeCurrentTo(this.config, this.type);
        this.type = newType;
        loadFrom(this.config, newType);
        broadcastChanges();
    }

    /** 把当前 GUI 编辑值写入 {@code cfg} 的 {@code Filters.<media>}。
     *  仅物品页（media==0）的槽容器代表 ghost 列表；流体/化学页的 ghost 是 FluidStack，
     *  无法在物品槽呈现——切页时原样保留 config 里已有的 Ghosts 列表，防止被空槽覆盖清掉。 */
    private void storeCurrentTo(CompoundTag cfg, int media) {
        CompoundTag filterTag = new CompoundTag();
        filterTag.putInt("FilterMode", Math.max(0, Math.min(1, filterMode)));
        filterTag.putBoolean("Blacklist", blacklist);
        filterTag.putBoolean("IgnoreNbt", ignoreNbt);
        filterTag.putBoolean("IgnoreDurability", ignoreDurability);
        var tagsTag = new net.minecraft.nbt.ListTag();
        for (String t : tags) {
            tagsTag.add(net.minecraft.nbt.StringTag.valueOf(t));
        }
        filterTag.put("Tags", tagsTag);
        if (media == TYPE_ITEM || media == TYPE_FLUID) {
            var ghosts = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < SLOT_COUNT; i++) {
                CompoundTag entry = new CompoundTag();
                PipeFilter.writeGhost(this.ghosts[i], entry, registryAccess);
                ghosts.add(entry);
            }
            filterTag.put("Ghosts", ghosts);
        } else {
            CompoundTag existing = PipeConfigSchema.filter(cfg, media);
            if (existing != null && existing.contains("Ghosts", net.minecraft.nbt.Tag.TAG_LIST)) {
                filterTag.put("Ghosts", existing.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND).copy());
            }
        }
        PipeConfigSchema.putFilter(cfg, media, filterTag);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 1.8：与 PipeMenu 相同的 8 格 + 管道 BE 判定。
        // 通用管道的服务端 BE 固定是 UniversalPipeTileEntity；openFilterGui 只对
        // extracting 面开 GUI，面/方块在会话中不会被更换类型。
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(pos) instanceof PipeTileEntity;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }

    // Getters
    public BlockPos getPos() { return pos; }
    public Direction getSide() { return side; }
    public int getItemType() { return type; }
    public int getTransferMode() { return transferMode; }
    public int getFilterMode() { return filterMode; }
    public boolean isBlacklist() { return blacklist; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    public CompoundTag getConfig() { return config; }
    public java.util.List<String> getTags() { return java.util.Collections.unmodifiableList(tags); }

    /** 添加 tag（去重、去空白、上限 {@link PipeFilter#MAX_TAGS}），成功返回 true。 */
    public boolean addTag(String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (tag.isEmpty() || tag.contains(" ") || tags.size() >= PipeFilter.MAX_TAGS) {
            return false;
        }
        for (String existing : tags) {
            if (existing.equalsIgnoreCase(tag)) {
                return false;
            }
        }
        tags.add(tag);
        return true;
    }

    public void removeTag(int index) {
        if (index >= 0 && index < tags.size()) {
            tags.remove(index);
        }
    }

    public boolean editTag(int index, String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (index < 0 || index >= tags.size() || tag.isEmpty() || tag.contains(" ")) {
            return false;
        }
        tags.set(index, tag);
        return true;
    }

    // Setters
    public void setType(int t) {
        switchType(t);
    }
    public void setTransferMode(int m) { transferMode = PipeMenu.clampTransferMode(m); }
    public void setFilterMode(int m) { filterMode = m; }
    public void setBlacklist(boolean b) { blacklist = b; }
    public void setIgnoreNbt(boolean i) { ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { ignoreDurability = i; }

    /** JEI ghost 录入口（物品页）：写容器槽 + 同步 config 的 Filters.0 ghost 列表。 */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        ItemStack copy = stack.copyWithCount(1);
        this.ghosts[index] = copy;
        filter.setItem(index, copy);
        // 同步到 config 的物品页 ghost 列表，保证切页/关窗时不丢
        storeCurrentTo(this.config, TYPE_ITEM);
    }

    /** JEI 流体 ghost 录入口（流体页）：写真相源 + 同步 config 流体页 ghost 列表。 */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        this.ghosts[index] = fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
        storeCurrentTo(this.config, TYPE_FLUID);
    }

    /**
     * 组装回传包：先把当前介质页写入 config（其余两页保持服务端下发时的原样），
     * 顶层带 {@code GLConfigVersion} + {@code TransferMode}（步骤 1.7a 统一 schema）。
     */
    public CompoundTag buildConfig() {
        storeCurrentTo(this.config, this.type);
        this.config.putInt(PipeConfigSchema.KEY_VERSION, PipeConfigSchema.VERSION);
        this.config.putInt(PipeConfigSchema.KEY_TRANSFER_MODE, transferMode);
        return this.config;
    }
}
