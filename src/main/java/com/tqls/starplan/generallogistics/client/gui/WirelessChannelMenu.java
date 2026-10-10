package com.tqls.starplan.generallogistics.client.gui;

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
        this.type = this.config.getInt("Type");
        this.transferMode = this.config.getInt("Mode");
        this.filterMode = 0;
        this.blacklist = true;
        this.ignoreNbt = true;
        this.ignoreDurability = true;
        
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
    public boolean stillValid(@NotNull Player player) { return true; }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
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
    
    public CompoundTag buildConfig() {
        config.putInt("Type", type);
        config.putInt("Mode", transferMode);
        return config;
    }
}
