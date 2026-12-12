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

    /**
     * 无线桥接结果缓存（用户实测「卡死 / 保存并退出卡在保存界面」根因修复）。
     * 旧实现{@code bridgedMachines(cap)} 每次被 handler 热方法（getSlots/getChemicalInTank/
     * insertChemical…）调用时都重做「路由器组 BFS + 无线频道查询 + 全机器能力扫描」，
     * 多组同频道时每 tick 就是 O(槽数×组数×机器数) 次世界访问，服务端线程被拖死。
     * 改为缓存：仅组结构变化或每 {@link #BRIDGE_TTL_TICKS} tick 重算一次，热路径只读三份列表（O(1)）。
     */
    private List<RouterNetwork.Machine> bridgedItem = List.of();
    private List<RouterNetwork.Machine> bridgedFluid = List.of();
    private List<RouterNetwork.Machine> bridgedChemical = List.of();
    /** 审计 P1#5：能量跨频道桥接（能量路由器 refreshIfNeeded 复用）。*/
    private List<RouterNetwork.Machine> bridgedEnergy = List.of();
    private long bridgeStamp = -1L;
    private static final int BRIDGE_TTL_TICKS = 20;

    // ---- 模式 4（试验）：模式 3 的均分+逐台灌满 + 每台机器槽数缓存 ----
    // 背景：Mek 的 IMekanismInventory.getSlots() 每次调用都 new ArrayList + addAll
    //（jstack 实证 32/60 采样落点），模式 3 单次 insertItem 遍历全部 n 台 × getSlots，
    // 256 台时 ≈5ms/次调用，直接击穿管道引擎 4ms 时间预算。
    // 模式 4 与模式 3 语义完全一致（均分+carry 滚动），仅「每台槽数」改为缓存读取：
    // 缓存失效 = 机器列表重建（引用变化）/ 机器数变化 / TTL（200t，兜底机器形态动态变化）。
    // 确认稳定后模式 3 可退役（当前保留作 A/B 对比）。
    private int[] mode4SlotCounts = new int[0];
    private List<RouterNetwork.Machine> mode4SlotCountsList = List.of();
    private long mode4SlotCountsTick = Long.MIN_VALUE;

    // ---- 可插入槽位缓存（A 通用 + B Mek 专用 + C 优先上次成功）----
    // 背景（2026-11-15）：模式 4 遍历 getSlots() 全部 18 槽（9 输入 + 9 输出），
    // 但输出槽 insertItem 必然被拒——256 台 × 9 = 2304 次跨 mod 调用纯浪费（约 50%）。
    // 三层策略：
    //   B（Mek 专用）：IMekanismInventory.getInventorySlots + isItemValid 精准筛出可插入槽，
    //                  零试探（isItemValid 是纯 validator.test，无容器遍历）。
    //   A（通用）：非 Mek handler 首次全遍历试探一次，记录哪些槽接受（输出槽会被拒）。
    //   C（通用）：lastGoodSlot 记住上次成功的槽，热路径优先试它（通常 1 次命中）。
    // 缓存按 ItemKey（含组件）分键——isItemValid 依赖物品类型（粉碎工厂只收矿石）。
    /** 每台机器的可插入槽索引（按 ItemKey 分键，与 itemCapMap 同结构）。*/
    private final java.util.Map<RouterNetwork.Machine, int[]> insertableSlotsCache = new java.util.IdentityHashMap<>();
    /** 缓存所属的机器列表引用（引用变化= 机器增减 →整体失效）。*/
    private List<RouterNetwork.Machine> insertableSlotsList = List.of();
    /**
     * 记录的机器数量（2026-11-15 修复）。
     * <p>
     * bridgedItem 每 20t（BRIDGE_TTL_TICKS）被 recomputeBridged 重建为<b>新 ArrayList</b>，
     * 但其中 Machine 对象是稳定的（mergeWithCap 复用原对象引用）。
     * 旧失效条件用 {@code insertableSlotsList != bridgedItem}（引用比较）→ 每 20t 误判失效
     * → 清空缓存 → 昂贵的 insertItem(SIMULATE) 全量重算（256台×18槽≈4608次跨mod调用）。
     * 改为「数量变化」判断：只有机器增减才失效，bridgedItem 重建但数量不变时缓存长期有效。
     */
    private int insertableSlotsMachineCount = -1;
     /** 缓存所属的物品 key（物品变化→整体失效；Map 的 key 已是 Machine，故这里记当前物品）。*/
    private net.minecraft.world.item.Item insertableSlotsItem;
    private Object insertableSlotsPatch;
     /** 上次成功插入的槽索引（C 方案，-1 = 未知，热路径优先试它）。*/
    private int[] lastGoodSlot = new int[0];
     /** 槽位缓存刷新时刻（TTL 200t，与 mode4SlotCounts 同节奏）。*/
    private long insertableSlotsTick = Long.MIN_VALUE;
    private static final int SLOT_CACHE_TTL_TICKS = 200;
    /** mode0 探测缓存跨 pass 复用的 TTL（tick）：到期全量重探校正机器消耗漂移。
     *  12t（0.6s）：缓存 caps 只减不增（EXECUTE 递减感知不到机器内部消耗腾位），
     *  消耗快的机器在缓存递减到 0 后要等重探才有料——TTL 40t 时摆烂窗口 2s（256 PRC
     *  实测「一半摆烂/两成正常/其余间歇」），压到 12t 缩短感知延迟；重探成本
     *  insertableSlots 排除输出槽后 ~9ms，折合 ~1.5% TPS 可接受。 */
    private static final long ROUTER_CAP_TTL_TICKS = 12L;
    /** mode0 分配轮转起点：EXECUTE 每 pass 从「上次收货台+1」继续。
     *  Q&lt;n（源槽堆叠 64 &lt; 机器数 257）时 ceil 份额每台恒 1，固定遍历序会把
     *  remaining 全部分给前 Q 台（256 PRC 实测：64 台垄断收货、192 台恒空）——
     *  轮转起点让每 pass 的 Q 个喂给「接下来的空位机器」，约 n/Q 个 pass 公平扫完全场。*/
    private int rrMachineCursor = 0;

    // ═══════════════════════════════════════════════════════════════════════
    // 空转休眠（提取侧，2026-11-15）
    //
    // 目的：extractItem 每次要遍历 18 槽找货（256 台 × 18 = 4608 次跨 mod 调用）。
    //      空机器（占多数）的遍历全是浪费 → 连续多次抽不到就暂时跳过整台机器。
    //
    // 机制：连续空转 3 次 → 进档 1（休眠 4t）；休眠后仍空转 → 档+1（每档 +4t）；
    //      封顶 25 档 = 100t（5 秒）；任意一次抽到东西 → 完全重置。
    //
    // 铁律：必须靠【时间过期】兜底（idleExpire），到期自动复查 ——
    //      这是与 P3-4 事故的本质区别（P3-4 靠签名，货物产出不改签名 → 永久漏料）。
    //
    // 粒度：按【机器】（Machine 对象身份）而非按槽 —— 箱子等纯容器无输入/输出概念，
    //      所有槽都可插可抽，按槽判定无意义。
    //
    // ⚠️ 索引方式（2026-11-15 修正）：必须用 Machine 对象身份（IdentityHashMap），
    //      不能用 slot 索引 —— 因为 extractItem 的 slot 来自 orderedMachines(CAP_ITEM,false)，
    //      而它在模式 1/2 下会按距离重新排序，与 bridgedItem 顺序不同。
    //      用 slot 索引会导致「状态记在 A 机器、判断时查 B 机器」的错位（实测休眠近乎失效）。
    // ═══════════════════════════════════════════════════════════════════════
    /** 每台机器的空转状态（Machine 身份索引，O(1) 查找，与列表顺序无关）。 */
    private final java.util.Map<RouterNetwork.Machine, ExtractIdleState> extractIdleStates =
            new java.util.IdentityHashMap<>();

    /** 单台机器的空转状态。 */
    private static final class ExtractIdleState {
        /** 连续空转次数。 */
        int count;
        /** 当前退避档（0=正常，最大 25）。 */
        int level;
        /** 休眠到期时刻（tick）；仅在 level>0 时有效。 */
        long expire;
    }

    /** 首次进入休眠的连续空转阈值。 */
    private static final int EXTRACT_IDLE_THRESHOLD = 3;
    /** 每档递增的基础时长（tick）。 */
    private static final long EXTRACT_IDLE_BASE_TICKS = 4L;
    /** 最大退避档（25 × 4t = 100t = 5 秒）。 */
    private static final int EXTRACT_IDLE_MAX_LEVEL = 25;

    // ═══════════════════════════════════════════════════════════════════════
    // P3-2（2026-11-15）：角色分表（流体/化学 源·负载 4 表）
    //
    // 目的：把「每次 fill/drain/extract 现场 classifyFluid/classifyChemical」
    //      变成「预计算角色表 + 热路径直接遍历」，缩小遍历量。
    //
    // 铁律：这些表只回答「这台机器能不能处理」，绝不缓存「现在有没有」。
    //       判定依据是静态的 Mek 面配置（canInsert/canExtract），不是动态内容。
    //
    // 失效：内容签名（pos+side hash）变化才重建；事件驱动（invalidateGroupCaches）
    //       让签名变化立即生效；分帧构建避免卡 tick；构建期间旧表继续服务（方向安全）。
    // ═══════════════════════════════════════════════════════════════════════
    /** 流体：能抽出的机器（SOURCE_ONLY + BIDIRECTIONAL，真源在前）。 */
    private List<RouterNetwork.Machine> fluidSources = List.of();
    /** 流体：能接收的机器（SINK_ONLY + BIDIRECTIONAL，真负载在前）。 */
    private List<RouterNetwork.Machine> fluidSinks = List.of();
    /** 化学：能抽出的机器。 */
    private List<RouterNetwork.Machine> chemSources = List.of();
    /** 化学：能接收的机器。 */
    private List<RouterNetwork.Machine> chemSinks = List.of();

    /** 当前生效表所属的机器集合签名（pos+side 的 hash）。 */
    private long roleTablesSignature = Long.MIN_VALUE;
    /** A-3（第二轮审查）：随 recomputeBridged 缓存的联合签名，ensureRoleTables 只做 O(1) 比较。 */
    private long roleTablesSignatureCache = Long.MIN_VALUE;

    /** 后台构建中的新表（分帧构建，建完原子替换）。 */
    private List<RouterNetwork.Machine> buildFluidSources;
    private List<RouterNetwork.Machine> buildFluidSinks;
    private List<RouterNetwork.Machine> buildChemSources;
    private List<RouterNetwork.Machine> buildChemSinks;
    /** 构建进度游标：[0]=流体源 [1]=流体负载 [2]=化学源 [3]=化学负载（均已扫描的机器数）。 */
    private int[] roleBuildCursor;
    /** 本次构建对应的签名（建完后赋给 roleTablesSignature）。 */
    private long roleBuildSignature = Long.MIN_VALUE;
    /** 是否正在分帧构建。 */
    private boolean roleBuilding;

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
    // 而调用方（GLCapabilities.registerGasHandlers）已用 isMekanismInstalled() 守卫。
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
     * {@code save} 需要registryAccess（ghost 编解码）；level 未就绪时 provider 为 null，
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
     * 模式键含 contains 才写并钳位 0..2；回传协议双轨——
     * ①优先{@code Config.Input/.Output.<type>}（新协议：六视图 4 开关 Tags+Ghosts 全量，
     * 键存在即完整意图，缺子键安全）；②缺省回落{@code Filters.<i> + Dir}（旧单视图语义，
     * 兼容既有调用方）。Dir/Type 为 GUI 焦点态，不持久化到BE。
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
        // 低频（仅 applyConfig 时），不接diagLogOn 总闸。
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
            // 旧协议回落：Filters.<i> 按Dir 定侧。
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
        setChanged();
    }

    private void refreshIfNeeded() {
        if (level == null) return;
        RouterNetwork.CachedGroup cached = RouterNetwork.cachedGroup(level, getBlockPos());
        boolean groupChanged = cached != lastGroup;
        if (groupChanged) {
            lastGroup = cached;
            machines = RouterNetwork.findMachines(level, cached.group, getBlockPos());
            // P1-7：机器列表重建 → Machine 对象全量换代，旧键的 idle 状态永不再被访问。
            // extractIdleStates 是 IdentityHashMap（按对象身份索引），不清理会随每 200t 换代持续泄漏
            //（对照 insertableSlotsCache 有三重 clear 兜底，此处原先无任何兜底）。
            extractIdleStates.clear();
        }
        // 桥接缓存：组变化即时重算；否则每 BRIDGE_TTL_TICKS 重算一次（吸收跨组/频道变化）。
        long now = level.getGameTime();
        if (groupChanged || bridgeStamp < 0 || now - bridgeStamp >= BRIDGE_TTL_TICKS) {
            bridgeStamp = now;
            recomputeBridged();
        }
    }

    /**
     * 步骤 3.0c（X2）：危险重载——{@code this.level} 未就绪（ghost 还原路径先 new 再 load，
     * 时 provider 为 null，PipeFilter.load 解析 ItemStack 即 NPE。ghost 还原已改走
     * {@link #loadAdditional(CompoundTag, HolderLookup.Provider)} 显式传入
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

    /**
     * 无线组级桥接（用户诉求：同频道无线连接器把两堆路由器"算同一堆"）——<b>只读缓存</b>。
     *
     * <p>实际计算在{@link #recomputeBridged()}（由 {@link #refreshIfNeeded()} 按「组结构变化
     * 或每 {@link #BRIDGE_TTL_TICKS} tick」节流触发）；本方法仅按介质返回对应缓存列表，
     * 热路径零世界访问（旧版每次现算 BFS/能力扫描导致服务端线程被拖死，见字段注释）。/p>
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
        int mode = input ? inputTransferMode : outputTransferMode;
        return sortByDistance(bridgedMachines(capBit), mode);
    }

    /**
     * 距离排序（A-1 共享：模式 1/2 也作用于角色表过滤后的子集）。
     * mode1=升序（最近优先）；mode2=降序（最远优先）；distance<=0 视为未知距离，
     * 排 mode1 尾 / mode2 首（与原 orderedMachines 语义一致）。
     */
    private static List<RouterNetwork.Machine> sortByDistance(List<RouterNetwork.Machine> base, int mode) {
        if (mode != 1 && mode != 2) {
            return base;
        }
        List<RouterNetwork.Machine> list = new java.util.ArrayList<>(base);
        java.util.Comparator<RouterNetwork.Machine> cmp = java.util.Comparator.comparingInt(
                (RouterNetwork.Machine m) -> m.distance <= 0 ? Integer.MAX_VALUE : m.distance);
        list.sort(mode == 2 ? cmp.reversed() : cmp);
        return list;
    }

    /** 重算三份桥接机器列表（仅在组变化 / TTL 到期时调用）。*/
    private void recomputeBridged() {
        List<RouterNetwork.Machine> extra = collectBridgedMachines();
        bridgedItem = mergeWithCap(machines, extra, RouterNetwork.CAP_ITEM);
        bridgedFluid = mergeWithCap(machines, extra, RouterNetwork.CAP_FLUID);
        bridgedChemical = mergeWithCap(machines, extra, RouterNetwork.CAP_CHEMICAL);
        // A-3（第二轮审查）：角色表签名随 bridged 重建一次性计算（O(N) 本地算术，
        // 相对 BFS 重建无感），ensureRoleTables 热路径只做 O(1) 比较，不再每次重算。
        roleTablesSignatureCache = signatureOf(bridgedFluid) * 31 + signatureOf(bridgedChemical);
        // 审计 P1#5：能量路由器复用桥接列表——collectBridgedMachines 已扫 CAP_ENERGY
        // （neighbouring EnergyStorage），补一份 bridgedEnergy 供能量路由器跨频道分发。
        bridgedEnergy = mergeWithCap(machines, extra, RouterNetwork.CAP_ENERGY);
        // 化学对外视图改为「按化学种类聚合」：重建聚合缓存（每种一条，amount=全网合计）。
        chemicalAgg = buildChemicalAggregate();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // P3-2：角色分表 —— 内容签名 / 分帧构建 / 热路径入口
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * 机器集合的内容签名（位置 + 朝向的 hash）。
     *
     * <p>
     * 用途：判断「角色表是否需要重建」。相比直接比较 List 引用（{@code bridgedFluid != oldList}），
     * 内容签名能识别「List 被重建但内容完全没变」的情况，避免无谓的 classify 全量重算。
     */
    private static long signatureOf(List<RouterNetwork.Machine> list) {
        long h = 1125899906842597L;
        for (RouterNetwork.Machine m : list) {
            h = 31 * h + m.pos.asLong();
            h = 31 * h + m.side.ordinal();
        }
        return h;
    }

    /** 流体+化学机器集合的联合签名（随 recomputeBridged 缓存，A-3）。 */
    private long roleTablesSignatureNow() {
        return roleTablesSignatureCache;
    }

    /**
     * P3-2 热路径入口：确保角色表可用（懒建 + 内容签名 + 分帧构建）。
     *
     * <p>
     * 调用时机：流体/化学 handler 的 fill/drain/insert/extract 入口。
     * <b>绝不放在 {@code refreshIfNeeded}/{@code recomputeBridged} 里</b>——那里会被
     * probe 的 {@code insertItem} 触发，造成尖峰（P3-b 的教训）。
     *
     * <p>
     * 分帧：每次调用最多处理 {@code N}（流体源）/ {@code 1.5N}（流体负载）/
     * {@code N}（化学源）/ {@code 1.5N}（化学负载）台；<b>N 是单 tick 处理量上限</b>，
     * 不足则提前结束。构建期间热路径仍读旧表（方向安全：只少处理，不漏料）。
     */
    private void ensureRoleTables() {
        if (level == null) {
            return;
        }
        long sig = roleTablesSignatureNow();
        if (roleTablesSignature == sig && !roleBuilding) {
            return;                                   // 表已是最新
        }
        if (!roleBuilding || roleBuildSignature != sig) {
            // 触发（重新）构建：新建一套「构建中」的表，从头开始。
            // ⚠️ 关键：此时热路径仍在读【旧表】（fluidSources/fluidSinks/...），
            //    不会被这里的 new 影响 —— 只有本 tick 末尾的「边建边暴露」才切换。
            buildFluidSources = new ArrayList<>();
            buildFluidSinks = new ArrayList<>();
            buildChemSources = new ArrayList<>();
            buildChemSinks = new ArrayList<>();
            roleBuildCursor = new int[4];
            roleBuildSignature = sig;
            roleBuilding = true;
        }

        // Bug2 缓解（2026-11-15）：分帧构建期间表是「部分可用」的（边建边暴露），
        // 所以把单 tick 上限翻倍，缩短「表完全建好」的耗时（256 台 / 128 = 2 tick），
        // 减少冷启动/重建期间的处理缺口。
        int n = roleTableBatchN() * 2;
        int limitFluidSrc = n;
        int limitFluidSnk = Math.max(1, n * 3 / 2);   // 1.5N
        int limitChemSrc = n;
        int limitChemSnk = Math.max(1, n * 3 / 2);    // 1.5N

        // ---- 流体源 ----
        int total = bridgedFluid.size();
        int end = Math.min(roleBuildCursor[0] + limitFluidSrc, total);
        for (int i = roleBuildCursor[0]; i < end; i++) {
            RouterNetwork.Machine.EnergyRole role = fluidRoleOf(bridgedFluid.get(i));
            if (role == RouterNetwork.Machine.EnergyRole.SOURCE_ONLY) {
                buildFluidSources.add(bridgedFluid.get(i));
            } else if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildFluidSources.add(bridgedFluid.get(i));   // 双向/两可 → 两表都收
            }
        }
        roleBuildCursor[0] = end;

        // ---- 流体负载 ----
        end = Math.min(roleBuildCursor[1] + limitFluidSnk, total);
        for (int i = roleBuildCursor[1]; i < end; i++) {
            RouterNetwork.Machine.EnergyRole role = fluidRoleOf(bridgedFluid.get(i));
            if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY) {
                buildFluidSinks.add(bridgedFluid.get(i));
            } else if (role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildFluidSinks.add(bridgedFluid.get(i));
            }
        }
        roleBuildCursor[1] = end;

        // ---- 化学源 ----
        total = bridgedChemical.size();
        end = Math.min(roleBuildCursor[2] + limitChemSrc, total);
        for (int i = roleBuildCursor[2]; i < end; i++) {
            RouterNetwork.Machine.EnergyRole role = chemRoleOf(bridgedChemical.get(i));
            if (role == RouterNetwork.Machine.EnergyRole.SOURCE_ONLY
                    || role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildChemSources.add(bridgedChemical.get(i));
            }
        }
        roleBuildCursor[2] = end;

        // ---- 化学负载 ----
        end = Math.min(roleBuildCursor[3] + limitChemSnk, total);
        for (int i = roleBuildCursor[3]; i < end; i++) {
            RouterNetwork.Machine.EnergyRole role = chemRoleOf(bridgedChemical.get(i));
            if (role == RouterNetwork.Machine.EnergyRole.SINK_ONLY
                    || role == RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL
                    || role == RouterNetwork.Machine.EnergyRole.AMBIGUOUS) {
                buildChemSinks.add(bridgedChemical.get(i));
            }
        }
        roleBuildCursor[3] = end;

        // ---- Bug2 缓解：分情况暴露 ----
        // 表是【增量只追加】的（游标单调前进，已加入的机器不会再被移除），所以「已建好的部分」
        // 是当前扫描范围的正确子集 —— 方向安全（只少处理，不漏料、不超发）。
        //
        // 但必须区分两种场景，否则会引入新的性能回退：
        //   ① 首次构建（旧表为空，如冷启动/进存档）→ 边建边暴露：
        //      从「0 台」逐步增长到完整，消除「表全空 → 完全不传输」的空窗。
        //   ② 重建（旧表非空，如拓扑变化）→ 不暴露，继续用【完整旧表】：
        //      若此时暴露部分新表，处理能力会从「旧表 256 台」掉到「新表 128 台」，得不偿失。
        boolean firstBuild = fluidSources.isEmpty() && fluidSinks.isEmpty()
                && chemSources.isEmpty() && chemSinks.isEmpty();
        if (roleBuilding && firstBuild) {
            fluidSources = buildFluidSources;
            fluidSinks = buildFluidSinks;
            chemSources = buildChemSources;
            chemSinks = buildChemSinks;
        }

        // ---- 全部建完 → 原子替换（首次与重建都走这里）----
        if (roleBuildCursor[0] >= bridgedFluid.size() && roleBuildCursor[1] >= bridgedFluid.size()
                && roleBuildCursor[2] >= bridgedChemical.size()
                && roleBuildCursor[3] >= bridgedChemical.size()) {
            fluidSources = buildFluidSources;
            fluidSinks = buildFluidSinks;
            chemSources = buildChemSources;
            chemSinks = buildChemSinks;
            roleTablesSignature = roleBuildSignature;
            roleBuilding = false;
            // 诊断（2026-11-21）：分表覆盖数——验证「机器被分表意外踢出」类问题。
            // 256 PRC 场景 fluidSink/chemSink 应接近 bridged 总数；显著偏小=角色误判/分帧遗漏。
            com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.info("[GL] role tables built: fluidSrc={} fluidSink={} chemSrc={} chemSink={} (bridged item={}/fluid={}/chem={})",
                    fluidSources.size(), fluidSinks.size(), chemSources.size(), chemSinks.size(),
                    bridgedItem.size(), bridgedFluid.size(), bridgedChemical.size());
            // 注意：不置 null —— 表已被热路径引用，置 null 会让热路径短暂读到 null。
        }
    }

    /** 单 tick 处理量上限的基准 N（配置项，默认 64）。 */
    private static int roleTableBatchN() {
        try {
            return Math.max(8, com.tqls.starplan.generallogistics.GLConfig.PIPE_ROLE_TABLE_BATCH_N.get());
        } catch (Throwable t) {
            return 64;
        }
    }

    /** 取某台机器的流体角色（handler 缺失 → AMBIGUOUS，与现状一致）。 */
    private RouterNetwork.Machine.EnergyRole fluidRoleOf(RouterNetwork.Machine m) {
        Level w = machineLevel(m);
        if (w == null) {
            return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
        }
        IFluidHandler h = CapabilityCache.fluid(w, m.pos, m.side.getOpposite());
        if (h == null) {
            return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
        }
        // 与 RouterFluidHandler.classifyFluid 同语义（该方法在内部类里，外层不可直接调用）：
        // 能进(recv>0) + 能出(give>0) = BIDIRECTIONAL；只出 = SOURCE_ONLY；只进 = SINK_ONLY；否则 AMBIGUOUS。
        try {
            FluidStack probe = h.getFluidInTank(0);
            FluidStack test = probe.isEmpty()
                    ? new FluidStack(net.minecraft.world.level.material.Fluids.WATER, Integer.MAX_VALUE)
                    : new FluidStack(probe.getFluid(), Integer.MAX_VALUE);
            long recv = h.fill(test, IFluidHandler.FluidAction.SIMULATE);
            FluidStack out = h.drain(test, IFluidHandler.FluidAction.SIMULATE);
            long give = out.getAmount();
            if (give > 0 && recv > 0) {
                return RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL;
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

    /** 取某台机器的化学角色（handler 缺失 → AMBIGUOUS，与现状一致）。 */
    private RouterNetwork.Machine.EnergyRole chemRoleOf(RouterNetwork.Machine m) {
        Level w = machineLevel(m);
        if (w == null) {
            return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
        }
        Object ch = CapabilityCache.chemical(w, m.pos, m.side.getOpposite());
        if (!(ch instanceof IChemicalHandler h)) {
            return RouterNetwork.Machine.EnergyRole.AMBIGUOUS;
        }
        return RouterNetwork.classifyChemical(h);
    }

    /**
     * 按registeredName 聚合桥接化学机器的全部罐（每种化学一条，amount=全网合计）。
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
     * 收集「同频道其它连接器所在路由器组」的机器（不含本组已有，按DimPos 去重）。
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
        // 2. 各频避→同频道其它连接器 →邻接路由器组 →机器（去重）。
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
        // 探测缓存（2026-11-13，2026-11-21 跨 pass 升级）：模式 0 第一遍逐台探测 257 台×27 槽
        // 实测 ~42ms 且不可中断——每 pass 全量重探会把物品 pass 频率拖到极低（「充不满 16384」根源）。
        // 升级：命中条件从「同 tick」放宽为「TTL 40t 内」，列表判定从「引用相同」改为「数量相同」
        // （bridgedMachines 每 20t 重建新 List 但 Machine 顺序稳定，引用比较会击穿缓存）；
        // EXECUTE 递减修正保持跨 pass 精确；TTL 到期全量重探校正机器消耗漂移。
        private net.minecraft.world.item.Item probeCacheItem;
        private Object probeCachePatch;
        private long probeCacheTick = Long.MIN_VALUE;
        private int probeCacheListSize = -1;
        private long[] probeCacheCaps;
        // P0-2：与 probeCacheCaps 同生命周期缓存 handlers——命中分支若不恢复它，
        // 第二遍分配 handlers[i] 恒 null → 每台 continue → EXECUTE 一个不插（默认模式 0 即静默失效）。
        private IItemHandler[] probeCacheHandlers;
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
            RouterNetwork.Machine target = list.get(slot);
            // 空转休眠（2026-11-15）：休眠中的机器直接返回空，跳过 18 槽扫描。
            // 注意：此处【只读】休眠状态，不更新计数 —— 因为 getStackInSlot 是高频只读调用
            // （管道每 pass 对每个 slot 都调一次），用它更新计数会被高频读取污染，
            // 导致机器过早进入休眠。计数只由 extractItem（低频、真实抽取）更新。
            long idleTickNow = level != null ? level.getGameTime() : 0L;
            if (isExtractSleeping(target, idleTickNow)) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            Level w = machineLevel(target);
            if (w == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            IItemHandler h = CapabilityCache.item(w, list.get(slot).pos, list.get(slot).side.getOpposite());
            if (h == null) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            // 性能：getSlots() 在Mek 侧每次调用都 new ArrayList + addAll（jstack 实测 32/60 采样落点），
            // 循环条件里反复调用会把分配量放大分N 倍——循环外取一次（tick 内槽数稳定）。
            int slots = h.getSlots();
            for (int s = 0; s < slots; s++) {
                net.minecraft.world.item.ItemStack st = h.getStackInSlot(s);
                // P1-3：必须同时判输出过滤——有货但被 outputFilters[0] 拒绝时 extractItem 永远返 EMPTY，
                // 若此处仍重置空转计数，该机器永远进不了休眠（退化为每 pass 全槽遍历 18 次跨 mod 调用）。
                if (!st.isEmpty() && outputFilters[0].matchesItem(st)) {
                    // 有货且可抽 → 重置该机器的空转计数（它没在空转）
                    updateExtractIdle(target, true, idleTickNow);
                    return st;
                }
            }
            // 扫完 18 槽全空 → 这台机器当前确实没货 → 累加空转计数（达阈值则进休眠）。
            // 这是让「空机器」进入休眠的唯一信号源：管道侧的 matched=false 时不会调 extractItem，
            // 所以 extractItem 里的 updateExtractIdle 永远收不到「空」的信号（死结）。
            // 频率合适：管道每 pass 对每 slot 调一次 getStackInSlot，不是每 tick。
            updateExtractIdle(target, false, idleTickNow);
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack insertItem(int slot, net.minecraft.world.item.ItemStack stack, boolean simulate) {
            // 聚合写入口收敛（2026-11-28，MSPT 修复）：本方法【忽略 slot、每次对全部下游机器做
            // 完整探测+分配】，而 getSlots() 返回的是「下游机器数」（如 257）。任何遵循
            // IItemHandler 标准「逐槽遍历」的第三方都会把同一次全下游探测重复执行 getSlots() 遍：
            //   AE2 ExternalStorageFacade.insertExternal：for(i=0..256) insertItem(i) × SIM+MOD
            //   → 257×257×2 ≈ 13.2 万次下游跨 mod 访问 = O(N²)，下游满时 MSPT 暴涨。
            // （Pipez / IntegratedTunnels / Sky Logistics 的 ItemHandlerHelper 同理）
            // 修复：非 0 槽直接原样返回（"该槽塞不进"是合法 IItemHandler 语义），退化为 O(1) 空转。
            // GL 内部零影响：PipeTransferHandler.insertInto 对 AggregatedItemHandler 本就只调 slot 0。
            // 必须在方法第一句——放在 refreshIfNeeded/bridgedMachines 之后，空转仍要付 O(N) 取表成本。
            if (slot != 0) {
                return stack;
            }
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
                return insertMode0(stack, simulate, list);
            }
            if (inputTransferMode == 3) {
                return insertMode3(stack, simulate, list);
            }
            if (inputTransferMode == 4) {
                return insertMode4(stack, simulate, list);
            }
            return insertSequential(stack, simulate);
        }

        /** 模式 0：探测 + 容量比例分配（自 insertItem 拆出，逻辑原样）。 */
        private net.minecraft.world.item.ItemStack insertMode0(net.minecraft.world.item.ItemStack stack, boolean simulate, List<RouterNetwork.Machine> list) {
            // 用户诉求（均分）：按「目标真实容量比例」分配（A 改造）。
            // 旧实现 share = 传入量×机器数——份额随传入量变化，导致探测（传大探针）与
            // 执行（传分配量）算出不同份额，探测结论与实际插入严重脱节
            //（实测 extracted=640 以 inserted=48，白搬 92%）。
            // 新实现：先 SIMULATE 探每台机器真实可收量 cap_i，再按 cap_i/Σcap 分配——
            // 份额只由目标容量决定，与传入量无关，探测与执行结果必然一致。
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            long[] caps = new long[n];
            IItemHandler[] handlers = new IItemHandler[n];
            long totalCap = 0L;
            // 第一遍：探测每台真实可收量。
            // 探针量= 本次传入量（stack.getCount()）——SIMULATE 与 EXECUTE 两次调用
            // 传入量不同时，各自按「自己的量」探测+分配，比例基准自洽：
            //   探测：cap_i 是「传入 640 时这台能收多少」。
            //   执行：share_i = 150 × cap_i / 危cap（比例不变）
            // 这样份额比例始终由容量决定，与传入量解耦。
            // 探针口径（2026-11-21 修正）：恒用 probeCap 大探针——探针必须 ≥ 目标空位才能探出
            // 真实空位（caps=探针被吃量=空位）。旧设计「探针=源槽 stack.getCount()」在源槽小/
            // EXECUTE 残量小时探出假空位，且被 probeCache 缓存 40t——caps=[1,1,...] 的直接根源。
            // 比例基准不受影响：share 由 caps 占比决定，与探针绝对值无关。
            int probeAmount = com.tqls.starplan.generallogistics.logic.PipeTransferHandler.probeCap;
            // 探测缓存命中（2026-11-21 跨 pass 升级）：同物品（含组件）+ 机器数量一致 + TTL 40t 内
            // 直接复用 caps/total/handlers——42ms 全量重探从每 pass 一次降到每 40t 一次。
            // EXECUTE 递减修正保持缓存跨 pass 精确；TTL 到期全量重探校正机器消耗漂移。
            // 传入量不同时各自按「自己的量」分配，比例基准自洽（份额由容量决定，与传入量解耦）。
            long tickNow = level != null ? level.getGameTime() : Long.MIN_VALUE;
            boolean probeCacheHit = probeCacheCaps != null && probeCacheCaps.length == n
                    && probeCacheItem == stack.getItem()
                    && java.util.Objects.equals(probeCachePatch, stack.getComponentsPatch())
                    && probeCacheListSize == n
                    && tickNow >= probeCacheTick
                    && tickNow - probeCacheTick < ROUTER_CAP_TTL_TICKS;
            if (probeCacheHit) {
                caps = probeCacheCaps;
                totalCap = probeCacheTotal;
                handlers = probeCacheHandlers;   // P0-2：命中分支必须一并恢复 handlers
            } else {
                // [临时诊断] 逐台探测失败原因归类（定位"257 台全 0"用，定位后移除）。
                int dbgNoLevel = 0, dbgNoHandler = 0, dbgZeroCap = 0;
                long dbgSampleMek = -2L, dbgSampleGeneric = -2L;
                for (int i = 0; i < n; i++) {
                    RouterNetwork.Machine m = list.get(i);
                    Level w = machineLevel(m);
                    if (w == null) {
                        dbgNoLevel++;
                        continue;
                    }
                    IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                    if (h == null) {
                        dbgNoHandler++;
                        continue;
                    }
                    handlers[i] = h;
                    long cap = probeCapacity(m, h, stack, probeAmount, tickNow);
                    if (cap > 0L) {
                        caps[i] = cap;
                        totalCap += cap;
                    } else {
                        dbgZeroCap++;
                        // 采样前 3 台：区分「Mek 大数探测返 0」与「通用逐槽探测返 0」
                        if (dbgSampleMek == -2L) {
                            dbgSampleMek = com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()
                                    ? com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                                            .probeCapacity(w, m.pos, m.side.getOpposite(), stack, probeAmount)
                                    : -3L;
                            net.minecraft.world.item.ItemStack full = stack.copyWithCount((int) Math.min(probeAmount, Integer.MAX_VALUE));
                            int[] sl = insertableSlotsFor(m, h, stack, tickNow);
                            for (int s : sl) {
                                if (full.isEmpty()) break;
                                full = h.insertItem(s, full, true);
                            }
                            dbgSampleGeneric = (long) Math.min(probeAmount, Integer.MAX_VALUE) - full.getCount();
                        }
                    }
                }
                if (com.tqls.starplan.generallogistics.logic.PipeTransferHandler.diagLogOn
                        && com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.isDebugEnabled()) {
                    com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                            "[GL diag] mode0 probe-fail n={} noLevel={} noHandler={} zeroCap={} sampleMekCap={} sampleGenericCap={} probeAmount={} item={}",
                            n, dbgNoLevel, dbgNoHandler, dbgZeroCap, dbgSampleMek, dbgSampleGeneric,
                            probeAmount, stack.getItem());
                }
                // 写缓存（克隆副本：本在caps 与缓存分离，EXECUTE 修正只作用缓存）
                // 写缓存（克隆副本：本在caps 与缓存分离，EXECUTE 修正只作用缓存）
                probeCacheItem = stack.getItem();
                probeCachePatch = stack.getComponentsPatch();
                probeCacheTick = tickNow;
                probeCacheListSize = list.size();
                probeCacheCaps = caps.clone();
                probeCacheHandlers = handlers.clone();   // P0-2：与 caps 同步缓存 handlers
                probeCacheTotal = totalCap;
            }
            if (totalCap <= 0L) {
                return remaining; // 全满：背压，不抽台
            }
            // [临时诊断] 打印每台 cap 与总容量——验该A 改造的容量比例是否合理。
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
            // 第二遍：按容量比例分配并执行。
            // 轮转起点（2026-11-21）：EXECUTE 每 pass 传入量=源槽堆叠（64）<机器数时，
            // share=ceil(Q×cap_i/Σcap) 每台 ceil 后恒 1，固定序前 Q 台拿完 remaining
            // 耗尽退出→后段永久饥饿（SIMULATE 传 1M 探针时每台 5461 份探测却「人人有份」，
            // 两副面孔，returned=0 反而掩盖）。从上次收货台+1 扫一圈，Q 个按序喂
            // 「接下来的空位机器」；SIMULATE 只探测不推进 cursor，两调用同起点保持一致。
            int startIdx = rrMachineCursor % n;
            int lastServed = -1;
            for (int k = 0; k < n && !remaining.isEmpty(); k++) {
                int i = (startIdx + k) % n;
                IItemHandler h = handlers[i];
                if (h == null || caps[i] <= 0L) continue;
                RouterNetwork.Machine m = list.get(i);
                // 份额 = 传入重× cap_i / 危cap（比例由容量决定，与传入量绝对值无关）
                long share = (long) Math.ceil((double) stack.getCount() * caps[i] / totalCap);
                int wantCount = (int) Math.min(Math.min(share, caps[i]), remaining.getCount());
                if (wantCount <= 0) continue;
                net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                 // 性能：getSlots() 提到循环外（Mek 每次调用都 new ArrayList）。
                // P2 (2026-11-15): insertable-slots cache (excludes output slots) + lastGoodSlot priority.
                int delta;
                long mekIns = -1L;
                if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                    mekIns = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                            .insert(machineLevel(m), m.pos, m.side.getOpposite(), remaining, wantCount, simulate);
                }
                if (mekIns >= 0L) {
                    // 2026-11-23：Mek 大数插入（IInventorySlot getLimit 上限，Bin/大容量目标一次塞大数）。
                    // 与 probeCapacity 的 Mek 大数探测成对，避免「探测大数/插入 64」的白搬。
                    delta = (int) mekIns;
                    remaining.shrink(delta);
                } else {
                    int[] insertSlots = insertableSlotsFor(m, h, remaining, tickNow);
                    if (lastGoodSlot.length <= i) {
                        int[] grown = new int[Math.max(n, i + 1)];
                        java.util.Arrays.fill(grown, -1);
                        System.arraycopy(lastGoodSlot, 0, grown, 0, lastGoodSlot.length);
                        lastGoodSlot = grown;
                    }
                    int last = lastGoodSlot[i];
                    if (last >= 0 && !offer.isEmpty()) {
                        offer = h.insertItem(last, offer, simulate);
                    }
                    for (int idx : insertSlots) {
                        if (offer.isEmpty()) break;
                        if (idx == last) continue;
                        offer = h.insertItem(idx, offer, simulate);
                    }
                    remaining.shrink(wantCount - offer.getCount());
                    delta = wantCount - offer.getCount();
                }
                if (delta > 0 && !simulate) {
                    lastServed = i;
                }
                if (!simulate && probeCacheCaps != null && i < probeCacheCaps.length && delta > 0) {
                    probeCacheCaps[i] = Math.max(0L, probeCacheCaps[i] - delta);
                    probeCacheTotal = Math.max(0L, probeCacheTotal - delta);
                }
            }
            if (!simulate && lastServed >= 0) {
                rrMachineCursor = (lastServed + 1) % n;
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

        /** 模式 3：均分 + carry 顺延灌满（自 insertItem 拆出，逻辑原样）。 */
        private net.minecraft.world.item.ItemStack insertMode3(net.minecraft.world.item.ItemStack stack, boolean simulate, List<RouterNetwork.Machine> list) {
            // 模式 3（玩家可选）：均分意图 + 逐台灌满——单轮实现。
            //
             // 【修复 2026-11-13】原实现是「第一轮均分+ 第二轮灌满」两轮循环，导致
            // SIMULATE 下重复计数：SIMULATE 不改目标状态，两轮都会看到同一批空位，
            // 探测值虚高到 2 倍（实测 extracted=344 = 真实容量 172 × 2），
             // 于是把 344 只插 172、退 172，效率 50%。
            //
             // 新实现单轮遍历：每台可用额度 = 均分份额 + 前面机器没吃完的 carry，
            // 塞不完的立即滚给下一台（而不是留到第二轮再遍历一遍）。
            // 语义与「先均分、剩余补漏」等价，但只有一轮遍历，探测不会重复计数。
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            int total = remaining.getCount();
            long shareTarget = Math.max(1, (long) Math.ceil((double) total / Math.max(1, n)));
            long carry = 0L; // 前面机器没塞完的额度，滚给下一台
            long tickNow = level != null ? level.getGameTime() : 0L;
            for (int i = 0; i < n; i++) {
                RouterNetwork.Machine m = list.get(i);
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
                int[] insertSlots = insertableSlotsFor(m, h, remaining, tickNow);
                if (lastGoodSlot.length <= i) {
                    int[] grown = new int[Math.max(n, i + 1)];
                    java.util.Arrays.fill(grown, -1);
                    System.arraycopy(lastGoodSlot, 0, grown, 0, lastGoodSlot.length);
                    lastGoodSlot = grown;
                }
                int last = lastGoodSlot[i];
                if (last >= 0 && !offer.isEmpty()) {
                    offer = h.insertItem(last, offer, simulate);
                }
                for (int idx : insertSlots) {
                    if (offer.isEmpty()) break;
                    if (idx == last) continue;
                    offer = h.insertItem(idx, offer, simulate);
                }
                long inserted = wantCount - offer.getCount();
                remaining.shrink((int) inserted);
                carry = quota - inserted; // 没塞完的额度滚到下一台
            }
            return remaining;
        }

        /** 模式 4：模式 3 语义 + 槽数缓存/全满预判/好槽优先（自 insertItem 拆出，逻辑原样）。 */
        private net.minecraft.world.item.ItemStack insertMode4(net.minecraft.world.item.ItemStack stack, boolean simulate, List<RouterNetwork.Machine> list) {
            // 模式 4（试验）：模式 3 的均分+逐台灌满 + 每台机器槽数缓存——
            // 语义与模开3 完全一致（shareTarget 均分 + carry 滚动 + handler 自拒），
             // 唯一差异：「每台槽数」从缓存读取，消除 Mek getSlots() 每次 new ArrayList 的热点，
             //（jstack 实证 32/60 采样落点，56 台单次调用 15ms→约 2.5ms，回 4ms 预算内）。
             // 确认稳定后模式 3 可退役。
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            long tickNow = level != null ? level.getGameTime() : 0L;
             // 槽数缓存失效：机器列表重建（引用变化）/ 机器数变化 / TTL 200t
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
                 // 确保 lastGoodSlot 有本台的槽位（-1 = 未知）。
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

        /** 模式 1/2：按距离排序灌满（自 insertItem 拆出，逻辑原样）。 */
        private net.minecraft.world.item.ItemStack insertSequential(net.minecraft.world.item.ItemStack stack, boolean simulate) {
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
            // P2 (2026-11-15): insertable-slots cache (excludes output slots).
            // No lastGoodSlot here: orderedMachines() may return a reshuffled list each call.
            int[] insertSlots = insertableSlotsFor(m, h, remaining,
                    level != null ? level.getGameTime() : 0L);
            for (int idx : insertSlots) {
                if (remaining.isEmpty()) break;
                remaining = h.insertItem(idx, remaining, simulate);
            }
        }
        return remaining;
        }

        /**
         * A 改造辅助：探测单个目标 handler 的真实可收量（SIMULATE 逐槽插入）。
         * <p>
          * 与 {@code PipeTransferHandler.probeItem} 的差异：这里探的是「这台机器的槽位能塞多少」，
         * 供模开0 的按容量比例分配使用；探针量用待分配总量（不放大也不台budget 影响），
          * 保证探测与执行的份额计算基准一致。
         *
          * @param template 物品模板（决定能塞进哪些槽——受 isItemValidForInsertion 约束）
          * @param probe    探针量（通常传待分配总量）
         * @return 该目标实际能接收的数重
         */
        private long probeCapacity(RouterNetwork.Machine m, IItemHandler handler,
                                   net.minecraft.world.item.ItemStack template, int probe, long tickNow) {
            if (probe <= 0) {
                return 0L;
            }
            // 2026-11-23：Mek 目标走 IInventorySlot 大数探测（内部 insertItem 用 getLimit 上限，不钳 64），
            // 一次就能测出真实可收量（含 Bin 类大容量目标），且省逐槽调用。
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                long mekCap = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .probeCapacity(machineLevel(m), m.pos, m.side.getOpposite(), template, probe);
                if (mekCap >= 0L) {
                    return mekCap;
                }
            }
            net.minecraft.world.item.ItemStack full = template.copyWithCount(probe);
            // P2-4：用「可插入槽集」（insertableSlotsFor，已排除输出槽）探测，不再全槽遍历——
            // 输出槽占比可达 ~50%，全槽探测等于白付一倍跨 mod 调用。
            int[] slots = insertableSlotsFor(m, handler, template, tickNow);
            for (int s : slots) {
                if (full.isEmpty()) break;
                full = handler.insertItem(s, full, true);
            }
            return probe - full.getCount();
        }

        /**
         * 廉价全满预判（借鉴 Pipez 的{@code isFull}）。
         *
         * <p>
          * 动机：往一台机器 {@code insertItem} 前，若它已经全满，那次跨 mod 调用纯属浪费
         * （Mek 内部会遍历容器再拒收）。用 {@code getStackInSlot} + {@code getSlotLimit}
         * 做本地预判——这些是 GL 侧的廉价调用，比跨mod 的{@code insertItem} 便宜得多。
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
         *       {@code GLMekSlotAdapter}——{@code IInventorySlot.isItemValid} 精准筛出可插入槽，零试探。/li>
          *   <li><b>A（通用）</b>：非 Mek handler 首次全遍历试探一次（{@code insertItem(SIMULATE, 1 个)}），
         *       记录哪些槽接受——输出槽会被拒，从此不再访问。/li>
          *   <li><b>C</b>：结果按「机器→槽索引数组」缓存，热路径直接读。/li>
         * </ol>
         *
         * <p>
         * 缓存失效：机器列表引用变化/ 物品 key 变化 / TTL 200t。
         *
          * @return 可插入槽索引数组（空数组 = 该机器对这类物品完全拒收）
         */
        private int[] insertableSlotsFor(RouterNetwork.Machine m, IItemHandler handler,
                                         net.minecraft.world.item.ItemStack template, long tickNow) {
            boolean itemChanged = insertableSlotsItem != template.getItem()
                    || !java.util.Objects.equals(insertableSlotsPatch, template.getComponentsPatch());
            // P3-fix：用「机器数量」而非「List 引用」判断——bridgedItem 每 20t 重建新 List，
            // 但 Machine 对象稳定；引用比较会导致每 20t 误清缓存（insertItem(SIMULATE) 全量重算很贵）。
            if (insertableSlotsMachineCount != bridgedItem.size() || itemChanged
                    || tickNow - insertableSlotsTick > SLOT_CACHE_TTL_TICKS) {
                insertableSlotsCache.clear();
                insertableSlotsList = bridgedItem;
                insertableSlotsMachineCount = bridgedItem.size();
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

        /** 计算可插入槽索引（B Mek 优先 →A 通用试探兜底）。*/
        private int[] computeInsertableSlots(RouterNetwork.Machine m, IItemHandler handler,
                                             net.minecraft.world.item.ItemStack template) {
             // B：Mekanism 专用（isItemValid 精准，零试探）
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                int[] mekSlots = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .insertableSlots(machineLevel(m), m.pos, m.side.getOpposite(), template);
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

    // ═══════════════════════════════════════════════════════════════════════
    // 空转休眠（提取侧）：状态管理
    // ═══════════════════════════════════════════════════════════════════════

    /** 取某台机器的空转状态（不存在则返回 null）。 */
    private ExtractIdleState extractIdleStateOf(RouterNetwork.Machine m) {
        return m == null ? null : extractIdleStates.get(m);
    }

    /** 该机器当前是否处于休眠中（应跳过 18 槽遍历）。 */
    private boolean isExtractSleeping(RouterNetwork.Machine m, long tickNow) {
        ExtractIdleState st = extractIdleStateOf(m);
        return st != null && st.level > 0 && tickNow < st.expire;
    }

    /**
     * 遍历结束后更新休眠状态（按 Machine 身份索引，与列表顺序无关）。
     *
     * @param got 本次是否抽到了东西
     */
    private void updateExtractIdle(RouterNetwork.Machine m, boolean got, long tickNow) {
        if (m == null) {
            return;
        }
        if (got) {
            extractIdleStates.remove(m);           // 抽到 → 完全重置
            return;
        }
        ExtractIdleState st = extractIdleStates.get(m);
        if (st == null) {
            st = new ExtractIdleState();
            extractIdleStates.put(m, st);
        }
        st.count++;
        boolean trigger = (st.level == 0)
                ? (st.count >= EXTRACT_IDLE_THRESHOLD)   // 首次：连续 3 次
                : true;                                  // 已在退避：失败即升档
        if (trigger) {
            st.level = Math.min(st.level + 1, EXTRACT_IDLE_MAX_LEVEL);
            // 4, 8, 12, ..., 100 tick
            st.expire = tickNow + st.level * EXTRACT_IDLE_BASE_TICKS;
            st.count = 0;
        }
    }
        /**
         * 提取侧聚合（用户实测缺陷回填）：从第 slot 台item 机器提取。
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
            // 空转休眠（2026-11-15）：连续多次抽不到的机器暂时跳过，省掉 18 槽遍历。
            // 铁律：靠 expire 时间过期兜底，到期自动复查 —— 只延迟，不永久漏料。
            // 索引方式：按 Machine 对象身份（非 slot）—— slot 来自 orderedMachines，
            // 模式 1/2 下会重排序，与 bridgedItem 顺序不同，用 slot 索引会错位。
            long tickNow = level != null ? level.getGameTime() : 0L;
            List<RouterNetwork.Machine> list = orderedMachines(RouterNetwork.CAP_ITEM, false);
            if (slot < 0 || slot >= list.size()) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            RouterNetwork.Machine target = list.get(slot);
            if (isExtractSleeping(target, tickNow)) {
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
            // P3-4' (2026-11-15): single-pass extraction (merged the old two loops).
            //
            // Old: loop1 probed all slots via extractItem(SIMULATE,1) to find a template,
            //      then loop2 walked all slots again to extract matching ones -> ~36 mod calls/machine.
            // New: one pass - read the stack, lock the template on first match, extract immediately.
            //      Saves the entire 18-call pre-scan; no caching of dynamic state -> cannot leak items.
            int slotCount = h.getSlots();
            net.minecraft.world.item.ItemStack template = net.minecraft.world.item.ItemStack.EMPTY;
            net.minecraft.world.item.ItemStack result = net.minecraft.world.item.ItemStack.EMPTY;
            int remaining = amount;
            for (int s = 0; s < slotCount && remaining > 0; s++) {
                net.minecraft.world.item.ItemStack cur = h.getStackInSlot(s);
                if (cur.isEmpty()) {
                    continue;
                }
                if (template.isEmpty()) {
                    // 首个「能抽出且匹配过滤」的槽决定模板（与原 loop1 语义完全一致）。
                    // 注意：必须先用 extractItem(SIMULATE) 确认「可抽」再锁定模板——
                    // 否则输入槽（有内容但 canExtract=false）会锁死模板，导致输出槽的产物抽不出来。
                    if (!outputFilters[0].matchesItem(cur)) {
                        continue;
                    }
                    net.minecraft.world.item.ItemStack probe =
                            h.extractItem(s, Math.min(remaining, cur.getCount()), simulate);
                    if (probe.isEmpty()) {
                        continue;      // 不可抽（如输入槽）→ 继续找下一个候选
                    }
                    template = probe;  // 锁定这一种物品
                    if (result.isEmpty()) {
                        result = probe;
                    } else {
                        result.grow(probe.getCount());
                    }
                    remaining -= probe.getCount();
                    continue;          // 本槽已处理
                } else if (!net.minecraft.world.item.ItemStack.isSameItemSameComponents(cur, template)) {
                    continue;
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
            // 空转休眠：更新本台机器的状态（抽到 → 完全重置；没抽到 → 累加/升档）
            updateExtractIdle(target, !result.isEmpty(), tickNow);
            return result;
        }
        // A-2：getSlotLimit 真实化——slot 语义与 getStackInSlot 对齐（第 slot 台机器），
        // 返回该机器全部下游槽的容量 Σ。改前恒 64 是谎言值：Σ getSlotLimit(0..getSlots()-1)
        // 与真实容量无关，误导第三方容量估算（SFM/Pipez/AE2 都按 getSlots × getSlotLimit 估容量）。
        // 饱和钳制必须有：Creative 槽 getSlotLimit=Integer.MAX_VALUE，直接相加必溢出成负。
        // 成本警示：从 O(1) 变为跨 mod O(下游槽数)（Mek getSlots 每次 new ArrayList），
        // 调用方勿高频循环调用；GL 内部当前零消费（insertInto 只调 insertItem、isHandlerFull
        // 对的是下游 handler）。对照流体侧 P2-3（getTankCapacity 返回 0）的取舍见接口 Javadoc。
        @Override
        public int getSlotLimit(int slot) {
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = orderedMachines(RouterNetwork.CAP_ITEM, false);
            if (slot < 0 || slot >= list.size()) {
                return 0;
            }
            RouterNetwork.Machine m = list.get(slot);
            Level w = machineLevel(m);
            IItemHandler h = w == null ? null : CapabilityCache.item(w, m.pos, m.side.getOpposite());
            if (h == null) {
                return 0;
            }
            int sum = 0;
            int slots = h.getSlots();
            for (int s = 0; s < slots; s++) {
                sum = Math.min(Integer.MAX_VALUE, sum + h.getSlotLimit(s));
            }
            return sum;
        }
        @Override
        public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) {
            // 聚合 handler 契约一致性（2026-11-28）：只有 slot 0（聚合入口）承载真实写路径，
            // 与 insertItem 开头的 `if (slot != 0) return stack;` 守卫对齐。
            // 原先恒 true 会让第三方误以为 getSlots() 个槽（=下游机器数）都能塞，与 insertItem
            // 实际行为自相矛盾。影响面已核实：AE2 的 ExternalStorageFacade.insertExternal 只调
            // getSlots + insertItem、不调本方法（零影响）；Pipez 走 ItemHandlerHelper.insertItem
            // 会逐槽预检，改后直接跳过 slot>0 的空转（正向）；GL 内部零调用。
            return slot == 0;
        }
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
        // P2-3：聚合只读视图——容量无意义（真实容量分散在下游各机器，逐台聚合成本高且需缓存）。
        // 本 handler 仅供 Jade/Mek 悬浮显示「有哪些介质」，不做容量比例分配；0 为契约允许的空罐语义。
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
                // A-1（第二轮审查）：模式 1/2 同样基于方向角色表——P2-10/P3-2 的过滤只覆盖
                // 模式 0 属修复不完整；距离排序作用于过滤后子集：纯源机器不进送货遍历
                // （防「灌回源 → 拒收 → 挂账 → 熔断」链复活）。
                ensureRoleTables();
                FluidStack rem = resource.copy();
                for (RouterNetwork.Machine m : sortByDistance(fluidSinks, inputTransferMode)) {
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
             // P2-10 方向过滤：只选「能进不能出」的纯负载面（SIMULATE 判定）——
             // 防止把流体白灌回创造储罐/发电机类源（拒收→挂账→熔断→全链停）。
            // P3-2（2026-11-15）：用预计算的负载表，替代「现场遍历全部机器做 classifyFluid」。
            // 表只含 SINK_ONLY（真负载，在前）+ BIDIRECTIONAL/AMBIGUOUS（在后），
            // 纯源机器不再参与遍历。构建期间旧表服务（方向安全：只少处理，不漏料）。
            ensureRoleTables();
            List<RouterNetwork.Machine> sinks = fluidSinks;
            if (sinks.isEmpty()) return 0;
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
            // P3-2: table is ordered SINK_ONLY first, BIDIRECTIONAL/AMBIGUOUS last,
            // so a single balanced pass over the whole table equals the old two-stage fill.
            return resource.getAmount() - remaining.getAmount();
        }

        /** P2-10：流体方向判定（SIMULATE 接触面探测，同classifyChemical 语义）。*/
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
                    return RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL;  // 双向：双名单，送货/提取均排最同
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
         * 台{@code outputFilters[1]}（输出过滤）约束——匹配该机器可提供的内容才放行；
          * simulate 透传。空机器列表/无匹配= EMPTY（引擎继续试其它目标源）。
         */
        @Override
        public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) {
            if (resource.isEmpty()) return FluidStack.EMPTY;
            refreshIfNeeded();
            // P3-2（2026-11-15）：用预计算的源表，替代「extractOrder + 每台 classifyFluid」。
            // 表已按「真源(SOURCE_ONLY) 在前、双向/两可 在后」排序，纯负载机器不再参与遍历。
            ensureRoleTables();
            for (RouterNetwork.Machine m : fluidSources) {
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
         /** 提取侧聚合：对组内机器逐个按容量请求 drain（同 outputFilters[1] 约束）。*/
        @Override
        public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) {
            if (maxDrain <= 0) return FluidStack.EMPTY;
            refreshIfNeeded();
            // P3-2：用预计算的源表（同 drain(resource)）
            ensureRoleTables();
            for (RouterNetwork.Machine m : fluidSources) {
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
        // P2-3：聚合只读视图——容量无意义（同上，逐台下探成本高）。0 = 空罐语义。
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
             // tank 索引对应「第 tank 种聚合化学」，遍历机器找到含该种化学的罐抽取（保持一个
            // getChemicalTanks/getChemicalInTank 一致的按种类语义）。
            if (tank < 0 || tank >= chemicalAgg.size()) {
                return ChemicalStack.EMPTY;
            }
            String wantKey = chemicalAgg.get(tank).getChemicalHolder().getRegisteredName();
            if (wantKey.isEmpty()) {
                return ChemicalStack.EMPTY;
            }
            // P3-2 (2026-11-15): precomputed source table (ordered SOURCE_ONLY first).
            ensureRoleTables();
            for (RouterNetwork.Machine m : chemSources) {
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
                // A-1：同流体侧——模式 1/2 基于角色表子集 + 距离排序。
                ensureRoleTables();
                ChemicalStack rem = stack.copy();
                for (RouterNetwork.Machine m : sortByDistance(chemSinks, inputTransferMode)) {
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
            // 每轮每台把remaining/机器数（至少 1 单位），收敛到各容器近似等量。
            ChemicalStack remaining = stack.copy();
             // P2-10（用户图1/2 卡死根因）：方向过滤——SOURCE_ONLY(只出不进)与 AMBIGUOUS(两可默认输入)
             // 的机器不进送货名单。创造气体储罐此前被当送货目标 →氧白灌回 →拒收 →挂账 →熔断 →全链停。
            // P3-2 (2026-11-15): use precomputed sink table instead of per-call classifyChemical.
            ensureRoleTables();
            List<RouterNetwork.Machine> sinks = chemSinks;
            if (sinks.isEmpty()) return remaining;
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
            // P3-2: table already ordered SINK_ONLY first, BIDIRECTIONAL/AMBIGUOUS last,
            // so the single balanced pass above covers the old two-stage semantics.
            return remaining;
        }
        /** 提取侧聚合（用户实测缺陷回填）：遍历组内化学机器，受 outputFilters[2] 约束。*/
        @Override
        public @NotNull ChemicalStack extractChemical(long amount, @NotNull Action action) {
            if (amount <= 0) return ChemicalStack.EMPTY;
            refreshIfNeeded();
            // P3-2 (2026-11-15): precomputed source table (ordered SOURCE_ONLY first).
            ensureRoleTables();
            for (RouterNetwork.Machine m : chemSources) {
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
            // P3-2 (2026-11-15): precomputed source table (ordered SOURCE_ONLY first).
            ensureRoleTables();
            for (RouterNetwork.Machine m : chemSources) {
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
