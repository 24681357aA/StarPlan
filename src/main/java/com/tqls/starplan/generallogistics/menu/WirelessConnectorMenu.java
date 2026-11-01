package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.WirelessConnectorTileEntity;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class WirelessConnectorMenu extends AbstractContainerMenu {
    public static final MenuType<WirelessConnectorMenu> TYPE = IMenuTypeExtension.create(WirelessConnectorMenu::new);
    
    private final BlockPos pos;
    private String channel;
    private final List<String> channels = new ArrayList<>();

    public WirelessConnectorMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        super(TYPE, windowId);
        BlockPos p = buf.readBlockPos();
        CompoundTag tag = GuiPayloads.readNbt(buf);
        this.pos = p;
        this.channel = tag == null ? "" : tag.getString("C");
        if (tag != null && tag.contains("L", net.minecraft.nbt.Tag.TAG_LIST)) {
            ListTag list = tag.getList("L", net.minecraft.nbt.Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                this.channels.add(list.getString(i));
            }
        }
        addPlayerSlots(inv);
    }

    public WirelessConnectorMenu(int windowId, Inventory inv, BlockPos pos, String channel, List<String> channels) {
        super(TYPE, windowId);
        this.pos = pos;
        this.channel = channel == null ? "" : channel;
        if (channels != null) {
            this.channels.addAll(channels);
        }
        addPlayerSlots(inv);
    }

    /** 恢复玩家背包 + 热键槽（176×166 标准布局，EMI 可正常贴靠）。 */
    private void addPlayerSlots(Inventory inv) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, 141 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 199));
        }
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 3.3（X6 后半，阶段 3 范围）：区块已加载 + 距离 ≤8 格 + 目标仍是无线连接器实体。
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(pos) instanceof WirelessConnectorTileEntity;
    }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
    // Getters
    public BlockPos getPos() { return pos; }
    public String getChannel() { return channel; }
    public List<String> getChannels() { return channels; }
    
    // Setters
    public void setChannel(String ch) { channel = ch; }
    public void addChannel(String ch) { if (!channels.contains(ch)) channels.add(ch); }
    public void removeChannel(String ch) { channels.remove(ch); }

    public static CompoundTag buildPayload(String channel, List<String> channels) {
        CompoundTag tag = new CompoundTag();
        tag.putString("C", channel == null ? "" : channel);
        ListTag list = new ListTag();
        if (channels != null) {
            for (String s : channels) {
                list.add(StringTag.valueOf(s));
            }
        }
        tag.put("L", list);
        return tag;
    }
}
