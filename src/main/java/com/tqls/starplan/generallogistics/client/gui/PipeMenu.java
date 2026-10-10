package com.tqls.starplan.generallogistics.client.gui;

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
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import org.jetbrains.annotations.NotNull;

public class PipeMenu extends AbstractContainerMenu {
    public static final int SLOT_COUNT = 27;
    public static final MenuType<PipeMenu> TYPE = IMenuTypeExtension.create(PipeMenu::new);
    
    private final BlockPos pos;
    private final Direction side;
    private final SimpleContainer filter;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;

    public PipeMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readEnum(Direction.class), GuiPayloads.readNbt(buf));
    }

    public PipeMenu(int windowId, Inventory inv, BlockPos pos, Direction side, CompoundTag config) {
        super(TYPE, windowId);
        this.pos = pos;
        this.side = side;
        this.filter = new SimpleContainer(27);
        this.filterMode = 0;
        this.blacklist = true;
        this.ignoreNbt = true;
        this.ignoreDurability = true;
        this.transferMode = 0;
        
        // Filter slots (27)
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(filter, i, 47 + i % 9 * 18, 116 + i / 9 * 18) {
                @Override
                public boolean mayPlace(@NotNull ItemStack stack) { return false; }
                @Override
                public boolean mayPickup(@NotNull Player player) { return false; }
                @Override
                public boolean isActive() { return PipeMenu.this.filterMode == 0; }
            });
        }
        
        // Player inventory (3 rows of 9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 47 + col * 18, 282 + row * 18));
            }
        }
        
        // Hotbar (1 row of 9)
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 47 + col * 18, 338));
        }
    }

    @Override
    public boolean stillValid(@NotNull Player player) { return true; }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
    // Getters/Setters
    public BlockPos getPos() { return pos; }
    public Direction getSide() { return side; }
    public SimpleContainer getFilter() { return filter; }
    public int getFilterMode() { return filterMode; }
    public void setFilterMode(int mode) { filterMode = mode; }
    public boolean isBlacklist() { return blacklist; }
    public void setBlacklist(boolean bl) { blacklist = bl; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public void setIgnoreNbt(boolean ign) { ignoreNbt = ign; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public void setIgnoreDurability(boolean ign) { ignoreDurability = ign; }
    public int getTransferMode() { return transferMode; }
    public void setTransferMode(int mode) { transferMode = mode; }
}
