package com.tqls.starplan.generallogistics.client.gui;

import com.tqls.starplan.generallogistics.blocks.tileentity.RouterTileEntity;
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

public class RouterMenu extends AbstractContainerMenu {
    public static final int SLOT_COUNT = 27;
    public static final MenuType<RouterMenu> TYPE = IMenuTypeExtension.create(RouterMenu::new);
    
    private final BlockPos pos;
    private final CompoundTag config;
    private final SimpleContainer filter;
    private int direction;
    private int type;
    private int inputTransferMode;
    private int outputTransferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;

    public RouterMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), GuiPayloads.readNbt(buf), GuiPayloads.readNbt(buf));
    }

    public RouterMenu(int windowId, Inventory inv, BlockPos pos, CompoundTag config, CompoundTag machinesTag) {
        super(TYPE, windowId);
        this.pos = pos;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(27);
        this.direction = this.config.getInt("Dir");
        this.type = this.config.getInt("Type");
        this.inputTransferMode = this.config.getInt("InputMode");
        this.outputTransferMode = this.config.getInt("OutputMode");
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
                public boolean isActive() { return RouterMenu.this.filterMode == 0; }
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
        // 步骤 3.3（X6 后半，阶段 3 范围）：与 PipeMenu 同款三重判定——
        // 区块已加载 + 距离 ≤8 格 + 目标方块仍是路由器实体。
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(pos) instanceof RouterTileEntity;
    }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
    // Getters
    public BlockPos getPos() { return pos; }
    public int getDirection() { return direction; }
    public int getFilterType() { return type; }
    public int getInputTransferMode() { return inputTransferMode; }
    public int getOutputTransferMode() { return outputTransferMode; }
    public int getFilterMode() { return filterMode; }
    public boolean isBlacklist() { return blacklist; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    
    // Setters
    public void setDirection(int d) { direction = d; }
    public void setType(int t) { type = t; }
    public void setFilterMode(int m) { filterMode = m; }
    public void setBlacklist(boolean b) { blacklist = b; }
    public void setIgnoreNbt(boolean i) { ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { ignoreDurability = i; }
    public void setTransferMode(int m) { 
        if (direction == 0) inputTransferMode = m;
        else outputTransferMode = m;
    }
    
    public CompoundTag buildConfig() {
        config.putInt("Dir", direction);
        config.putInt("Type", type);
        config.putInt("InputMode", inputTransferMode);
        config.putInt("OutputMode", outputTransferMode);
        return config;
    }
}
