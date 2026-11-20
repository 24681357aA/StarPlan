package com.tqls.starplan.generallogistics.logic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * 无线频道注册表（步骤 3.4，X10 第一断）。
 *
 * <p>overworld 单一 {@link SavedData}（存 {@code data/general_logistics_wireless.dat}）：
 * 连接器可跨维度注册频道，per-ServerLevel 存储天然与"跨维"语义矛盾——改为全服一张表，
 * {@link #get(ServerLevel)} 透传到 overworld 的 DataStorage。真实现 save/load：
 * {@code Channels.<ch>.Connectors} = [Dim@PosLong] 条目列表。</p>
 */
public class RouterWirelessStorage extends SavedData {
    public static final String DATA_NAME = "general_logistics_wireless";
    private static final String ROOT_KEY = "WirelessV1";
    private final Map<String, Set<RouterNetwork.DimPos>> channelConnectors = new HashMap<>();
    private final Map<RouterNetwork.DimPos, String> connectorChannels = new HashMap<>();

    private RouterWirelessStorage() {
    }

    /** 全服单表：任意 ServerLevel 都路由到 overworld 的 DataStorage（跨维语义，X10）。 */
    public static RouterWirelessStorage get(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new Factory<>(RouterWirelessStorage::new, RouterWirelessStorage::load),
                DATA_NAME);
    }

    public static RouterWirelessStorage load(CompoundTag tag, HolderLookup.Provider provider) {
        RouterWirelessStorage storage = new RouterWirelessStorage();
        CompoundTag root = tag.getCompound(ROOT_KEY);
        ListTag channels = root.getList("Channels", Tag.TAG_COMPOUND);
        for (int i = 0; i < channels.size(); i++) {
            CompoundTag channelTag = channels.getCompound(i);
            String channel = channelTag.getString("Name");
            if (channel.isEmpty()) continue;
            ListTag connectors = channelTag.getList("Connectors", Tag.TAG_COMPOUND);
            for (int j = 0; j < connectors.size(); j++) {
                CompoundTag entry = connectors.getCompound(j);
                // P1-12：用容错版 tryParse 而非严格版 parse——后者遇非法字符串直接抛异常，
                // 而此处由 SavedData 加载时调用，会把单个坏条目放大成「整个世界加载失败」。
                net.minecraft.resources.ResourceLocation rl =
                        net.minecraft.resources.ResourceLocation.tryParse(entry.getString("Dim"));
                if (rl == null) {
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.warn(
                            "[GL] wireless storage: illegal dim '{}', entry skipped", entry.getString("Dim"));
                    continue;
                }
                ResourceKey<Level> dim = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, rl);
                RouterNetwork.DimPos dp = new RouterNetwork.DimPos(dim, BlockPos.of(entry.getLong("P")));
                storage.connectorChannels.put(dp, channel);
                storage.channelConnectors.computeIfAbsent(channel, k -> new HashSet<>()).add(dp);
            }
        }
        return storage;
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider provider) {
        CompoundTag root = new CompoundTag();
        ListTag channels = new ListTag();
        for (Map.Entry<String, Set<RouterNetwork.DimPos>> e : channelConnectors.entrySet()) {
            CompoundTag channelTag = new CompoundTag();
            channelTag.putString("Name", e.getKey());
            ListTag connectors = new ListTag();
            for (RouterNetwork.DimPos dp : e.getValue()) {
                CompoundTag entry = new CompoundTag();
                entry.putString("Dim", dp.dim.location().toString());
                entry.putLong("P", dp.pos.asLong());
                connectors.add(entry);
            }
            channelTag.put("Connectors", connectors);
            channels.add(channelTag);
        }
        root.put("Channels", channels);
        tag.put(ROOT_KEY, root);
        return tag;
    }

    /** 兼容旧调用点（1.20.1 名字）；直接转 {@link #markDirty()}。 */
    public void setDirtyPublic() {
        setDirty();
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
        String normalized = channel == null ? "" : channel;
        String oldChannel = connectorChannels.get(dp);
        if (normalized.equals(oldChannel)) {
            // 幂等：仍要登记持久化（onPlace 路径），但避免无谓 bump
            return;
        }
        if (oldChannel != null) {
            Set<RouterNetwork.DimPos> oldSet = channelConnectors.get(oldChannel);
            if (oldSet != null) {
                oldSet.remove(dp);
                if (oldSet.isEmpty()) channelConnectors.remove(oldChannel);
            }
        }
        connectorChannels.put(dp, normalized);
        channelConnectors.computeIfAbsent(normalized, k -> new HashSet<>()).add(dp);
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
