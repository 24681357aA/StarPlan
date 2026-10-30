package com.tqls.starplan.generallogistics.client.gui;

import com.tqls.starplan.generallogistics.blocks.tileentity.WirelessManagerTileEntity;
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
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;

    public WirelessChannelMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readInt(), GuiPayloads.readNbt(buf));
    }

    public WirelessChannelMenu(int windowId, Inventory inv, BlockPos managerPos, int channel, CompoundTag config) {
        super(TYPE, windowId);
        this.managerPos = managerPos;
        this.channel = channel;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(27);
        // 阶段 3 偏差 3 收尾（本任务补充项 1）：从服务端现值初始化过滤器/黑白名单。
        // payload 唯一生产者是 WirelessManagerTileEntity.getChannelConfigNbt(channel)
        // （{Channel, Filters.0/1/2, Mode, Faces}），缺 Filters.0 时保持旧默认值。
        CompoundTag itemFilter = this.config.getCompound("Filters").getCompound("0");
        if (!itemFilter.isEmpty()) {
            this.filterMode = Math.max(0, Math.min(1, itemFilter.getInt("FilterMode")));
            this.blacklist = !itemFilter.contains("Blacklist") || itemFilter.getBoolean("Blacklist");
            this.ignoreNbt = !itemFilter.contains("IgnoreNbt") || itemFilter.getBoolean("IgnoreNbt");
            this.ignoreDurability = !itemFilter.contains("IgnoreDurability") || itemFilter.getBoolean("IgnoreDurability");
        }
        this.type = Math.max(0, Math.min(2, this.config.contains("Type") ? this.config.getInt("Type") : 0));
        this.transferMode = Math.max(0, Math.min(2, this.config.contains("Mode") ? this.config.getInt("Mode") : 0));
        
        // Filter slots (27)
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(filter, i, 47 + i % 9 * 18, 116 + i / 9 * 18) {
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
                addSlot(new Slot(inv, 9 + col + row * 9, 47 + col * 18, 282 + row * 18));
            }
        }
        
        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 47 + col * 18, 338));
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
    
    /** JEI ghost 录入口（对照 PipeMenu.setGhostItem）：写镜像槽渲染（ghost 真相源=整包回传）。 */
    public void setGhostItem(int index, ItemStack stack) {
        if (index >= 0 && index < SLOT_COUNT) {
            filter.setItem(index, stack.copyWithCount(1));
        }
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
     * 阶段 3 偏差 3 收尾（本任务补充项 1）：组装回传包。
     * 服务端消费方 {@code WirelessManagerTileEntity.applyChannelConfig(channel, cfg)}
     * 读 {@code Filters.<0/1/2>} 子表（FilterMode/Blacklist/IgnoreNbt/IgnoreDurability）
     * 与 {@code Mode}（钳位 0..2）——此处按同一 schema 写回物品页（Filters.0）现值。
     * ghost 槽（mayPlace=false 27 格）当前无录入路径（JEI handler 占位），整包不携带
     * Ghosts 键；applyChannelConfig 对缺键子表跳过（不重置），服务端 Faces/其余媒体
     * 过滤不受本次回传影响。
     */
    public CompoundTag buildConfig() {
        CompoundTag filterTag = new CompoundTag();
        filterTag.putInt("FilterMode", Math.max(0, Math.min(1, filterMode)));
        filterTag.putBoolean("Blacklist", blacklist);
        filterTag.putBoolean("IgnoreNbt", ignoreNbt);
        filterTag.putBoolean("IgnoreDurability", ignoreDurability);
        CompoundTag filters = new CompoundTag();
        filters.put("0", filterTag);
        CompoundTag out = new CompoundTag();
        out.putInt("Channel", channel);
        out.put("Filters", filters);
        out.putInt("Mode", Math.max(0, Math.min(2, transferMode)));
        return out;
    }
}
