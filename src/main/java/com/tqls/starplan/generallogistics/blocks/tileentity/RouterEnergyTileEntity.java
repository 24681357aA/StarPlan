package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.logic.CapabilityCache;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RouterEnergyTileEntity extends PipeTileEntity {
    private static final int MAX_ENERGY = 1000000;
    private static final int MAX_RECEIVE_PER_CALL = 10000000;

    private RouterNetwork.CachedGroup lastGroup = null;
    private List<RouterNetwork.Machine> machines = List.of();
    private final Set<String> unchecked = new HashSet<>();
    private final IEnergyStorage energyStorage = new RouterEnergyStorage();

    public RouterEnergyTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public IEnergyStorage getEnergyStorage() { return energyStorage; }

    private boolean isChecked(RouterNetwork.Machine m) {
        return !unchecked.contains(keyOf(m));
    }

    private static String keyOf(RouterNetwork.Machine m) {
        return m.dim.location() + "|" + m.pos.asLong();
    }

    private void refreshIfNeeded() {
        if (level == null) return;
        RouterNetwork.CachedGroup cached = RouterNetwork.cachedGroup(level, getBlockPos());
        if (cached != lastGroup) {
            lastGroup = cached;
            machines = RouterNetwork.findEnergyMachines(level, cached.group, getBlockPos());
        }
    }

    public void invalidateGroup() { lastGroup = null; }

    private List<RouterNetwork.Machine> checkedMachines() {
        refreshIfNeeded();
        if (machines.isEmpty()) return List.of();
        List<RouterNetwork.Machine> out = new ArrayList<>(machines.size());
        for (RouterNetwork.Machine m : machines) {
            if (isChecked(m)) out.add(m);
        }
        return out;
    }

    @Nullable
    private Level machineLevel(RouterNetwork.Machine m) {
        if (level == null) return null;
        if (m.dim.equals(level.dimension())) return level;
        if (level instanceof ServerLevel) {
            ServerLevel other = ((ServerLevel) level).getServer().getLevel(m.dim);
            return other != null && other.isLoaded(m.pos) ? other : null;
        }
        return null;
    }

    private IEnergyStorage resolve(RouterNetwork.Machine m) {
        Level w = machineLevel(m);
        return w == null ? null : CapabilityCache.energy(w, m.pos, m.side.getOpposite());
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.Provider provider) {
        unchecked.clear();
        if (compound.contains("Unchecked", Tag.TAG_LIST)) {
            ListTag list = compound.getList("Unchecked", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                unchecked.add(list.getString(i));
            }
        }
    }

    @Override
    public void saveAdditional(CompoundTag compound, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (String key : unchecked) list.add(StringTag.valueOf(key));
        compound.put("Unchecked", list);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, provider);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private class RouterEnergyStorage implements IEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (maxReceive <= 0) return 0;
            int budget = Math.min(maxReceive, MAX_RECEIVE_PER_CALL);
            List<RouterNetwork.Machine> mList = checkedMachines();
            if (mList.isEmpty()) return 0;

            int n = mList.size();
            IEnergyStorage[] handlers = new IEnergyStorage[n];
            boolean[] dead = new boolean[n];
            int alive = 0;
            for (int i = 0; i < n; i++) {
                IEnergyStorage h = resolve(mList.get(i));
                if (h != null && h.canReceive()) { handlers[i] = h; alive++; }
                else { dead[i] = true; }
            }
            if (alive == 0) return 0;

            int remaining = budget;
            int share = budget / alive;
            for (int i = 0; i < n; i++) {
                if (!dead[i]) {
                    int ix = Math.min(share, remaining);
                    int inserted = Math.min(ix, handlers[i].receiveEnergy(ix, simulate));
                    remaining -= inserted;
                    if (inserted <= 0) { dead[i] = true; alive--; }
                }
            }
            for (int i = 0; i < n && remaining > 0; i++) {
                if (!dead[i]) {
                    int inserted = handlers[i].receiveEnergy(1, simulate);
                    remaining -= inserted;
                    if (inserted <= 0) { dead[i] = true; alive--; }
                }
            }
            return budget - remaining;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) { return 0; }
        @Override
        public int getEnergyStored() { return 0; }
        @Override
        public int getMaxEnergyStored() { return MAX_ENERGY; }
        @Override
        public boolean canExtract() { return false; }
        @Override
        public boolean canReceive() { return true; }
    }
}
