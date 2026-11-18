package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.logic.CapabilityCache;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import lombok.Getter;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class RouterTileEntity extends BlockEntity {
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_GAS = 2;

    private final PipeFilter[] inputFilters = new PipeFilter[3];
    private final PipeFilter[] outputFilters = new PipeFilter[3];
    @Getter
    private int inputTransferMode = 0;
    @Getter
    private int outputTransferMode = 0;
    private RouterNetwork.CachedGroup lastGroup = null;
    private List<RouterNetwork.Machine> machines = List.of();
    private int structVersion = 0;

    /**
     * 无线桥接结果缓存（用户实测「卡住 / 保存并退出卡在保存界面」根因修复）。
     * 旧实现 {@code bridgedMachines(cap)} 每次被 handler 热方法（getSlots/getChemicalInTank/
     * insertChemical…）调用时都重做「路由器组 BFS + 无线频道查询 + 全机器能力扫描」，
     * 多组同频道时每 tick 就是 O(槽数×组数×机器数) 次世界访问 → 服务端线程被拖死。
     * 改为缓存：仅组结构变化或每 {@link #BRIDGE_TTL_TICKS} tick 重算一次，热路径只读三份列表（O(1)）。
     */
    private List<RouterNetwork.Machine> bridgedItem = List.of();
    private List<RouterNetwork.Machine> bridgedFluid = List.of();
    private List<RouterNetwork.Machine> bridgedChemical = List.of();
    /** 审计 P1#5：能量跨频道桥接（能量路由器 refreshIfNeeded 复用）。 */
    private List<RouterNetwork.Machine> bridgedEnergy = List.of();
    private long bridgeStamp = -1L;
    private static final int BRIDGE_TTL_TICKS = 20;

    // ---- 模式 4（试验）：模式 3 的均分+逐台灌满 + 每台机器槽数缓存 ----
    // 背景：Mek 的 IMekanismInventory.getSlots() 每次调用都 new ArrayList + addAll
    //（jstack 实证 32/60 采样落点），模式 3 单次 insertItem 遍历全部 n 台 × getSlots，
    // 256 台时 ≈15ms/次调用，直接击穿管道引擎 4ms 时间预算。
    // 模式 4 与模式 3 语义完全一致（均分+carry 滚动），仅「每台槽数」改为缓存读取：
    // 缓存失效 = 机器列表重建（引用变化）/ 机器数变化 / TTL（200t，兜底机器形态动态变化）。
    // 确认稳定后模式 3 可退役（当前保留作 A/B 对比）。
    private int[] mode4SlotCounts = new int[0];
    private List<RouterNetwork.Machine> mode4SlotCountsList = List.of();
    private long mode4SlotCountsTick = Long.MIN_VALUE;

    // ---- 可插入槽位缓存（A 通用 + B Mek 专用 + C 优先上次成功）----
    // 背景（2026-11-15）：模式 4 遍历 getSlots() 全部 18 槽（9 输入 + 9 输出），
    // 但输出槽 insertItem 必然被拒——256 台 × 9 = 2304 次跨 mod 调用纯浪费（占 50%）。
    // 三层策略：
    //   B（Mek 专用）：IMekanismInventory.getInventorySlots + isItemValid 精准筛出可插入槽，
    //                  零试探（isItemValid 是纯 validator.test，无容器遍历）。
    //   A（通用）：非 Mek handler 首次全遍历试探一次，记录哪些槽接受（输出槽会被拒）。
    //   C（通用）：lastGoodSlot 记住上次成功的槽，热路径优先试它（通常 1 次命中）。
    // 缓存按 ItemKey（含组件）分键——isItemValid 依赖物品类型（粉碎工厂只收矿石）。
    /** 每台机器的可插入槽索引（按 ItemKey 分键，与 itemCapMap 同结构）。 */
    private final java.util.Map<RouterNetwork.Machine, int[]> insertableSlotsCache = new java.util.IdentityHashMap<>();
    /** 缓存所属的机器列表引用（引用变化 = 机器增减 → 整体失效）。 */
    private List<RouterNetwork.Machine> insertableSlotsList = List.of();
    /** 缓存所属的物品 key（物品变化 → 整体失效；Map 的 key 已是 Machine，故这里记当前物品）。 */
    private net.minecraft.world.item.Item insertableSlotsItem;
    private Object insertableSlotsPatch;
    /** 上次成功插入的槽索引（C 方案：-1 = 未知，热路径优先试它）。 */
    private int[] lastGoodSlot = new int[0];
    /** 槽位缓存刷新时刻（TTL 200t，与 mode4SlotCounts 同节奏）。 */
    private long insertableSlotsTick = Long.MIN_VALUE;
    private static final int SLOT_CACHE_TTL_TICKS = 200;

    /**
     * 化学聚合缓存（按 registeredName 去重求和，每种化学一条；amount = 全网合计）。
     * 供对外 {@code getChemicalTanks()/getChemicalInTank()} 按「化学种类」呈现，避免路由器把
     * 多台机器伪装成多个 tank 后被 Mekanism 自带 Jade/TOP 逐机器渲染成多条（用户反馈：5 条氧）。
     * 随 {@link #recomputeBridged()} 同频重建（组变化或每 {@link #BRIDGE_TTL_TICKS} tick），
     * 热路径只读本列表（O(1)），不做世界访问。
     */
    private List<ChemicalStack> chemicalAgg = List.of();

    @Getter
    private final IItemHandler itemHandler = new RouterItemHandler();
    @Getter
    private final IFluidHandler fluidHandler = new RouterFluidHandler();
    // 软依赖 Mekanism：不在字段初始化时 new RouterChemicalHandler()（其 implements IChemicalHandler，
    // 无 Mekanism 时会类加载即崩）。改为懒创建，仅 getChemicalHandler() 首次调用时实例化，
    // 而调用方（GLCapabilities.registerGasHandlers）已由 isMekanismInstalled() 守卫。
    private Object chemicalHandler;

    public RouterTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        for (int i = 0; i < 3; i++) {
            inputFilters[i] = new PipeFilter();
            outputFilters[i] = new PipeFilter();
        }
    }

    public PipeFilter getInputFilter(int type) { return inputFilters[type]; }
    public PipeFilter getOutputFilter(int type) { return outputFilters[type]; }

    public IChemicalHandler getChemicalHandler() {
        if (chemicalHandler == null) {
            chemicalHandler = new RouterChemicalHandler();
        }
        return (IChemicalHandler) chemicalHandler;
    }

    /**
     * 问题7（P-7a / RC-10）：GUI 下发扩展为完整配置——{@code InputMode/OutputMode} +
     * {@code Input.0/1/2} + {@code Output.0/1/2} 六键（旧版只有两个模式键，GUI 全幽灵值根因）。
     * {@code save} 需要 registryAccess（ghost 编解码）；level 未就绪时 provider 为 null，
     * PipeFilter.save 对 null 安全（只写开关位与空列表）。
     */
    @Nullable
    public CompoundTag getConfigNbt() {
        CompoundTag cfg = new CompoundTag();
        cfg.putInt("InputMode", inputTransferMode);
        cfg.putInt("OutputMode", outputTransferMode);
        var provider = level != null ? level.registryAccess() : null;
        CompoundTag inputTag = new CompoundTag();
        CompoundTag outputTag = new CompoundTag();
        for (int i = 0; i < 3; i++) {
            inputTag.put(String.valueOf(i), inputFilters[i].save(new CompoundTag(), provider));
            outputTag.put(String.valueOf(i), outputFilters[i].save(new CompoundTag(), provider));
        }
        cfg.put("Input", inputTag);
        cfg.put("Output", outputTag);
        return cfg;
    }

    /**
     * 问题7（P-7a）：GUI 回传统一入口（SyncRouterPacket.handle 调用）。
     * 模式键 contains 才写并钳位 0..2；回传协议双轨——
     * ①优先 {@code Config.Input/.Output.<type>}（新协议：六视图 4 开关+Tags+Ghosts 全量，
     * 键存在即完整意图，缺子键安全）；②缺省回落 {@code Filters.<i> + Dir}（旧单视图语义，
     * 兼容既有调用方）。Dir/Type 为 GUI 焦点态，不持久化到 BE。
     * 主档读档走 loadAdditional（勿混淆，RC-15 交叉指认纪律）。
     */
    public void applyConfig(CompoundTag cfg) {
        if (cfg == null) {
            return;
        }
        if (cfg.contains("InputMode")) {
            inputTransferMode = Math.clamp(cfg.getInt("InputMode"), 0, 4);
        }
        if (cfg.contains("OutputMode")) {
            outputTransferMode = Math.clamp(cfg.getInt("OutputMode"), 0, 4);
        }
        // [临时诊断] 确认 GUI 的模式切换是否真的下发到服务端（排查模式未生效）。
        // 低频（仅 applyConfig 时），不接 diagLogOn 总闸。
        com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                "[GL diag] applyConfig inputMode={} outputMode={} hasInputKey={} pos={}",
                inputTransferMode, outputTransferMode, cfg.contains("InputMode"),
                getBlockPos().toShortString());
        var provider = level != null ? level.registryAccess() : null;
        if (cfg.contains("Config", Tag.TAG_COMPOUND)) {
            // 新协议：双侧六视图全量（RouterMenu.buildConfig 键完备性契约）。
            CompoundTag cfgRoot = cfg.getCompound("Config");
            for (int d = 0; d < 2; d++) {
                PipeFilter[] target = d == 0 ? inputFilters : outputFilters;
                CompoundTag side = cfgRoot.getCompound(d == 0 ? "Input" : "Output");
                for (int t = 0; t < 3; t++) {
                    CompoundTag sub = side.getCompound(String.valueOf(t));
                    if (!sub.isEmpty()) {
                        target[t].loadPartial(sub, provider);
                    }
                }
            }
        } else {
            // 旧协议回落：Filters.<i> 按 Dir 定侧。
            CompoundTag filters = cfg.getCompound("Filters");
            if (!filters.isEmpty()) {
                int dir = Math.clamp(cfg.getInt("Dir"), 0, 1);
                PipeFilter[] target = dir == 0 ? inputFilters : outputFilters;
                for (int i = 0; i < 3; i++) {
                    if (filters.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                        target[i].loadPartial(filters.getCompound(String.valueOf(i)), provider);
                    }
                }
            }
        }
        structVersion++;
        setChanged();
    }

    private void refreshIfNeeded() {
        if (level == null) return;
        RouterNetwork.CachedGroup cached = RouterNetwork.cachedGroup(level, getBlockPos());
        boolean groupChanged = cached != lastGroup;
        if (groupChanged) {
            lastGroup = cached;
            machines = RouterNetwork.findMachines(level, cached.group, getBlockPos());
        }
        // 桥接缓存：组变化即时重算；否则每 BRIDGE_TTL_TICKS 重算一次（吸收跨组/频道变化）。
        long now = level.getGameTime();
        if (groupChanged || bridgeStamp < 0 || now - bridgeStamp >= BRIDGE_TTL_TICKS) {
            bridgeStamp = now;
            recomputeBridged();
        }
    }

    public void invalidateGroup() { lastGroup = null; }

    /**
     * 步骤 3.0c（X2）：危险重载——{@code this.level} 未就绪（ghost 还原路径先 new 再 load）
     * 时 provider 为 null，PipeFilter.load 解析 ItemStack 即 NPE。ghost 还原已改走
     * {@link #loadAdditional(CompoundTag, HolderLookup.Provider)} 显式传
     * {@code level.registryAccess()}；保留本方法仅为序列化框架兼容，勿在新代码调用。
     */
    @Deprecated
    public void load(CompoundTag tag) {
        loadAdditional(tag, level != null ? level.registryAccess() : null);
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        inputTransferMode = compound.getInt("InputMode");
        outputTransferMode = compound.getInt("OutputMode");
        if (compound.contains("Input", Tag.TAG_COMPOUND)) {
            CompoundTag tag = compound.getCompound("Input");
            for (int i = 0; i < 3; i++) {
                if (tag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    inputFilters[i].load(tag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
        if (compound.contains("Output", Tag.TAG_COMPOUND)) {
            CompoundTag tag = compound.getCompound("Output");
            for (int i = 0; i < 3; i++) {
                if (tag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    outputFilters[i].load(tag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
    }

    @Override
    public void saveAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        compound.putInt("InputMode", inputTransferMode);
        compound.putInt("OutputMode", outputTransferMode);
        CompoundTag inputTag = new CompoundTag();
        for (int i = 0; i < 3; i++) inputTag.put(String.valueOf(i), inputFilters[i].save(new CompoundTag(), provider));
        CompoundTag outputTag = new CompoundTag();
        for (int i = 0; i < 3; i++) outputTag.put(String.valueOf(i), outputFilters[i].save(new CompoundTag(), provider));
        compound.put("Input", inputTag);
        compound.put("Output", outputTag);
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

    // ---- Inner Handler Classes ----

    /** 按介质能力位过滤的机器列表（提取侧聚合用；调用前先 refreshIfNeeded）。 */
    private List<RouterNetwork.Machine> machinesWithCap(int cap) {
        List<RouterNetwork.Machine> list = new ArrayList<>();
        for (RouterNetwork.Machine m : machines) {
            if ((m.caps & cap) != 0) {
                list.add(m);
            }
        }
        return list;
    }

    /**
     * 无线组级桥接（用户诉求：同频道无线连接器把两堆路由器"算同一堆"）——<b>只读缓存版</b>。
     *
     * <p>实际计算在 {@link #recomputeBridged()}（由 {@link #refreshIfNeeded()} 按「组结构变化
     * 或每 {@link #BRIDGE_TTL_TICKS} tick」节流触发）；本方法仅按介质返回对应缓存列表，
     * 热路径零世界访问（旧版每次现算 BFS/能力扫描导致服务端线程被拖死，见字段注释）。</p>
     */
    private List<RouterNetwork.Machine> bridgedMachines(int cap) {
        // 兜底：尚未构建过（正常路径各 handler 已先 refreshIfNeeded）时补一次；之后纯读缓存。
        if (bridgeStamp < 0 && level != null) {
            refreshIfNeeded();
        }
        if (cap == RouterNetwork.CAP_ITEM) {
            return bridgedItem;
        }
        if (cap == RouterNetwork.CAP_FLUID) {
            return bridgedFluid;
        }
        if (cap == RouterNetwork.CAP_CHEMICAL) {
            return bridgedChemical;
        }
        if (cap == RouterNetwork.CAP_ENERGY) {
            // 审计 P1#5：能量桥接列表对外可见
            return bridgedEnergy;
        }
        return List.of();
    }

    /**
     * 按传输模式排序的机器列表（补齐参考版 orderedMachines）：
     * mode0=原顺序（直接返回缓存，零分配）；mode1=距离升序（最近优先）；mode2=降序（最远优先）。
     * 跨组桥接机器 distance=0 视为未知距离，排 mode1 末尾 / mode2 最前。
     */
    private List<RouterNetwork.Machine> orderedMachines(int capBit, boolean input) {
        List<RouterNetwork.Machine> base = bridgedMachines(capBit);
        int mode = input ? inputTransferMode : outputTransferMode;
        if (mode != 1 && mode != 2) {
            return base;
        }
        List<RouterNetwork.Machine> list = new java.util.ArrayList<>(base);
        java.util.Comparator<RouterNetwork.Machine> cmp = java.util.Comparator.comparingInt(
                (RouterNetwork.Machine m) -> m.distance <= 0 ? Integer.MAX_VALUE : m.distance);
        list.sort(mode == 2 ? cmp.reversed() : cmp);
        return list;
    }

    /** 重算三份桥接机器列表（仅在组变化 / TTL 到期时调用）。 */
    private void recomputeBridged() {
        List<RouterNetwork.Machine> extra = collectBridgedMachines();
        bridgedItem = mergeWithCap(machines, extra, RouterNetwork.CAP_ITEM);
        bridgedFluid = mergeWithCap(machines, extra, RouterNetwork.CAP_FLUID);
        bridgedChemical = mergeWithCap(machines, extra, RouterNetwork.CAP_CHEMICAL);
        // 审计 P1#5：能量路由器复用桥接列表——collectBridgedMachines 已扫 CAP_ENERGY
        // （ neighbouring EnergyStorage），补一份 bridgedEnergy 供能量路由器跨频道分发。
        bridgedEnergy = mergeWithCap(machines, extra, RouterNetwork.CAP_ENERGY);
        // 化学对外视图改为「按化学种类聚合」：重建聚合缓存（每种一条，amount=全网合计）。
        chemicalAgg = buildChemicalAggregate();
    }

    /**
     * 按 registeredName 聚合桥接化学机器的全部罐（每种化学一条，amount=全网合计）。
     * 仅在 {@link #recomputeBridged()} 内、组变化或每 {@link #BRIDGE_TTL_TICKS} tick 调用一次，
     * 不在热路径执行。无化学机器（含未装 Mekanism 时 bridgedChemical 恒空）直接返回空表。
     */
    private List<ChemicalStack> buildChemicalAggregate() {
        if (bridgedChemical.isEmpty() || level == null) {
            return List.of();
        }
        java.util.Map<String, long[]> agg = new java.util.LinkedHashMap<>();
        java.util.Map<String, ChemicalStack> proto = new java.util.HashMap<>();
        for (RouterNetwork.Machine m : bridgedChemical) {
            Level w = machineLevel(m);
            if (w == null) {
                continue;
            }
            Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
            if (!(hObj instanceof IChemicalHandler h)) {
                continue;
            }
            for (int t = 0; t < h.getChemicalTanks(); t++) {
                ChemicalStack c = h.getChemicalInTank(t);
                if (c.isEmpty()) {
                    continue;
                }
                String key = c.getChemicalHolder().getRegisteredName();
                if (key.isEmpty()) {
                    continue;
                }
                agg.computeIfAbsent(key, k -> new long[1])[0] += c.getAmount();
                proto.putIfAbsent(key, c.copy());
            }
        }
        List<ChemicalStack> out = new ArrayList<>(agg.size());
        for (java.util.Map.Entry<String, long[]> e : agg.entrySet()) {
            ChemicalStack p = proto.get(e.getKey());
            if (p == null) {
                continue;
            }
            ChemicalStack c = p.copy();
            c.setAmount(Math.min(e.getValue()[0], Long.MAX_VALUE));
            out.add(c);
        }
        return out;
    }

    private static List<RouterNetwork.Machine> mergeWithCap(
            List<RouterNetwork.Machine> base, List<RouterNetwork.Machine> extra, int cap) {
        List<RouterNetwork.Machine> out = new ArrayList<>();
        for (RouterNetwork.Machine m : base) {
            if ((m.caps & cap) != 0) {
                out.add(m);
            }
        }
        for (RouterNetwork.Machine m : extra) {
            if ((m.caps & cap) != 0) {
                out.add(m);
            }
        }
        return out;
    }

    /**
     * 收集「同频道其它连接器所在路由器组」的机器（不含本组已有，按 DimPos 去重）。
     * 仅服务端执行：客户端/JEI 查询返回空（同旧行为）。连接器须贴着路由器（6 邻接）才归属该组。
     */
    private List<RouterNetwork.Machine> collectBridgedMachines() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return List.of();
        }
        RouterNetwork.CachedGroup own = lastGroup;
        if (own == null) {
            return List.of();
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (RouterNetwork.Machine m : machines) {
            seen.add(m.dim.location() + "|" + m.pos.asLong());
        }
        // 1. 本组邻接的无线连接器频道集合。
        java.util.Set<String> channels = new java.util.LinkedHashSet<>();
        for (RouterNetwork.DimPos member : own.group) {
            if (!member.dim.equals(level.dimension())) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                BlockPos near = member.pos.relative(dir);
                if (level.getBlockEntity(near) instanceof WirelessConnectorTileEntity conn) {
                    String ch = conn.getChannel();
                    if (ch != null && !ch.isEmpty()) {
                        channels.add(ch);
                    }
                }
            }
        }
        if (channels.isEmpty()) {
            return List.of();
        }
        // 2. 各频道 → 同频道其它连接器 → 邻接路由器组 → 机器（去重）。
        List<RouterNetwork.Machine> extras = new ArrayList<>();
        RouterWirelessStorage storage = RouterWirelessStorage.get(serverLevel);
        for (String channel : channels) {
            for (RouterNetwork.DimPos connPos : storage.connectorsOn(channel)) {
                Level w = connPos.dim.equals(level.dimension()) ? level
                        : serverLevel.getServer().getLevel(connPos.dim);
                if (w == null) {
                    continue;
                }
                for (Direction dir : Direction.values()) {
                    BlockPos near = connPos.pos.relative(dir);
                    if (!(w.getBlockState(near).getBlock()
                            instanceof com.tqls.starplan.generallogistics.blocks.RouterBaseBlock)) {
                        continue;
                    }
                    RouterNetwork.CachedGroup group = RouterNetwork.cachedGroup(w, near);
                    for (RouterNetwork.Machine mm : RouterNetwork.findMachines(w, group.group, null)) {
                        if (seen.add(mm.dim.location() + "|" + mm.pos.asLong())) {
                            extras.add(mm);
                        }
                    }
                }
            }
        }
        return extras;
    }

    private final class RouterItemHandler
            implements IItemHandler, com.tqls.starplan.generallogistics.api.AggregatedItemHandler {
        // 探测缓存（2026-11-13）：模式 0 第一遍逐台探测每次约 3.9ms（56 台工厂实测），
        // 一个 pass 的多源槽循环会对同一目标重复探测（SIMULATE 不改状态，容量不变）。
        // 缓存最近一次探测的 caps/total：同 tick + 同物品（含组件）+ 同机器列表实例时复用；
        // EXECUTE 实际插入后增量修正（占用容量同步扣减，保证同 tick 内后续 SIMULATE 精确）；
        // 机器列表重建（引用变化）或跨 tick 自动失效。
        private net.minecraft.world.item.Item probeCacheItem;
        private Object probeCachePatch;
        private long probeCacheTick = Long.MIN_VALUE;
        private List<RouterNetwork.Machine> probeCacheList;
        private long[] probeCacheCaps;
        private long probeCacheTotal;
        @Override
        public int getSlots() { refreshIfNeeded(); return bridgedMachines(RouterNetwork.CAP_ITEM).size(); }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack getStackInSlot(int slot) {
            // P-1 后续（用户实测"管道无法从路由器抽取"）：提取侧聚合实装——
            // slot 语义 = 第 slot 台 item 机器（一台机器一个聚合槽），返回其第一个非空槽的只读视图。
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = orderedMachines(RouterNetwork.CAP_ITEM, false);
            if (slot < 0 || slot >= list.size()) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            Level w = machineLevel(list.get(slot));
            if (w == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            IItemHandler h = CapabilityCache.item(w, list.get(slot).pos, list.get(slot).side.getOpposite());
            if (h == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            // 性能：getSlots() 在 Mek 侧每次调用都 new ArrayList + addAll（jstack 实测 32/60 采样落点），
            // 循环条件里反复调用会把分配量放大到 N 倍——循环外取一次（tick 内槽数稳定）。
            int slots = h.getSlots();
            for (int s = 0; s < slots; s++) {
                net.minecraft.world.item.ItemStack st = h.getStackInSlot(s);
                if (!st.isEmpty()) {
                    return st;
                }
            }
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack insertItem(int slot, net.minecraft.world.item.ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return stack;
            if (!inputFilters[0].matchesItem(stack)) return stack;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = bridgedMachines(RouterNetwork.CAP_ITEM);
            if (list.isEmpty()) return stack;
            // [临时诊断] 确认目标机器数量与当前模式——排查「A 改造为何未生效」。
            // 待定位后移除。
            if (simulate && !stack.isEmpty()
                    && com.tqls.starplan.generallogistics.logic.PipeTransferHandler.diagLogOn
                    && com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.isDebugEnabled()) {
                com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                        "[GL diag] insertItem sim mode={} machines={} amount={} pos={}",
                        inputTransferMode, list.size(), stack.getCount(), RouterTileEntity.this.getBlockPos().toShortString());
            }
            if (inputTransferMode == 0) {
                // 用户诉求（均分）：按「目标真实容量比例」分配（A 改造）。
                // 旧实现 share = 传入量/机器数——份额随传入量变化，导致探测（传大探针）与
                // 执行（传分配量）算出不同份额，探测结论与实际插入严重脱节
                //（实测 extracted=640 仅 inserted=48，白搬 92%）。
                // 新实现：先 SIMULATE 探每台机器真实可收量 cap_i，再按 cap_i/Σcap 分配——
                // 份额只由目标容量决定，与传入量无关，探测与执行结果必然一致。
                net.minecraft.world.item.ItemStack remaining = stack.copy();
                int n = list.size();
                long[] caps = new long[n];
                IItemHandler[] handlers = new IItemHandler[n];
                long totalCap = 0L;
                // 第一遍：探测每台真实可收量。
                // 探针量 = 本次传入量（stack.getCount()）——SIMULATE 与 EXECUTE 两次调用
                // 传入量不同时，各自按「自己的量」探测/分配，比例基准自洽：
                //   探测：cap_i 是「传入 640 时这台能收多少」
                //   执行：share_i = 150 × cap_i / Σcap（比例不变）
                // 这样份额比例始终由容量决定，与传入量解耦。
                int probeAmount = stack.getCount();
                // 探测缓存命中：同 tick + 同物品（含组件）+ 同机器列表实例 → 直接复用 caps/total。
                // 复用时跳过第一遍逐台探测（56 台工厂实测每次约 3.9ms，pass 内多源槽会重复探测）。
                // EXECUTE 后有增量修正，同 tick 内缓存保持精确；跨 tick 自动失效（机器消耗腾空间）。
                long tickNow = level != null ? level.getGameTime() : Long.MIN_VALUE;
                boolean probeCacheHit = probeCacheCaps != null && probeCacheCaps.length == n
                        && probeCacheItem == stack.getItem()
                        && java.util.Objects.equals(probeCachePatch, stack.getComponentsPatch())
                        && probeCacheTick == tickNow
                        && probeCacheList == list;
                if (probeCacheHit) {
                    caps = probeCacheCaps;
                    totalCap = probeCacheTotal;
                } else {
                    for (int i = 0; i < n; i++) {
                        RouterNetwork.Machine m = list.get(i);
                        Level w = machineLevel(m);
                        if (w == null) continue;
                        IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                        if (h == null) continue;
                        handlers[i] = h;
                        long cap = probeCapacity(h, stack, probeAmount);
                        if (cap > 0L) {
                            caps[i] = cap;
                            totalCap += cap;
                        }
                    }
                    // 写缓存（克隆副本：本地 caps 与缓存分离，EXECUTE 修正只作用缓存）
                    // 写缓存（克隆副本：本地 caps 与缓存分离，EXECUTE 修正只作用缓存）
                    probeCacheItem = stack.getItem();
                    probeCachePatch = stack.getComponentsPatch();
                    probeCacheTick = tickNow;
                    probeCacheList = list;
                    probeCacheCaps = caps.clone();
                    probeCacheTotal = totalCap;
                }
                if (totalCap <= 0L) {
                    return remaining; // 全满：背压，不抽取
                }
                // [临时诊断] 打印每台 cap 与总容量——验证 A 改造的容量比例是否合理。
                // 总闸：debug && pipeDiagLog（PipeTransferHandler.diagLogOn）。
                if (simulate
                        && com.tqls.starplan.generallogistics.logic.PipeTransferHandler.diagLogOn
                        && com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.isDebugEnabled()) {
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < n; i++) {
                        if (i > 0) sb.append(',');
                        sb.append(caps[i]);
                    }
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                            "[GL diag] mode0 caps=[{}] totalCap={} in={} pos={}",
                            sb, totalCap, stack.getCount(), RouterTileEntity.this.getBlockPos().toShortString());
                }
                // 第二遍：按容量比例分配并执行
                for (int i = 0; i < n && !remaining.isEmpty(); i++) {
                    IItemHandler h = handlers[i];
                    if (h == null || caps[i] <= 0L) continue;
                    // 份额 = 传入量 × cap_i / Σcap（比例由容量决定，与传入量绝对值无关）
                    long share = (long) Math.ceil((double) stack.getCount() * caps[i] / totalCap);
                    int wantCount = (int) Math.min(Math.min(share, caps[i]), remaining.getCount());
                    if (wantCount <= 0) continue;
                    net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                    // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
                    int targetSlots = h.getSlots();
                    for (int targetSlot = 0; targetSlot < targetSlots && !offer.isEmpty(); targetSlot++) {
                        offer = h.insertItem(targetSlot, offer, simulate);
                    }
                    remaining.shrink(wantCount - offer.getCount());
                    // 探测缓存增量修正：EXECUTE 实际插入占用容量，缓存同步扣减——
                    // 保证同 tick 内后续 SIMULATE/EXECUTE 用「插入后的剩余容量」，
                    // 避免「缓存虚高 → 探测超发 → 抽了退回」。
                    // cacheHit 时 caps 与 probeCacheCaps 同引用，本地 caps[i] 同步减小也正确
                    //（反映该机器实际剩余容量）；miss 时 probeCacheCaps 是克隆副本，互不影响。
                    if (!simulate && probeCacheCaps != null && i < probeCacheCaps.length) {
                        int delta = wantCount - offer.getCount();
                        if (delta > 0) {
                            probeCacheCaps[i] = Math.max(0L, probeCacheCaps[i] - delta);
                            probeCacheTotal = Math.max(0L, probeCacheTotal - delta);
                        }
                    }
                }
                // [临时诊断] 打印 A 分支返回的 remaining——判定失真出在 share 计算还是 probeItem 侧。
                // 总闸：debug && pipeDiagLog（PipeTransferHandler.diagLogOn）。
                if (simulate
                        && com.tqls.starplan.generallogistics.logic.PipeTransferHandler.diagLogOn
                        && com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.isDebugEnabled()) {
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                            "[GL diag] mode0 return remaining={} in={} totalCap={} pos={}",
                            remaining.getCount(), stack.getCount(), totalCap,
                            RouterTileEntity.this.getBlockPos().toShortString());
                }
                return remaining;
            }
            if (inputTransferMode == 3) {
                // 模式 3（玩家可选）：均分意图 + 逐台灌满——**单轮实现**。
                //
                // 【修复 2026-11-13】原实现是「第一轮均分 + 第二轮灌满」两轮循环，导致
                // SIMULATE 下重复计数：SIMULATE 不改目标状态，两轮都会看到同一批空位，
                // 探测值虚高到 2 倍（实测 extracted=344 = 真实容量 172 × 2），
                // 于是抽 344 只插 172、退 172，效率 50%。
                //
                // 新实现单轮遍历：每台可用额度 = 均分份额 + 前面机器没吃完的 carry，
                // 塞不完的立即滚给下一台（而不是留到第二轮再遍历一遍）。
                // 语义与「先均分、剩余补漏」等价，但只有一轮遍历，探测不会重复计数。
                net.minecraft.world.item.ItemStack remaining = stack.copy();
                int n = list.size();
                int total = remaining.getCount();
                long shareTarget = Math.max(1, (long) Math.ceil((double) total / Math.max(1, n)));
                long carry = 0L; // 前面机器没塞完的额度，滚给下一台
                for (RouterNetwork.Machine m : list) {
                    if (remaining.isEmpty()) break;
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                    if (h == null) continue;
                    // 本台额度 = 均分份额 + 前面积累的剩余（最后一台自然承担全部余量）
                    long quota = shareTarget + carry;
                    int wantCount = (int) Math.min(Math.min(quota, remaining.getCount()), Integer.MAX_VALUE);
                    if (wantCount <= 0) continue;
                    net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                    int targetSlots = h.getSlots();
                    for (int targetSlot = 0; targetSlot < targetSlots && !offer.isEmpty(); targetSlot++) {
                        offer = h.insertItem(targetSlot, offer, simulate);
                    }
                    long inserted = wantCount - offer.getCount();
                    remaining.shrink((int) inserted);
                    carry = quota - inserted; // 没塞完的额度滚到下一台
                }
                return remaining;
            }
            if (inputTransferMode == 4) {
                // 模式 4（试验）：模式 3 的均分+逐台灌满 + 每台机器槽数缓存——
                // 语义与模式 3 完全一致（shareTarget 均分 + carry 滚动 + handler 自拒），
                // 唯一差异：「每台槽数」从缓存读取，消除 Mek getSlots() 每次 new ArrayList 的热点
                //（jstack 实证 32/60 采样落点；256 台单次调用 15ms→约 2.5ms，回 4ms 预算内）。
                // 确认稳定后模式 3 可退役。
                net.minecraft.world.item.ItemStack remaining = stack.copy();
                int n = list.size();
                // 槽数缓存失效：机器列表重建（引用变化）/ 机器数变化 / TTL 200t
                long tickNow = level != null ? level.getGameTime() : 0L;
                if (mode4SlotCountsList != list || mode4SlotCounts.length != n
                        || tickNow - mode4SlotCountsTick > 200) {
                    mode4SlotCounts = new int[n];
                    for (int i = 0; i < n; i++) {
                        RouterNetwork.Machine m = list.get(i);
                        Level w = machineLevel(m);
                        IItemHandler h = w == null ? null : CapabilityCache.item(w, m.pos, m.side.getOpposite());
                        mode4SlotCounts[i] = h == null ? 0 : h.getSlots();
                    }
                    mode4SlotCountsList = list;
                    mode4SlotCountsTick = tickNow;
                }
                int total = remaining.getCount();
                long shareTarget = Math.max(1, (long) Math.ceil((double) total / Math.max(1, n)));
                long carry = 0L;
                for (int i = 0; i < n; i++) {
                    if (remaining.isEmpty()) break;
                    RouterNetwork.Machine m = list.get(i);
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                    if (h == null) continue;
                    // Pipez 式廉价预判：全满机器直接跳过，省一次跨 mod insertItem 调用
                    if (isHandlerFull(h, mode4SlotCounts[i])) continue;
                    long quota = shareTarget + carry;
                    int wantCount = (int) Math.min(Math.min(quota, remaining.getCount()), Integer.MAX_VALUE);
                    if (wantCount <= 0) continue;
                    net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                    // 可插入槽位（A 通用 + B Mek 专用 + C 优先上次成功）：
                    // 只遍历真正接受该物品的槽——输出槽（9 个）不再产生跨 mod 调用。
                    int[] insertSlots = insertableSlotsFor(m, h, remaining, tickNow);
                    // 确保 lastGoodSlot 有本台的槽位（-1 = 未知）
                    if (lastGoodSlot.length <= i) {
                        int[] grown = new int[Math.max(n, i + 1)];
                        java.util.Arrays.fill(grown, -1);
                        System.arraycopy(lastGoodSlot, 0, grown, 0, lastGoodSlot.length);
                        lastGoodSlot = grown;
                    }
                    // C：优先试上次成功的槽（通常 1 次调用命中）
                    int last = lastGoodSlot[i];
                    int goodSlot = -1;   // 本次实际成功插入的槽
                    if (last >= 0 && !offer.isEmpty()) {
                        int before = offer.getCount();
                        offer = h.insertItem(last, offer, simulate);
                        if (offer.getCount() < before) {
                            goodSlot = last;   // 命中
                        }
                    }
                    for (int idx : insertSlots) {
                        if (offer.isEmpty()) break;
                        if (idx == last) continue;   // 已试过
                        int before = offer.getCount();
                        offer = h.insertItem(idx, offer, simulate);
                        if (offer.getCount() < before && goodSlot < 0) {
                            goodSlot = idx;          // 记录首个实际成功的槽
                        }
                    }
                    if (goodSlot >= 0) {
                        lastGoodSlot[i] = goodSlot;   // 下次优先试它
                    }
                    long inserted = wantCount - offer.getCount();
                    remaining.shrink((int) inserted);
                    carry = quota - inserted;
                }
                return remaining;
            }
            // 模式 1/2：按距离排序顺序灌满（最近/最远优先，每台塞满再下一台）。
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            for (RouterNetwork.Machine m : orderedMachines(RouterNetwork.CAP_ITEM, true)) {
                if (remaining.isEmpty()) break;
                Level w = machineLevel(m);
                if (w == null) continue;
                IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                if (h == null) continue;
                // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
                int seqSlots = h.getSlots();
                // Pipez 式廉价预判：全满机器直接跳过
                if (isHandlerFull(h, seqSlots)) continue;
                for (int targetSlot = 0; targetSlot < seqSlots && !remaining.isEmpty(); targetSlot++) {
                    remaining = h.insertItem(targetSlot, remaining, simulate);
                }
            }
            return remaining;
        }

        /**
         * A 改造辅助：探测单个目标 handler 的真实可收量（SIMULATE 逐槽插入）。
         * <p>
         * 与 {@code PipeTransferHandler.probeItem} 的差异：这里探的是「这台机器的槽位能塞多少」，
         * 供模式 0 的按容量比例分配使用；探针量用待分配总量（不放大也不受 budget 影响），
         * 保证探测与执行的份额计算基准一致。
         *
         * @param template 物品模板（决定能塞进哪些槽——受 isItemValidForInsertion 约束）
         * @param probe    探针量（通常传待分配总量）
         * @return 该目标实际能接收的数量
         */
        private static long probeCapacity(IItemHandler handler, net.minecraft.world.item.ItemStack template, int probe) {
            if (probe <= 0) {
                return 0L;
            }
            net.minecraft.world.item.ItemStack full = template.copyWithCount(probe);
            int slots = handler.getSlots();
            for (int s = 0; s < slots && !full.isEmpty(); s++) {
                full = handler.insertItem(s, full, true);
            }
            return probe - full.getCount();
        }

        /**
         * 廉价全满预判（借鉴 Pipez 的 {@code isFull}）。
         *
         * <p>
         * 动机：往一台机器 {@code insertItem} 前，若它已经全满，那次跨 mod 调用纯属浪费
         * （Mek 内部会遍历容器再拒收）。用 {@code getStackInSlot} + {@code getSlotLimit}
         * 做本地预判——这些是 GL 侧的廉价调用，比跨 mod 的 {@code insertItem} 便宜得多。
         *
         * <p>
         * 判定语义：所有槽的 {@code getCount() >= getSlotLimit(slot)} 才算满。
         * 注意这与「这个槽能不能收**这种物品**」无关（那是 insertableSlots 的职责）——
         * 这里只回答「还有没有任何物理空间」。
         *
         * @return true = 全满，调用方应跳过这台机器
         */
        private static boolean isHandlerFull(IItemHandler handler, int slots) {
            for (int s = 0; s < slots; s++) {
                net.minecraft.world.item.ItemStack inSlot = handler.getStackInSlot(s);
                if (inSlot.getCount() < handler.getSlotLimit(s)) {
                    return false;   // 有空位
                }
            }
            return true;
        }

        /**
         * 取「这台机器能插入该物品的槽索引」（A 通用 + B Mek 专用 + C 优先缓存）。
         *
         * <p>
         * 三层策略（详见字段注释）：
         * <ol>
         *   <li><b>B（Mek 专用）</b>：{@code isMekanismInstalled()} 时走
         *       {@code GLMekSlotAdapter}——{@code IInventorySlot.isItemValid} 精准筛出可插入槽，零试探。</li>
         *   <li><b>A（通用）</b>：非 Mek handler 首次全遍历试探一次（{@code insertItem(SIMULATE, 1 个)}），
         *       记录哪些槽接受——输出槽会被拒，从此不再访问。</li>
         *   <li><b>C</b>：结果按「机器 → 槽索引数组」缓存，热路径直接读。</li>
         * </ol>
         *
         * <p>
         * 缓存失效：机器列表引用变化 / 物品 key 变化 / TTL 200t。
         *
         * @return 可插入槽索引数组（空数组 = 该机器对这类物品完全拒收）
         */
        private int[] insertableSlotsFor(RouterNetwork.Machine m, IItemHandler handler,
                                         net.minecraft.world.item.ItemStack template, long tickNow) {
            boolean itemChanged = insertableSlotsItem != template.getItem()
                    || !java.util.Objects.equals(insertableSlotsPatch, template.getComponentsPatch());
            if (insertableSlotsList != bridgedItem || itemChanged
                    || tickNow - insertableSlotsTick > SLOT_CACHE_TTL_TICKS) {
                insertableSlotsCache.clear();
                insertableSlotsList = bridgedItem;
                insertableSlotsItem = template.getItem();
                insertableSlotsPatch = template.getComponentsPatch();
                insertableSlotsTick = tickNow;
                if (lastGoodSlot.length != 0) {
                    java.util.Arrays.fill(lastGoodSlot, -1);
                }
            }
            int[] cached = insertableSlotsCache.get(m);
            if (cached != null) {
                return cached;
            }
            int[] computed = computeInsertableSlots(m, handler, template);
            insertableSlotsCache.put(m, computed);
            return computed;
        }

        /** 计算可插入槽索引（B Mek 优先 → A 通用试探兜底）。 */
        private int[] computeInsertableSlots(RouterNetwork.Machine m, IItemHandler handler,
                                             net.minecraft.world.item.ItemStack template) {
            // B：Mekanism 专用（isItemValid 精准，零试探）
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                int[] mekSlots = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .insertableSlots(handler, m.side.getOpposite(), template);
                if (mekSlots != null) {
                    return mekSlots;
                }
            }
            // A：通用路径——全遍历一次，记录哪些槽接受（输出槽会被拒）
            int slots = handler.getSlots();
            if (slots <= 0) {
                return new int[0];
            }
            net.minecraft.world.item.ItemStack probe = template.copyWithCount(1);
            int[] buf = new int[slots];
            int count = 0;
            for (int s = 0; s < slots; s++) {
                net.minecraft.world.item.ItemStack rest = handler.insertItem(s, probe, true);
                if (rest.getCount() < probe.getCount()) {
                    buf[count++] = s;
                }
            }
            if (count == 0) {
                return new int[0];
            }
            int[] out = new int[count];
            System.arraycopy(buf, 0, out, 0, count);
            return out;
        }

        /**
         * 提取侧聚合（用户实测缺陷回填）：从第 slot 台 item 机器提取。
         * 该机器内部逐槽找首个非空槽；受 {@code outputFilters[0]}（输出过滤）约束——
         * 与输入侧 {@code inputFilters[0]} 对称（GUI 输入/输出过滤语义成立）。
         * simulate 全程透传，守恒由机器 handler 保证。
         */
        @Override
        public net.minecraft.world.item.@NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = orderedMachines(RouterNetwork.CAP_ITEM, false);
            if (slot < 0 || slot >= list.size()) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            Level w = machineLevel(list.get(slot));
            if (w == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            IItemHandler h = CapabilityCache.item(w, list.get(slot).pos, list.get(slot).side.getOpposite());
            if (h == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            // 跨槽聚合（两遍结构）：产物常分散多格（每格几十个），旧实现单次只抽「首个非空槽」
            // 导致管道每 tick 的抽取额度被首槽存量浪费（首格 37 < 需求 64 → 浪费 27/tick）。
            // 第一遍：定模板类型（首个非空+过输出过滤的槽）；第二遍：遍历全部同类槽逐槽抽取
            // 凑满 amount 合并返回——单次调用吞吐=机器产物总量，与管道满速对齐。
            // 单一物品栈契约：跨槽只聚合同类（isSameItemSameComponents），异类跳过。
            // SIMULATE 与 EXECUTE 同构守恒：探测拿到的聚合量，EXECUTE 逐槽严格等量执行。
            net.minecraft.world.item.ItemStack template = net.minecraft.world.item.ItemStack.EMPTY;
            // 性能：getSlots() 提到循环外，两遍结构共用同一槽数快照（Mek 每次调用都 new ArrayList）。
            int slotCount = h.getSlots();
            for (int s = 0; s < slotCount && template.isEmpty(); s++) {
                net.minecraft.world.item.ItemStack probe = h.extractItem(s, 1, true);
                if (!probe.isEmpty() && outputFilters[0].matchesItem(probe)) {
                    template = probe;
                }
            }
            if (template.isEmpty()) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            net.minecraft.world.item.ItemStack result = net.minecraft.world.item.ItemStack.EMPTY;
            int remaining = amount;
            for (int s = 0; s < slotCount && remaining > 0; s++) {
                net.minecraft.world.item.ItemStack cur = h.getStackInSlot(s);
                if (cur.isEmpty() || !net.minecraft.world.item.ItemStack.isSameItemSameComponents(cur, template)) {
                    continue; // 空槽/非同类 → 跳过
                }
                net.minecraft.world.item.ItemStack got = h.extractItem(s, Math.min(remaining, cur.getCount()), simulate);
                if (got.isEmpty()) {
                    continue;
                }
                if (result.isEmpty()) {
                    result = got;
                } else {
                    result.grow(got.getCount());
                }
                remaining -= got.getCount();
            }
            return result;
        }
        @Override
        public int getSlotLimit(int slot) { return 64; }
        @Override
        public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) { return true; }
    }

    private final class RouterFluidHandler implements IFluidHandler {
        @Override
        public int getTanks() { refreshIfNeeded(); return bridgedMachines(RouterNetwork.CAP_FLUID).size(); }
        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            // 聚合只读视图：第 tank 台流体机器的首个非空罐内容。
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = orderedMachines(RouterNetwork.CAP_FLUID, false);
            if (tank < 0 || tank >= list.size()) {
                return FluidStack.EMPTY;
            }
            Level w = machineLevel(list.get(tank));
            if (w == null) {
                return FluidStack.EMPTY;
            }
            IFluidHandler h = CapabilityCache.fluid(w, list.get(tank).pos, list.get(tank).side.getOpposite());
            if (h == null) {
                return FluidStack.EMPTY;
            }
            for (int t = 0; t < h.getTanks(); t++) {
                FluidStack f = h.getFluidInTank(t);
                if (!f.isEmpty()) {
                    return f;
                }
            }
            return FluidStack.EMPTY;
        }
        @Override
        public int getTankCapacity(int tank) { return 0; }
        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) { return true; }
        @Override
        public int fill(FluidStack resource, @NotNull FluidAction action) {
            if (resource.isEmpty()) return 0;
            if (!inputFilters[1].matchesFluid(resource)) return 0;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = bridgedMachines(RouterNetwork.CAP_FLUID);
            if (list.isEmpty()) return 0;
            // 模式 1/2：按距离排序顺序灌满（最近/最远优先）。
            if (inputTransferMode != 0) {
                FluidStack rem = resource.copy();
                for (RouterNetwork.Machine m : orderedMachines(RouterNetwork.CAP_FLUID, true)) {
                    if (rem.isEmpty()) break;
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                    if (h == null) continue;
                    int filled = h.fill(rem, action);
                    if (filled > 0) rem.shrink(filled);
                }
                return resource.getAmount() - rem.getAmount();
            }
            // 用户诉求（均分）：比例轮转——每轮每台投 remaining/机器数（至少 1mB），
            // 收敛到各容器近似等量（旧实现逐台灌满）。
            FluidStack remaining = resource.copy();
            // P2-10 方向过滤：只送"能进不能出"的纯负载面（SIMULATE 判定）——
            // 防止把流体白灌回创造储罐/发电机类源（拒收→挂账→熔断→全链停）。
            List<RouterNetwork.Machine> sinks = new java.util.ArrayList<>(list.size());
            List<RouterNetwork.Machine> bidirSinks = new java.util.ArrayList<>();
            for (RouterNetwork.Machine m : list) {
                Level w = machineLevel(m);
                if (w == null) continue;
                IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                if (h == null) continue;
                RouterNetwork.Machine.EnergyRole role = classifyFluid(h);
                if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY) {
                    sinks.add(m);
                } else if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL) {
                    bidirSinks.add(m);   // 双向容器：接收优先级最低，真负载吃饱后的剩余才轮到
                }
            }
            if (sinks.isEmpty() && bidirSinks.isEmpty()) return 0;
            // 单轮均分（O(N)）：旧 while 轮转在含 0 容量假机器时退化为 O(N²)，实测卡死服务端线程。
            int share = Math.max(1, remaining.getAmount() / Math.max(1, sinks.size()));
            for (RouterNetwork.Machine m : sinks) {
                if (remaining.isEmpty()) break;
                Level w = machineLevel(m);
                if (w == null) continue;
                IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                if (h == null) continue;
                FluidStack offer = remaining.copy();
                offer.setAmount(Math.min(share, remaining.getAmount()));
                int filled = h.fill(offer, action);
                if (filled > 0) {
                    remaining.shrink(filled);
                }
            }
            // 第二段：剩余给双向容器（接收优先级最低；单轮均分、不无限追灌）
            if (!remaining.isEmpty() && !bidirSinks.isEmpty()) {
                int share2 = Math.max(1, remaining.getAmount() / bidirSinks.size());
                for (RouterNetwork.Machine m : bidirSinks) {
                    if (remaining.isEmpty()) break;
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                    if (h == null) continue;
                    FluidStack offer = remaining.copy();
                    offer.setAmount(Math.min(share2, remaining.getAmount()));
                    int filled = h.fill(offer, action);
                    if (filled > 0) {
                        remaining.shrink(filled);
                    }
                }
            }
            return resource.getAmount() - remaining.getAmount();
        }

        /** P2-10：流体方向判定（SIMULATE 接触面探测，同 classifyChemical 语义）。 */
        private static RouterNetwork.Machine.EnergyRole classifyFluid(IFluidHandler h) {
            try {
                FluidStack probe = h.getFluidInTank(0);
                FluidStack test = probe.isEmpty()
                        ? new FluidStack(net.minecraft.world.level.material.Fluids.WATER, Integer.MAX_VALUE)
                        : new FluidStack(probe.getFluid(), Integer.MAX_VALUE);
                long recv = h.fill(test, IFluidHandler.FluidAction.SIMULATE);
                FluidStack out = h.drain(test, IFluidHandler.FluidAction.SIMULATE);
                long give = out.getAmount();
                if (give > 0 && recv > 0) {
                    return RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL;  // 双向：双名单，送货/提取均排最后
                }
                if (give > 0) {
                    return RouterNetwork.Machine.EnergyRole.SOURCE_ONLY;
                }
                if (recv > 0) {
                    return RouterNetwork.Machine.EnergyRole.SINK_ONLY;
                }
                return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
            } catch (Throwable e) {
                return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
            }
        }
        /**
         * 提取侧聚合（用户实测缺陷回填）：遍历组内流体机器，首个匹配请求的机器 drain。
         * 受 {@code outputFilters[1]}（输出过滤）约束——匹配该机器可提供的内容才放行；
         * simulate 透传。空机器列表/无匹配 = EMPTY（引擎继续试其它槽/源）。
         */
        @Override
        public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) {
            if (resource.isEmpty()) return FluidStack.EMPTY;
            refreshIfNeeded();
            for (RouterNetwork.Machine m : RouterNetwork.extractOrder(orderedMachines(RouterNetwork.CAP_FLUID, false),
                    mm -> {
                        Level w = machineLevel(mm);
                        IFluidHandler fh = w == null ? null : CapabilityCache.fluid(w, mm.pos, mm.side.getOpposite());
                        return fh == null ? RouterNetwork.Machine.EnergyRole.AMBIGUOUS : classifyFluid(fh);
                    })) {
                Level w = machineLevel(m);
                if (w == null) {
                    continue;
                }
                IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                if (h == null) {
                    continue;
                }
                for (int t = 0; t < h.getTanks(); t++) {
                    FluidStack available = h.getFluidInTank(t);
                    if (available.isEmpty() || !outputFilters[1].matchesFluid(available)) {
                        continue;
                    }
                    FluidStack drained = h.drain(resource, action);
                    if (!drained.isEmpty()) {
                        return drained;
                    }
                }
            }
            return FluidStack.EMPTY;
        }
        /** 提取侧聚合：对组内机器逐个按容量请求 drain（同 outputFilters[1] 约束）。 */
        @Override
        public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) {
            if (maxDrain <= 0) return FluidStack.EMPTY;
            refreshIfNeeded();
            for (RouterNetwork.Machine m : RouterNetwork.extractOrder(orderedMachines(RouterNetwork.CAP_FLUID, false),
                    mm -> {
                        Level w = machineLevel(mm);
                        IFluidHandler fh = w == null ? null : CapabilityCache.fluid(w, mm.pos, mm.side.getOpposite());
                        return fh == null ? RouterNetwork.Machine.EnergyRole.AMBIGUOUS : classifyFluid(fh);
                    })) {
                Level w = machineLevel(m);
                if (w == null) {
                    continue;
                }
                IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
                if (h == null) {
                    continue;
                }
                for (int t = 0; t < h.getTanks(); t++) {
                    FluidStack available = h.getFluidInTank(t);
                    if (available.isEmpty() || !outputFilters[1].matchesFluid(available)) {
                        continue;
                    }
                    FluidStack drained = h.drain(Math.min(maxDrain, available.getAmount()), action);
                    if (!drained.isEmpty()) {
                        return drained;
                    }
                }
            }
            return FluidStack.EMPTY;
        }
    }

    private final class RouterChemicalHandler implements IChemicalHandler {
        @Override
        public int getChemicalTanks() { refreshIfNeeded(); return chemicalAgg.size(); }
        @Override
        public @NotNull ChemicalStack getChemicalInTank(int tank) {
            // 按化学种类聚合视图：第 tank 种化学的聚合总量（每种一条，避免被逐机器渲染多条）。
            refreshIfNeeded();
            if (tank < 0 || tank >= chemicalAgg.size()) {
                return ChemicalStack.EMPTY;
            }
            return chemicalAgg.get(tank);
        }
        @Override
        public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) { }
        @Override
        public long getChemicalTankCapacity(int tank) { return 0; }
        @Override
        public boolean isValid(int tank, @NotNull ChemicalStack stack) { return true; }
        @Override
        public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) {
            return insertChemical(stack, action);
        }
        @Override
        public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) {
            if (amount <= 0) return ChemicalStack.EMPTY;
            refreshIfNeeded();
            // tank 索引对应「第 tank 种聚合化学」，遍历机器找到含该种化学的罐抽取（保持与
            // getChemicalTanks/getChemicalInTank 一致的按种类语义）。
            if (tank < 0 || tank >= chemicalAgg.size()) {
                return ChemicalStack.EMPTY;
            }
            String wantKey = chemicalAgg.get(tank).getChemicalHolder().getRegisteredName();
            if (wantKey.isEmpty()) {
                return ChemicalStack.EMPTY;
            }
            for (RouterNetwork.Machine m : RouterNetwork.extractOrder(orderedMachines(RouterNetwork.CAP_CHEMICAL, false),
                    mm -> {
                        Level w = machineLevel(mm);
                        Object ch = w == null ? null : CapabilityCache.chemical(w, mm.pos, mm.side.getOpposite());
                        return ch == null ? RouterNetwork.Machine.EnergyRole.AMBIGUOUS : RouterNetwork.classifyChemical(ch);
                    })) {
                Level w = machineLevel(m);
                if (w == null) {
                    continue;
                }
                Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                if (!(hObj instanceof IChemicalHandler h)) {
                    continue;
                }
                for (int t = 0; t < h.getChemicalTanks(); t++) {
                    ChemicalStack available = h.getChemicalInTank(t);
                    if (available.isEmpty()) {
                        continue;
                    }
                    if (!wantKey.equals(available.getChemicalHolder().getRegisteredName())) {
                        continue;
                    }
                    if (!outputFilters[2].matchesChemical(available)) {
                        continue;
                    }
                    ChemicalStack drained = h.extractChemical(t, amount, action);
                    if (!drained.isEmpty()) {
                        return drained;
                    }
                }
            }
            return ChemicalStack.EMPTY;
        }
        @Override
        public @NotNull ChemicalStack insertChemical(ChemicalStack stack, @NotNull Action action) {
            if (stack.isEmpty()) return ChemicalStack.EMPTY;
            if (!inputFilters[2].matchesChemical(stack)) return stack;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = bridgedMachines(RouterNetwork.CAP_CHEMICAL);
            if (list.isEmpty()) return stack;
            // 模式 1/2：按距离排序顺序灌满（最近/最远优先）。
            if (inputTransferMode != 0) {
                ChemicalStack rem = stack.copy();
                for (RouterNetwork.Machine m : orderedMachines(RouterNetwork.CAP_CHEMICAL, true)) {
                    if (rem.isEmpty()) break;
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                    if (!(hObj instanceof IChemicalHandler h)) continue;
                    ChemicalStack left = h.insertChemical(rem, action);
                    long acc = rem.getAmount() - left.getAmount();
                    if (acc > 0) rem.shrink(acc);
                }
                return rem;
            }
            // t3 守恒修复（G3）：真转发不静默吞；用户诉求（均分）：比例轮转——
            // 每轮每台投 remaining/机器数（至少 1 单位），收敛到各容器近似等量。
            ChemicalStack remaining = stack.copy();
            // P2-10（用户图1/2 卡死根因）：方向过滤——SOURCE_ONLY(只出不进)与 AMBIGUOUS(两可默认输入)
            // 的机器不进"送货名单"。创造气体储罐此前被当送货目标 → 氧白灌回 → 拒收 → 挂账 → 熔断 → 全链停。
            List<RouterNetwork.Machine> sinks = new java.util.ArrayList<>(list.size());
            List<RouterNetwork.Machine> bidirSinks = new java.util.ArrayList<>();
            for (RouterNetwork.Machine m : list) {
                Level w = machineLevel(m);
                if (w == null) continue;
                Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                if (!(hObj instanceof IChemicalHandler)) continue;
                RouterNetwork.Machine.EnergyRole role = RouterNetwork.classifyChemical(hObj);
                if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY) {
                    sinks.add(m);
                } else if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL) {
                    bidirSinks.add(m);   // 双向容器：接收优先级最低，真负载吃饱后的剩余才轮到
                }
            }
            if (sinks.isEmpty() && bidirSinks.isEmpty()) return remaining;
            // 单轮均分（O(N)）：旧 while 轮转在机器列表含大量 0 容量假机器（气体管道被 GAS_HANDLER
            // 误判为 CAP_CHEMICAL）时退化为 O(N²) 迭代——jstack 实测 Server thread 卡在此循环。
            long share = Math.max(1, remaining.getAmount() / Math.max(1, sinks.size()));
            for (RouterNetwork.Machine m : sinks) {
                if (remaining.isEmpty()) break;
                Level w = machineLevel(m);
                if (w == null) continue;
                Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                if (!(hObj instanceof IChemicalHandler h)) continue;
                ChemicalStack offer = remaining.copy();
                offer.setAmount(Math.min(share, remaining.getAmount()));
                ChemicalStack left = h.insertChemical(offer, action);
                long accepted = offer.getAmount() - left.getAmount();
                if (accepted > 0) {
                    remaining.shrink(accepted);
                }
            }
            // 第二段：剩余给双向容器（接收优先级最低；单轮均分、不无限追灌）
            if (!remaining.isEmpty() && !bidirSinks.isEmpty()) {
                long share2 = Math.max(1, remaining.getAmount() / bidirSinks.size());
                for (RouterNetwork.Machine m : bidirSinks) {
                    if (remaining.isEmpty()) break;
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                    if (!(hObj instanceof IChemicalHandler h)) continue;
                    ChemicalStack offer = remaining.copy();
                    offer.setAmount(Math.min(share2, remaining.getAmount()));
                    ChemicalStack left = h.insertChemical(offer, action);
                    long accepted = offer.getAmount() - left.getAmount();
                    if (accepted > 0) {
                        remaining.shrink(accepted);
                    }
                }
            }
            return remaining;
        }
        /** 提取侧聚合（用户实测缺陷回填）：遍历组内化学机器，受 outputFilters[2] 约束。 */
        @Override
        public @NotNull ChemicalStack extractChemical(long amount, @NotNull Action action) {
            if (amount <= 0) return ChemicalStack.EMPTY;
            refreshIfNeeded();
            for (RouterNetwork.Machine m : RouterNetwork.extractOrder(orderedMachines(RouterNetwork.CAP_CHEMICAL, false),
                    mm -> {
                        Level w = machineLevel(mm);
                        Object ch = w == null ? null : CapabilityCache.chemical(w, mm.pos, mm.side.getOpposite());
                        return ch == null ? RouterNetwork.Machine.EnergyRole.AMBIGUOUS : RouterNetwork.classifyChemical(ch);
                    })) {
                Level w = machineLevel(m);
                if (w == null) {
                    continue;
                }
                Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                if (!(hObj instanceof IChemicalHandler h)) {
                    continue;
                }
                for (int t = 0; t < h.getChemicalTanks(); t++) {
                    ChemicalStack probe = h.extractChemical(t, amount, Action.SIMULATE);
                    if (!probe.isEmpty() && outputFilters[2].matchesChemical(probe)) {
                        return h.extractChemical(t, amount, action);
                    }
                }
            }
            return ChemicalStack.EMPTY;
        }
        @Override
        public @NotNull ChemicalStack extractChemical(@NotNull ChemicalStack stack, @NotNull Action action) {
            if (stack.isEmpty()) return ChemicalStack.EMPTY;
            refreshIfNeeded();
            for (RouterNetwork.Machine m : RouterNetwork.extractOrder(orderedMachines(RouterNetwork.CAP_CHEMICAL, false),
                    mm -> {
                        Level w = machineLevel(mm);
                        Object ch = w == null ? null : CapabilityCache.chemical(w, mm.pos, mm.side.getOpposite());
                        return ch == null ? RouterNetwork.Machine.EnergyRole.AMBIGUOUS : RouterNetwork.classifyChemical(ch);
                    })) {
                Level w = machineLevel(m);
                if (w == null) {
                    continue;
                }
                Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
                if (!(hObj instanceof IChemicalHandler h)) {
                    continue;
                }
                for (int t = 0; t < h.getChemicalTanks(); t++) {
                    ChemicalStack available = h.getChemicalInTank(t);
                    if (!available.isEmpty() && outputFilters[2].matchesChemical(available)) {
                        ChemicalStack drained = h.extractChemical(stack, action);
                        if (!drained.isEmpty()) {
                            return drained;
                        }
                    }
                }
            }
            return ChemicalStack.EMPTY;
        }
    }

    /**
     * Jade 兼容：汇总「网络」（本组 + 同频道无线桥接，即 bridgedMachines）中各机器全部流体，
     * 按总量降序取前 limit 种返回（amount=全网合计）。仅服务端调用（level 非空）。
     */
    public List<FluidStack> snapshotNetworkFluids(int limit) {
        refreshIfNeeded();
        List<FluidStack> out = new java.util.ArrayList<>();
        if (level == null || limit <= 0) {
            return out;
        }
        java.util.Map<String, long[]> agg = new java.util.LinkedHashMap<>();
        java.util.Map<String, FluidStack> proto = new java.util.HashMap<>();
        for (RouterNetwork.Machine m : bridgedMachines(RouterNetwork.CAP_FLUID)) {
            Level w = machineLevel(m);
            if (w == null) continue;
            IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
            if (h == null) continue;
            for (int t = 0; t < h.getTanks(); t++) {
                FluidStack f = h.getFluidInTank(t);
                if (f.isEmpty()) continue;
                String key = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()).toString();
                agg.computeIfAbsent(key, k -> new long[1])[0] += f.getAmount();
                proto.putIfAbsent(key, f.copy());
            }
        }
        agg.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                .limit(limit)
                .forEach(e -> {
                    FluidStack p = proto.get(e.getKey());
                    if (p != null) {
                        FluidStack c = p.copy();
                        c.setAmount((int) Math.min(e.getValue()[0], Integer.MAX_VALUE));
                        out.add(c);
                    }
                });
        return out;
    }

    /**
     * Jade 兼容：汇总「网络」（本组 + 同频道无线桥接）中各机器全部化学品，按总量降序取前 limit 种。
     * 仅服务端调用（level 非空）。
     */
    public List<ChemicalStack> snapshotNetworkChemicals(int limit) {
        refreshIfNeeded();
        List<ChemicalStack> out = new java.util.ArrayList<>();
        if (level == null || limit <= 0) {
            return out;
        }
        java.util.Map<String, long[]> agg = new java.util.LinkedHashMap<>();
        java.util.Map<String, ChemicalStack> proto = new java.util.HashMap<>();
        for (RouterNetwork.Machine m : bridgedMachines(RouterNetwork.CAP_CHEMICAL)) {
            Level w = machineLevel(m);
            if (w == null) continue;
            Object hObj = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
            if (!(hObj instanceof IChemicalHandler h)) continue;
            for (int t = 0; t < h.getChemicalTanks(); t++) {
                ChemicalStack c = h.getChemicalInTank(t);
                if (c.isEmpty()) continue;
                String key = c.getChemicalHolder().getRegisteredName();
                if (key.isEmpty()) continue;
                agg.computeIfAbsent(key, k -> new long[1])[0] += c.getAmount();
                proto.putIfAbsent(key, c.copy());
            }
        }
        agg.entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]))
                .limit(limit)
                .forEach(e -> {
                    ChemicalStack p = proto.get(e.getKey());
                    if (p != null) {
                        ChemicalStack c = p.copy();
                        c.setAmount(Math.min(e.getValue()[0], Long.MAX_VALUE));
                        out.add(c);
                    }
                });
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

    // ---- Ghost Storage Methods ----

    public CompoundTag saveWithFullMetadata() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, level != null ? level.registryAccess() : null);
        return tag;
    }

    public void syncData() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
    }
}
