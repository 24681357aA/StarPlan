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

public class WirelessChannelMenu extends AbstractContainerMenu implements com.tqls.starplan.generallogistics.menu.TagHost {
    /**
     * 三期 AE2 风格重设计：过滤槽 16 格（8×2，与 GLTagEditor ghost 录入网格
     * GHOST_COLS×GHOST_ROWS 及一期 PipeMenu 决策一致）。服务端 PipeFilter.MAX_SLOTS
     * 仍为 27——旧 payload 的 Ghosts 17..27 条目在装载时被自然截断、回传只写 16 条，
     * 服务端 loadPartial「键存在即 clear+读」会一并清掉旧高位条目（任务授权的兼容截断）。
     */
    public static final int SLOT_COUNT = 16;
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
    private final com.tqls.starplan.generallogistics.menu.TagList tags = new com.tqls.starplan.generallogistics.menu.TagList();
    /**
     * P-12：ghost 真相源（对照 PipeMenu.ghosts[]）——流体/化学 ghost 无法在物品槽呈现，
     * 容器只做物品 ghost 的镜像渲染，序列化以本数组为准，防止关窗时把非物品 ghost 覆盖清掉。
     */
    private final Object[] ghosts = new Object[SLOT_COUNT];
    /**
     * 方案 A（2026-11-28）：16 个 ghost 过滤槽的引用——切到「面列表」页时把它们从
     * {@code menu.slots} 真正移除，切回过滤页再加回，使槽框彻底消失（而非只靠 isActive
     * 挡交互 + 盖板遮挡）。
     */
    private final Slot[] filterSlots = new Slot[SLOT_COUNT];
    /** 当前 16 格是否已挂载在 slots 里（避免重复 add/remove）。 */
    private boolean filterSlotsAttached = true;

    public WirelessChannelMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readInt(), GuiPayloads.readNbt(buf));
    }

    public WirelessChannelMenu(int windowId, Inventory inv, BlockPos managerPos, int channel, CompoundTag config) {
        super(TYPE, windowId);
        this.managerPos = managerPos;
        this.channel = channel;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(SLOT_COUNT);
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
        
        // Filter slots（三期：16 格 8×2 @(8,16)，与 wireless_channel.png / Screen 常量三处同步）
        // 2026-11-28 方案 A：这 16 格与「面列表」共用同一块区域（均从 y=16 起），原先无条件
        // addSlot + isActive() 只挡交互、不挡绘制，切到面列表页时格子仍会画出来（盖板盖不全）。
        // 改为保留引用，切页时真正把槽从 menu.slots 移除/加回，槽框随之消失。
        for (int i = 0; i < SLOT_COUNT; i++) {
            Slot s = new Slot(filter, i, 8 + i % 8 * 18, 16 + i / 8 * 18) {
                @Override
                public boolean mayPlace(@NotNull ItemStack stack) { return false; }
                @Override
                public boolean mayPickup(@NotNull Player player) { return false; }
            };
            this.filterSlots[i] = s;
            addSlot(s);
        }
        
        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, 132 + row * 18));
            }
        }
        
        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 184));
        }
    }

    /**
     * 方案 A（2026-11-28）：切页时挂载/卸载 16 个 ghost 过滤槽。
     *
     * <p>背景：这 16 格与「面列表」共用同一块区域（都从 y=16 开始）。原先无条件 addSlot +
     * {@code Slot.isActive()} 只挡「可交互」不挡「可绘制」，切到面列表页时格子边框仍会露出来
     * （盖板盖不全）。现在直接把 Slot 从 {@code slots} 里增删，槽框彻底消失。</p>
     *
     * <p>注意：只增删 {@code slots} 列表，玩家背包/热键槽（后 36 个）不受影响；
     * {@code filter} 容器本身与 {@code ghosts} 真相源保持不动，数据不丢。</p>
     *
     * @param show true=显示过滤格（挂载）；false=显示面列表（卸载）
     */
    public void setFilterSlotsVisible(boolean show) {
        if (show == this.filterSlotsAttached) {
            return;   // 状态一致，避免重复 add/remove 打乱 slots 顺序
        }
        if (show) {
            // 加回时必须插到「玩家背包之前」，保持 filter(0..15) → inv(16..51) 的原有顺序。
            int at = Math.min(SLOT_COUNT, this.slots.size());
            for (int i = 0; i < SLOT_COUNT; i++) {
                this.slots.add(at + i, this.filterSlots[i]);
            }
        } else {
            for (Slot s : this.filterSlots) {
                this.slots.remove(s);
            }
        }
        this.filterSlotsAttached = show;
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
        tags.loadFrom(filterTag);
    }

    public java.util.List<String> getTags() {
        return tags.get();
    }

    /** 添加 tag（去重、去空白、上限 {@link com.tqls.starplan.generallogistics.logic.PipeFilter#MAX_TAGS}），成功返回 true。 */
    public boolean addTag(String raw) {
        return tags.add(raw);
    }

    public void removeTag(int index) {
        tags.remove(index);
    }

    public boolean editTag(int index, String raw) {
        return tags.edit(index, raw);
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
        tags.saveTo(filterTag);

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
