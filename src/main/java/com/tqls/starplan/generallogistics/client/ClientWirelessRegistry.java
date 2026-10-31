package com.tqls.starplan.generallogistics.client;

import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 无线频道客户端缓存（P-11a / RC-16 数据层→呈现层桥）。
 *
 * <p><b>不复用</b> {@code logic/RouterWirelessStorage}——那是服务端 SavedData（构造私有、
 * computeIfAbsent 挂 overworld DataStorage），客户端无权构造。本类是纯内存快照：
 * {@code SyncWirelessPacket.handle → clientApply(全量替换)}，map 构建完成后整体赋值
 * volatile 字段（渲染线程只读，无锁）。</p>
 *
 * <p>解析结构与服务端 {@code RouterWirelessStorage.load:44-63} 同构：
 * {@code WirelessV1.Channels.{Name, Connectors.{Dim,P}}}。</p>
 *
 * <p>失效策略：断线后静态域整体丢弃（JVM 重启）；重连必走登录推送
 * （GLModule PlayerLoggedInEvent → sendWirelessTo）。不做增量 diff。</p>
 */
public final class ClientWirelessRegistry {
    private static volatile Snapshot snapshot = Snapshot.EMPTY;

    private ClientWirelessRegistry() {
    }

    private static final class Snapshot {
        static final Snapshot EMPTY = new Snapshot(Map.of(), Map.of());
        final Map<String, Set<RouterNetwork.DimPos>> channelConnectors;
        final Map<RouterNetwork.DimPos, String> connectorChannels;

        Snapshot(Map<String, Set<RouterNetwork.DimPos>> channelConnectors,
                 Map<RouterNetwork.DimPos, String> connectorChannels) {
            this.channelConnectors = channelConnectors;
            this.connectorChannels = connectorChannels;
        }
    }

    /** 全量替换（主线程，enqueueWork 内）。null/空 NBT = 清空。 */
    public static void clientApply(@Nullable CompoundTag data) {
        if (data == null || data.isEmpty()) {
            snapshot = Snapshot.EMPTY;
            return;
        }
        Map<String, Set<RouterNetwork.DimPos>> byChannel = new HashMap<>();
        Map<RouterNetwork.DimPos, String> byConnector = new HashMap<>();
        CompoundTag root = data.getCompound("WirelessV1");
        ListTag channels = root.getList("Channels", Tag.TAG_COMPOUND);
        for (int i = 0; i < channels.size(); i++) {
            CompoundTag channelTag = channels.getCompound(i);
            String channel = channelTag.getString("Name");
            if (channel.isEmpty()) {
                continue;
            }
            ListTag connectors = channelTag.getList("Connectors", Tag.TAG_COMPOUND);
            for (int j = 0; j < connectors.size(); j++) {
                CompoundTag entry = connectors.getCompound(j);
                ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION,
                        ResourceLocation.parse(entry.getString("Dim")));
                RouterNetwork.DimPos dp = new RouterNetwork.DimPos(dim, BlockPos.of(entry.getLong("P")));
                byConnector.put(dp, channel);
                byChannel.computeIfAbsent(channel, k -> new HashSet<>()).add(dp);
            }
        }
        // 整体赋值（渲染只读快照，无部分可见状态）。
        snapshot = new Snapshot(Collections.unmodifiableMap(byChannel), Map.copyOf(byConnector));
    }

    /** 该连接器所在频道；未注册返回 null。 */
    @Nullable
    public static String channelAt(RouterNetwork.DimPos dp) {
        return snapshot.connectorChannels.get(dp);
    }

    /** 频道成员（可能跨维——BER 侧过滤同维）。 */
    public static Set<RouterNetwork.DimPos> connectorsOn(String channel) {
        Set<RouterNetwork.DimPos> set = snapshot.channelConnectors.get(channel);
        return set == null ? Set.of() : set;
    }

    public static Set<String> allChannels() {
        return snapshot.channelConnectors.keySet();
    }
}
