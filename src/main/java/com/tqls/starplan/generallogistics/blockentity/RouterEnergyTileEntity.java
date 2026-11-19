package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.api.GLLongEnergyHandler;
import com.tqls.starplan.generallogistics.logic.CapabilityCache;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.utils.GasUtils;
import com.tqls.starplan.generallogistics.utils.MekanismUtils;
import lombok.Getter;
import mekanism.api.Action;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.util.UnitDisplayUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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
    /** T-F5：单次接收上限提至 Integer.MAX_VALUE——10M 钳制曾把 G 级创造电源
     *  的推送钉死在 10M FE/call（实测吻合：3E 源只过 10M）。迭代重分配
     *  （T-F3）保证大额预算仍会正确分光，不会单机撑爆。 */
    private static final int MAX_RECEIVE_PER_CALL = Integer.MAX_VALUE;

    private RouterNetwork.CachedGroup lastGroup = null;
    private List<RouterNetwork.Machine> machines = List.of();
    /** T-F4：机器 capability 快照的定期失效——同位置拆放方块不触发组缓存变化，
     *  resolve() 会拿到旧 capability 引用导致掉速；每 40 tick 强制重建一次。 */
    private static final long MACHINES_REFRESH_INTERVAL = 40L;
    private long machinesRefreshAt = Long.MIN_VALUE;

    // ═══════════════════════════════════════════════════════════════════════
    // P3-3（2026-11-15）：能量角色分表（源 / 负载 2 表）
    //
    // 目的：把 distributeEnergy 里「每次现场遍历 machines 按 energyRole 分组」
    //      变成「预计算 energySources/energySinks + 热路径直接遍历」。
    //
    // 注意：能量角色 m.energyRole 已在 findEnergyMachines 时预存（零跨 mod），
    //       所以分组本身不贵；本表主要价值 = 架构统一 + 可配合内容签名减少重建。
    //
    // 失效：内容签名（pos+side hash）变化才重建；分帧构建避免卡 tick；
    //       构建期间旧表继续服务（方向安全：只少处理，不漏料）。
    // ═══════════════════════════════════════════════════════════════════════
    /** 能量：能输出（SOURCE_ONLY + BIDIRECTIONAL，真源在前）。 */
    private List<RouterNetwork.Machine> energySources = List.of();
    /** 能量：能接收（SINK_ONLY + BIDIRECTIONAL，真负载在前）。 */
    private List<RouterNetwork.Machine> energySinks = List.of();

    /** 当前生效表所属的机器集合签名（pos+side 的 hash）。 */
    private long energyTablesSignature = Long.MIN_VALUE;

    /** 后台构建中的新表（分帧构建，建完原子替换）。 */
    private List<RouterNetwork.Machine> buildEnergySources;
    private List<RouterNetwork.Machine> buildEnergySinks;
    /** 构建进度游标：[0]=源 [1]=负载（均已扫描的机器数）。 */
    private int[] energyBuildCursor;
    /** 本次构建对应的签名。 */
    private long energyBuildSignature = Long.MIN_VALUE;
    /** 是否正在分帧构建。 */
    private boolean energyBuilding;

    private final Set<String> unchecked = new HashSet<>();
    @Getter
    private final IEnergyStorage energyStorage = new RouterEnergyStorage();
    /** GL 自定义长整能量能力（long，到 Long.MAX≈9.22E），供 GL/第三方长整设备直接长整搬运；不依赖 Mekanism。 */
    @Getter
    private final GLLongEnergyHandler longEnergyStorage = new RouterLongEnergyStorage();
    /** Mekanism 长整能量接收视图（软依赖，懒创建；无 Mekanism 时不会被实例化）。 */
    private Object strictEnergyHandler;
    /** T-D1 诊断快照：最近一次 receiveEnergy 的关键变量（Jade 悬浮显示用）。volatile=渲染线程读。 */
    @Getter
    private volatile int diagHandlers;      // findEnergyMachines 收集的接收端总数（按位置去重）
    @Getter
    private volatile int diagAlive;         // 本 tick 实际可接收的 handler 数
    private volatile long diagBudget;       // 本 tick 收到的总预算 FE（long：支持 9.22E 级）
    private volatile long diagInserted;     // 本 tick 实际分出去的 FE（long）
    private volatile long diagShare;        // 迭代第一轮的均分份额（long）
    @Getter
    private volatile int diagSinks;         // 输出面(负载)数量
    @Getter
    private volatile int diagSources;       // 输入面(纯源+两可默认输入)数量
    @Getter
    private volatile int diagBidir;         // 双向容器数量（双名单：供应被动收+接收排最后）
    /** J-ENERGY：下游(SINK)储备/容量聚合缓存——懒计算 40t 失效（Jade 每 tick 查 getEnergyStored）。 */
    private volatile long[] downstreamEnergyCache = null; // [stored, capacity]
    private long downstreamEnergyAt = Long.MIN_VALUE;

    public int getDiagBudget() { return (int) Math.min(Integer.MAX_VALUE, diagBudget); }
    public long getDiagBudgetLong() { return diagBudget; }
    public int getDiagInserted() { return (int) Math.min(Integer.MAX_VALUE, diagInserted); }
    public long getDiagInsertedLong() { return diagInserted; }
    public int getDiagShare() { return (int) Math.min(Integer.MAX_VALUE, diagShare); }
    public long getDiagShareLong() { return diagShare; }

    public RouterEnergyTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private boolean isChecked(RouterNetwork.Machine m) {
        return !unchecked.contains(keyOf(m));
    }

    private static String keyOf(RouterNetwork.Machine m) {
        return m.dim.location() + "|" + m.pos.asLong();
    }

    private void refreshIfNeeded() {
        if (level == null) return;
        long now = level.getGameTime();
        RouterNetwork.CachedGroup cached = RouterNetwork.cachedGroup(level, getBlockPos());
        // T-F4：组缓存变化 或 到达定期失效点 → 重建机器快照（修复同位拆放后
        // 旧 capability 引用掉速：新建 BE 的 machinesRefreshAt=MIN_VALUE 立即重建）。
        if (cached != lastGroup || now >= machinesRefreshAt) {
            lastGroup = cached;
            machinesRefreshAt = now + MACHINES_REFRESH_INTERVAL;
            machines = RouterNetwork.findEnergyMachines(level, cached.group, getBlockPos());
        }
    }

    public void invalidateGroup() { lastGroup = null; downstreamEnergyAt = Long.MIN_VALUE; }

    /**
     * J-ENERGY：下游(SINK) 储备/容量聚合缓存（40t 失效防热路径扫描），一次遍历产双口径：
     * [0/1]=FE 口径（GL long 能力显示、无 MEK 自研条）；[2/3]=J 口径（喂 Mekanism
     * EnergyElement，显示由 Mekanism 自动换算）。单位闭环：Mek 下游原值 J、GL long/Forge
     * 下游 FE 语义，FE↔J 一律经 Mekanism 的 FORGE_ENERGY 换算（读 forgeConversionRate 配置，
     * 不硬编码 2.5）。聚合用饱和加法：多台矩阵超 9.22E 时钳到 Long.MAX（Mekanism 显示「无限」）。
     */
    private long[] downstreamEnergy() {
        long now = level == null ? 0L : level.getGameTime();
        long[] cached = downstreamEnergyCache;
        if (cached != null && now < downstreamEnergyAt) {
            return cached;
        }
        long feStored = 0L, feCapacity = 0L, jStored = 0L, jCapacity = 0L;
        boolean mek = MekanismUtils.isMekanismInstalled();
        // 换算率走 Mekanism 配置（forgeConversionRate，默认 1FE=2.5J），MEK 不在场时不需要换算。
        mekanism.common.util.UnitDisplayUtils.EnergyUnit feUnit =
                mek ? mekanism.common.util.UnitDisplayUtils.EnergyUnit.FORGE_ENERGY : null;
        refreshIfNeeded();
        for (RouterNetwork.Machine m : machines) {
            RouterNetwork.Machine.EnergyRole r = m.energyRole;
            if (r != RouterNetwork.Machine.EnergyRole.SINK_ONLY && r != RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL) {
                continue;
            }
            Level w = machineLevel(m);
            if (w == null) {
                continue;
            }
            Direction face = m.side.getOpposite();
            // 1) GL 长整能量（FE 语义）
            GLLongEnergyHandler gl = CapabilityCache.longEnergy(w, m.pos, face);
            if (gl != null) {
                try {
                    long s = Math.max(0L, gl.getEnergyStored());
                    long c = Math.max(0L, gl.getMaxEnergyStored());
                    feStored = satAdd(feStored, s);
                    feCapacity = satAdd(feCapacity, c);
                    if (feUnit != null) {
                        jStored = satAdd(jStored, feUnit.convertFrom(s));
                        jCapacity = satAdd(jCapacity, feUnit.convertFrom(c));
                    }
                } catch (Throwable ignored) {
                }
                continue;
            }
            // 2) Mekanism 长整能量（J 语义，软依赖；无能力返回 -1）
            BlockEntity be = w.getBlockEntity(m.pos);
            if (be != null) {
                long capJ = GasUtils.strictEnergyCapacity(be, face);
                if (capJ >= 0L) {
                    long sJ = Math.max(0L, GasUtils.strictEnergyStored(be, face));
                    long cJ = capJ;
                    jStored = satAdd(jStored, sJ);
                    jCapacity = satAdd(jCapacity, cJ);
                    if (feUnit != null) {
                        feStored = satAdd(feStored, feUnit.convertTo(sJ));
                        feCapacity = satAdd(feCapacity, feUnit.convertTo(cJ));
                    }
                    continue;
                }
            }
            // 3) Forge IEnergyStorage（FE 语义，int 回退）
            IEnergyStorage h = resolve(m);
            if (h == null) {
                continue;
            }
            try {
                long s = Math.max(0L, h.getEnergyStored());
                long c = Math.max(0L, h.getMaxEnergyStored());
                feStored = satAdd(feStored, s);
                feCapacity = satAdd(feCapacity, c);
                if (feUnit != null) {
                    jStored = satAdd(jStored, feUnit.convertFrom(s));
                    jCapacity = satAdd(jCapacity, feUnit.convertFrom(c));
                }
            } catch (Throwable ignored) {
                // 单个坏容器不拖垮聚合
            }
        }
        long[] out = {feStored, feCapacity, jStored, jCapacity};
        downstreamEnergyCache = out;
        downstreamEnergyAt = now + MACHINES_REFRESH_INTERVAL;
        return out;
    }

    /** J 口径聚合（喂 Mekanism EnergyElement；显示由 Mekanism 自动转配置单位）。 */
    private long[] downstreamEnergyJ() {
        long[] agg = downstreamEnergy();
        return new long[]{agg[2], agg[3]};
    }

    /** 饱和加法：聚合超 Long.MAX（9.22E）时钳到 Long.MAX——Mekanism 显示「无限」，不溢出不崩。 */
    private static long satAdd(long a, long b) {
        if (b > 0L && a > Long.MAX_VALUE - b) {
            return Long.MAX_VALUE;
        }
        return a + b;
    }

    private List<RouterNetwork.Machine> checkedMachines() {
        refreshIfNeeded();
        if (machines.isEmpty()) return List.of();
        List<RouterNetwork.Machine> out = new ArrayList<>(machines.size());
        for (RouterNetwork.Machine m : machines) {
            if (isChecked(m)) out.add(m);
        }
        return out;
    }

    // ═══════════════════════════════════════════════════════════════════════
    // P3-3：能量角色分表 —— 内容签名 / 分帧构建
    // ═══════════════════════════════════════════════════════════════════════

    /** 机器集合的内容签名（位置 + 朝向的 hash）。 */
    private static long signatureOf(List<RouterNetwork.Machine> list) {
        long h = 1125899906842597L;
        for (RouterNetwork.Machine m : list) {
            h = 31 * h + m.pos.asLong();
            h = 31 * h + m.side.ordinal();
        }
        return h;
    }

    /**
     * P3-3 热路径入口：确保能量角色表可用（懒建 + 内容签名 + 分帧构建）。
     *
     * <p>
     * 调用时机：{@code distributeEnergy} 入口。
     * 分帧：每次最多处理 {@code 3N} 台（N = {@code pipeRoleTableBatchN}，默认 64 → 192）。
     * <b>N 是单 tick 处理量上限</b>，不足则提前结束。构建期间热路径仍读旧表（方向安全）。
     *
     * <p>
     * 说明：能量角色 {@code m.energyRole} 已预存（零跨 mod），单台分组成本极低；
     * 本表主要价值是架构统一 + 减少 {@code findEnergyMachines} 全量重建。
     */
    private void ensureEnergyTables() {
        if (level == null) {
            return;
        }
        refreshIfNeeded();
        long sig = signatureOf(machines);
        if (energyTablesSignature == sig && !energyBuilding) {
            return;                                   // 表已是最新
        }
        if (!energyBuilding || energyBuildSignature != sig) {
            // 触发（重新）构建：丢弃未完成的旧构建，从头开始
            buildEnergySources = new ArrayList<>();
            buildEnergySinks = new ArrayList<>();
            energyBuildCursor = new int[2];
            energyBuildSignature = sig;
            energyBuilding = true;
        }

        int n = machines.size();
        // Bug2 缓解（2026-11-15）：单 tick 上限翻倍（同 RouterTileEntity），
        // 配合「边建边暴露」缩短表完全建好的耗时，减少冷启动/重建期间的处理缺口。
        int limit = Math.max(1, roleTableBatchN() * 3 * 2);   // 能量系数 3× 再翻倍

        // ---- 源（SOURCE_ONLY + BIDIRECTIONAL + AMBIGUOUS）----
        int end = Math.min(energyBuildCursor[0] + limit, n);
        for (int i = energyBuildCursor[0]; i < end; i++) {
            RouterNetwork.Machine m = machines.get(i);
            if (!isChecked(m)) {
                continue;                       // unchecked 黑名单（拆放后 capability 失效）
            }
            RouterNetwork.Machine.EnergyRole role = m.energyRole;
            if (role == RouterNetwork.Machine.EnergyRole.SOURCE_ONLY
                    || role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildEnergySources.add(m);
            }
        }
        energyBuildCursor[0] = end;

        // ---- 负载（SINK_ONLY + BIDIRECTIONAL + AMBIGUOUS）----
        end = Math.min(energyBuildCursor[1] + limit, n);
        for (int i = energyBuildCursor[1]; i < end; i++) {
            RouterNetwork.Machine m = machines.get(i);
            if (!isChecked(m)) {
                continue;
            }
            RouterNetwork.Machine.EnergyRole role = m.energyRole;
            if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY
                    || role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildEnergySinks.add(m);
            }
        }
        energyBuildCursor[1] = end;

        // ---- Bug2 缓解：分情况暴露（同 RouterTileEntity）----
        // ① 首次构建（旧表为空）→ 边建边暴露，消除「表全空 → 完全不送电」的空窗。
        // ② 重建（旧表非空）→ 不暴露，继续用完整旧表（避免处理能力从 256 台掉到 128 台）。
        boolean firstBuild = energySources.isEmpty() && energySinks.isEmpty();
        if (energyBuilding && firstBuild) {
            energySources = buildEnergySources;
            energySinks = buildEnergySinks;
        }

        // ---- 全部建完 → 原子替换（首次与重建都走这里）----
        if (energyBuildCursor[0] >= n && energyBuildCursor[1] >= n) {
            energySources = buildEnergySources;
            energySinks = buildEnergySinks;
            energyTablesSignature = energyBuildSignature;
            energyBuilding = false;
            // 注意：不置 null —— 表已被热路径引用。
        }
    }

    /** 单 tick 处理量上限的基准 N（配置项，默认 64）。 */
    private static int roleTableBatchN() {
        try {
            return Math.max(8, com.tqls.starplan.StarPlanConfig.PIPE_ROLE_TABLE_BATCH_N.get());
        } catch (Throwable t) {
            return 64;
        }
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
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        // P3 修复：漏调 super——PipeTileEntity 基类的字段（提取面/断开面/模式等）此前全不持久化，
        // 重启存档后能量路由器的扳手配置全部丢失。
        super.loadAdditional(compound, provider);
        unchecked.clear();
        if (compound.contains("Unchecked", Tag.TAG_LIST)) {
            ListTag list = compound.getList("Unchecked", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                unchecked.add(list.getString(i));
            }
        }
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.saveAdditional(compound, provider);
        ListTag list = new ListTag();
        for (String key : unchecked) list.add(StringTag.valueOf(key));
        compound.put("Unchecked", list);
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
        return super.getUpdatePacket();
    }

    /** 下游能量注入目标（long）。 */
    private interface EnergySink {
        long insert(long amount, boolean simulate);
    }

    /**
     * 统一 long 能量分发：把预算 budget 按迭代均分送到下游 SINK 机器（单轮 O(N) 收敛，不会 O(N²) 卡死）。
     * <b>本方法内 budget / 返回值一律为 FE 口径</b>（诊断行也据此显示 FE，不会把 J 当 FE）；
     * 下游目标按各自单位换算：GL 长整能力(FE) → Mekanism 长整能力(J，入出双向 J↔FE) → Forge IEnergyStorage(int FE)。
     * 返回实际分发总量（FE，long，可达 9.22E 级）。
     */
    private long distributeEnergy(long budget, boolean simulate) {
        if (budget <= 0L) return 0L;
        // P3-3（2026-11-15）：确保能量角色表可用（懒建 + 内容签名 + 分帧，构建期间用旧表）。
        ensureEnergyTables();
        List<RouterNetwork.Machine> mList = energySinks;
        if (mList.isEmpty()) return 0L;
        int n = mList.size();
        EnergySink[] sinks = new EnergySink[n];
        boolean[] dead = new boolean[n];
        int alive = 0;
        List<EnergySink> bidirSinks = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            RouterNetwork.Machine.EnergyRole role = mList.get(i).energyRole;
            if (role == RouterNetwork.Machine.EnergyRole.SOURCE_ONLY || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                dead[i] = true;
                continue;
            }
            if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL) {
                // 双向容器：接收优先级最低——第一段不分给它们，真负载吃饱后的剩余才轮到（第二段）
                EnergySink s = resolveSink(mList.get(i));
                if (s != null) bidirSinks.add(s);
                dead[i] = true;
                continue;
            }
            EnergySink s = resolveSink(mList.get(i));
            if (s != null) {
                sinks[i] = s;
                alive++;
            } else {
                dead[i] = true;
            }
        }
        // T-D1 诊断快照
        this.diagHandlers = n;
        this.diagAlive = alive;
        this.diagBudget = budget;
        this.diagShare = alive > 0 ? budget / alive : 0L;
        this.diagInserted = 0L;
        int sInkCnt = 0, srcCnt = 0, bidirCnt = 0;
        for (int i = 0; i < n; i++) {
            RouterNetwork.Machine.EnergyRole role = mList.get(i).energyRole;
            if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY) sInkCnt++;
            else if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL) bidirCnt++;
            else srcCnt++;
        }
        this.diagSinks = sInkCnt;
        this.diagSources = srcCnt;
        this.diagBidir = bidirCnt;
        // 只有「完全无接收目标」才早退——有双向容器（bidirSinks 非空）时必须继续走到第二段，
        // 否则纯双向接收场景（如仅感应矩阵端口）预算会被直接退回、电送不进矩阵。
        if (alive == 0 && bidirSinks.isEmpty()) return 0L;
        long remaining = budget;
        while (remaining > 0L) {
            int open = 0;
            for (int i = 0; i < n; i++) if (!dead[i]) open++;
            if (open == 0) break;
            long share = remaining / open;
            if (share <= 0L) share = 1L;
            boolean progressed = false;
            for (int i = 0; i < n && remaining > 0L; i++) {
                if (dead[i]) continue;
                long want = Math.min(share, remaining);
                long inserted = sinks[i].insert(want, simulate);
                if (inserted < 0L) inserted = 0L;
                remaining -= inserted;
                if (inserted > 0L) progressed = true;
                if (inserted < want) {
                    dead[i] = true;
                    alive--;
                }
            }
            if (!progressed) break;
        }
        // 第二段：剩余电给双向容器（接收优先级最低；单轮均分、不无限追灌——收不下的退回上游）
        if (remaining > 0L && !bidirSinks.isEmpty()) {
            long share = Math.max(1L, remaining / bidirSinks.size());
            for (EnergySink s : bidirSinks) {
                if (remaining <= 0L) break;
                long want = Math.min(share, remaining);
                long inserted = s.insert(want, simulate);
                if (inserted < 0L) inserted = 0L;
                remaining -= inserted;
            }
        }
        long insertedTotal = budget - remaining;
        this.diagInserted = insertedTotal;
        return insertedTotal;
    }

    /**
     * 解析单台下游机器的能量注入目标：GL long(FE) → Mek strict(J) → Forge int(FE)；都不支持返回 null。
     * 统一契约：{@link EnergySink#insert} 的入参与返回值均为 <b>FE</b>；Mek 下游在此做 FE→J 注入、
     * 返回值 J→FE 转回（避免把 FE 当 J 灌入造成 2.5 倍偏差）。
     */
    @Nullable
    private EnergySink resolveSink(RouterNetwork.Machine m) {
        Level w = machineLevel(m);
        if (w == null) return null;
        var face = m.side.getOpposite();
        GLLongEnergyHandler gl = CapabilityCache.longEnergy(w, m.pos, face);
        if (gl != null) {
            return gl::insertEnergy;
        }
        BlockEntity be = w.getBlockEntity(m.pos);
        if (be != null && GasUtils.strictEnergyCapacity(be, face) >= 0L) {
            return (amtFe, sim) -> {
                // FE → J 注入 Mek；插入量 J → FE 转回，保持 FE 契约。
                // 大额防蒸发：convertFrom(FE→J) 内部 clampToLong 饱和（amtFe > Long.MAX/conv 时静默丢电），
                // 故按换算率切安全小批循环注入——每批不溢出，数学上严格守恒。
                var feUnit = mekanism.common.util.UnitDisplayUtils.EnergyUnit.FORGE_ENERGY;
                double conv = feUnit.getConversion();
                if (conv <= 0) return 0L;
                long maxSafeFe = (long) (Long.MAX_VALUE / conv / 2);
                if (maxSafeFe <= 0L) return 0L;
                long totalFe = 0L;
                long remFe = amtFe;
                for (int batch = 0; remFe > 0L && batch < 64; batch++) {
                    long batchFe = Math.min(remFe, maxSafeFe);
                    long jAmt = feUnit.convertFrom(batchFe);
                    long jInserted = GasUtils.insertStrictEnergy(be, face, jAmt, sim);
                    long feIns = jInserted < 0L ? 0L : feUnit.convertTo(jInserted);
                    totalFe += feIns;
                    if (feIns <= 0L) break;      // 拒收 → 停
                    remFe -= feIns;              // 按实际注入回算扣减，总量不超发
                    if (jInserted < jAmt) break; // 罐满（本批没吃满）→ 停
                }
                return totalFe;
            };
        }
        IEnergyStorage fe = CapabilityCache.energy(w, m.pos, face);
        if (fe != null) {
            return (amt, sim) -> (long) fe.receiveEnergy((int) Math.min(amt, Integer.MAX_VALUE), sim);
        }
        return null;
    }

    /** GL 长整能量视图（long，通道不储能，只转发；stored/capacity = 下游 SINK 聚合）。 */
    private final class RouterLongEnergyStorage implements GLLongEnergyHandler {
        @Override public long getEnergyStored() { return downstreamEnergy()[0]; }
        @Override public long getMaxEnergyStored() { return downstreamEnergy()[1]; }
        @Override public long insertEnergy(long maxInsert, boolean simulate) { return distributeEnergy(maxInsert, simulate); }
        @Override public long extractEnergy(long maxExtract, boolean simulate) { return 0L; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    /** Mekanism 长整能量接收视图（long J，软依赖）；懒创建由 {@link #getStrictEnergyHandler()} 守卫。 */
    public Object getStrictEnergyHandler() {
        if (strictEnergyHandler == null) {
            strictEnergyHandler = new RouterStrictEnergyHandler();
        }
        return strictEnergyHandler;
    }

    private final class RouterStrictEnergyHandler implements IStrictEnergyHandler {
        @Override public int getEnergyContainerCount() { return 1; }
        @Override public long getEnergy(int container) { return downstreamEnergyJ()[0]; }
        @Override public void setEnergy(int container, long energy) { }
        @Override public long getMaxEnergy(int container) { return downstreamEnergyJ()[1]; }
        @Override public long getNeededEnergy(int container) {
            long[] agg = downstreamEnergyJ();
            return Math.max(0L, agg[1] - agg[0]);
        }
        @Override public long insertEnergy(int container, long amount, @NotNull Action action) {
            if (amount <= 0L) return amount;
            // Mek 入参是 J；distributeEnergy 契约是 FE——双向换算（入 J→FE，返回 FE→J）
            var feUnit = UnitDisplayUtils.EnergyUnit.FORGE_ENERGY;
            long feAmt = feUnit.convertTo(amount);
            long feInserted = distributeEnergy(feAmt, action == mekanism.api.Action.SIMULATE);
            return amount - feUnit.convertFrom(feInserted);
        }
        @Override public long extractEnergy(int container, long amount, @NotNull Action action) { return 0L; }
    }

    private class RouterEnergyStorage implements IEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (maxReceive <= 0) return 0;
            long budget = Math.min((long) maxReceive, (long) MAX_RECEIVE_PER_CALL);
            long inserted = distributeEnergy(budget, simulate);
            return (int) Math.min(Integer.MAX_VALUE, inserted);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) { return 0; }
        @Override
        public int getEnergyStored() {
            // J-ENERGY：显示下游储备总和（int 截断安全：聚合可能超 int 上限，钳到 MAX_VALUE）
            long[] agg = downstreamEnergy();
            return (int) Math.min(Integer.MAX_VALUE, agg[0]);
        }
        @Override
        public int getMaxEnergyStored() {
            long[] agg = downstreamEnergy();
            return (int) Math.min(Integer.MAX_VALUE, agg[1]);
        }
        @Override
        public boolean canExtract() { return false; }
        @Override
        public boolean canReceive() { return true; }
    }
}
