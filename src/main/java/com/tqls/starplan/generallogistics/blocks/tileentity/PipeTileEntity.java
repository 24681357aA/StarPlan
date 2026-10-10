package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PipeTileEntity extends BlockEntity {
    protected boolean[] extractingSides = new boolean[Direction.values().length];
    protected boolean[] disconnectedSides = new boolean[Direction.values().length];
    private final PipeFilter filter = new PipeFilter();
    protected int transferMode;
    private int rrIndex;

    public PipeTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void markPipesDirty(Level world, BlockPos pos) {
        PipeTransferHandler.bumpStructure(world, pos);
    }

    public boolean isExtracting(Direction side) {
        return extractingSides[side.get3DDataValue()];
    }

    public boolean isExtracting() {
        for (boolean extract : extractingSides) {
            if (extract) return true;
        }
        return false;
    }

    public boolean hasReasonToStay() {
        if (isExtracting()) return true;
        for (boolean d : disconnectedSides) {
            if (d) return true;
        }
        return false;
    }

    public void setExtracting(Direction side, boolean extracting) {
        extractingSides[side.get3DDataValue()] = extracting;
        if (extracting) PipeTransferHandler.bumpStructure(level, getBlockPos());
        setChanged();
    }

    public boolean isDisconnected(Direction side) {
        return disconnectedSides[side.get3DDataValue()];
    }

    public void setDisconnected(Direction side, boolean disconnected) {
        disconnectedSides[side.get3DDataValue()] = disconnected;
        setChanged();
    }

    public PipeFilter getFilter() { return filter; }
    public int getTransferMode() { return transferMode; }
    public void setTransferMode(int mode) { transferMode = mode; setChanged(); }
    public int getAndIncrementRr() { return rrIndex++; }

    @Nullable
    public CompoundTag getConfigNbt() {
        CompoundTag cfg = new CompoundTag();
        filter.save(cfg, level != null ? level.registryAccess() : null);
        cfg.putInt("TransferMode", transferMode);
        return cfg;
    }

    public void applyConfig(CompoundTag cfg) {
        if (cfg != null) {
            filter.load(cfg, level != null ? level.registryAccess() : null);
            transferMode = cfg.getInt("TransferMode");
            setChanged();
        }
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        extractingSides = new boolean[Direction.values().length];
        ListTag extractingList = compound.getList("ExtractingSides", Tag.TAG_BYTE);
        for (int i = 0; i < extractingSides.length && i < extractingList.size(); i++) {
            extractingSides[i] = ((net.minecraft.nbt.ByteTag) extractingList.get(i)).getAsByte() != 0;
        }
        disconnectedSides = new boolean[Direction.values().length];
        ListTag disconnectedList = compound.getList("DisconnectedSides", Tag.TAG_BYTE);
        for (int i = 0; i < disconnectedSides.length && i < disconnectedList.size(); i++) {
            disconnectedSides[i] = ((net.minecraft.nbt.ByteTag) disconnectedList.get(i)).getAsByte() != 0;
        }
        if (compound.contains("FilterConfig")) {
            filter.load(compound.getCompound("FilterConfig"), provider);
        }
        transferMode = compound.getInt("TransferMode");
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        ListTag extractingList = new ListTag();
        for (boolean b : extractingSides) extractingList.add(net.minecraft.nbt.ByteTag.valueOf(b));
        compound.put("ExtractingSides", extractingList);
        ListTag disconnectedList = new ListTag();
        for (boolean b : disconnectedSides) disconnectedList.add(net.minecraft.nbt.ByteTag.valueOf(b));
        compound.put("DisconnectedSides", disconnectedList);
        compound.put("FilterConfig", filter.save(new CompoundTag(), provider));
        compound.putInt("TransferMode", transferMode);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider provider) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, provider);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
