package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.blocks.RouterBaseBlock;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

public class RouterGhostStorage extends SavedData {
    public static final String DATA_NAME = "general_logistics_ghosts";
    @Nullable
    private static RouterGhostStorage CLIENT = new RouterGhostStorage();
    private final Map<BlockPos, GhostData> ghosts = new HashMap<>();

    private RouterGhostStorage() {
    }

    public static RouterGhostStorage get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(
                    new Factory<>(RouterGhostStorage::new, RouterGhostStorage::load),
                    DATA_NAME);
        } else {
            if (CLIENT == null) CLIENT = new RouterGhostStorage();
            return CLIENT;
        }
    }

    public static void clientApply(@Nullable CompoundTag tag) {
        if (CLIENT == null) CLIENT = new RouterGhostStorage();
        CLIENT.ghosts.clear();
        if (tag != null && tag.contains("Ghosts", net.minecraft.nbt.Tag.TAG_LIST)) {
            ListTag list = tag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); ++i) {
                CompoundTag entry = list.getCompound(i);
                BlockPos pos = BlockPos.of(entry.getLong("P"));
                CLIENT.ghosts.put(pos, GhostData.fromTag(entry.getCompound("D")));
            }
        }
    }

    public static RouterGhostStorage load(CompoundTag tag, HolderLookup.Provider provider) {
        RouterGhostStorage storage = new RouterGhostStorage();
        ListTag list = tag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag entry = list.getCompound(i);
            BlockPos pos = BlockPos.of(entry.getLong("P"));
            storage.ghosts.put(pos, GhostData.fromTag(entry.getCompound("D")));
        }
        return storage;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        ListTag list = new ListTag();
        for (Map.Entry<BlockPos, GhostData> e : this.ghosts.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("P", e.getKey().asLong());
            entry.put("D", e.getValue().save(new CompoundTag(), provider));
            list.add(entry);
        }
        tag.put("Ghosts", list);
        return tag;
    }

    public boolean has(BlockPos pos) {
        return ghosts.containsKey(pos);
    }

    public boolean isEmpty() {
        return ghosts.isEmpty();
    }

    @Nullable
    public GhostData get(BlockPos pos) {
        return ghosts.get(pos);
    }

    public void put(BlockPos pos, BlockState state, CompoundTag teTag) {
        ghosts.put(pos, new GhostData(state, teTag));
        markDirty();
    }

    @Nullable
    public GhostData remove(BlockPos pos) {
        GhostData data = ghosts.remove(pos);
        if (data != null) {
            markDirty();
        }
        return data;
    }

    public void clear() {
        ghosts.clear();
        markDirty();
    }

    public void markDirty() {
        setDirty();
    }

    public static class GhostData {
        private final byte blocked;
        @Getter
        private final CompoundTag teTag;

        GhostData(BlockState state, CompoundTag teTag) {
            byte bits = 0;
            if (state.getBlock() instanceof RouterBaseBlock router) {
                for (Direction dir : Direction.values()) {
                    if (router.isBlocked(state, dir)) {
                        bits |= (byte) (1 << dir.get3DDataValue());
                    }
                }
            }
            this.blocked = bits;
            this.teTag = teTag == null ? new CompoundTag() : teTag;
        }

        private GhostData(byte blocked, CompoundTag teTag) {
            this.blocked = blocked;
            this.teTag = teTag == null ? new CompoundTag() : teTag;
        }

        public boolean isBlocked(Direction dir) {
            return (this.blocked & 1 << dir.get3DDataValue()) != 0;
        }

        CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putByte("B", this.blocked);
            tag.put("T", this.teTag);
            return tag;
        }

        static GhostData fromTag(CompoundTag tag) {
            return new GhostData(tag.getByte("B"), tag.getCompound("T"));
        }
    }
}
