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
    /** B1：每频道每 pass 时间预算（毫秒）——防大规模单 tick 卡 TPS。 */
    private static final long PASS_TIME_BUDGET_MS = 4L;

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
                // 角色互斥（2026-11-28）：同一 (pos, side) 不能同时是提取面和输出面——
                // extracts/outputs 是两个独立 List，此前两侧都 add 会让该面既被当源又被当目的地，
                // 物品原地打转、调度名单重叠。写入侧清一次永久正确（优于传输侧每 pass 判）。
                (extract ? cfg.outputs : cfg.extracts).remove(ref);
                list.add(ref);
                setChanged();
                return FaceResult.ADDED;
            }
        } else {
            return FaceResult.CHANNEL_LIMIT;
        }
    }

    /**
     * 单面 toggle：{@code shift=true} 操作提取面（extracts），{@code shift=false} 操作输出面（outputs）。
     *
     * <p>2026-11-28 修正：原实现 shift 分支查/删的是 {@code getChannelFaces(channel, false)}（输出面）
     * 而添加用的是 {@code true}（提取面）——查删加三处口径不一致，导致 shift 右键一个已在
     * extracts 里的面既不会移除、也无法正确 toggle。现统一为 {@code !shift} 表示 extract。</p>
     */
    public FaceResult interactFace(int channel, BlockPos pos, Direction side, boolean shift) {
        FaceRef ref = new FaceRef(pos, side);
        // shift=提取面（extract=true），否则输出面（extract=false）——三处必须同一口径。
        boolean extract = shift;
        if (getChannelFaces(channel, extract).contains(ref)) {
            removeFace(channel, pos, side, extract);
            return FaceResult.REMOVED;
        }
        return setFace(channel, pos, side, extract);
    }

    public void removeFace(int channel, BlockPos pos, Direction side, boolean extract) {
        if (!hasChannel(channel)) return;
        ChannelConfig cfg = channels.get(channel);
        List list = extract ? cfg.extracts : cfg.outputs;
        list.remove(new FaceRef(pos, side));
        setChanged();
    }

    /** 幂等添加面（已在则不动、未满则加），返回是否新增。批量设面用（对齐 AE2LT 过载接口 addOrUpdate 语义）。 */
    public boolean ensureFace(int channel, BlockPos pos, Direction side, boolean extract) {
        if (channel < 1 || channel > 64) return false;
        ChannelConfig cfg = ensureChannel(channel);
        List list = extract ? cfg.extracts : cfg.outputs;
        FaceRef ref = new FaceRef(pos, side);
        if (list.contains(ref)) return false;
        if (list.size() >= 256) return false;
        // 角色互斥（2026-11-28）：同 setFace 的理由——加入本侧前先清对面侧的同一面，
        // 保证一个面只有一种角色（提取 或 输出），不会同时出现在两个名单里。
        (extract ? cfg.outputs : cfg.extracts).remove(ref);
        list.add(ref);
        setChanged();
        return true;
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
                // P1-13：byName 未命中返回 null，直接入表会在后续 hashCode（list.contains 等）处 NPE。
                Direction eSide = Direction.byName(e.getString("S"));
                if (eSide == null) {
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.warn(
                            "[GL] wireless manager: bad extract dir '{}', entry skipped", e.getString("S"));
                    continue;
                }
                cfg.extracts.add(new FaceRef(BlockPos.of(e.getLong("P")), eSide));
            }
            ListTag outputs = channelTag.getList("Outputs", Tag.TAG_COMPOUND);
            for (int j = 0; j < outputs.size(); j++) {
                CompoundTag o = outputs.getCompound(j);
                // P1-13：同上，outputs 侧同样校验 null 方向。
                Direction oSide = Direction.byName(o.getString("S"));
                if (oSide == null) {
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.warn(
                            "[GL] wireless manager: bad output dir '{}', entry skipped", o.getString("S"));
                    continue;
                }
                cfg.outputs.add(new FaceRef(BlockPos.of(o.getLong("P")), oSide));
            }
            // 旧存档迁移（2026-11-28）：角色互斥规则加入前，同一 (pos, side) 可能同时存在于
            // extracts 与 outputs（两侧独立 List、写入互不检查）。加载时以 outputs 为准清掉
            // extracts 侧的重复项，避免旧存档继续出现「同一面既抽又送、物品原地打转」。
            int before = cfg.extracts.size();
            cfg.extracts.removeIf(cfg.outputs::contains);
            if (cfg.extracts.size() != before) {
                com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.warn(
                        "[GL] wireless manager ch{}: dropped {} duplicate extract face(s) that were also outputs (role-exclusivity migration)",
                        channel, before - cfg.extracts.size());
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
        long time = level.getGameTime();
        boolean anyChanged = false;
        for (Map.Entry<Integer, ChannelConfig> entry : te.channels.entrySet()) {
            ChannelConfig cfg = entry.getValue();
            // 审计 P1#7①：validateFaces——每 20t 清理指向空气/已拆方块的面（对齐参考版，
            // 结构破坏后残留面永久空转=白耗每 tick 扫描预算）。
            if (time % 20L == 0L) {
                anyChanged |= validateFaces(level, cfg);
            }
            // 审计 P1#7②：退避调度——nextRun/idleWait 4↔40，moved 才加速（对齐参考版）。
            if (time < cfg.nextRun) {
                continue;
            }
            try {
                // B1：本频道本 pass 时间预算（per-频道；多频道同 tick 叠加靠 idleWait 错峰）。
                long deadline = System.nanoTime() + PASS_TIME_BUDGET_MS * 1_000_000L;
                boolean moved = WirelessManagerTransferHandler.runChannel(level, pos, te, entry.getKey(), cfg, deadline);
                if (moved) {
                    cfg.idleWait = 4;
                } else {
                    cfg.idleWait = Math.min(40, cfg.idleWait + 8);
                }
                cfg.nextRun = time + cfg.idleWait;
            } catch (Throwable t) {
                ModLog.LOGGER.warn("Wireless channel {} pass failed at {}", entry.getKey(), pos, t);
            }
        }
        // 审计 P1#7③：validateFaces 清理过面 → setChanged 落盘（面变更的客户端同步已由
        // BlockEvents.setFactoryWrenchFace 的 sendBlockUpdated 覆盖，这里只管持久化）。
        if (anyChanged) {
            te.setChanged();
        }
    }

    /** 审计 P1#7①：清理指向空气面的 FaceRef。返回是否有变更。 */
    private static boolean validateFaces(Level level, ChannelConfig cfg) {
        // P1-14：补 isLoaded 守卫——1.21.1 对未加载区块 getBlockState 会走同步加载，
        // 64 频道 × 每频道最多 512 面 / 每 20t 是显著 TPS 开销；且违背项目自身规范
        //（CapabilityCache:152-156、PipeTileEntity:227 均有 isLoaded 守卫）。
        boolean changed = cfg.extracts.removeIf(ref -> level.isLoaded(ref.pos) && level.getBlockState(ref.pos).isAir());
        changed |= cfg.outputs.removeIf(ref -> level.isLoaded(ref.pos) && level.getBlockState(ref.pos).isAir());
        return changed;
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
        /** 审计 P1#7：serverTick 退避（对齐参考版 idleWait 4↔40）。 */
        public long nextRun = 0L;
        public int idleWait = 4;
        /** B1：物品断点续跑游标——当前源在 extracts 的索引 + 源内槽（超时后下 pass 从此续）。 */
        public int itemResumeSrcIdx = 0;
        public int itemResumeSlot = 0;
        /** B1：流体/化学断点续跑游标（源索引 + 罐索引，超时后下 pass 续）。 */
        public int fluidResumeSrcIdx = 0;
        public int fluidResumeTank = 0;
        public int chemResumeSrcIdx = 0;
        public int chemResumeTank = 0;
        /** B4：每目标空转退避状态（按 FaceRef），及 pass 计数（对齐管道 idleLevel/idleFailCount/idleRetryPass）。 */
        public final java.util.Map<FaceRef, Integer> destIdleFail = new java.util.LinkedHashMap<>();
        public final java.util.Map<FaceRef, Integer> destIdleLevel = new java.util.LinkedHashMap<>();
        public final java.util.Map<FaceRef, Long> destIdleRetryPass = new java.util.LinkedHashMap<>();
        public long passCounter = 0L;
    }
}
