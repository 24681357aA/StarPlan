package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.logic.WirelessManagerTransferHandler;
import com.tqls.starplan.generallogistics.utils.ModLog;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class WirelessManagerTileEntity extends BlockEntity {
    public enum FaceResult { ADDED, FACE_LIMIT, CHANNEL_LIMIT, REMOVED }

    private final Map<Integer, ChannelConfig> channels = new LinkedHashMap<>();

    public WirelessManagerTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public boolean hasChannel(int channel) {
        return channels.containsKey(channel);
    }

    public ChannelConfig ensureChannel(int channel) {
        return channels.computeIfAbsent(channel, k -> new ChannelConfig());
    }

    public FaceResult setFace(int channel, BlockPos pos, Direction side, boolean extract) {
        if (channel >= 1 && channel <= 64) {
            ChannelConfig cfg = ensureChannel(channel);
            List list = extract ? cfg.extracts : cfg.outputs;
            FaceRef ref = new FaceRef(pos, side);
            if (list.contains(ref)) {
                list.remove(ref);
                setChanged();
                return FaceResult.REMOVED;
            } else if (list.size() >= 256) {
                return FaceResult.FACE_LIMIT;
            } else {
                list.add(ref);
                setChanged();
                return FaceResult.ADDED;
            }
        } else {
            return FaceResult.CHANNEL_LIMIT;
        }
    }

    public FaceResult interactFace(int channel, BlockPos pos, Direction side, boolean shift) {
        FaceRef ref = new FaceRef(pos, side);
        if (shift) {
            if (getChannelFaces(channel, false).contains(ref)) {
                removeFace(channel, pos, side, false);
                return FaceResult.REMOVED;
            } else {
                return setFace(channel, pos, side, true);
            }
        } else if (getChannelFaces(channel, true).contains(ref)) {
            removeFace(channel, pos, side, true);
            return FaceResult.REMOVED;
        } else {
            return setFace(channel, pos, side, false);
        }
    }

    public void removeFace(int channel, BlockPos pos, Direction side, boolean extract) {
        if (!hasChannel(channel)) return;
        ChannelConfig cfg = channels.get(channel);
        List list = extract ? cfg.extracts : cfg.outputs;
        list.remove(new FaceRef(pos, side));
        setChanged();
    }

    public List getChannelFaces(int channel, boolean extract) {
        if (!hasChannel(channel)) return new ArrayList<>();
        ChannelConfig cfg = channels.get(channel);
        return extract ? cfg.extracts : cfg.outputs;
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        channels.clear();
        ListTag channelList = compound.getList("Channels", Tag.TAG_COMPOUND);
        for (int i = 0; i < channelList.size(); i++) {
            CompoundTag channelTag = channelList.getCompound(i);
            int channel = channelTag.getInt("Channel");
            ChannelConfig cfg = new ChannelConfig();
            ListTag extracts = channelTag.getList("Extracts", Tag.TAG_COMPOUND);
            for (int j = 0; j < extracts.size(); j++) {
                CompoundTag e = extracts.getCompound(j);
                cfg.extracts.add(new FaceRef(BlockPos.of(e.getLong("P")), Direction.byName(e.getString("S"))));
            }
            ListTag outputs = channelTag.getList("Outputs", Tag.TAG_COMPOUND);
            for (int j = 0; j < outputs.size(); j++) {
                CompoundTag o = outputs.getCompound(j);
                cfg.outputs.add(new FaceRef(BlockPos.of(o.getLong("P")), Direction.byName(o.getString("S"))));
            }
            for (int j = 0; j < 3; j++) {
                if (channelTag.contains("Filter" + j)) {
                    cfg.filters[j].load(channelTag.getCompound("Filter" + j), provider);
                }
            }
            cfg.transferMode = channelTag.getInt("TransferMode");
            cfg.rr = channelTag.getInt("Rr");
            channels.put(channel, cfg);
        }
    }

    @Override
    public void saveAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        ListTag channelList = new ListTag();
        for (Map.Entry<Integer, ChannelConfig> entry : channels.entrySet()) {
            CompoundTag channelTag = new CompoundTag();
            channelTag.putInt("Channel", entry.getKey());
            ChannelConfig cfg = entry.getValue();
            ListTag extracts = new ListTag();
            for (FaceRef ref : cfg.extracts) {
                CompoundTag e = new CompoundTag();
                e.putLong("P", ref.pos.asLong());
                e.putString("S", ref.side.getName());
                extracts.add(e);
            }
            channelTag.put("Extracts", extracts);
            ListTag outputs = new ListTag();
            for (FaceRef ref : cfg.outputs) {
                CompoundTag o = new CompoundTag();
                o.putLong("P", ref.pos.asLong());
                o.putString("S", ref.side.getName());
                outputs.add(o);
            }
            channelTag.put("Outputs", outputs);
            for (int j = 0; j < 3; j++) {
                channelTag.put("Filter" + j, cfg.filters[j].save(new CompoundTag(), provider));
            }
            channelTag.putInt("TransferMode", cfg.transferMode);
            channelTag.putInt("Rr", cfg.rr);
            channelList.add(channelTag);
        }
        compound.put("Channels", channelList);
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

    /**
     * 步骤 3.3：GUI payload（频道配置）——1.20.1 {@code getChannelConfigNbt} 语义平移。
     * {@code Filters.<0/1/2>} 子表 + {@code Mode} + {@code Faces}（extracts/outputs）。
     */
    public CompoundTag getChannelConfigNbt(int channel) {
        CompoundTag cfg = new CompoundTag();
        cfg.putInt("Channel", channel);
        ChannelConfig c = channels.get(channel);
        if (c != null) {
            CompoundTag filters = new CompoundTag();
            for (int i = 0; i < 3; i++) {
                filters.put(String.valueOf(i), c.filters[i].save(new CompoundTag(), level != null ? level.registryAccess() : null));
            }
            cfg.put("Filters", filters);
            cfg.putInt("Mode", c.transferMode);
        }
        cfg.put("Faces", facesTag(channel));
        return cfg;
    }

    /**
     * 问题12（P-12 / RC-15）：按 1.20.1 {@code applyChannelConfig} 语义回写频道过滤/模式，
     * 但过滤器加载改走 {@link PipeFilter#loadPartial}（缺子键跳过、键存在即完整意图）——
     * 旧实现子表存在即无条件 {@code load}（clear-then-read），旧 GUI 回传缺 Tags/Ghosts 键
     * 会静默清空服务端频道过滤配置（RC-15 数据破坏）。<b>此为 GUI 回传唯一入口，
     * 主档读档走 {@code load}（saveAdditional 对应的 loadAdditional 路径），勿互换。</b>
     */
    public void applyChannelConfig(int channel, CompoundTag cfg) {
        if (channel < 1 || channel > 64) return;
        ChannelConfig c = ensureChannel(channel);
        CompoundTag filters = cfg.getCompound("Filters");
        for (int i = 0; i < 3; i++) {
            if (filters.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                c.filters[i].loadPartial(filters.getCompound(String.valueOf(i)), level != null ? level.registryAccess() : null);
            }
        }
        if (cfg.contains("Mode")) {
            c.transferMode = Math.max(0, Math.min(2, cfg.getInt("Mode")));
        }
        setChanged();
    }

    private ListTag facesTag(int channel) {
        ListTag faces = new ListTag();
        ChannelConfig c = channels.get(channel);
        if (c == null) return faces;
        for (FaceRef ref : c.extracts) {
            CompoundTag e = new CompoundTag();
            e.putLong("P", ref.pos.asLong());
            e.putString("S", ref.side.getName());
            e.putBoolean("E", true);
            faces.add(e);
        }
        for (FaceRef ref : c.outputs) {
            CompoundTag e = new CompoundTag();
            e.putLong("P", ref.pos.asLong());
            e.putString("S", ref.side.getName());
            e.putBoolean("E", false);
            faces.add(e);
        }
        return faces;
    }

    /**
     * 步骤 3.4（X10 第三断）：无线引擎唯一入口——每 tick 对每个有源频道跑一次
     * {@link WirelessManagerTransferHandler#runChannel}。预算/退避属阶段 4（X18 模式）。
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, WirelessManagerTileEntity te) {
        if (level.isClientSide || te.channels.isEmpty()) {
            return;
        }
        for (Map.Entry<Integer, ChannelConfig> entry : te.channels.entrySet()) {
            try {
                WirelessManagerTransferHandler.runChannel(level, pos, te, entry.getKey(), entry.getValue());
            } catch (Throwable t) {
                ModLog.LOGGER.warn("Wireless channel {} pass failed at {}", entry.getKey(), pos, t);
            }
        }
    }

    public static class FaceRef {
        public final BlockPos pos;
        public final Direction side;

        public FaceRef(BlockPos pos, Direction side) {
            this.pos = pos;
            this.side = side;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof FaceRef)) return false;
            FaceRef faceRef = (FaceRef) o;
            return pos.equals(faceRef.pos) && side == faceRef.side;
        }

        @Override
        public int hashCode() {
            return 31 * pos.hashCode() + side.hashCode();
        }
    }

    public static class ChannelConfig {
        public final List<FaceRef> extracts = new ArrayList<>();
        public final List<FaceRef> outputs = new ArrayList<>();
        public final PipeFilter[] filters = new PipeFilter[]{new PipeFilter(), new PipeFilter(), new PipeFilter()};
        public int transferMode = 0;
        public int rr = 0;
    }
}
