package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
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

public class WirelessChannelMenu extends AbstractContainerMenu {
    public static final int SLOT_COUNT = 27;
    public static final MenuType<WirelessChannelMenu> TYPE = IMenuTypeExtension.create(WirelessChannelMenu::new);
    
    private final BlockPos managerPos;
    private final int channel;
    private final CompoundTag config;
    private final SimpleContainer filter;
    /** P-12：双端构造菜单都可取到 player level 的注册表访问器（ghost 编解码需要）。 */
    private final net.minecraft.core.HolderLookup.Provider registryAccess;
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** P-12：Tag 过滤串真相源（随整包往返服务端），对照 PipeMenu.tags。 */
    private final java.util.List<String> tags = new java.util.ArrayList<>();
    /**
     * P-12：ghost 真相源（对照 PipeMenu.ghosts[]）——流体/化学 ghost 无法在物品槽呈现，
     * 容器只做物品 ghost 的镜像渲染，序列化以本数组为准，防止关窗时把非物品 ghost 覆盖清掉。
     */
    private final Object[] ghosts = new Object[SLOT_COUNT];

    public WirelessChannelMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readInt(), GuiPayloads.readNbt(buf));
    }

    public WirelessChannelMenu(int windowId, Inventory inv, BlockPos managerPos, int channel, CompoundTag config) {
        super(TYPE, windowId);
        this.managerPos = managerPos;
        this.channel = channel;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(27);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        // 阶段 3 偏差 3 收尾 + 问题12（P-12/RC-15）：从服务端现值初始化过滤器/黑白名单，
        // 并补 tags + ghosts 真相源装载（对照 PipeMenu.loadTags/loadGhosts）——
        // 此前只读 4 开关，tags/ghosts 现值根本没进 Menu，即使 buildConfig 补键也是凭空清空。
        // payload 唯一生产者是 WirelessManagerTileEntity.getChannelConfigNbt(channel)
        // （{Channel, Filters.0/1/2, Mode, Faces}），缺 Filters.0 时保持旧默认值。
        // P0-1：先解析 type，读取侧按「当前介质下标」取过滤器——
        // 此前恒读 "0"，导致流体/气体页显示的是物品过滤器。
        this.type = Math.max(0, Math.min(2, this.config.contains("Type") ? this.config.getInt("Type") : 0));
        CompoundTag itemFilter = this.config.getCompound("Filters").getCompound(String.valueOf(this.type));
        if (!itemFilter.isEmpty()) {
            this.filterMode = Math.max(0, Math.min(1, itemFilter.getInt("FilterMode")));
            this.blacklist = !itemFilter.contains("Blacklist") || itemFilter.getBoolean("Blacklist");
            this.ignoreNbt = !itemFilter.contains("IgnoreNbt") || itemFilter.getBoolean("IgnoreNbt");
            this.ignoreDurability = !itemFilter.contains("IgnoreDurability") || itemFilter.getBoolean("IgnoreDurability");
            loadTags(itemFilter);
            loadGhosts(itemFilter);
        }
        // （type 已在读取过滤器之前解析，见上方 P0-1）
        this.transferMode = Math.max(0, Math.min(2, this.config.contains("Mode") ? this.config.getInt("Mode") : 0));
        
        // Filter slots (27)
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(filter, i, 8 + i % 9 * 18, 16 + i / 9 * 18) {
                @Override
                public boolean mayPlace(@NotNull ItemStack stack) { return false; }
                @Override
                public boolean mayPickup(@NotNull Player player) { return false; }
                @Override
                public boolean isActive() { return WirelessChannelMenu.this.filterMode == 0; }
            });
        }
        
        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, 138 + row * 18));
            }
        }
        
        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 194));
        }
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 3.3（X6 后半，阶段 3 范围）：区块已加载 + 距离 ≤8 格 + 目标仍是无线管理器实体。
        Level level = player.level();
        if (!level.isLoaded(managerPos)) {
            return false;
        }
        if (player.distanceToSqr(managerPos.getX() + 0.5D, managerPos.getY() + 0.5D, managerPos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(managerPos) instanceof WirelessManagerTileEntity;
    }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
    /**
     * JEI ghost 录入口（问题12 P-12：对照 PipeMenu.setGhostItem 改「写真相源 + 镜像槽渲染」——
     * 旧实现只写镜像槽，关窗整包无从序列化 =「只渲染不保存」）。
     */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        ItemStack copy = stack.copyWithCount(1);
        this.ghosts[index] = copy;
        filter.setItem(index, copy);
    }

    /** JEI 流体 ghost 录入口：写真相源，镜像物品槽置空。 */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        this.ghosts[index] = fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
    }

    public Object getGhost(int index) {
        return (index >= 0 && index < SLOT_COUNT) ? ghosts[index] : null;
    }

    private void loadGhosts(CompoundTag filterTag) {
        var ghostsTag = filterTag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ghostsTag.size() && i < SLOT_COUNT; i++) {
            Object ghost = com.tqls.starplan.generallogistics.logic.PipeFilter.readGhost(ghostsTag.getCompound(i), registryAccess);
            if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                this.ghosts[i] = stack.copyWithCount(1);
                filter.setItem(i, (ItemStack) this.ghosts[i]);
            } else if (ghost instanceof net.neoforged.neoforge.fluids.FluidStack fluid && !fluid.isEmpty()) {
                this.ghosts[i] = fluid.copy();
            }
        }
    }

    private void loadTags(CompoundTag filterTag) {
        tags.clear();
        var list = filterTag.getList("Tags", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < list.size() && i < com.tqls.starplan.generallogistics.logic.PipeFilter.MAX_TAGS; i++) {
            tags.add(list.getString(i));
        }
    }

    public java.util.List<String> getTags() {
        return java.util.Collections.unmodifiableList(tags);
    }

    /** 添加 tag（去重、去空白、上限 {@link com.tqls.starplan.generallogistics.logic.PipeFilter#MAX_TAGS}），成功返回 true。 */
    public boolean addTag(String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (tag.isEmpty() || tag.contains(" ") || tags.size() >= com.tqls.starplan.generallogistics.logic.PipeFilter.MAX_TAGS) {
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

    // Getters
    public BlockPos getManagerPos() { return managerPos; }
    public int getChannel() { return channel; }
    public CompoundTag getConfig() { return config; }
    public int getItemType() { return type; }
    public int getTransferMode() { return transferMode; }
    public int getFilterMode() { return filterMode; }
    public boolean isBlacklist() { return blacklist; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    
    // Setters
    public void setType(int t) { type = t; }
    public void setTransferMode(int m) { transferMode = m; }
    public void setFilterMode(int m) { filterMode = m; }
    public void setBlacklist(boolean b) { blacklist = b; }
    public void setIgnoreNbt(boolean i) { ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { ignoreDurability = i; }
    
    /**
     * 组装回传包（问题12 P-12：键完备性契约——编辑域全集回传，空也要写空列表 = 故意清空）。
     * 服务端消费方 {@code WirelessManagerTileEntity.applyChannelConfig(channel, cfg)}
     * 走 {@code PipeFilter.loadPartial}（缺子键跳过、键存在即完整意图）。
     * Ghosts 以真相源 {@link #ghosts} 序列化（含流体 ghost，与容器槽镜像无关）；
     * Tags 以真相源 {@link #tags} 序列化——空 GUI 开/关窗原样往返 = 零副作用。
     */
    public CompoundTag buildConfig() {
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
        var ghostsTag = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag entry = new CompoundTag();
            // 以真相源 ghosts[] 序列化（保留流体 ghost），不是容器槽
            com.tqls.starplan.generallogistics.logic.PipeFilter.writeGhost(this.ghosts[i], entry, registryAccess);
            ghostsTag.add(entry);
        }
        filterTag.put("Ghosts", ghostsTag);
        CompoundTag filters = new CompoundTag();
        // P0-1：按当前介质类型写下标——此前恒写 "0"，导致在流体/气体页编辑时覆盖物品过滤器，
        // 且 Filters.1/Filters.2 永不被写入（流体/气体过滤器实际无法配置）。
        filters.put(String.valueOf(type), filterTag);
        CompoundTag out = new CompoundTag();
        out.putInt("Channel", channel);
        out.put("Filters", filters);
        out.putInt("Mode", Math.max(0, Math.min(2, transferMode)));
        // 遗留项 A8：介质焦点态随整包往返（此前 payload 无 Type 键 = 死键恒 0）。
        // 服务端 applyChannelConfig 不消费 Type（GUI 焦点态不落库）。
        out.putInt("Type", Math.max(0, Math.min(2, type)));
        return out;
    }
}
