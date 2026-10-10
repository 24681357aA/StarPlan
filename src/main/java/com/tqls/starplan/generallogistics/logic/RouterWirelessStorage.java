package com.tqls.starplan.generallogistics.logic;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public class RouterWirelessStorage extends SavedData {
    public static final String DATA_NAME = "general_logistics_wireless";
    private final Map<String, Set<RouterNetwork.DimPos>> channelConnectors = new HashMap<>();
    private final Map<RouterNetwork.DimPos, String> connectorChannels = new HashMap<>();

    private RouterWirelessStorage() {
    }

    public static RouterWirelessStorage get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new Factory<>(RouterWirelessStorage::new, RouterWirelessStorage::load),
                DATA_NAME);
    }

    public static RouterWirelessStorage load(CompoundTag tag, HolderLookup.Provider provider) {
        return new RouterWirelessStorage();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        return tag;
    }

    public void markDirty() {
        setDirty();
    }

    @Nullable
    public String channelAt(RouterNetwork.DimPos dp) {
        return connectorChannels.get(dp);
    }

    public Collection<RouterNetwork.DimPos> connectorsOn(String channel) {
        return Collections.unmodifiableSet(channelConnectors.getOrDefault(channel, Collections.emptySet()));
    }

    public void setChannel(RouterNetwork.DimPos dp, String channel) {
        String oldChannel = connectorChannels.remove(dp);
        if (oldChannel != null && oldChannel.equals(channel)) return;

        if (oldChannel != null) {
            Set<RouterNetwork.DimPos> oldSet = channelConnectors.get(oldChannel);
            if (oldSet != null) {
                oldSet.remove(dp);
                if (oldSet.isEmpty()) channelConnectors.remove(oldChannel);
            }
        }

        connectorChannels.put(dp, channel);
        channelConnectors.computeIfAbsent(channel, k -> new HashSet<>()).add(dp);
        markDirty();
        RouterNetwork.bumpWirelessVersion();
    }

    public void remove(RouterNetwork.DimPos dp) {
        String oldChannel = connectorChannels.remove(dp);
        if (oldChannel != null) {
            Set<RouterNetwork.DimPos> oldSet = channelConnectors.get(oldChannel);
            if (oldSet != null) {
                oldSet.remove(dp);
                if (oldSet.isEmpty()) channelConnectors.remove(oldChannel);
            }
            markDirty();
            RouterNetwork.bumpWirelessVersion();
        }
    }

    public Collection<String> allChannels() {
        return Collections.unmodifiableCollection(channelConnectors.keySet());
    }
}
