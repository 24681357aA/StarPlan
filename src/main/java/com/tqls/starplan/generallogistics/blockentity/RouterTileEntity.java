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
     * 鏃犵嚎妗ユ帴缁撴灉缂撳瓨锛堢敤鎴峰疄娴嬨€屽崱浣?/ 淇濆瓨骞堕€€鍑哄崱鍦ㄤ繚瀛樼晫闈€嶆牴鍥犱慨澶嶏級銆?
     * 鏃у疄鐜?{@code bridgedMachines(cap)} 姣忔琚?handler 鐑柟娉曪紙getSlots/getChemicalInTank/
     * insertChemical鈥︼級璋冪敤鏃堕兘閲嶅仛銆岃矾鐢卞櫒缁?BFS + 鏃犵嚎棰戦亾鏌ヨ + 鍏ㄦ満鍣ㄨ兘鍔涙壂鎻忋€嶏紝
     * 澶氱粍鍚岄閬撴椂姣?tick 灏辨槸 O(妲芥暟脳缁勬暟脳鏈哄櫒鏁? 娆′笘鐣岃闂?鈫?鏈嶅姟绔嚎绋嬭鎷栨銆?
     * 鏀逛负缂撳瓨锛氫粎缁勭粨鏋勫彉鍖栨垨姣?{@link #BRIDGE_TTL_TICKS} tick 閲嶇畻涓€娆★紝鐑矾寰勫彧璇讳笁浠藉垪琛紙O(1)锛夈€?
     */
    private List<RouterNetwork.Machine> bridgedItem = List.of();
    private List<RouterNetwork.Machine> bridgedFluid = List.of();
    private List<RouterNetwork.Machine> bridgedChemical = List.of();
    /** 瀹¤ P1#5锛氳兘閲忚法棰戦亾妗ユ帴锛堣兘閲忚矾鐢卞櫒 refreshIfNeeded 澶嶇敤锛夈€?*/
    private List<RouterNetwork.Machine> bridgedEnergy = List.of();
    private long bridgeStamp = -1L;
    private static final int BRIDGE_TTL_TICKS = 20;

    // ---- 妯″紡 4锛堣瘯楠岋級锛氭ā寮?3 鐨勫潎鍒?閫愬彴鐏屾弧 + 姣忓彴鏈哄櫒妲芥暟缂撳瓨 ----
    // 鑳屾櫙锛歁ek 鐨?IMekanismInventory.getSlots() 姣忔璋冪敤閮?new ArrayList + addAll
    //锛坖stack 瀹炶瘉 32/60 閲囨牱钀界偣锛夛紝妯″紡 3 鍗曟 insertItem 閬嶅巻鍏ㄩ儴 n 鍙?脳 getSlots锛?
    // 256 鍙版椂 鈮?5ms/娆¤皟鐢紝鐩存帴鍑荤┛绠￠亾寮曟搸 4ms 鏃堕棿棰勭畻銆?
    // 妯″紡 4 涓庢ā寮?3 璇箟瀹屽叏涓€鑷达紙鍧囧垎+carry 婊氬姩锛夛紝浠呫€屾瘡鍙版Ы鏁般€嶆敼涓虹紦瀛樿鍙栵細
    // 缂撳瓨澶辨晥 = 鏈哄櫒鍒楄〃閲嶅缓锛堝紩鐢ㄥ彉鍖栵級/ 鏈哄櫒鏁板彉鍖?/ TTL锛?00t锛屽厹搴曟満鍣ㄥ舰鎬佸姩鎬佸彉鍖栵級銆?
    // 纭绋冲畾鍚庢ā寮?3 鍙€€褰癸紙褰撳墠淇濈暀浣?A/B 瀵规瘮锛夈€?
    private int[] mode4SlotCounts = new int[0];
    private List<RouterNetwork.Machine> mode4SlotCountsList = List.of();
    private long mode4SlotCountsTick = Long.MIN_VALUE;

    // ---- 鍙彃鍏ユЫ浣嶇紦瀛橈紙A 閫氱敤 + B Mek 涓撶敤 + C 浼樺厛涓婃鎴愬姛锛?---
    // 鑳屾櫙锛?026-11-15锛夛細妯″紡 4 閬嶅巻 getSlots() 鍏ㄩ儴 18 妲斤紙9 杈撳叆 + 9 杈撳嚭锛夛紝
    // 浣嗚緭鍑烘Ы insertItem 蹇呯劧琚嫆鈥斺€?56 鍙?脳 9 = 2304 娆¤法 mod 璋冪敤绾氮璐癸紙鍗?50%锛夈€?
    // 涓夊眰绛栫暐锛?
    //   B锛圡ek 涓撶敤锛夛細IMekanismInventory.getInventorySlots + isItemValid 绮惧噯绛涘嚭鍙彃鍏ユЫ锛?
    //                  闆惰瘯鎺紙isItemValid 鏄函 validator.test锛屾棤瀹瑰櫒閬嶅巻锛夈€?
    //   A锛堥€氱敤锛夛細闈?Mek handler 棣栨鍏ㄩ亶鍘嗚瘯鎺竴娆★紝璁板綍鍝簺妲芥帴鍙楋紙杈撳嚭妲戒細琚嫆锛夈€?
    //   C锛堥€氱敤锛夛細lastGoodSlot 璁颁綇涓婃鎴愬姛鐨勬Ы锛岀儹璺緞浼樺厛璇曞畠锛堥€氬父 1 娆″懡涓級銆?
    // 缂撳瓨鎸?ItemKey锛堝惈缁勪欢锛夊垎閿€斺€攊sItemValid 渚濊禆鐗╁搧绫诲瀷锛堢矇纰庡伐鍘傚彧鏀剁熆鐭筹級銆?
    /** 姣忓彴鏈哄櫒鐨勫彲鎻掑叆妲界储寮曪紙鎸?ItemKey 鍒嗛敭锛屼笌 itemCapMap 鍚岀粨鏋勶級銆?*/
    private final java.util.Map<RouterNetwork.Machine, int[]> insertableSlotsCache = new java.util.IdentityHashMap<>();
    /** 缂撳瓨鎵€灞炵殑鏈哄櫒鍒楄〃寮曠敤锛堝紩鐢ㄥ彉鍖?= 鏈哄櫒澧炲噺 鈫?鏁翠綋澶辨晥锛夈€?*/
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
    /** 缂撳瓨鎵€灞炵殑鐗╁搧 key锛堢墿鍝佸彉鍖?鈫?鏁翠綋澶辨晥锛汳ap 鐨?key 宸叉槸 Machine锛屾晠杩欓噷璁板綋鍓嶇墿鍝侊級銆?*/
    private net.minecraft.world.item.Item insertableSlotsItem;
    private Object insertableSlotsPatch;
    /** 涓婃鎴愬姛鎻掑叆鐨勬Ы绱㈠紩锛圕 鏂规锛?1 = 鏈煡锛岀儹璺緞浼樺厛璇曞畠锛夈€?*/
    private int[] lastGoodSlot = new int[0];
    /** 妲戒綅缂撳瓨鍒锋柊鏃跺埢锛圱TL 200t锛屼笌 mode4SlotCounts 鍚岃妭濂忥級銆?*/
    private long insertableSlotsTick = Long.MIN_VALUE;
    private static final int SLOT_CACHE_TTL_TICKS = 200;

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
     * 鍖栧鑱氬悎缂撳瓨锛堟寜 registeredName 鍘婚噸姹傚拰锛屾瘡绉嶅寲瀛︿竴鏉★紱amount = 鍏ㄧ綉鍚堣锛夈€?
     * 渚涘澶?{@code getChemicalTanks()/getChemicalInTank()} 鎸夈€屽寲瀛︾绫汇€嶅憟鐜帮紝閬垮厤璺敱鍣ㄦ妸
     * 澶氬彴鏈哄櫒浼鎴愬涓?tank 鍚庤 Mekanism 鑷甫 Jade/TOP 閫愭満鍣ㄦ覆鏌撴垚澶氭潯锛堢敤鎴峰弽棣堬細5 鏉℃哀锛夈€?
     * 闅?{@link #recomputeBridged()} 鍚岄閲嶅缓锛堢粍鍙樺寲鎴栨瘡 {@link #BRIDGE_TTL_TICKS} tick锛夛紝
     * 鐑矾寰勫彧璇绘湰鍒楄〃锛圤(1)锛夛紝涓嶅仛涓栫晫璁块棶銆?
     */
    private List<ChemicalStack> chemicalAgg = List.of();

    @Getter
    private final IItemHandler itemHandler = new RouterItemHandler();
    @Getter
    private final IFluidHandler fluidHandler = new RouterFluidHandler();
    // 杞緷璧?Mekanism锛氫笉鍦ㄥ瓧娈靛垵濮嬪寲鏃?new RouterChemicalHandler()锛堝叾 implements IChemicalHandler锛?
    // 鏃?Mekanism 鏃朵細绫诲姞杞藉嵆宕╋級銆傛敼涓烘噿鍒涘缓锛屼粎 getChemicalHandler() 棣栨璋冪敤鏃跺疄渚嬪寲锛?
    // 鑰岃皟鐢ㄦ柟锛圙LCapabilities.registerGasHandlers锛夊凡鐢?isMekanismInstalled() 瀹堝崼銆?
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
     * 闂7锛圥-7a / RC-10锛夛細GUI 涓嬪彂鎵╁睍涓哄畬鏁撮厤缃€斺€攞@code InputMode/OutputMode} +
     * {@code Input.0/1/2} + {@code Output.0/1/2} 鍏敭锛堟棫鐗堝彧鏈変袱涓ā寮忛敭锛孏UI 鍏ㄥ菇鐏靛€兼牴鍥狅級銆?
     * {@code save} 闇€瑕?registryAccess锛坓host 缂栬В鐮侊級锛沴evel 鏈氨缁椂 provider 涓?null锛?
     * PipeFilter.save 瀵?null 瀹夊叏锛堝彧鍐欏紑鍏充綅涓庣┖鍒楄〃锛夈€?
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
     * 闂7锛圥-7a锛夛細GUI 鍥炰紶缁熶竴鍏ュ彛锛圫yncRouterPacket.handle 璋冪敤锛夈€?
     * 妯″紡閿?contains 鎵嶅啓骞堕挸浣?0..2锛涘洖浼犲崗璁弻杞ㄢ€斺€?
     * 鈶犱紭鍏?{@code Config.Input/.Output.<type>}锛堟柊鍗忚锛氬叚瑙嗗浘 4 寮€鍏?Tags+Ghosts 鍏ㄩ噺锛?
     * 閿瓨鍦ㄥ嵆瀹屾暣鎰忓浘锛岀己瀛愰敭瀹夊叏锛夛紱鈶＄己鐪佸洖钀?{@code Filters.<i> + Dir}锛堟棫鍗曡鍥捐涔夛紝
     * 鍏煎鏃㈡湁璋冪敤鏂癸級銆侱ir/Type 涓?GUI 鐒︾偣鎬侊紝涓嶆寔涔呭寲鍒?BE銆?
     * 涓绘。璇绘。璧?loadAdditional锛堝嬁娣锋穯锛孯C-15 浜ゅ弶鎸囪绾緥锛夈€?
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
        // [涓存椂璇婃柇] 纭 GUI 鐨勬ā寮忓垏鎹㈡槸鍚︾湡鐨勪笅鍙戝埌鏈嶅姟绔紙鎺掓煡妯″紡鏈敓鏁堬級銆?
        // 浣庨锛堜粎 applyConfig 鏃讹級锛屼笉鎺?diagLogOn 鎬婚椄銆?
        com.tqls.starplan.generallogistics.utils.ModLog.LOGGER.debug(
                "[GL diag] applyConfig inputMode={} outputMode={} hasInputKey={} pos={}",
                inputTransferMode, outputTransferMode, cfg.contains("InputMode"),
                getBlockPos().toShortString());
        var provider = level != null ? level.registryAccess() : null;
        if (cfg.contains("Config", Tag.TAG_COMPOUND)) {
            // 鏂板崗璁細鍙屼晶鍏鍥惧叏閲忥紙RouterMenu.buildConfig 閿畬澶囨€у绾︼級銆?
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
            // 鏃у崗璁洖钀斤細Filters.<i> 鎸?Dir 瀹氫晶銆?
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
        // 妗ユ帴缂撳瓨锛氱粍鍙樺寲鍗虫椂閲嶇畻锛涘惁鍒欐瘡 BRIDGE_TTL_TICKS 閲嶇畻涓€娆★紙鍚告敹璺ㄧ粍/棰戦亾鍙樺寲锛夈€?
        long now = level.getGameTime();
        if (groupChanged || bridgeStamp < 0 || now - bridgeStamp >= BRIDGE_TTL_TICKS) {
            bridgeStamp = now;
            recomputeBridged();
        }
    }

    /**
     * 姝ラ 3.0c锛圶2锛夛細鍗遍櫓閲嶈浇鈥斺€攞@code this.level} 鏈氨缁紙ghost 杩樺師璺緞鍏?new 鍐?load锛?
     * 鏃?provider 涓?null锛孭ipeFilter.load 瑙ｆ瀽 ItemStack 鍗?NPE銆俫host 杩樺師宸叉敼璧?
     * {@link #loadAdditional(CompoundTag, HolderLookup.Provider)} 鏄惧紡浼?
     * {@code level.registryAccess()}锛涗繚鐣欐湰鏂规硶浠呬负搴忓垪鍖栨鏋跺吋瀹癸紝鍕垮湪鏂颁唬鐮佽皟鐢ㄣ€?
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
     * 鏃犵嚎缁勭骇妗ユ帴锛堢敤鎴疯瘔姹傦細鍚岄閬撴棤绾胯繛鎺ュ櫒鎶婁袱鍫嗚矾鐢卞櫒"绠楀悓涓€鍫?锛夆€斺€?b>鍙缂撳瓨鐗?/b>銆?
     *
     * <p>瀹為檯璁＄畻鍦?{@link #recomputeBridged()}锛堢敱 {@link #refreshIfNeeded()} 鎸夈€岀粍缁撴瀯鍙樺寲
     * 鎴栨瘡 {@link #BRIDGE_TTL_TICKS} tick銆嶈妭娴佽Е鍙戯級锛涙湰鏂规硶浠呮寜浠嬭川杩斿洖瀵瑰簲缂撳瓨鍒楄〃锛?
     * 鐑矾寰勯浂涓栫晫璁块棶锛堟棫鐗堟瘡娆＄幇绠?BFS/鑳藉姏鎵弿瀵艰嚧鏈嶅姟绔嚎绋嬭鎷栨锛岃瀛楁娉ㄩ噴锛夈€?/p>
     */
    private List<RouterNetwork.Machine> bridgedMachines(int cap) {
        // 鍏滃簳锛氬皻鏈瀯寤鸿繃锛堟甯歌矾寰勫悇 handler 宸插厛 refreshIfNeeded锛夋椂琛ヤ竴娆★紱涔嬪悗绾缂撳瓨銆?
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
            // 瀹¤ P1#5锛氳兘閲忔ˉ鎺ュ垪琛ㄥ澶栧彲瑙?
            return bridgedEnergy;
        }
        return List.of();
    }

    /**
     * 鎸変紶杈撴ā寮忔帓搴忕殑鏈哄櫒鍒楄〃锛堣ˉ榻愬弬鑰冪増 orderedMachines锛夛細
     * mode0=鍘熼『搴忥紙鐩存帴杩斿洖缂撳瓨锛岄浂鍒嗛厤锛夛紱mode1=璺濈鍗囧簭锛堟渶杩戜紭鍏堬級锛沵ode2=闄嶅簭锛堟渶杩滀紭鍏堬級銆?
     * 璺ㄧ粍妗ユ帴鏈哄櫒 distance=0 瑙嗕负鏈煡璺濈锛屾帓 mode1 鏈熬 / mode2 鏈€鍓嶃€?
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

    /** 閲嶇畻涓変唤妗ユ帴鏈哄櫒鍒楄〃锛堜粎鍦ㄧ粍鍙樺寲 / TTL 鍒版湡鏃惰皟鐢級銆?*/
    private void recomputeBridged() {
        List<RouterNetwork.Machine> extra = collectBridgedMachines();
        bridgedItem = mergeWithCap(machines, extra, RouterNetwork.CAP_ITEM);
        bridgedFluid = mergeWithCap(machines, extra, RouterNetwork.CAP_FLUID);
        bridgedChemical = mergeWithCap(machines, extra, RouterNetwork.CAP_CHEMICAL);
        // A-3（第二轮审查）：角色表签名随 bridged 重建一次性计算（O(N) 本地算术，
        // 相对 BFS 重建无感），ensureRoleTables 热路径只做 O(1) 比较，不再每次重算。
        roleTablesSignatureCache = signatureOf(bridgedFluid) * 31 + signatureOf(bridgedChemical);
        // 瀹¤ P1#5锛氳兘閲忚矾鐢卞櫒澶嶇敤妗ユ帴鍒楄〃鈥斺€攃ollectBridgedMachines 宸叉壂 CAP_ENERGY
        // 锛?neighbouring EnergyStorage锛夛紝琛ヤ竴浠?bridgedEnergy 渚涜兘閲忚矾鐢卞櫒璺ㄩ閬撳垎鍙戙€?
        bridgedEnergy = mergeWithCap(machines, extra, RouterNetwork.CAP_ENERGY);
        // 鍖栧瀵瑰瑙嗗浘鏀逛负銆屾寜鍖栧绉嶇被鑱氬悎銆嶏細閲嶅缓鑱氬悎缂撳瓨锛堟瘡绉嶄竴鏉★紝amount=鍏ㄧ綉鍚堣锛夈€?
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
            // 注意：不置 null —— 表已被热路径引用，置 null 会让热路径短暂读到 null。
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
     * 鎸?registeredName 鑱氬悎妗ユ帴鍖栧鏈哄櫒鐨勫叏閮ㄧ綈锛堟瘡绉嶅寲瀛︿竴鏉★紝amount=鍏ㄧ綉鍚堣锛夈€?
     * 浠呭湪 {@link #recomputeBridged()} 鍐呫€佺粍鍙樺寲鎴栨瘡 {@link #BRIDGE_TTL_TICKS} tick 璋冪敤涓€娆★紝
     * 涓嶅湪鐑矾寰勬墽琛屻€傛棤鍖栧鏈哄櫒锛堝惈鏈 Mekanism 鏃?bridgedChemical 鎭掔┖锛夌洿鎺ヨ繑鍥炵┖琛ㄣ€?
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
     * 鏀堕泦銆屽悓棰戦亾鍏跺畠杩炴帴鍣ㄦ墍鍦ㄨ矾鐢卞櫒缁勩€嶇殑鏈哄櫒锛堜笉鍚湰缁勫凡鏈夛紝鎸?DimPos 鍘婚噸锛夈€?
     * 浠呮湇鍔＄鎵ц锛氬鎴风/JEI 鏌ヨ杩斿洖绌猴紙鍚屾棫琛屼负锛夈€傝繛鎺ュ櫒椤昏创鐫€璺敱鍣紙6 閭绘帴锛夋墠褰掑睘璇ョ粍銆?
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
        // 1. 鏈粍閭绘帴鐨勬棤绾胯繛鎺ュ櫒棰戦亾闆嗗悎銆?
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
        // 2. 鍚勯閬?鈫?鍚岄閬撳叾瀹冭繛鎺ュ櫒 鈫?閭绘帴璺敱鍣ㄧ粍 鈫?鏈哄櫒锛堝幓閲嶏級銆?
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
        // 鎺㈡祴缂撳瓨锛?026-11-13锛夛細妯″紡 0 绗竴閬嶉€愬彴鎺㈡祴姣忔绾?3.9ms锛?6 鍙板伐鍘傚疄娴嬶級锛?
        // 涓€涓?pass 鐨勫婧愭Ы寰幆浼氬鍚屼竴鐩爣閲嶅鎺㈡祴锛圫IMULATE 涓嶆敼鐘舵€侊紝瀹归噺涓嶅彉锛夈€?
        // 缂撳瓨鏈€杩戜竴娆℃帰娴嬬殑 caps/total锛氬悓 tick + 鍚岀墿鍝侊紙鍚粍浠讹級+ 鍚屾満鍣ㄥ垪琛ㄥ疄渚嬫椂澶嶇敤锛?
        // EXECUTE 瀹為檯鎻掑叆鍚庡閲忎慨姝ｏ紙鍗犵敤瀹归噺鍚屾鎵ｅ噺锛屼繚璇佸悓 tick 鍐呭悗缁?SIMULATE 绮剧‘锛夛紱
        // 鏈哄櫒鍒楄〃閲嶅缓锛堝紩鐢ㄥ彉鍖栵級鎴栬法 tick 鑷姩澶辨晥銆?
        private net.minecraft.world.item.Item probeCacheItem;
        private Object probeCachePatch;
        private long probeCacheTick = Long.MIN_VALUE;
        private List<RouterNetwork.Machine> probeCacheList;
        private long[] probeCacheCaps;
        // P0-2：与 probeCacheCaps 同生命周期缓存 handlers——命中分支若不恢复它，
        // 第二遍分配 handlers[i] 恒 null → 每台 continue → EXECUTE 一个不插（默认模式 0 即静默失效）。
        private IItemHandler[] probeCacheHandlers;
        private long probeCacheTotal;
        @Override
        public int getSlots() { refreshIfNeeded(); return bridgedMachines(RouterNetwork.CAP_ITEM).size(); }
        @Override
        public net.minecraft.world.item.@NotNull ItemStack getStackInSlot(int slot) {
            // P-1 鍚庣画锛堢敤鎴峰疄娴?绠￠亾鏃犳硶浠庤矾鐢卞櫒鎶藉彇"锛夛細鎻愬彇渚ц仛鍚堝疄瑁呪€斺€?
            // slot 璇箟 = 绗?slot 鍙?item 鏈哄櫒锛堜竴鍙版満鍣ㄤ竴涓仛鍚堟Ы锛夛紝杩斿洖鍏剁涓€涓潪绌烘Ы鐨勫彧璇昏鍥俱€?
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
            // 鎬ц兘锛歡etSlots() 鍦?Mek 渚ф瘡娆¤皟鐢ㄩ兘 new ArrayList + addAll锛坖stack 瀹炴祴 32/60 閲囨牱钀界偣锛夛紝
            // 寰幆鏉′欢閲屽弽澶嶈皟鐢ㄤ細鎶婂垎閰嶉噺鏀惧ぇ鍒?N 鍊嶁€斺€斿惊鐜鍙栦竴娆★紙tick 鍐呮Ы鏁扮ǔ瀹氾級銆?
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
            if (stack.isEmpty()) return stack;
            if (!inputFilters[0].matchesItem(stack)) return stack;
            refreshIfNeeded();
            List<RouterNetwork.Machine> list = bridgedMachines(RouterNetwork.CAP_ITEM);
            if (list.isEmpty()) return stack;
            // [涓存椂璇婃柇] 纭鐩爣鏈哄櫒鏁伴噺涓庡綋鍓嶆ā寮忊€斺€旀帓鏌ャ€孉 鏀归€犱负浣曟湭鐢熸晥銆嶃€?
            // 寰呭畾浣嶅悗绉婚櫎銆?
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
            // 鐢ㄦ埛璇夋眰锛堝潎鍒嗭級锛氭寜銆岀洰鏍囩湡瀹炲閲忔瘮渚嬨€嶅垎閰嶏紙A 鏀归€狅級銆?
            // 鏃у疄鐜?share = 浼犲叆閲?鏈哄櫒鏁扳€斺€斾唤棰濋殢浼犲叆閲忓彉鍖栵紝瀵艰嚧鎺㈡祴锛堜紶澶ф帰閽堬級涓?
            // 鎵ц锛堜紶鍒嗛厤閲忥級绠楀嚭涓嶅悓浠介锛屾帰娴嬬粨璁轰笌瀹為檯鎻掑叆涓ラ噸鑴辫妭
            //锛堝疄娴?extracted=640 浠?inserted=48锛岀櫧鎼?92%锛夈€?
            // 鏂板疄鐜帮細鍏?SIMULATE 鎺㈡瘡鍙版満鍣ㄧ湡瀹炲彲鏀堕噺 cap_i锛屽啀鎸?cap_i/危cap 鍒嗛厤鈥斺€?
            // 浠介鍙敱鐩爣瀹归噺鍐冲畾锛屼笌浼犲叆閲忔棤鍏筹紝鎺㈡祴涓庢墽琛岀粨鏋滃繀鐒朵竴鑷淬€?
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            long[] caps = new long[n];
            IItemHandler[] handlers = new IItemHandler[n];
            long totalCap = 0L;
            // 绗竴閬嶏細鎺㈡祴姣忓彴鐪熷疄鍙敹閲忋€?
            // 鎺㈤拡閲?= 鏈浼犲叆閲忥紙stack.getCount()锛夆€斺€擲IMULATE 涓?EXECUTE 涓ゆ璋冪敤
            // 浼犲叆閲忎笉鍚屾椂锛屽悇鑷寜銆岃嚜宸辩殑閲忋€嶆帰娴?鍒嗛厤锛屾瘮渚嬪熀鍑嗚嚜娲斤細
            //   鎺㈡祴锛歝ap_i 鏄€屼紶鍏?640 鏃惰繖鍙拌兘鏀跺灏戙€?
            //   鎵ц锛歴hare_i = 150 脳 cap_i / 危cap锛堟瘮渚嬩笉鍙橈級
            // 杩欐牱浠介姣斾緥濮嬬粓鐢卞閲忓喅瀹氾紝涓庝紶鍏ラ噺瑙ｈ€︺€?
            int probeAmount = stack.getCount();
            // 鎺㈡祴缂撳瓨鍛戒腑锛氬悓 tick + 鍚岀墿鍝侊紙鍚粍浠讹級+ 鍚屾満鍣ㄥ垪琛ㄥ疄渚?鈫?鐩存帴澶嶇敤 caps/total銆?
            // 澶嶇敤鏃惰烦杩囩涓€閬嶉€愬彴鎺㈡祴锛?6 鍙板伐鍘傚疄娴嬫瘡娆＄害 3.9ms锛宲ass 鍐呭婧愭Ы浼氶噸澶嶆帰娴嬶級銆?
            // EXECUTE 鍚庢湁澧為噺淇锛屽悓 tick 鍐呯紦瀛樹繚鎸佺簿纭紱璺?tick 鑷姩澶辨晥锛堟満鍣ㄦ秷鑰楄吘绌洪棿锛夈€?
            long tickNow = level != null ? level.getGameTime() : Long.MIN_VALUE;
            boolean probeCacheHit = probeCacheCaps != null && probeCacheCaps.length == n
                    && probeCacheItem == stack.getItem()
                    && java.util.Objects.equals(probeCachePatch, stack.getComponentsPatch())
                    && probeCacheTick == tickNow
                    && probeCacheList == list;
            if (probeCacheHit) {
                caps = probeCacheCaps;
                totalCap = probeCacheTotal;
                handlers = probeCacheHandlers;   // P0-2：命中分支必须一并恢复 handlers
            } else {
                for (int i = 0; i < n; i++) {
                    RouterNetwork.Machine m = list.get(i);
                    Level w = machineLevel(m);
                    if (w == null) continue;
                    IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                    if (h == null) continue;
                    handlers[i] = h;
                    long cap = probeCapacity(m, h, stack, probeAmount, tickNow);
                    if (cap > 0L) {
                        caps[i] = cap;
                        totalCap += cap;
                    }
                }
                // 鍐欑紦瀛橈紙鍏嬮殕鍓湰锛氭湰鍦?caps 涓庣紦瀛樺垎绂伙紝EXECUTE 淇鍙綔鐢ㄧ紦瀛橈級
                // 鍐欑紦瀛橈紙鍏嬮殕鍓湰锛氭湰鍦?caps 涓庣紦瀛樺垎绂伙紝EXECUTE 淇鍙綔鐢ㄧ紦瀛橈級
                probeCacheItem = stack.getItem();
                probeCachePatch = stack.getComponentsPatch();
                probeCacheTick = tickNow;
                probeCacheList = list;
                probeCacheCaps = caps.clone();
                probeCacheHandlers = handlers.clone();   // P0-2：与 caps 同步缓存 handlers
                probeCacheTotal = totalCap;
            }
            if (totalCap <= 0L) {
                return remaining; // 鍏ㄦ弧锛氳儗鍘嬶紝涓嶆娊鍙?
            }
            // [涓存椂璇婃柇] 鎵撳嵃姣忓彴 cap 涓庢€诲閲忊€斺€旈獙璇?A 鏀归€犵殑瀹归噺姣斾緥鏄惁鍚堢悊銆?
            // 鎬婚椄锛歞ebug && pipeDiagLog锛圥ipeTransferHandler.diagLogOn锛夈€?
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
            // 绗簩閬嶏細鎸夊閲忔瘮渚嬪垎閰嶅苟鎵ц
            for (int i = 0; i < n && !remaining.isEmpty(); i++) {
                IItemHandler h = handlers[i];
                if (h == null || caps[i] <= 0L) continue;
                RouterNetwork.Machine m = list.get(i);
                // 浠介 = 浼犲叆閲?脳 cap_i / 危cap锛堟瘮渚嬬敱瀹归噺鍐冲畾锛屼笌浼犲叆閲忕粷瀵瑰€兼棤鍏筹級
                long share = (long) Math.ceil((double) stack.getCount() * caps[i] / totalCap);
                int wantCount = (int) Math.min(Math.min(share, caps[i]), remaining.getCount());
                if (wantCount <= 0) continue;
                net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                // 鎬ц兘锛歡etSlots() 鎻愬埌寰幆澶栵紙Mek 姣忔璋冪敤閮?new ArrayList锛夈€?
                // P2 (2026-11-15): insertable-slots cache (excludes output slots) + lastGoodSlot priority.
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
                // 淇濊瘉鍚?tick 鍐呭悗缁?SIMULATE/EXECUTE 鐢ㄣ€屾彃鍏ュ悗鐨勫墿浣欏閲忋€嶏紝
                // 閬垮厤銆岀紦瀛樿櫄楂?鈫?鎺㈡祴瓒呭彂 鈫?鎶戒簡閫€鍥炪€嶃€?
                // cacheHit 鏃?caps 涓?probeCacheCaps 鍚屽紩鐢紝鏈湴 caps[i] 鍚屾鍑忓皬涔熸纭?
                //锛堝弽鏄犺鏈哄櫒瀹為檯鍓╀綑瀹归噺锛夛紱miss 鏃?probeCacheCaps 鏄厠闅嗗壇鏈紝浜掍笉褰卞搷銆?
                if (!simulate && probeCacheCaps != null && i < probeCacheCaps.length) {
                    int delta = wantCount - offer.getCount();
                    if (delta > 0) {
                        probeCacheCaps[i] = Math.max(0L, probeCacheCaps[i] - delta);
                        probeCacheTotal = Math.max(0L, probeCacheTotal - delta);
                    }
                }
            }
            // [涓存椂璇婃柇] 鎵撳嵃 A 鍒嗘敮杩斿洖鐨?remaining鈥斺€斿垽瀹氬け鐪熷嚭鍦?share 璁＄畻杩樻槸 probeItem 渚с€?
            // 鎬婚椄锛歞ebug && pipeDiagLog锛圥ipeTransferHandler.diagLogOn锛夈€?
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
            // 妯″紡 3锛堢帺瀹跺彲閫夛級锛氬潎鍒嗘剰鍥?+ 閫愬彴鐏屾弧鈥斺€?*鍗曡疆瀹炵幇**銆?
            //
            // 銆愪慨澶?2026-11-13銆戝師瀹炵幇鏄€岀涓€杞潎鍒?+ 绗簩杞亴婊°€嶄袱杞惊鐜紝瀵艰嚧
            // SIMULATE 涓嬮噸澶嶈鏁帮細SIMULATE 涓嶆敼鐩爣鐘舵€侊紝涓よ疆閮戒細鐪嬪埌鍚屼竴鎵圭┖浣嶏紝
            // 鎺㈡祴鍊艰櫄楂樺埌 2 鍊嶏紙瀹炴祴 extracted=344 = 鐪熷疄瀹归噺 172 脳 2锛夛紝
            // 浜庢槸鎶?344 鍙彃 172銆侀€€ 172锛屾晥鐜?50%銆?
            //
            // 鏂板疄鐜板崟杞亶鍘嗭細姣忓彴鍙敤棰濆害 = 鍧囧垎浠介 + 鍓嶉潰鏈哄櫒娌″悆瀹岀殑 carry锛?
            // 濉炰笉瀹岀殑绔嬪嵆婊氱粰涓嬩竴鍙帮紙鑰屼笉鏄暀鍒扮浜岃疆鍐嶉亶鍘嗕竴閬嶏級銆?
            // 璇箟涓庛€屽厛鍧囧垎銆佸墿浣欒ˉ婕忋€嶇瓑浠凤紝浣嗗彧鏈変竴杞亶鍘嗭紝鎺㈡祴涓嶄細閲嶅璁℃暟銆?
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            int total = remaining.getCount();
            long shareTarget = Math.max(1, (long) Math.ceil((double) total / Math.max(1, n)));
            long carry = 0L; // 鍓嶉潰鏈哄櫒娌″瀹岀殑棰濆害锛屾粴缁欎笅涓€鍙?
            long tickNow = level != null ? level.getGameTime() : 0L;
            for (int i = 0; i < n; i++) {
                RouterNetwork.Machine m = list.get(i);
                if (remaining.isEmpty()) break;
                Level w = machineLevel(m);
                if (w == null) continue;
                IItemHandler h = CapabilityCache.item(w, m.pos, m.side.getOpposite());
                if (h == null) continue;
                // 鏈彴棰濆害 = 鍧囧垎浠介 + 鍓嶉潰绉疮鐨勫墿浣欙紙鏈€鍚庝竴鍙拌嚜鐒舵壙鎷呭叏閮ㄤ綑閲忥級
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
                carry = quota - inserted; // 娌″瀹岀殑棰濆害婊氬埌涓嬩竴鍙?
            }
            return remaining;
        }

        /** 模式 4：模式 3 语义 + 槽数缓存/全满预判/好槽优先（自 insertItem 拆出，逻辑原样）。 */
        private net.minecraft.world.item.ItemStack insertMode4(net.minecraft.world.item.ItemStack stack, boolean simulate, List<RouterNetwork.Machine> list) {
            // 妯″紡 4锛堣瘯楠岋級锛氭ā寮?3 鐨勫潎鍒?閫愬彴鐏屾弧 + 姣忓彴鏈哄櫒妲芥暟缂撳瓨鈥斺€?
            // 璇箟涓庢ā寮?3 瀹屽叏涓€鑷达紙shareTarget 鍧囧垎 + carry 婊氬姩 + handler 鑷嫆锛夛紝
            // 鍞竴宸紓锛氥€屾瘡鍙版Ы鏁般€嶄粠缂撳瓨璇诲彇锛屾秷闄?Mek getSlots() 姣忔 new ArrayList 鐨勭儹鐐?
            //锛坖stack 瀹炶瘉 32/60 閲囨牱钀界偣锛?56 鍙板崟娆¤皟鐢?15ms鈫掔害 2.5ms锛屽洖 4ms 棰勭畻鍐咃級銆?
            // 纭绋冲畾鍚庢ā寮?3 鍙€€褰广€?
            net.minecraft.world.item.ItemStack remaining = stack.copy();
            int n = list.size();
            long tickNow = level != null ? level.getGameTime() : 0L;
            // 妲芥暟缂撳瓨澶辨晥锛氭満鍣ㄥ垪琛ㄩ噸寤猴紙寮曠敤鍙樺寲锛? 鏈哄櫒鏁板彉鍖?/ TTL 200t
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
                // Pipez 寮忓粔浠烽鍒わ細鍏ㄦ弧鏈哄櫒鐩存帴璺宠繃锛岀渷涓€娆¤法 mod insertItem 璋冪敤
                if (isHandlerFull(h, mode4SlotCounts[i])) continue;
                long quota = shareTarget + carry;
                int wantCount = (int) Math.min(Math.min(quota, remaining.getCount()), Integer.MAX_VALUE);
                if (wantCount <= 0) continue;
                net.minecraft.world.item.ItemStack offer = remaining.copyWithCount(wantCount);
                // 鍙彃鍏ユЫ浣嶏紙A 閫氱敤 + B Mek 涓撶敤 + C 浼樺厛涓婃鎴愬姛锛夛細
                // 鍙亶鍘嗙湡姝ｆ帴鍙楄鐗╁搧鐨勬Ы鈥斺€旇緭鍑烘Ы锛? 涓級涓嶅啀浜х敓璺?mod 璋冪敤銆?
                int[] insertSlots = insertableSlotsFor(m, h, remaining, tickNow);
                // 纭繚 lastGoodSlot 鏈夋湰鍙扮殑妲戒綅锛?1 = 鏈煡锛?
                if (lastGoodSlot.length <= i) {
                    int[] grown = new int[Math.max(n, i + 1)];
                    java.util.Arrays.fill(grown, -1);
                    System.arraycopy(lastGoodSlot, 0, grown, 0, lastGoodSlot.length);
                    lastGoodSlot = grown;
                }
                // C锛氫紭鍏堣瘯涓婃鎴愬姛鐨勬Ы锛堥€氬父 1 娆¤皟鐢ㄥ懡涓級
                int last = lastGoodSlot[i];
                int goodSlot = -1;   // 鏈瀹為檯鎴愬姛鎻掑叆鐨勬Ы
                if (last >= 0 && !offer.isEmpty()) {
                    int before = offer.getCount();
                    offer = h.insertItem(last, offer, simulate);
                    if (offer.getCount() < before) {
                        goodSlot = last;   // 鍛戒腑
                    }
                }
                for (int idx : insertSlots) {
                    if (offer.isEmpty()) break;
                    if (idx == last) continue;   // 宸茶瘯杩?
                    int before = offer.getCount();
                    offer = h.insertItem(idx, offer, simulate);
                    if (offer.getCount() < before && goodSlot < 0) {
                        goodSlot = idx;          // 璁板綍棣栦釜瀹為檯鎴愬姛鐨勬Ы
                    }
                }
                if (goodSlot >= 0) {
                    lastGoodSlot[i] = goodSlot;   // 涓嬫浼樺厛璇曞畠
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
            // 鎬ц兘锛歡etSlots() 鎻愬埌寰幆澶栵紙Mek 姣忔璋冪敤閮?new ArrayList锛夈€?
            int seqSlots = h.getSlots();
            // Pipez 寮忓粔浠烽鍒わ細鍏ㄦ弧鏈哄櫒鐩存帴璺宠繃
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
         * A 鏀归€犺緟鍔╋細鎺㈡祴鍗曚釜鐩爣 handler 鐨勭湡瀹炲彲鏀堕噺锛圫IMULATE 閫愭Ы鎻掑叆锛夈€?
         * <p>
         * 涓?{@code PipeTransferHandler.probeItem} 鐨勫樊寮傦細杩欓噷鎺㈢殑鏄€岃繖鍙版満鍣ㄧ殑妲戒綅鑳藉澶氬皯銆嶏紝
         * 渚涙ā寮?0 鐨勬寜瀹归噺姣斾緥鍒嗛厤浣跨敤锛涙帰閽堥噺鐢ㄥ緟鍒嗛厤鎬婚噺锛堜笉鏀惧ぇ涔熶笉鍙?budget 褰卞搷锛夛紝
         * 淇濊瘉鎺㈡祴涓庢墽琛岀殑浠介璁＄畻鍩哄噯涓€鑷淬€?
         *
         * @param template 鐗╁搧妯℃澘锛堝喅瀹氳兘濉炶繘鍝簺妲解€斺€斿彈 isItemValidForInsertion 绾︽潫锛?
         * @param probe    鎺㈤拡閲忥紙閫氬父浼犲緟鍒嗛厤鎬婚噺锛?
         * @return 璇ョ洰鏍囧疄闄呰兘鎺ユ敹鐨勬暟閲?
         */
        private long probeCapacity(RouterNetwork.Machine m, IItemHandler handler,
                                   net.minecraft.world.item.ItemStack template, int probe, long tickNow) {
            if (probe <= 0) {
                return 0L;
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
         * 寤変环鍏ㄦ弧棰勫垽锛堝€熼壌 Pipez 鐨?{@code isFull}锛夈€?
         *
         * <p>
         * 鍔ㄦ満锛氬線涓€鍙版満鍣?{@code insertItem} 鍓嶏紝鑻ュ畠宸茬粡鍏ㄦ弧锛岄偅娆¤法 mod 璋冪敤绾睘娴垂
         * 锛圡ek 鍐呴儴浼氶亶鍘嗗鍣ㄥ啀鎷掓敹锛夈€傜敤 {@code getStackInSlot} + {@code getSlotLimit}
         * 鍋氭湰鍦伴鍒も€斺€旇繖浜涙槸 GL 渚х殑寤変环璋冪敤锛屾瘮璺?mod 鐨?{@code insertItem} 渚垮疁寰楀銆?
         *
         * <p>
         * 鍒ゅ畾璇箟锛氭墍鏈夋Ы鐨?{@code getCount() >= getSlotLimit(slot)} 鎵嶇畻婊°€?
         * 娉ㄦ剰杩欎笌銆岃繖涓Ы鑳戒笉鑳芥敹**杩欑鐗╁搧**銆嶆棤鍏筹紙閭ｆ槸 insertableSlots 鐨勮亴璐ｏ級鈥斺€?
         * 杩欓噷鍙洖绛斻€岃繕鏈夋病鏈変换浣曠墿鐞嗙┖闂淬€嶃€?
         *
         * @return true = 鍏ㄦ弧锛岃皟鐢ㄦ柟搴旇烦杩囪繖鍙版満鍣?
         */
        private static boolean isHandlerFull(IItemHandler handler, int slots) {
            for (int s = 0; s < slots; s++) {
                net.minecraft.world.item.ItemStack inSlot = handler.getStackInSlot(s);
                if (inSlot.getCount() < handler.getSlotLimit(s)) {
                    return false;   // 鏈夌┖浣?
                }
            }
            return true;
        }

        /**
         * 鍙栥€岃繖鍙版満鍣ㄨ兘鎻掑叆璇ョ墿鍝佺殑妲界储寮曘€嶏紙A 閫氱敤 + B Mek 涓撶敤 + C 浼樺厛缂撳瓨锛夈€?
         *
         * <p>
         * 涓夊眰绛栫暐锛堣瑙佸瓧娈垫敞閲婏級锛?
         * <ol>
         *   <li><b>B锛圡ek 涓撶敤锛?/b>锛歿@code isMekanismInstalled()} 鏃惰蛋
         *       {@code GLMekSlotAdapter}鈥斺€攞@code IInventorySlot.isItemValid} 绮惧噯绛涘嚭鍙彃鍏ユЫ锛岄浂璇曟帰銆?/li>
         *   <li><b>A锛堥€氱敤锛?/b>锛氶潪 Mek handler 棣栨鍏ㄩ亶鍘嗚瘯鎺竴娆★紙{@code insertItem(SIMULATE, 1 涓?}锛夛紝
         *       璁板綍鍝簺妲芥帴鍙椻€斺€旇緭鍑烘Ы浼氳鎷掞紝浠庢涓嶅啀璁块棶銆?/li>
         *   <li><b>C</b>锛氱粨鏋滄寜銆屾満鍣?鈫?妲界储寮曟暟缁勩€嶇紦瀛橈紝鐑矾寰勭洿鎺ヨ銆?/li>
         * </ol>
         *
         * <p>
         * 缂撳瓨澶辨晥锛氭満鍣ㄥ垪琛ㄥ紩鐢ㄥ彉鍖?/ 鐗╁搧 key 鍙樺寲 / TTL 200t銆?
         *
         * @return 鍙彃鍏ユЫ绱㈠紩鏁扮粍锛堢┖鏁扮粍 = 璇ユ満鍣ㄥ杩欑被鐗╁搧瀹屽叏鎷掓敹锛?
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

        /** 璁＄畻鍙彃鍏ユЫ绱㈠紩锛圔 Mek 浼樺厛 鈫?A 閫氱敤璇曟帰鍏滃簳锛夈€?*/
        private int[] computeInsertableSlots(RouterNetwork.Machine m, IItemHandler handler,
                                             net.minecraft.world.item.ItemStack template) {
            // B锛歁ekanism 涓撶敤锛坕sItemValid 绮惧噯锛岄浂璇曟帰锛?
            if (com.tqls.starplan.generallogistics.utils.MekanismUtils.isMekanismInstalled()) {
                int[] mekSlots = com.tqls.starplan.generallogistics.compat.mek.GLMekSlotAdapter
                        .insertableSlots(handler, m.side.getOpposite(), template);
                if (mekSlots != null) {
                    return mekSlots;
                }
            }
            // A锛氶€氱敤璺緞鈥斺€斿叏閬嶅巻涓€娆★紝璁板綍鍝簺妲芥帴鍙楋紙杈撳嚭妲戒細琚嫆锛?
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
         * 鎻愬彇渚ц仛鍚堬紙鐢ㄦ埛瀹炴祴缂洪櫡鍥炲～锛夛細浠庣 slot 鍙?item 鏈哄櫒鎻愬彇銆?
         * 璇ユ満鍣ㄥ唴閮ㄩ€愭Ы鎵鹃涓潪绌烘Ы锛涘彈 {@code outputFilters[0]}锛堣緭鍑鸿繃婊わ級绾︽潫鈥斺€?
         * 涓庤緭鍏ヤ晶 {@code inputFilters[0]} 瀵圭О锛圙UI 杈撳叆/杈撳嚭杩囨护璇箟鎴愮珛锛夈€?
         * simulate 鍏ㄧ▼閫忎紶锛屽畧鎭掔敱鏈哄櫒 handler 淇濊瘉銆?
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
        public boolean isItemValid(int slot, net.minecraft.world.item.@NotNull ItemStack stack) { return true; }
    }

    private final class RouterFluidHandler implements IFluidHandler {
        @Override
        public int getTanks() { refreshIfNeeded(); return bridgedMachines(RouterNetwork.CAP_FLUID).size(); }
        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            // 鑱氬悎鍙瑙嗗浘锛氱 tank 鍙版祦浣撴満鍣ㄧ殑棣栦釜闈炵┖缃愬唴瀹广€?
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
            // 妯″紡 1/2锛氭寜璺濈鎺掑簭椤哄簭鐏屾弧锛堟渶杩?鏈€杩滀紭鍏堬級銆?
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
            // 鐢ㄦ埛璇夋眰锛堝潎鍒嗭級锛氭瘮渚嬭疆杞€斺€旀瘡杞瘡鍙版姇 remaining/鏈哄櫒鏁帮紙鑷冲皯 1mB锛夛紝
            // 鏀舵暃鍒板悇瀹瑰櫒杩戜技绛夐噺锛堟棫瀹炵幇閫愬彴鐏屾弧锛夈€?
            FluidStack remaining = resource.copy();
            // P2-10 鏂瑰悜杩囨护锛氬彧閫?鑳借繘涓嶈兘鍑?鐨勭函璐熻浇闈紙SIMULATE 鍒ゅ畾锛夆€斺€?
            // 闃叉鎶婃祦浣撶櫧鐏屽洖鍒涢€犲偍缃?鍙戠數鏈虹被婧愶紙鎷掓敹鈫掓寕璐︹啋鐔旀柇鈫掑叏閾惧仠锛夈€?
            // P3-2（2026-11-15）：用预计算的负载表，替代「现场遍历全部机器做 classifyFluid」。
            // 表只含 SINK_ONLY（真负载，在前）+ BIDIRECTIONAL/AMBIGUOUS（在后），
            // 纯源机器不再参与遍历。构建期间旧表服务（方向安全：只少处理，不漏料）。
            ensureRoleTables();
            List<RouterNetwork.Machine> sinks = fluidSinks;
            if (sinks.isEmpty()) return 0;
            // 鍗曡疆鍧囧垎锛圤(N)锛夛細鏃?while 杞浆鍦ㄥ惈 0 瀹归噺鍋囨満鍣ㄦ椂閫€鍖栦负 O(N虏)锛屽疄娴嬪崱姝绘湇鍔＄绾跨▼銆?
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

        /** P2-10锛氭祦浣撴柟鍚戝垽瀹氾紙SIMULATE 鎺ヨЕ闈㈡帰娴嬶紝鍚?classifyChemical 璇箟锛夈€?*/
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
                    return RouterNetwork.Machine.EnergyRole.BIDIRECTIONAL;  // 鍙屽悜锛氬弻鍚嶅崟锛岄€佽揣/鎻愬彇鍧囨帓鏈€鍚?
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
         * 鎻愬彇渚ц仛鍚堬紙鐢ㄦ埛瀹炴祴缂洪櫡鍥炲～锛夛細閬嶅巻缁勫唴娴佷綋鏈哄櫒锛岄涓尮閰嶈姹傜殑鏈哄櫒 drain銆?
         * 鍙?{@code outputFilters[1]}锛堣緭鍑鸿繃婊わ級绾︽潫鈥斺€斿尮閰嶈鏈哄櫒鍙彁渚涚殑鍐呭鎵嶆斁琛岋紱
         * simulate 閫忎紶銆傜┖鏈哄櫒鍒楄〃/鏃犲尮閰?= EMPTY锛堝紩鎿庣户缁瘯鍏跺畠妲?婧愶級銆?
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
        /** 鎻愬彇渚ц仛鍚堬細瀵圭粍鍐呮満鍣ㄩ€愪釜鎸夊閲忚姹?drain锛堝悓 outputFilters[1] 绾︽潫锛夈€?*/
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
            // 鎸夊寲瀛︾绫昏仛鍚堣鍥撅細绗?tank 绉嶅寲瀛︾殑鑱氬悎鎬婚噺锛堟瘡绉嶄竴鏉★紝閬垮厤琚€愭満鍣ㄦ覆鏌撳鏉★級銆?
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
            // tank 绱㈠紩瀵瑰簲銆岀 tank 绉嶈仛鍚堝寲瀛︺€嶏紝閬嶅巻鏈哄櫒鎵惧埌鍚绉嶅寲瀛︾殑缃愭娊鍙栵紙淇濇寔涓?
            // getChemicalTanks/getChemicalInTank 涓€鑷寸殑鎸夌绫昏涔夛級銆?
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
            // 妯″紡 1/2锛氭寜璺濈鎺掑簭椤哄簭鐏屾弧锛堟渶杩?鏈€杩滀紭鍏堬級銆?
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
            // t3 瀹堟亽淇锛圙3锛夛細鐪熻浆鍙戜笉闈欓粯鍚烇紱鐢ㄦ埛璇夋眰锛堝潎鍒嗭級锛氭瘮渚嬭疆杞€斺€?
            // 姣忚疆姣忓彴鎶?remaining/鏈哄櫒鏁帮紙鑷冲皯 1 鍗曚綅锛夛紝鏀舵暃鍒板悇瀹瑰櫒杩戜技绛夐噺銆?
            ChemicalStack remaining = stack.copy();
            // P2-10锛堢敤鎴峰浘1/2 鍗℃鏍瑰洜锛夛細鏂瑰悜杩囨护鈥斺€擲OURCE_ONLY(鍙嚭涓嶈繘)涓?AMBIGUOUS(涓ゅ彲榛樿杈撳叆)
            // 鐨勬満鍣ㄤ笉杩?閫佽揣鍚嶅崟"銆傚垱閫犳皵浣撳偍缃愭鍓嶈褰撻€佽揣鐩爣 鈫?姘х櫧鐏屽洖 鈫?鎷掓敹 鈫?鎸傝处 鈫?鐔旀柇 鈫?鍏ㄩ摼鍋溿€?
            // P3-2 (2026-11-15): use precomputed sink table instead of per-call classifyChemical.
            ensureRoleTables();
            List<RouterNetwork.Machine> sinks = chemSinks;
            if (sinks.isEmpty()) return remaining;
            // 鍗曡疆鍧囧垎锛圤(N)锛夛細鏃?while 杞浆鍦ㄦ満鍣ㄥ垪琛ㄥ惈澶ч噺 0 瀹归噺鍋囨満鍣紙姘斾綋绠￠亾琚?GAS_HANDLER
            // 璇垽涓?CAP_CHEMICAL锛夋椂閫€鍖栦负 O(N虏) 杩唬鈥斺€攋stack 瀹炴祴 Server thread 鍗″湪姝ゅ惊鐜€?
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
        /** 鎻愬彇渚ц仛鍚堬紙鐢ㄦ埛瀹炴祴缂洪櫡鍥炲～锛夛細閬嶅巻缁勫唴鍖栧鏈哄櫒锛屽彈 outputFilters[2] 绾︽潫銆?*/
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
     * Jade 鍏煎锛氭眹鎬汇€岀綉缁溿€嶏紙鏈粍 + 鍚岄閬撴棤绾挎ˉ鎺ワ紝鍗?bridgedMachines锛変腑鍚勬満鍣ㄥ叏閮ㄦ祦浣擄紝
     * 鎸夋€婚噺闄嶅簭鍙栧墠 limit 绉嶈繑鍥烇紙amount=鍏ㄧ綉鍚堣锛夈€備粎鏈嶅姟绔皟鐢紙level 闈炵┖锛夈€?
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
     * Jade 鍏煎锛氭眹鎬汇€岀綉缁溿€嶏紙鏈粍 + 鍚岄閬撴棤绾挎ˉ鎺ワ級涓悇鏈哄櫒鍏ㄩ儴鍖栧鍝侊紝鎸夋€婚噺闄嶅簭鍙栧墠 limit 绉嶃€?
     * 浠呮湇鍔＄璋冪敤锛坙evel 闈炵┖锛夈€?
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
