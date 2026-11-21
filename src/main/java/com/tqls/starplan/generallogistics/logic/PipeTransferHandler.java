package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.StarPlanConfig;
import com.tqls.starplan.generallogistics.blocks.PipeBlock;
import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.utils.ModLog;
import mekanism.api.Action;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 绠￠亾浼犺緭寮曟搸锛圥0b-2锛孡2 鏍规不鐐癸級銆?
 *
 * <p>BFS 缃戠粶鍙戠幇锛坽@link #discover}锛? {@code NETWORK_CACHE} 鍒嗗眰缂撳瓨锛堝悓缃戞墍鏈夋垚鍛樺叡浜竴涓?
 * {@link CachedNetwork}锛岀粨鏋勫彉鏇?{@link #bumpStructure} 涓诲姩澶辨晥锛? 蹇欏嫟闂叉噿鎸囨暟閫€閬?
 * 锛坽@code idleWait} 4鈫?0锛? 瀹归噺鎺㈡祴 + 澶氱洰鏍囧叕骞冲垎閰?+ 鍏堟娊鍚庡彂銆佸け璐ュ洖婧愶紙淇濊瘉涓嶅嚟绌轰骇/閿€锛夈€?
 *
 * <p><b>浠嬭川鏃犲叧</b>锛氶潬 {@link PipeTileEntity#mediaMask()} 鍒嗘敮锛堜笉 instanceof 鍏蜂綋绠￠亾绫伙級銆?
 * P0b-2 瀹炵幇鐗╁搧 / 娴佷綋閫氶亾锛涘寲瀛︼紙Mekanism锛夐€氶亾鍦?S3 琛ュ叆 {@link #Pass#transferSource}銆?/p>
 */
public final class PipeTransferHandler {
    public static final int TRANSFER_ROUND_ROBIN = 0;
    public static final int TRANSFER_NEAREST = 1;
    public static final int TRANSFER_FARTHEST = 2;

    /** 姝ラ 4.3锛圶18锛夆啋 闂4锛圥-4/鍐崇瓥 B锛夛細姣?pass 婧愭暟涓婇檺锛坴olatile 蹇収锛岀儹閲嶈浇锛夈€?*/
    private static volatile int passSources = 8;
    /**
     * 姣?pass 鏃堕棿棰勭畻锛堢撼绉掞級锛?ms = 鍗?tick锛?0ms锛夌殑 8%銆?
     * <p>
     * 鏇夸唬鍘?{@code pipePassBudget}锛堟暟閲忛绠楋級銆備负浠€涔堟崲锛?
     * A+C 鏀归€?+ 鑱氬悎 handler 淇鍚庯紝鍗曟鎼繍閲忓凡鐢便€岀洰鏍囩湡瀹炵┖浣嶃€嶅喅瀹氾紝
     * 鏁伴噺棰勭畻鐨勩€岄槻鎺㈡祴澶辩湡銆嶄綔鐢ㄦ秷澶憋紝鍙墿銆岄槻 TPS 灏栧嘲銆嶁€斺€旀椂闂存墠鏄纭害閲忋€?
     * <p>
     * 4ms 鍙栧€间緷鎹細56 鍙板伐鍘傚疄娴嬪崟 pass 鑰楁椂绾?2ms锛岀暀 2 鍊嶄綑閲忥紱
     * 宸ㄥ瀷缃戠粶瑙﹂《鍚庤嚜鍔ㄩ『寤朵笅涓€ pass锛堜笉涓㈡暟鎹紝鍙檷鍚炲悙锛夈€?
     */
    private static final long PASS_TIME_BUDGET_NS = 4_000_000L;
    /** 缂撳瓨鍙屽悜瀵规娊寮€鍏筹紙volatile 蹇収锛屼笌 passSources 鍚屾壒 applyEngineConfig 鍒锋柊锛夈€?*/
    private static volatile boolean bidirectionalFlag = true;
    /**
     * 鎺㈤拡閲忎笂闄愶紙volatile 蹇収锛岀儹閲嶈浇锛夆€斺€斿喅瀹氬崟 pass 鏈€澶ф惉杩愰噺銆?
     * <p>
     * 鍚炲悙 = min(probeCap, 婧愪緵缁? 鐩爣绌轰綅) 梅 pass 闂撮殧銆傞粯璁?1024锛堜繚瀹堬級锛?
     * 4096=鎺ㄨ崘锛堥厤鍚堥棿闅?2t 鈫?2048/t锛夛紱16384=婵€杩涳紙閰嶅悎闂撮殧 1t锛夈€?
     * 鐜╁鍙湪 config/starplan-common.toml 鐨?{@code pipeProbeCap} 璋冩暣銆?
     */
    private static volatile int probeCap = 1024;
    /** P1-9锛氫緵鍚屽寘鏃犵嚎渚у鐢ㄥ悓涓€鎺㈤拡鍙ｅ緞 {@code min(婧愰噺, probeCap)}锛岄伩鍏嶄袱渚у彛寰勫垎瑁傘€?*/
    static int probeCapValue() { return probeCap; }
    /**
     * pass 闂撮殧锛坱ick锛寁olatile 蹇収锛岀儹閲嶈浇锛夆€斺€斿悶鍚愪笌瀹冩垚鍙嶆瘮銆?
     * <p>
     * 榛樿 4锛?00ms锛屼繚瀹堬級锛?=鎺ㄨ崘锛?00ms锛夛紱1=婵€杩涳紙50ms锛夈€?
     * 鐜╁鍙湪 config/starplan-common.toml 鐨?{@code pipeActiveInterval} 璋冩暣銆?
     */
    private static volatile int activeInterval = 4;
    /**
     * P0-2 鍚庣画锛氱閬撹瘖鏂棩蹇楁€婚椄锛坴olatile 蹇収锛岀儹閲嶈浇锛夈€?
     * 璇箟锛歿@code debug && pipeDiagLog} 鍚屾椂涓?true 鏃舵墠杈撳嚭 [GL diag] 璇婃柇鏃ュ織銆?
     * RouterTileEntity 鐨勪紶杈撹瘖鏂棩蹇椾篃璇昏繖涓瓧娈碉紙public锛屽悓鍖呭寮曠敤锛夈€?
     */
    public static volatile boolean diagLogOn = false;

    private static final long CAP_BLOCKED = -1L;
    private static final Map<Level, Map<Long, CachedNetwork>> NETWORK_CACHE = new ConcurrentHashMap<>();

    // ---- t3 瀹堟亽淇锛氬洖婧愬け璐ユ寕璐︼紙璺?pass 鏆傚瓨锛?---
    //
    // 鑳屾櫙锛歵ransferItems/transferFluids/transferChemical 鐨?鎶藉彇鈫掓彃鍏モ啋鍥炴簮"閾捐矾涓紝
    // 鍥炴簮 insertItem/fill/insertChemical 鐨勮繑鍥炰綑閲忚鐩存帴涓㈠純鈥斺€旀簮瀹瑰櫒濉炰笉涓嬫椂鐗╁搧/娴佷綋/
    // 鍖栧鍝佸嚟绌烘秷澶憋紙鐗╁搧鏂?:598-599/:683/:768 鏂█灞炲疄锛夈€備慨澶嶅悗浣欓噺鍏堣ˉ鎶曟湭绔熺洰鏍囷紝
    // 鍐嶅洖婧愶紙娑堣垂杩斿洖鍊硷級锛屾簮涔熷涓嶄笅鍒欐寜婧愬鍣ㄤ綅缃寕璐︼紝涓嬩釜 pass 浼樺厛閲嶆姇锛岀粷涓嶉潤榛樹涪寮冦€?
    //
    // 鎸傝处 key 鐢?ResourceKey<Level> 鑰岄潪 Level 寮哄紩鐢紙閬垮厤缁村害鍗歌浇鍚?Map 闃荤 GC锛夛紱
    // 婧愬鍣ㄨ鎷嗛櫎鍚庤处鐩嚜鐒舵粸鐣欙紙pos 澶嶇敤鏃朵細琚柊瀹瑰櫒娑堣垂锛夛紝閲忕骇涓哄崟涓?ItemStack锛屽彲鎺ュ彈銆?
    private record PendingItemKey(ResourceKey<Level> dim, BlockPos pos, int slot, Item item) {
    }

    private record PendingFluidKey(ResourceKey<Level> dim, BlockPos pos, Fluid fluid) {
    }

    private record PendingChemicalKey(ResourceKey<Level> dim, BlockPos pos, Chemical chemical) {
    }

    private static final Map<ResourceKey<Level>, Map<PendingItemKey, ItemStack>> PENDING_ITEM_RETURNS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Map<PendingFluidKey, FluidStack>> PENDING_FLUID_RETURNS = new ConcurrentHashMap<>();

    /** 璇ユ簮瀹瑰櫒褰撳墠鐗╁搧鎸傝处鎬婚噺锛堢啍鏂垽瀹氱敤锛夈€?*/
    private static long parkedItemTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingItemKey, ItemStack> ledger = PENDING_ITEM_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingItemKey, ItemStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getCount();
            }
        }
        return total;
    }

    /** 璇ユ簮瀹瑰櫒褰撳墠娴佷綋鎸傝处鎬婚噺锛堢啍鏂垽瀹氱敤锛夈€?*/
    private static long parkedFluidTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingFluidKey, FluidStack> ledger = PENDING_FLUID_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingFluidKey, FluidStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getAmount();
            }
        }
        return total;
    }
    private static final Map<ResourceKey<Level>, Map<PendingChemicalKey, ChemicalStack>> PENDING_CHEMICAL_RETURNS = new ConcurrentHashMap<>();
    /** 杩愯鏃ュ織 2026-11-04锛氬崟婧愬鍣ㄦ寕璐︾啍鏂槇鍊尖€斺€旇秴杩囧垯鏆傚仠鎶藉彇锛岀瓑琛ユ姇娑堝寲銆?*/
    private static final long PARKED_CIRCUIT_BREAKER = 1_000_000L;

    /** 璇ユ簮瀹瑰櫒褰撳墠鎸傝处鎬婚噺锛堢啍鏂垽瀹氱敤锛夈€?*/
    private static long parkedChemicalTotal(ResourceKey<Level> dim, BlockPos srcPos) {
        Map<PendingChemicalKey, ChemicalStack> ledger = PENDING_CHEMICAL_RETURNS.get(dim);
        if (ledger == null || ledger.isEmpty()) {
            return 0L;
        }
        long total = 0L;
        for (Map.Entry<PendingChemicalKey, ChemicalStack> e : ledger.entrySet()) {
            if (e.getKey().pos().equals(srcPos) && e.getValue() != null) {
                total += e.getValue().getAmount();
            }
        }
        return total;
    }

    // ---- 闂3锛圥-3 / 鍐崇瓥 A锛夛細璺?chunk 鏂竟閲嶈瘯鐧昏绨?----
    //
    // discover BFS 瀵规湭鍔犺浇閭诲眳璺宠繃 鈫?杈逛笉杩涚紦瀛樺浘锛屽尯鍧楀洖鏉ュ悗鍥句笉澶辨晥 鈫?鏂竟姘镐笉鑷剤銆?
    // 淇锛氳烦杩囨椂鐧昏 rootPos 鈫?鍖哄潡鍔犺浇浜嬩欢锛圕hunkEvent.Load锛夋秷璐圭櫥璁拌Е鍙?bumpStructure
    // 鈫?缃戠粶缂撳瓨澶辨晥閲嶅缓 鈫?鏂竟鑷剤銆傝烦杩囨湰韬彲瑙傛祴锛堣妭娴?debug锛?00t/缁村害锛夈€?
    private static final Map<ResourceKey<Level>, Map<Long, Set<Long>>> PENDING_RELOAD = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> LAST_SKIP_LOG = new ConcurrentHashMap<>();
    private static final long SKIP_LOG_INTERVAL_TICKS = 200L;

    /** BFS 纰板埌鏈姞杞介偦灞咃細鐧昏鍙楀奖鍝嶇綉缁?rootPos 绛夊尯鍧楀洖鏉ラ噸璇?+ 鑺傛祦 debug 鍙娴嬨€?*/
    private static void noteUnloadedBoundary(Level level, BlockPos rootPos, BlockPos unloaded) {
        PENDING_RELOAD.computeIfAbsent(level.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(ChunkPos.asLong(unloaded.getX() >> 4, unloaded.getZ() >> 4), k -> ConcurrentHashMap.newKeySet())
                .add(rootPos.asLong());
        long now = level.getGameTime();
        Long last = LAST_SKIP_LOG.get(level.dimension());
        if (last == null || now - last >= SKIP_LOG_INTERVAL_TICKS) {
            LAST_SKIP_LOG.put(level.dimension(), now);
            ModLog.LOGGER.debug("[GL] network at {} skipped unloaded boundary {} 鈥?edges dormant, retry armed on chunk load",
                    rootPos.toShortString(), unloaded.toShortString());
        }
    }

    /** 鍖哄潡鍔犺浇浜嬩欢娑堣垂寮忓彇璧拌鍖哄潡鐨勫叏閮ㄦ寕璧风綉缁?root锛涚┖杩斿洖 null锛堜簨浠朵晶 O(1) 鏃╅€€锛夈€?*/
    @Nullable
    public static Set<Long> consumePendingForChunk(ResourceKey<Level> dim, long chunkKey) {
        Map<Long, Set<Long>> perDim = PENDING_RELOAD.get(dim);
        if (perDim == null || perDim.isEmpty()) {
            return null;
        }
        Set<Long> roots = perDim.remove(chunkKey);
        if (roots != null && roots.isEmpty()) {
            roots = null;
        }
        if (perDim.isEmpty()) {
            PENDING_RELOAD.remove(dim, perDim);
        }
        return roots;
    }

    /** 缃戠粶涓诲姩澶辨晥/閲嶅缓鏃舵挙閿€璇?rootPos 鐨勫叏閮ㄦ寕璧风櫥璁帮紙闃插菇鐏?bump 閲嶅缓宸茶鎷嗛櫎鐨勭綉缁滐級銆?*/
    private static void clearPendingForRoot(LevelAccessor world, BlockPos rootPos) {
        if (!(world instanceof Level level)) {
            return;
        }
        Map<Long, Set<Long>> perDim = PENDING_RELOAD.get(level.dimension());
        if (perDim == null || perDim.isEmpty()) {
            return;
        }
        long root = rootPos.asLong();
        for (Set<Long> roots : perDim.values()) {
            roots.remove(root);
        }
    }

    /** 闂4锛圥-4 / 鍐崇瓥 B锛夛細COMMON 閰嶇疆蹇収搴旂敤锛圕OMMON spec 鍦?mod loading 鏈熷凡鍔犺浇瀹屾垚锛夈€?*/
    public static void applyEngineConfig() {
        passSources = StarPlanConfig.PIPE_PASS_SOURCES.get();
        // 鍚炲悙璋冨弬锛?026-11-15锛屽€熼壌 Pipez 鍗囩骇绯荤粺锛夛細鎺㈤拡閲忎笌 pass 闂撮殧鍙厤銆?
        probeCap = StarPlanConfig.PIPE_PROBE_CAP.get();
        activeInterval = StarPlanConfig.PIPE_ACTIVE_INTERVAL.get();
        // 鏃堕棿棰勭畻鏀归€狅細pipePassBudget锛堟暟閲忛绠楋級宸插垹闄わ紝鏀逛负纭紪鐮?PASS_TIME_BUDGET_NS銆?
        bidirectionalFlag = StarPlanConfig.PIPE_BIDIRECTIONAL.get();
        // P0-2 鍚庣画锛氳瘖鏂棩蹇楁€婚椄 = debug 鎬诲紑鍏?&& 绠￠亾璇婃柇鐙珛寮€鍏筹紙pipeDiagLog锛夈€?
        diagLogOn = StarPlanConfig.DEBUG_FORCE_SELF_BAR.get() && StarPlanConfig.PIPE_DIAG_LOG.get();
        // R1锛氳В鏋?缂撳瓨鍒嗙骇鏃ュ織闅?debug 寮€鍏崇儹鍒囨崲锛堝叧闂椂娓呯┖鐘舵€佽〃锛夈€?
        CapabilityCache.setVerbose(StarPlanConfig.DEBUG_FORCE_SELF_BAR.get());
    }

    /** 鎶藉彇闈㈢洰鏍囬泦鍚堟槸鍚﹀惈鍏跺畠鎶藉彇闈紙true=鏃х帺娉曞弻鍚戝鎶斤紝false=strict 鍙嚭涓嶈繘锛夈€?*/
    static boolean bidirectional() {
        return bidirectionalFlag;
    }

    private PipeTransferHandler() {
    }

    // ---- 鍏叡鎺ュ彛锛堟柟鍧?/ 瀹炰綋璋冪敤锛?---

    /** 缁撴瀯鍙樻洿锛氬け鏁堣浣嶇疆鎵€鍦ㄧ綉缁?+ 娓呰兘鍔涚紦瀛樸€?*/
    public static void bumpStructure(LevelAccessor world, BlockPos pos) {
        if (!(world instanceof Level level) || level.isClientSide) {
            return;
        }
        pruneConnGuard(level.dimension(), pos);
        // P-3锛氫富鍔ㄥけ鏁堝嵆娓呰 root 鐨勬寕璧烽噸璇曠櫥璁帮紙闃插菇鐏?bump 閲嶅缓宸叉媶缃戠粶锛夈€?
        clearPendingForRoot(world, pos);
        Map<Long, CachedNetwork> dimension = NETWORK_CACHE.get(level);
        if (dimension != null && !dimension.isEmpty()) {
            removeNetwork(dimension, pos);
            for (Direction dir : Direction.values()) {
                removeNetwork(dimension, pos.relative(dir));
            }
            if (dimension.isEmpty()) {
                NETWORK_CACHE.remove(level, dimension);
            }
        }
        CapabilityCache.purgeAround(level, pos);
    }

    public static void unloadLevel(Level level) {
        NETWORK_CACHE.remove(level);
        CapabilityCache.unloadLevel(level);
        // t3 瀹堟亽淇锛氱淮搴﹀嵏杞芥椂涓㈠純璇ョ淮搴︽寕璐︼紙璁板綍 warn鈥斺€旇繖浜涗綑閲忓凡鏃犲鍣ㄥ彲鍥烇級銆?
        // 鎸傝处浠呭瓨鍦ㄤ簬"鎶藉彇鍚庡洖婧愬け璐?鐨勫紓甯哥獥鍙ｏ紝閲忕骇涓哄崟缁勭墿鍝?鍗曠綈浠嬭川銆?
        ResourceKey<Level> dim = level.dimension();
        // P1-2锛氱淮搴﹀嵏杞芥椂鎸夌淮搴︽竻鐞嗙啍鏂〃锛堝師琛ㄩ敭鏃犵淮搴︼紝鍗歌浇鍚庢潯鐩案涔呮畫鐣欙級銆?
        CONN_COOLDOWN.keySet().removeIf(k -> k.dim().equals(dim));
        Map<PendingItemKey, ItemStack> items = PENDING_ITEM_RETURNS.remove(dim);
        if (items != null && !items.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} item ledger entries dropped on dimension unload {}",
                    items.size(), dim.location());
        }
        Map<PendingFluidKey, FluidStack> fluids = PENDING_FLUID_RETURNS.remove(dim);
        if (fluids != null && !fluids.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} fluid ledger entries dropped on dimension unload {}",
                    fluids.size(), dim.location());
        }
        Map<PendingChemicalKey, ChemicalStack> chemicals = PENDING_CHEMICAL_RETURNS.remove(dim);
        if (chemicals != null && !chemicals.isEmpty()) {
            ModLog.LOGGER.warn("[GL] {} chemical ledger entries dropped on dimension unload {}",
                    chemicals.size(), dim.location());
        }
    }

    /** 姣?tick 鐢?{@link PipeTileEntity#serverTick} 椹卞姩銆?*/
    /** 瀹¤ P1#8锛氶厤缃彉鏇村悗绔嬪嵆璺戜竴杞€斺€旀妸璇ョ鎵€灞炵綉缁滅殑 nextRun 褰掗浂锛?
     * 涓嬩竴 tick tickNetwork 鍗虫墽琛岋紙姝ゅ墠寤惰繜 4~40 tick 閫€閬挎墠鐢熸晥锛夈€?*/
    public static void forceNetworkRun(@Nullable Level level, @Nullable BlockPos pos) {
        if (level == null || pos == null || level.isClientSide) {
            return;
        }
        CachedNetwork net = cachedNetwork(level, pos);
        if (net != null) {
            net.nextRun = 0L;
            net.idleWait = 4;
        }
    }

    public static void tickNetwork(PipeTileEntity pipe, Level level, BlockPos pos) {
        if (!pipe.isExtracting()) {
            return;
        }
        long time = level.getGameTime();
        CachedNetwork net = cachedNetwork(level, pos);
        if (net != null && time >= net.nextRun) {
            runNetworkPass(level, pos, net);
        }
    }

    // ---- 缂撳瓨 ----

    private static CachedNetwork cachedNetwork(Level level, BlockPos rootPos) {
        Map<Long, CachedNetwork> dimension = NETWORK_CACHE.get(level);
        if (dimension != null) {
            CachedNetwork cached = dimension.get(rootPos.asLong());
            if (cached != null) {
                return cached;
            }
        }
        NetworkGraph graph = discover(level, rootPos);
        if (graph == null) {
            return null;
        }
        if (dimension == null) {
            dimension = NETWORK_CACHE.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        }
        CachedNetwork entry = new CachedNetwork(graph);
        for (long key : graph.memberKeys) {
            dimension.put(key, entry);
        }
        return entry;
    }

    private static void removeNetwork(Map<Long, CachedNetwork> dimension, BlockPos pos) {
        CachedNetwork network = dimension.get(pos.asLong());
        if (network == null) {
            return;
        }
        dimension.remove(pos.asLong(), network);
        for (long member : network.memberKeys) {
            dimension.remove(member, network);
        }
    }

    // ---- 缃戠粶鍙戠幇锛圔FS锛?---

    /**
     * 姝ラ 4.2锛圶17锛夛細鍗?conn 鐔旀柇榛戝悕鍗曪紙绗笁鏂瑰鍣ㄦ姏寮傚父鏃惰烦杩囪杩炴帴锛?
     * 涓嶆嫋鍨暣涓綉缁?pass锛涙垚鍔熶竴娆″嵆瑙ｇ鈥斺€斿鍣ㄦ仮澶嶅悗鑷姩鍥炲綊锛夈€?
     * key = containerPos.asLong() ^ side 3D 鏁版嵁鍊笺€?
     */
    /**
     * 鍗?conn 鐔旀柇绐楀彛锛坓ameTime锛夛細鐔旀柇鍚?60 tick 鍐呬笉鍐嶉噸璇曡杩炴帴锛堝惈鑳藉姏鎺㈡祴锛夛紝
     * 閬垮厤姣?tick 瀵瑰潖瀹瑰櫒鍋?try/catch 椋庢毚锛涘埌鏈熻嚜鍔ㄩ噸鎺紙鏃犻渶鏄惧紡瑙ｇ璺緞锛夈€?
     * 锛圥3 娓呯悊锛氬師 CONN_BLACKLIST 姝婚泦鍚堝凡鍒犫€斺€斿彧 add 浠庝笉 contains 鏌ヨ锛岃涓哄叏鐢?COOLDOWN 鍐冲畾銆傦級
     */
    // P1-2锛氱啍鏂〃閿繀椤诲惈缁村害鈥斺€斿師閿粎銆屽潗鏍?闈€嶏紝璺ㄧ淮搴﹀悓鍧愭爣浼氫簰鐩歌鐔旀柇 60t锛?
    // 涓旂淮搴﹀嵏杞芥棤娓呯悊璺緞锛堟棤鐣屽闀匡級銆傛敼涓?record 閿苟鎸夌淮搴﹀湪 unloadLevel 娓呯悊銆?
    private record ConnKey(ResourceKey<Level> dim, long pos, int face) {}
    private static final Map<ConnKey, Long> CONN_COOLDOWN = new ConcurrentHashMap<>();
    private static final long CONN_COOLDOWN_TICKS = 60L;

    private static boolean connTripped(Level level, Connection c) {
        ConnKey key = new ConnKey(level.dimension(), c.containerPos().asLong(), c.side().get3DDataValue());
        Long until = CONN_COOLDOWN.get(key);
        if (until != null) {
            if (level.getGameTime() < until) {
                return true;
            }
            CONN_COOLDOWN.remove(key);
        }
        return false;
    }

    private static void tripConn(Level level, Connection c) {
        CONN_COOLDOWN.put(new ConnKey(level.dimension(), c.containerPos().asLong(), c.side().get3DDataValue()),
                level.getGameTime() + CONN_COOLDOWN_TICKS);
        ModLog.LOGGER.debug("[GL] conn {} {} tripped 鈥?isolated for {} ticks",
                c.containerPos(), c.side(), CONN_COOLDOWN_TICKS);
    }

    /** 缁撴瀯鍙樻洿锛坆umpStructure锛夋椂娓呯悊宸叉秷澶变綅缃殑鐔旀柇璁板綍锛岄槻闀挎湡杩愯绱Н銆?*/
    private static void pruneConnGuard(ResourceKey<Level> dim, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            ConnKey key = new ConnKey(dim, pos.relative(dir).asLong(), dir.get3DDataValue());
            CONN_COOLDOWN.remove(key);
        }
    }

    /** P0-3锛氱洰鏍囧閲忕紦瀛橈紙itemCapMap 绛夛級鐨?TTL鈥斺€旀瘡 40t 鍏ㄩ噺澶辨晥涓€娆★紝鏍℃鏈哄櫒鑷韩娑堣€楀鑷寸殑婕傜Щ銆?*/
    private static final long ITEM_CAP_TTL_TICKS = 40;
    /** P0-4锛氶潪楗卞拰/BLOCKED 缂撳瓨鐨勭煭 TTL鈥斺€旀満鍣ㄦ秷鑰楄吘鍑虹┖浣嶅悗 200ms 鍐呴噸鎺㈡劅鐭ワ紝娑堥櫎鏂枡绐楀彛銆?*/
    private static final long ITEM_CAP_SHORT_TTL_TICKS = 4;

    private static boolean runNetworkPass(Level level, BlockPos rootPos, CachedNetwork net) {
        NetworkGraph graph = net.graph;
        // 绌鸿浆浼戠湢锛?026-11-15锛夛細pass 璁℃暟锛堥€€閬挎寜 pass 璁★紝涓嶆寜 tick锛?
        net.passCounter++;
        Pass pass = new Pass(level, net);
        // 妲界骇缁窇娓告爣锛堟Ы浣嶉ゥ楗夸慨澶嶏級锛氭妸涓婁竴 pass 鐨勬柇鐐逛氦缁?Pass锛屾湰 pass 缁撴潫鍚庡啓鍥炪€?
        pass.slotCursor = net.nextSlot;
        // P-4 鈫?鏃堕棿棰勭畻鏀归€狅細鏁伴噺棰勭畻锛坧ipePassBudget锛夊凡绉婚櫎锛屾敼涓虹‖缂栫爜鏃堕棿棰勭畻銆?
        // 璇箟锛氭瘡 pass 鏈€澶氳窇 PASS_TIME_BUDGET_NS锛?ms锛夛紝瓒呮椂鍒欏墿浣欐簮椤哄欢涓嬩竴 pass銆?
        // 涓轰粈涔堢敤鏃堕棿鑰岄潪鏁伴噺锛欰+C+鑱氬悎 handler 淇鍚庯紝鍗曟鎼繍閲忓凡鐢便€岀洰鏍囩湡瀹炵┖浣嶃€嶅喅瀹氾紝
        // 鏁伴噺棰勭畻澶卞幓闃插け鐪熶綔鐢紝鍙墿銆岄槻 TPS 灏栧嘲銆嶄竴涓敤閫斺€斺€旀椂闂寸淮搴︽墠鏄纭害閲忋€?
        final long deadline = System.nanoTime() + PASS_TIME_BUDGET_NS;
        // P0-3锛歝aps 缂撳瓨 TTL 澶辨晥锛堜笁璧勬簮缁熶竴锛夆€斺€旇法 pass 淇濈暀 + EXECUTE 澧為噺淇涓嬶紝
        // 浠呮満鍣ㄨ嚜韬?tick 娑堣€楀鑷寸殑婕傜Щ闇€瑕佸懆鏈熸€ф牎姝ｏ紙40t 涓€娆★紝鍧囨憡鍙拷鐣ワ級銆?
        long capNow = level.getGameTime();
        if (capNow - net.itemCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.itemCapMap.clear();
            net.itemCapStamp = capNow;
        }
        if (capNow - net.fluidCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.fluidCapMap.clear();
            net.fluidCapStamp = capNow;
        }
        if (capNow - net.chemCapStamp >= ITEM_CAP_TTL_TICKS) {
            net.chemCapMap.clear();
            net.chemCapStamp = capNow;
        }
        // 姣?pass 婧愭暟涓婇檺锛堜繚鐣欙級锛氫繚璇佸婧愯疆杞叕骞虫€э紝涓庢椂闂撮绠楁浜ゃ€?
        final int budgetSources = passSources;
        int startedAt = Math.floorMod(net.rrResume, Math.max(1, graph.sources.length));
        boolean moved = false;
        int ran = 0;
        for (int i = 0; i < graph.sources.length && ran < budgetSources; i++) {
            if (System.nanoTime() > deadline) {
                break; // 鏃堕棿棰勭畻鑰楀敖锛氬墿浣欐簮椤哄欢涓嬩竴 pass锛坮rResume 娓告爣缁х画锛?
            }
            int pi = (startedAt + i) % graph.sources.length;
            SourcePlan plan = graph.sources[pi];
            // 姝ラ 4.2锛圶17锛夛細寮傚父闅旂鈥斺€旀瘡涓簮鐙珛 try/catch(Throwable 闈?Error)锛?
            // 鍗曟簮鎶涘紓甯?trip 鐔旀柇鍚庣户缁笅涓€婧愶紱Error锛圤OM/StackOverflow锛夌収甯告姏鍑恒€?
            try {
                BlockPos at = graph.nodes.get(plan.nodeIdx());
                if (!level.isLoaded(at)) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(at);
                if (be instanceof PipeTileEntity srcTe) {
                    if (!connTripped(level, plan.conn())) {
                        moved |= pass.transferSource(srcTe, plan);
                    }
                    ran++;
                }
            } catch (VirtualMachineError | LinkageError err) {
                throw err;
            } catch (Throwable t) {
                tripConn(level, plan.conn());
                ModLog.LOGGER.warn("[GL] transfer pass isolated a failing connection at {} {}",
                        plan.conn().containerPos(), plan.conn().side(), t);
            }
        }
        // 缁窇娓告爣锛氭椂闂撮绠楁埅鏂椂涓嬩竴 pass 浠庢柇鐐圭户缁紙瀵归綈 rr 杞浆璇箟锛夈€?
        net.rrResume = (startedAt + ran) % Math.max(1, graph.sources.length);
        // 妲界骇缁窇娓告爣锛堟Ы浣嶉ゥ楗夸慨澶嶏級锛氳褰曟湰 pass 鍋滃湪鍝釜妲斤紝涓嬩竴 pass 浠庨偅閲岀户缁€?
        net.nextSlot = pass.slotCursor;
        // 姝ラ 4.3锛圶18锛夛細moved 鏀瑰噣鍙樺寲鍒ゅ畾鈥斺€攅xtract 澶辫触鍥炴簮鏃讹紙insertItem 鍥炵亴锛?
        // "extracted 闈炵┖"涓嶄唬琛ㄥ噣绉诲姩锛汸ass 璁板綍 netMoved锛堟彃鍏ユ垚鍔熶笖闈炲洖鐏岋級鎵嶆帹杩涚┖闂查€€閬裤€?
        moved |= pass.netMoved;
        // 鏃堕棿棰勭畻鏀归€狅細瓒呮椂涔熻涓恒€岀箒蹇欍€嶏紙涓嶈繘鍏ョ┖闂查€€閬匡級锛岄伩鍏嶆妸澶х綉缁滆鍒や负鏃犺礋杞姐€?
        boolean timedOut = System.nanoTime() > deadline;
        // 鍚炲悙璋冨弬锛?026-11-15锛夛細蹇欑闂撮殧鏀逛负鍙厤缃殑 activeInterval锛堥粯璁?4t锛?t=婵€杩涳級銆?
        // 绌鸿浆閫€閬夸粛淇濈暀锛?0t 涓婇檺锛夛紝閬垮厤鏃犺礋杞界綉缁滅┖杞氮璐?CPU銆?
        net.idleWait = (moved || timedOut) ? activeInterval : Math.min(40, net.idleWait + 8);
        net.nextRun = level.getGameTime() + net.idleWait;
        return moved;
    }

    private static NetworkGraph discover(Level level, BlockPos rootPos) {
        BlockState rootState = level.getBlockState(rootPos);
        Block rootBlock = rootState.getBlock();
        if (!(rootBlock instanceof PipeBlock)) {
            return null;
        }

        List<BlockPos> nodes = new ArrayList<>();
        Map<BlockPos, Integer> index = new HashMap<>();
        List<List<Integer>> adj = new ArrayList<>();
        List<Connection> conns = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        nodes.add(rootPos);
        index.put(rootPos, 0);
        adj.add(new ArrayList<>());
        queue.add(rootPos);

        while (true) {
            if (queue.isEmpty()) {
                SourcePlan[] sources = buildSources(nodes, adj, conns);
                long[] memberKeys = new long[nodes.size()];
                for (int i = 0; i < nodes.size(); i++) {
                    memberKeys[i] = nodes.get(i).asLong();
                }
                return new NetworkGraph(nodes, conns, sources, memberKeys);
            }

            BlockPos pos = queue.poll();
            int idx = index.get(pos);
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            if (block.getClass() != rootBlock.getClass()) {
                continue;
            }

            PipeBlock pipe = (PipeBlock) block;
            BlockEntity nodeBe = level.getBlockEntity(pos);

            for (Direction dir : Direction.values()) {
                if (!state.getValue(pipe.getProperty(dir))) {
                    continue;
                }
                BlockPos next = pos.relative(dir);
                // 姝ラ 4.1锛圶16锛夆啋 闂3锛圥-3/鍐崇瓥 A锛夛細鏈姞杞藉尯鍧椾弗绂佹帰娴嬧€斺€攇etBlockState/
                // getBlockEntity 浼氬悓姝ュ姞杞斤紝澶х缃戣法 chunk 杈圭晫閫?tick 鍚屾鍔犺浇鏄?TPS 灏栧嘲鏍瑰洜銆?
                // 鏈姞杞介偦灞呬笉鍏ュ浘涓嶅缓 conn锛涚櫥璁板埌閲嶈瘯绨匡紝绛夊尯鍧楀姞杞戒簨浠惰Е鍙戣嚜鎰?bump銆?
                if (!level.isLoaded(next)) {
                    noteUnloadedBoundary(level, rootPos, next);
                    continue;
                }
                BlockState nextState = level.getBlockState(next);
                if (nextState.getBlock().getClass() == block.getClass()) {
                    int nextIdx;
                    if (!index.containsKey(next)) {
                        nextIdx = nodes.size();
                        index.put(next, nextIdx);
                        nodes.add(next);
                        adj.add(new ArrayList<>());
                        queue.add(next);
                    } else {
                        nextIdx = index.get(next);
                    }
                    if (idx < nextIdx) {
                        adj.get(idx).add(nextIdx);
                        adj.get(nextIdx).add(idx);
                    }
                } else {
                    boolean extracting = nodeBe instanceof PipeTileEntity te && te.isExtracting(dir);
                    conns.add(new Connection(idx, dir, next, extracting));
                }
            }
        }
    }

    private static SourcePlan[] buildSources(List<BlockPos> nodes, List<List<Integer>> adj, List<Connection> conns) {
        int connCount = conns.size();
        List<SourcePlan> sources = new ArrayList<>();
        for (int ci = 0; ci < connCount; ci++) {
            Connection c = conns.get(ci);
            if (!c.extract) {
                continue;
            }
            // 鍊欓€夌洰鏍囷細鍏跺畠鎶藉彇婧愯繛鎺ヤ腑锛屽鍣ㄤ綅缃笉鍚岀殑
            // 闂4锛圥-4/鍐崇瓥 B锛夛細鐩爣闆嗗悎鏄惁鎺掗櫎 extract==true 杩炴帴鏀逛负閰嶇疆寮€鍏?
            // pipeBidirectional鈥斺€攖rue=鏃х帺娉曞弻鍚戝鎶斤紙A鈫擝 浜掑€掞紝v1.0.3 琛屼负锛夛紱
            // false=strict 鍗曞悜锛圶24銆屽彧鍑轰笉杩涖€嶏紝闃插鎶藉€掕吘锛夈€傚鍣ㄤ綅缃幓閲嶄袱妗ｉ€氱敤銆?
            int[] base = new int[connCount];
            int baseCount = 0;
            for (int cj = 0; cj < connCount; cj++) {
                if (cj != ci) {
                    Connection d = conns.get(cj);
                    if ((bidirectional() || !d.extract) && !d.containerPos.equals(c.containerPos)) {
                        base[baseCount++] = cj;
                    }
                }
            }
            int[] rr = Arrays.copyOf(base, baseCount);
            int[] dist = bfsDistances(adj, c.nodeIdx);
            int[] nearest = new int[baseCount];
            int[] farthest = new int[baseCount];
            int reachable = 0;
            for (int i = 0; i < baseCount; i++) {
                int nextIdx = base[i];
                if (dist[conns.get(nextIdx).nodeIdx] >= 0) {
                    nearest[reachable] = nextIdx;
                    farthest[reachable] = nextIdx;
                    reachable++;
                }
            }
            sortByDist(nearest, reachable, conns, dist, true);
            sortByDist(farthest, reachable, conns, dist, false);
            int[] nearestArr = Arrays.copyOf(nearest, reachable);
            int[] farthestArr = Arrays.copyOf(farthest, reachable);
            sources.add(new SourcePlan(c.nodeIdx, c, rr, nearestArr, farthestArr));
        }
        return sources.toArray(new SourcePlan[0]);
    }

    private static int[] bfsDistances(List<List<Integer>> adj, int start) {
        int n = adj.size();
        int[] dist = new int[n];
        Arrays.fill(dist, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        dist[start] = 0;
        queue.add(start);
        while (!queue.isEmpty()) {
            int u = queue.poll();
            for (int v : adj.get(u)) {
                if (dist[v] < 0) {
                    dist[v] = dist[u] + 1;
                    queue.add(v);
                }
            }
        }
        return dist;
    }

    private static void sortByDist(int[] arr, int len, List<Connection> conns, int[] dist, boolean ascending) {
        if (len > 1) {
            Integer[] boxed = new Integer[len];
            for (int i = 0; i < len; i++) {
                boxed[i] = arr[i];
            }
            Comparator<Integer> cmp = Comparator.comparingInt(ix -> dist[conns.get(ix).nodeIdx]);
            if (!ascending) {
                cmp = cmp.reversed();
            }
            Arrays.sort(boxed, cmp);
            for (int i = 0; i < len; i++) {
                arr[i] = boxed[i];
            }
        }
    }

    // ---- 鍥?/ 璁″垝 / 缂撳瓨瀵硅薄 ----

    /**
     * P0-3锛氬閲忕紦瀛?key锛堜粠 Pass 鍐呴儴鎻愬崌鍒板灞傦級鈥斺€擟achedNetwork 涓?Pass 閮借寮曠敤銆?
     * ItemKey 鎵嬪啓 equals/hashCode锛堢粍浠?patch 鐢?Objects.equals 姣旇緝锛屼繚璇佸悓鐗╁搧鍚岀粍浠跺懡涓級銆?
     */
    record ItemKey(Item item, Object patch) {
        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof ItemKey other)) {
                return false;
            }
            return item == other.item && java.util.Objects.equals(patch, other.patch);
        }

        @Override
        public int hashCode() {
            return 31 * item.hashCode() + java.util.Objects.hashCode(patch);
        }
    }

    record FluidKey(Fluid fluid) {
    }

    record ChemicalKey(Chemical chemical) {
    }

    private static final class CachedNetwork {
        final NetworkGraph graph;
        final long[] memberKeys;
        long nextRun;
        int idleWait = 4;
        /** 姝ラ 4.3锛歱ass 棰勭畻缁窇娓告爣锛堜笅涓€ pass 璧峰婧愪笅鏍囷級銆?*/
        int rrResume;
        /**
         * 妲界骇缁窇娓告爣锛氫笅涓€ pass 浠庛€屾簮瀹瑰櫒鐨勭鍑犱釜妲姐€嶅紑濮嬮亶鍘嗐€?
         * <p>
         * 鑳屾櫙锛?026-11-13 妲戒綅楗ラタ淇锛夛細鎶藉彇渚?src 鍙兘鏄仛鍚?handler锛堣矾鐢卞櫒锛?
         * {@code getSlots()}=涓嬫父鏈哄櫒鏁帮紝257 鍙版椂=257 妲斤級锛岃€屾椂闂撮绠楃殑 break 鍦ㄦЫ寰幆鍐呫€?
         * 鑻ユ瘡娆?pass 閮戒粠 slot 0 寮€濮嬶紝4ms 鍙澶勭悊鍓嶅嚑涓Ы锛?
         * <b>鍚庨潰鐨勬Ы姘歌繙杞笉鍒?鈫?閭ｄ簺鏈哄櫒鐨勪骇鐗╂案涔呭爢绉?/b>銆?
         * <p>
         * 姝ゆ父鏍囪褰曟柇鐐癸紝璁╀笅涓€ pass 浠庢柇鐐圭户缁紝鐜舰瑕嗙洊鎵€鏈夋Ы銆?
         * 涓庢簮绾?{@link #rrResume} 鍚屾瀯銆?
         */
        int nextSlot;
        /**
         * P0-3锛氱洰鏍囧閲忔帰娴嬬紦瀛橈紙璺?pass 淇濈暀锛夆€斺€旀寜鐗╁搧 key 缂撳瓨鍚勭洰鏍?handler 鐨勫彲鏀堕噺銆?
         * <p>
         * 鑳屾櫙锛?026-11-14 鍒嗘璁℃椂褰掑洜锛夛細渚涘簲 pass 鐨?probe 娈?鈮?.3ms = 256 鍙懊?7 妲界殑
         * 6912 娆¤法 mod SIMULATE 璋冪敤銆傛鍓?caps 缂撳瓨鍦?Pass 瀹炰緥涓婏紙姣?pass 鏂板缓 鈫?姣?pass
         * 鍏ㄩ噺閲嶆帰锛夈€傝縼绉诲埌缃戠粶绾у悗璺?pass 澶嶇敤锛宲robe 娈典粎 TTL 鍒版湡鏃跺彂鐢熶竴娆°€?
         * <p>
         * 澶辨晥绛栫暐锛氣憼EXECUTE 瀹為檯鎻掑叆鍚庢寜 inserted 澧為噺鎵ｅ噺锛堝崰鐢ㄥ閲忓悓姝ュ弽鏄狅級锛?
         * 鈶TL 40t 鍏ㄩ噺澶辨晥涓€娆★紙鏈哄櫒鑷韩 tick 娑堣€?GL 鏃犳硶鎰熺煡锛屾紓绉诲彧浼氬亸灏?鈫?灏戞娊锛屼笉瓒呭彂锛夛紱
         * 鈶@code ICapabilityInvalidationListener}锛圕apabilityCache 灞傦級瑕嗙洊鏂瑰潡鑳藉姏鍙樺寲銆?
         */
        final Map<ItemKey, long[]> itemCapMap = new HashMap<>();
        /** P0-4锛歝aps[ci] 鐨勬帰娴嬪啓鍏ユ椂闂达紙涓?itemCapMap 骞宠鍚?key锛夆€斺€旈潪楗卞拰灏忓€肩殑鐭?TTL 澶辨晥鍒ゅ畾鐢ㄣ€?*/
        final Map<ItemKey, long[]> itemCapProbeTick = new HashMap<>();
        // P1-1锛氬摠鍏靛繀椤绘槸 0 鑰岄潪 Long.MIN_VALUE鈥斺€斿垽瀹氬紡涓?capNow - stamp >= TTL锛?
        // Long.MIN_VALUE 浼氳 capNow - stamp 婧㈠嚭鎴愯礋鏁?鈫?40t 鍛ㄦ湡鏍℃姘镐笉瑙﹀彂銆?
        // gameTime 浠?0 鍗曡皟閫掑锛屽彇 0 鍒欓涓?pass 蹇呯劧瑙﹀彂娓呯┖锛屼笖鏃犳孩鍑洪闄┿€?
        long itemCapStamp = 0L;
        final Map<FluidKey, long[]> fluidCapMap = new HashMap<>();
        long fluidCapStamp = 0L;
        final Map<ChemicalKey, long[]> chemCapMap = new HashMap<>();
        long chemCapStamp = 0L;

        // 鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺?
        // 绌鸿浆浼戠湢锛?026-11-15锛夛細鎸夈€恜ass銆戣鏁扮殑绾挎€ч€€閬裤€?
        //
        // 涓轰粈涔堢敤 pass 鑰岄潪 tick锛歱ass 闂撮殧 4~40t 涓嶅潎锛坕dleWait 閫掑锛夛紝
        // 鍚屾牱銆?0t銆嶅湪涓嶅悓鐘舵€佷笅瀹為檯浼戠湢鐨?pass 鏁板樊 5 鍊?鈫?tick 璁℃椂涓嶅彲鎺с€?
        // pass 鏄灞傝嚜宸辩殑鎵ц鑺傛媿锛岀敤瀹冭鏃舵墠绮剧‘銆?
        //
        // 瑙勫垯锛氳繛缁?3 娆″け璐?鈫?杩涙。 1锛堜紤鐪?1 pass锛夛紱浼戠湢鍚庝粛澶辫触 鈫?妗?1锛?
        //      灏侀《 10 妗ｏ紙10 pass锛夛紱浠绘剰涓€娆℃垚鍔?鈫?瀹屽叏閲嶇疆銆?
        //
        // 涓轰粈涔堜笉鍔犳椂闂翠笂闄愶細闇€鍚屾椂杈炬垚銆宲ass 闂撮殧 40t銆嶅拰銆岄€€閬?10 妗ｃ€嶏紝
        // 涓よ€呭悓鏃舵垚绔嬫剰鍛崇潃鏁翠釜缃戠粶闀挎椂闂存棤杩愯緭闇€姹?鈥斺€?姝ゆ椂寤惰繜鏃犲銆?
        // 鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺愨晲鈺?
        /** 杩炵画澶辫触娆℃暟锛堟寜 conn ci锛夈€?*/
        final int[] idleFailCount;
        /** 褰撳墠閫€閬挎。锛?=姝ｅ父锛屾渶澶?IDLE_MAX_BACKOFF锛夈€?*/
        final int[] idleLevel;
        /** 浼戠湢鍒扮鍑犱釜 pass銆?*/
        final long[] idleRetryPass;
        /** 鍏ㄥ眬 pass 璁℃暟锛堟瘡 pass 璧风偣 ++锛夈€?*/
        long passCounter;

        CachedNetwork(NetworkGraph graph) {
            this.graph = graph;
            this.memberKeys = graph.memberKeys;
            int n = graph.conns.size();
            this.idleFailCount = new int[n];
            this.idleLevel = new int[n];
            this.idleRetryPass = new long[n];
        }
    }

    /** 棣栨杩涘叆浼戠湢鐨勮繛缁け璐ラ槇鍊笺€?*/
    private static final int IDLE_THRESHOLD = 3;
    /** 鏈€澶ч€€閬挎。锛? 鏈€澶氫紤鐪犵殑 pass 鏁帮級銆?*/
    private static final int IDLE_MAX_BACKOFF = 10;

    /** 璇ヨ繛鎺ュ綋鍓嶆槸鍚﹀浜庝紤鐪犱腑锛堝簲璺宠繃锛夈€?*/
    private static boolean isIdleSleeping(CachedNetwork net, int ci) {
        return ci >= 0 && ci < net.idleLevel.length && net.passCounter < net.idleRetryPass[ci];
    }

    /** 鏇存柊鏌愯繛鎺ョ殑绌鸿浆浼戠湢鐘舵€併€?*/
    private static void updateIdle(CachedNetwork net, int ci, boolean success) {
        if (ci < 0 || ci >= net.idleLevel.length) {
            return;
        }
        if (success) {
            net.idleFailCount[ci] = 0;                 // 鎴愬姛 鈫?瀹屽叏閲嶇疆
            net.idleLevel[ci] = 0;
            net.idleRetryPass[ci] = 0L;
            return;
        }
        net.idleFailCount[ci]++;
        boolean trigger = (net.idleLevel[ci] == 0)
                ? (net.idleFailCount[ci] >= IDLE_THRESHOLD)   // 棣栨锛氳繛缁?3 娆?
                : true;                                       // 宸插湪閫€閬匡細澶辫触鍗冲崌妗?
        if (trigger) {
            net.idleLevel[ci] = Math.min(net.idleLevel[ci] + 1, IDLE_MAX_BACKOFF);
            net.idleRetryPass[ci] = net.passCounter + net.idleLevel[ci];
            net.idleFailCount[ci] = 0;
        }
    }

    private record NetworkGraph(List<BlockPos> nodes, List<Connection> conns, SourcePlan[] sources, long[] memberKeys) {
    }

    record Connection(int nodeIdx, Direction side, BlockPos containerPos, boolean extract) {
    }

    record SourcePlan(int nodeIdx, Connection conn, int[] rr, int[] nearest, int[] farthest) {
        int[] destsFor(int mode) {
            return switch (mode) {
                case TRANSFER_NEAREST -> nearest;
                case TRANSFER_FARTHEST -> farthest;
                default -> rr;
            };
        }
    }

    // ---- 姣忚疆浼犺緭 Pass ----

    static final class Pass {
        final Level level;
        final NetworkGraph graph;
        final long[] accept;
        final int[] active;
        /** 姝ラ 4.3锛圶18锛夛細鍑€绉诲姩鏍囧織鈥斺€斾粎"鎻掑叆鎴愬姛"鎵嶇疆浣嶏紙extract 澶辫触鍥炴簮涓嶇畻锛夈€?*/
        boolean netMoved;
        /**
         * 鏃堕棿棰勭畻鏀归€狅細鏈?pass 鐨勬埅姝㈡椂鍒伙紙{@link System#nanoTime()} 鍩哄噯锛夈€?
         * <p>
         * 鏇夸唬鍘?{@code itemBudget}锛堟暟閲忛绠楋級銆傚悇 transferXxx 鐨勬Ы/tank 寰幆寮€澶存鏌?
         * {@code System.nanoTime() > deadline} 鍗宠烦鍑猴紝鍓╀綑閮ㄥ垎椤哄欢涓嬩竴 pass銆?
         * 涓嶅啀闇€瑕併€屾祦浣?mB/1000銆佸寲瀛︽寜娑堣€楅噺鎶樼畻銆嶈繖绫诲崟浣嶆崲绠椼€?
         */
        final long deadline;
        /** 鏈?pass 璧峰鏃跺埢锛堢敤浜庣粺璁¤€楁椂 elapsed锛夈€?*/
        final long startedAt;
        // t3 瀹堟亽淇锛歱ass 绾у璐﹁鏁帮紙extracted = inserted + returned + parked + 璐︾洰鍑€鍙樺寲锛夛紝
        // transferXxx 缁撴潫鏃舵墦涓€鏉?debug锛屼緵瀹炴祴瀹氫綅"鐗╁搧鍘诲摢浜?銆?
        long statItemExtracted;
        long statItemInserted;
        long statItemReturned;
        long statItemParked;
        // 鍒嗘璁℃椂锛圥0 褰掑洜锛夛細probe=SIMULATE 鎺㈡祴 / extract=EXECUTE 鎶芥簮 / insert=EXECUTE 濉炵洰鏍囥€?
        // pass 姹囨€绘棩蹇楁寜 debug 绾ц緭鍑轰笁娈靛崰姣旓紝瀹氫綅銆屾娊婧?vs 濉炵洰鏍囥€嶅摢娈靛崰澶уご銆?
        long probeNanos;
        long extractNanos;
        long insertNanos;
        // P0-3 琛ュ叏锛歴rcScan=婧愭Ы寰幆鐨?getStackInSlot+filter 鎵弿锛堣繃杞?ME 鎺ュ彛绗笁鏂规垚鏈級锛?
        // parked=鎸傝处琛ユ姇鑰楁椂銆傝ˉ鍏ㄥ悗 pass 鍏ㄩ儴鑰楁椂閮芥湁褰掑睘銆?
        long srcScanNanos;
        long parkedNanos;
        long statFluidDrained;
        long statFluidInserted;
        long statFluidReturned;
        long statFluidParked;
        long statChemExtracted;
        long statChemInserted;
        long statChemReturned;
        long statChemParked;
        private Object[] itemHandlers;
        private Object[] fluidHandlers;
        private Object[] chemHandlers;
        private final CachedNetwork net;
        private final Map<ItemKey, long[]> itemCapMap;
        private final Map<ItemKey, long[]> itemCapProbeTick;
        private final Map<FluidKey, long[]> fluidCapMap;
        private final Map<ChemicalKey, long[]> chemCapMap;
        private static final Object NO_HANDLER = new Object();

        Pass(Level level, CachedNetwork net) {
            this.level = level;
            this.net = net;
            this.graph = net.graph;
            // P0-3锛歝aps 缂撳瓨杩佺Щ鍒扮綉缁滅骇锛坣et 鎸佹湁锛岃法 pass 澶嶇敤锛夆€斺€?
            // Pass 淇濈暀寮曠敤鍒悕锛屽啓鍏ヤ笌 TTL 澶辨晥閮界洿鎺ヤ綔鐢ㄤ簬 net 鐨?map銆?
            this.itemCapMap = net.itemCapMap;
            this.itemCapProbeTick = net.itemCapProbeTick;
            this.fluidCapMap = net.fluidCapMap;
            this.chemCapMap = net.chemCapMap;
            int n = graph.conns.size();
            this.accept = new long[n];
            this.active = new int[n];
            // 鏃堕棿棰勭畻鏀归€狅細pass 绾?deadline锛堝悇 transferXxx 鐨勫惊鐜紑澶存鏌ワ級銆?
            this.startedAt = System.nanoTime();
            this.deadline = this.startedAt + PASS_TIME_BUDGET_NS;
        }

        /**
         * 鐩爣 handler 妲芥暟缂撳瓨锛堟寜 connection index锛夈€?
         * <p>
         * 鎬ц兘鍔ㄦ満锛?026-11-13 瀹炴祴锛夛細鍗曟簮鑰楁椂 4~6ms锛屽叾涓ぇ澶存槸
         * {@code insertInto} 姣忔璋冪敤閮芥墽琛?{@code handler.getSlots()}鈥斺€?
         * Mek 鐨?{@code IMekanismInventory.getSlots()} <b>姣忔璋冪敤閮?new ArrayList + addAll</b>銆?
         * 鍗曟簮 27 妲?脳 69 鐩爣 脳 2 娆★紙鎺㈡祴+鎵ц锛? 3726 娆￠噸寤恒€?
         * <p>
         * 缂撳瓨鍚庢瘡 pass 姣忕洰鏍囧彧鍙栦竴娆★紙69 娆★級锛岄檷绾?98%銆?
         * <p>
         * 瀹夊叏鎬э細pass 鐢熷懡鍛ㄦ湡浠呮暟姣锛孧ek 鏈哄櫒妲芥暟鍦ㄦ鏈熼棿涓嶅彉
         *锛堝鏂瑰潡鎴愬舰/纰庤涓嶄細鍦ㄦ绉掑唴鍙嶅锛夛紱涓?{@code caps[ci]=0} 澶辨晥鏈哄埗
         * 宸蹭繚璇併€屾彃鍏ュ悗閲嶆帰銆嶏紝妲芥暟鍙樺寲鏈€鍧忔儏鍐垫槸鏈鎻掑叆灏戝锛屼笅涓€ pass 鑷劧淇銆?
         */
        private int[] handlerSlots;
        private boolean[] handlerSlotsKnown;

        /** 鍙栫洰鏍?handler 鐨勬Ы鏁帮紙pass 鍐呯紦瀛橈紝棣栨璋冪敤鏃惰鍙栵級銆?*/
        int cachedSlots(int ci, IItemHandler h) {
            if (handlerSlots == null) {
                int n = graph.conns.size();
                handlerSlots = new int[n];
                handlerSlotsKnown = new boolean[n];
            }
            if (!handlerSlotsKnown[ci]) {
                handlerSlots[ci] = h.getSlots();
                handlerSlotsKnown[ci] = true;
            }
            return handlerSlots[ci];
        }

        /** 妲芥暟缂撳瓨澶辨晥锛堢洰鏍?handler 鎹簡瀹炰緥鏃惰皟鐢紝濡傝兘鍔涘け鏁堝悗閲嶈В鏋愶級銆?*/
        void invalidateSlots(int ci) {
            if (handlerSlotsKnown != null) {
                handlerSlotsKnown[ci] = false;
            }
        }

        /**
         * 妲界骇缁窇娓告爣锛氫笅涓€ pass 搴斾粠銆屾簮瀹瑰櫒鐨勭鍑犱釜妲姐€嶅紑濮嬮亶鍘嗐€?
         * <p>
         * 妲戒綅楗ラタ淇锛?026-11-13锛夛細鎶藉彇渚?src 鍙兘鏄仛鍚?handler锛堣矾鐢卞櫒锛?
         * {@code getSlots()}=涓嬫父鏈哄櫒鏁帮級锛屾椂闂撮绠楃殑 break 鍦ㄦЫ寰幆鍐呫€?
         * 鑻ユ瘡娆?pass 閮戒粠 slot 0 寮€濮嬶紝4ms 鍙澶勭悊鍓嶅嚑涓Ы锛屽悗闈㈢殑妲芥案杩滆疆涓嶅埌
         * 鈫?閭ｄ簺鏈哄櫒鐨勪骇鐗╂案涔呭爢绉€傛娓告爣璁╀笅涓€ pass 浠庢柇鐐圭户缁紝鐜舰瑕嗙洊鍏ㄩ儴妲姐€?
         */
        int slotCursor;

        /** 鏈?pass 宸茶€楁椂锛堟绉掞紝淇濈暀 1 浣嶅皬鏁帮級锛屼緵鏃ュ織瑙傚療鏄惁瑙﹂《銆?*/
        double elapsedMs() {
            return (System.nanoTime() - startedAt) / 1_000_000.0;
        }

        /** 鏃堕棿棰勭畻鏄惁宸茶€楀敖锛堝悇 transferXxx 鐨勬Ы/tank 寰幆寮€澶磋皟鐢級銆?*/
        boolean timedOut() {
            return System.nanoTime() > deadline;
        }

        IItemHandler itemHandler(int ci) {
            if (itemHandlers == null) {
                itemHandlers = new Object[graph.conns.size()];
            }
            Object h = itemHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                IItemHandler real = CapabilityCache.item(level, c.containerPos(), c.side().getOpposite());
                h = real == null ? NO_HANDLER : real;
                itemHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IItemHandler) h;
        }

        IFluidHandler fluidHandler(int ci) {
            if (fluidHandlers == null) {
                fluidHandlers = new Object[graph.conns.size()];
            }
            Object h = fluidHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                IFluidHandler real = CapabilityCache.fluid(level, c.containerPos(), c.side().getOpposite());
                h = real == null ? NO_HANDLER : real;
                fluidHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IFluidHandler) h;
        }

        long[] itemCaps(ItemKey key) {
            return itemCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        /** P0-4锛歝aps 鐨勬帰娴嬪啓鍏ユ椂闂存埑锛堜笌 itemCaps 鍚?key 鍚屽昂瀵革紝鎺㈡祴鍐欏叆鏃跺悓姝ユ洿鏂帮級銆?*/
        long[] itemCapTicks(ItemKey key) {
            return itemCapProbeTick.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        long[] fluidCaps(FluidKey key) {
            return fluidCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        IChemicalHandler chemHandler(int ci) {
            if (chemHandlers == null) {
                chemHandlers = new Object[graph.conns.size()];
            }
            Object h = chemHandlers[ci];
            if (h == null) {
                Connection c = graph.conns.get(ci);
                Object real = CapabilityCache.chemical(level, c.containerPos(), c.side().getOpposite());
                IChemicalHandler typed = real instanceof IChemicalHandler ? (IChemicalHandler) real : null;
                h = typed == null ? NO_HANDLER : typed;
                chemHandlers[ci] = h;
            }
            return h == NO_HANDLER ? null : (IChemicalHandler) h;
        }

        long[] chemCaps(ChemicalKey key) {
            return chemCapMap.computeIfAbsent(key, k -> new long[graph.conns.size()]);
        }

        void clearAccept(int n) {
            Arrays.fill(accept, 0, n, 0L);
        }

        boolean transferSource(PipeTileEntity srcTe, SourcePlan plan) {
            // 鏃堕棿棰勭畻鏀归€狅細棰勭畻鑰楀敖鍒欐湰婧愰『寤讹紙杩斿洖 false锛屼笉鍔?idleWait 鍒ゅ畾锛夈€?
            if (timedOut()) {
                return false;
            }
            int mask = srcTe.mediaMask();
            int mode = srcTe.getTransferMode();
            int[] dests = plan.destsFor(mode);
            boolean moved = false;
            if ((mask & PipeTileEntity.MEDIA_ITEM) != 0) {
                IItemHandler src = CapabilityCache.item(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (src != null) {
                    moved |= transferItems(src, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_ITEM), mode, dests, srcTe);
                }
            }
            if ((mask & PipeTileEntity.MEDIA_FLUID) != 0) {
                IFluidHandler src = CapabilityCache.fluid(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (src != null) {
                    moved |= transferFluids(src, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_FLUID), mode, dests, srcTe);
                }
            }
            if ((mask & PipeTileEntity.MEDIA_CHEMICAL) != 0) {
                Object srcObj = CapabilityCache.chemical(level, plan.conn().containerPos(), plan.conn().side().getOpposite());
                if (srcObj instanceof IChemicalHandler src) {
                    moved |= transferChemical(src, plan.conn().containerPos(), srcTe.filterFor(PipeTileEntity.MEDIA_CHEMICAL), mode, dests, srcTe);
                }
            }
            return moved;
        }

        boolean transferItems(IItemHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            // 杩愯鏃ュ織鐔旀柇锛氭寕璐﹁秴闃堝€肩殑婧愭殏鍋滄娊鍙栵紝绛夎ˉ鎶曟秷鍖栵紙鍚屽寲瀛︼級銆?
            if (parkedItemTotal(level.dimension(), srcContainerPos) > PARKED_CIRCUIT_BREAKER) {
                parkedItemRetry(level, level.dimension(), srcContainerPos, -1);
                return false;
            }
            // 鎸夐渶鎷夊彇鏃跺簭锛歱ass 寮€澶村厛琛ユ姇鍘嗗彶鎸傝处鈥斺€斾娇 SIMULATE 鎺㈡祴鍙嶆槧娓呰处鍚庣殑鐪熷疄瀹归噺銆?
            // caps 鎺㈡祴缂撳瓨宸茶縼绉诲埌缃戠粶绾э紙net.itemCapMap锛岃法 pass 澶嶇敤锛夛紝
            // TTL 澶辨晥缁熶竴鍦?runNetworkPass 澶勭悊鈥斺€旀湰澶勪笉鍐嶆瘡婧愭竻绌猴紝娑堥櫎銆屾瘡 pass 鍏ㄩ噺閲嶆帰 256 鍙般€嶃€?
            // P0-3 琛ュ叏锛氳ˉ鎶曡€楁椂璁″叆 parked 娈碉紙鏃犲綊灞炵己鍙ｅ€欓€変箣涓€锛夈€?
            long parkedT0 = System.nanoTime();
            parkedItemRetry(level, level.dimension(), srcContainerPos, -1);
            parkedNanos += System.nanoTime() - parkedT0;
            int n = 0;
            for (int di : dests) {
                if (itemHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            ResourceKey<Level> dim = level.dimension();
            // 鎬ц兘锛氭簮瀹瑰櫒妲芥暟鍙栦竴娆★紙Mek 鐨?getSlots() 姣忔璋冪敤閮?new ArrayList锛夈€?
            // 婧愪晶鍙涓嶅啓锛堟娊鍙栧湪妲藉惊鐜唴鎸夐渶鎵ц锛夛紝妲芥暟鍦?pass 鍐呯ǔ瀹氥€?
            int srcSlots = src.getSlots();
            // 妲戒綅楗ラタ淇锛氱幆褰㈤亶鍘?+ 鏂偣缁窇銆?
            // 鑻?srcSlots 鍙樺寲锛堝璺敱鍣ㄤ笅娓告満鍣ㄥ鍑忥級锛屽娓告爣鍙栨ā淇濊瘉鍚堟硶銆?
            int startSlot = srcSlots > 0 ? Math.floorMod(slotCursor, srcSlots) : 0;
            for (int i = 0; i < srcSlots; i++) {
                int slot = (startSlot + i) % srcSlots;
                if (timedOut()) {
                    // 鏃堕棿棰勭畻鑰楀敖锛氳褰曟柇鐐癸紝涓嬩竴 pass 浠庤繖閲岀户缁紙鑰屼笉鏄洖鍒?slot 0锛夈€?
                    slotCursor = slot;
                    break;
                }
                // P0-3 琛ュ叏锛氭簮妲芥壂鎻忚鏃垛€斺€攇etStackInSlot 璧扮涓夋柟 handler锛堣繃杞?ME 鎺ュ彛鐨?
                // PatternSlotHolder 姣忔 new ArrayList锛夈€俿canT0 蹇呴』鍦?getStackInSlot 涔嬪墠銆?
                long scanT0 = System.nanoTime();
                ItemStack stack = src.getStackInSlot(slot);
                boolean matched = !stack.isEmpty() && filter.matchesItem(stack);
                srcScanNanos += System.nanoTime() - scanT0;
                if (matched) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    ItemKey itemKey = new ItemKey(stack.getItem(), stack.getComponentsPatch());
                    long[] caps = itemCaps(itemKey);
                    long[] capTicks = itemCapTicks(itemKey);
                    long tickNow = level.getGameTime();
                    long probeNow = Math.min(stack.getCount(), probeCap);
                    long remaining = stack.getCount();
                    long totalAccepted = probeAndAccept(stack, caps, capTicks, tickNow, probeNow, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeItemTransfer(src, srcContainerPos, slot, dim, stack, caps, totalAccepted, n, offset);
                    }
                }
            }
            // 妲戒綅楗ラタ淇锛氳嫢鏈?pass 瀹屾暣璺戝畬锛堟湭瓒呮椂 break锛夛紝娓告爣鎺ㄨ繘涓€鏍尖€斺€?
            // 涓嬩竴 pass 浠庝笅涓€涓Ы寮€濮嬶紝閬垮厤姣忔閮戒粠鍚屼竴浣嶇疆璧锋壂锛堣疆杞叕骞虫€э級銆?
            if (!timedOut() && srcSlots > 0) {
                slotCursor = (startSlot + 1) % srcSlots;
            }
            if (statItemExtracted > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] item pass @{}: extracted={} inserted={} returned={} parked={} elapsed={}ms"
                                + " [probe={} extract={} insert={} srcScan={} park={} ms]",
                        srcContainerPos.toShortString(), statItemExtracted, statItemInserted,
                        statItemReturned, statItemParked, String.format("%.2f", elapsedMs()),
                        String.format("%.2f", probeNanos / 1e6), String.format("%.2f", extractNanos / 1e6),
                        String.format("%.2f", insertNanos / 1e6), String.format("%.2f", srcScanNanos / 1e6),
                        String.format("%.2f", parkedNanos / 1e6));
            }
            return moved;
        }

        /** 鎺㈡祴鍚勭洰鏍囩湡瀹炲彲鏀堕噺骞舵寜鍧囧垎+carry 濉厖 accept锛堣嚜 transferItems 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€傝繑鍥?totalAccepted銆?*/
        private long probeAndAccept(ItemStack stack, long[] caps, long[] capTicks, long tickNow, long probeNow, int n, int offset) {
                        long remaining = stack.getCount();
                        long totalAccepted = 0L;
                        clearAccept(n);

                        for (int k = 0; k < n && remaining > 0; k++) {
                            int ci = active[(k + offset) % n];
                            long cap = caps[ci];
                            // 绌鸿浆浼戠湢锛?026-11-15锛夛細璇ョ洰鏍囪繛缁娆℃惉涓嶈繘涓滆タ 鈫?鏆傛椂璺宠繃锛堢渷鎺㈡祴璋冪敤锛?
                            if (isIdleSleeping(net, ci)) {
                                continue;
                            }
                            // P0-4锛氶潪楗卞拰鐭?TTL鈥斺€攃aps 鍙劅鐭ュ鍏ュ崰鐢紙EXECUTE 閫掑噺锛夛紝涓嶆劅鐭ユ満鍣?
                            // 鍔犲伐娑堣€楄吘鍑虹殑绌轰綅锛岀紦瀛樺€煎崟璋冮€掑噺銆傜紦瀛樺€?< 鏈鎺㈤拡閲忥紙闈為ケ鍜屾垨宸?
                            // 閫掑噺锛夋垨 BLOCKED 鏃讹紝4t锛?00ms锛夊嵆澶辨晥閲嶆帰锛岀┖浣嶆仮澶嶅悗蹇€熸劅鐭ワ紱
                            // 楗卞拰鍊硷紙caps==鎺㈤拡锛岀┖浣嶅厖瓒筹級浠嶈蛋 itemCapMap 鐨?40t 闀跨紦瀛樸€?
                            if (cap != 0L && (cap < 0L || cap < probeNow)
                                    && tickNow - capTicks[ci] >= ITEM_CAP_SHORT_TTL_TICKS) {
                                caps[ci] = 0L;
                                cap = 0L;
                            }
                            if (cap == 0L) {
                                IItemHandler handler = itemHandler(ci);
                                if (handler == null) {
                                    continue;
                                }
                                // P2锛?026-11-15 鏋舵瀯淇锛夛細绉婚櫎鍙屽€艰嚜閫傚簲鈥斺€旇矾鐢卞櫒 SIMULATE
                                // 宸叉敼涓?O(1) 瀹归噺缂撳瓨锛屾帰閽堥噺澶у皬涓嶅啀褰卞搷鎴愭湰锛屾棤闇€鐚滄祴銆?
                                long probeT0 = System.nanoTime();
                                cap = probeItem(handler, stack, cachedSlots(ci, handler), probeNow);
                                probeNanos += System.nanoTime() - probeT0;
                                caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                                capTicks[ci] = tickNow;
                                if (cap <= 0L) {
                                    continue;
                                }
                            } else if (cap < 0L) {
                                continue;
                            }
                            long share = (remaining + (n - k) - 1L) / (n - k);
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }

                        // [涓存椂璇婃柇] 鎵撳嵃鎺㈡祴 cap 涓庡垎閰嶇粨鏋滐紙鏃堕棿棰勭畻鏀归€犲悗涓嶅啀鏈?budget 鎴柇锛夈€?
                        // 鎬婚椄锛歞ebug && pipeDiagLog 鍚屾椂寮€鍚墠杈撳嚭锛坉iagLogOn锛宎pplyEngineConfig 鍒锋柊锛夈€?
                        if (diagLogOn && ModLog.LOGGER.isDebugEnabled()) {
                            StringBuilder sb = new StringBuilder();
                            for (int k = 0; k < n; k++) {
                                if (k > 0) sb.append(',');
                                sb.append(caps[active[(k + offset) % n]]);
                            }
                            ModLog.LOGGER.debug("[GL diag] probe caps=[{}] accepted={} elapsed={}ms srcCount={}",
                                    sb, totalAccepted, String.format("%.2f", elapsedMs()), stack.getCount());
                        }
            return totalAccepted;
        }

        /** 鎶藉彇骞舵寜 accept 鍒嗗彂锛涗笉瓒冲洖婧愩€佸啀鎸傝处锛堣嚜 transferItems 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€傝繑鍥炴湰妲芥槸鍚﹀噣绉诲姩銆?*/
        private boolean executeItemTransfer(IItemHandler src, BlockPos srcContainerPos, int slot, ResourceKey<Level> dim, ItemStack stack, long[] caps, long totalAccepted, int n, int offset) {
                        long extractT0 = System.nanoTime();
                        ItemStack extracted = src.extractItem(slot, (int) Math.min(totalAccepted, Integer.MAX_VALUE), false);
                        extractNanos += System.nanoTime() - extractT0;
                        if (!extracted.isEmpty()) {
                            statItemExtracted += extracted.getCount();
                            // 鍘嗗彶鎸傝处琛ユ姇宸插墠绉昏嚦 pass 寮€澶达紙鎺㈡祴鍓嶆竻瀹归噺锛夛紝姝ゅ涓嶅啀琛ユ姇鈥斺€?
                            // 娑堥櫎銆屾帰娴嬪悗鎸ゅ崰 鈫?EXECUTE 宸噺 鈫?娈嬩綑鎸傝处銆嶇殑鏃跺簭寰幆銆?
                            ItemStack moving = extracted;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IItemHandler handler = itemHandler(ci);
                                    if (handler != null) {
                                        ItemStack part = moving.copy();
                                        part.setCount((int) Math.min(moving.getCount(), want));
                                        long insertT0 = System.nanoTime();
                                        ItemStack rest = insertInto(handler, part, false, cachedSlots(ci, handler));
                                        insertNanos += System.nanoTime() - insertT0;
                                        int inserted = part.getCount() - rest.getCount();
                                        if (inserted > 0) {
                                            moving.shrink(inserted);
                                            statItemInserted += inserted;
                                            netMoved = true; // 姝ラ 4.3锛氫粎鍑€鎻掑叆璁＄Щ鍔?
                                            // P0-3锛欵XECUTE 澧為噺淇锛堟浛浠?T-F2 鍏ㄥけ鏁堬級鈥斺€斿疄闄呮彃鍏ュ崰鐢ㄥ閲忥紝
                                            // caps 鍚屾鎵ｅ噺淇濇寔璺?pass 绮剧‘锛涙満鍣ㄨ嚜韬秷鑰楃殑婕傜Щ鐢?TTL 鏍℃
                                            //锛堟柟鍚戝畨鍏細婕傜Щ鍙細鍋忓皬 鈫?灏戞娊锛屼笉瓒呭彂锛夈€?
                                            // 鎺㈤拡鍙ｅ緞宸茬粺涓€锛坧robeCap銆佹帰閽堚墹婧愰噺锛夛紝閫掑噺涓嶅啀鏈?
                                            // 鍘嗗彶銆屽嚑浣曢€掑噺銆嶇殑鍙ｅ緞娣蜂贡銆?
                                            caps[ci] = Math.max(0L, caps[ci] - inserted);
                                        }
                                    if (inserted < want) {
                                            // 鐪熷疄閲嶆帰锛堟彃鍏ヤ笉瓒?= 鐩爣瀹归噺浼拌鍋忓ぇ锛夛細鐢ㄦ弧棰濇帰閽堥噺
                                            // 鎷垮埌鐪熷疄鍊笺€侾2锛氬弻鍊艰嚜閫傚簲宸茬Щ闄わ紙璺敱鍣?O(1) 缂撳瓨锛夈€?
                                            long reProbe = probeItem(handler, stack, cachedSlots(ci, handler), probeCap);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    // 绌鸿浆浼戠湢锛?026-11-15锛夛細鏈濉炲叆缁撴灉鍐冲畾璇ョ洰鏍囬€€閬跨姸鎬?
                                    updateIdle(net, ci, inserted > 0);
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                // t3 瀹堟亽淇锛堝師缂洪櫡 :598-599锛夛細鍥炴簮杩斿洖浣欓噺琚洿鎺ヤ涪寮冦€?
                                // 鐜板湪锛氬厛灏濊瘯琛ユ姇鏈珶鐩爣锛坅ccept 宸叉秷璐圭殑鐩爣涓嶅啀閲嶈瘯锛夛紝
                                // 鍐嶅洖婧愶紙娑堣垂杩斿洖鍊?shrink锛夛紱婧愪篃濉炰笉涓嬪垯鎸夋簮瀹瑰櫒鎸傝处锛?
                                // 涓嬩釜 pass 琛ユ姇锛岀粷涓嶉潤榛樻秷澶便€?
                                ItemStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IItemHandler handler = itemHandler(ci);
                                    if (handler != null) {
                                        long insertT0b = System.nanoTime();
                                        ItemStack rest = insertInto(handler, back, false, cachedSlots(ci, handler));
                                        insertNanos += System.nanoTime() - insertT0b;
                                        int inserted = back.getCount() - rest.getCount();
                                        if (inserted > 0) {
                                            back = rest;
                                            statItemInserted += inserted;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    ItemStack left = src.insertItem(slot, back, false);
                                    int returned = back.getCount() - left.getCount();
                                    if (returned > 0) {
                                        statItemReturned += returned;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] item return-to-source at {} slot {}: {}x {}",
                                                    srcContainerPos.toShortString(), slot, returned,
                                                    BuiltInRegistries.ITEM.getKey(back.getItem()));
                                        }
                                    }
                                    if (!left.isEmpty()) {
                                        // 鐪熸鐨勬渶鍚庝竴閬撻槻绾匡細浣欓噺鎸傝处锛屼笅涓?pass 浼樺厛琛ユ姇
                                        ItemStack merged = PENDING_ITEM_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingItemKey(dim, srcContainerPos.immutable(), slot, left.getItem()),
                                                        left.copy(), (a, b) -> {
                                                            a.grow(b.getCount());
                                                            return a;
                                                        });
                                        statItemParked += left.getCount();
                                        ModLog.LOGGER.warn("[GL] item conservation: return-to-source FULL at {} slot {} 鈥?parked {}x {} for retry ({} in ledger)",
                                                srcContainerPos.toShortString(), slot, left.getCount(),
                                                BuiltInRegistries.ITEM.getKey(left.getItem()), merged.getCount());
                                    }
                                }
                            }
            return true;
                        }
            return false;
        }

        boolean transferFluids(IFluidHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            // 杩愯鏃ュ織鐔旀柇锛氭寕璐﹁秴闃堝€肩殑婧愭殏鍋滄娊鍙栵紝绛夎ˉ鎶曟秷鍖栵紙鍚屽寲瀛︼級銆?
            if (parkedFluidTotal(level.dimension(), srcContainerPos) > PARKED_CIRCUIT_BREAKER) {
                parkedFluidRetry(level, level.dimension(), srcContainerPos);
                return false;
            }
            // 鎸夐渶鎷夊彇鏃跺簭锛堝悓鐗╁搧璺緞锛夛細pass 寮€澶村厛琛ユ姇鍘嗗彶鎸傝处鈥斺€斾娇 SIMULATE 鎺㈡祴鍙嶆槧娓呰处鍚庣殑鐪熷疄瀹归噺銆?
            // caps 鎺㈡祴缂撳瓨宸茶縼绉诲埌缃戠粶绾э紙net.fluidCapMap锛夛紝TTL 澶辨晥缁熶竴鍦?runNetworkPass 澶勭悊銆?
            parkedFluidRetry(level, level.dimension(), srcContainerPos);
            int n = 0;
            for (int di : dests) {
                if (fluidHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            ResourceKey<Level> dim = level.dimension();
            // 妲戒綅楗ラタ淇锛氭祦浣?tank 鍚屾牱鐜舰閬嶅巻 + 鏂偣缁窇锛堜笌鐗╁搧鍏辩敤 slotCursor锛夈€?
            int tankCount = src.getTanks();
            int startTank = tankCount > 0 ? Math.floorMod(slotCursor, tankCount) : 0;
            for (int ti = 0; ti < tankCount; ti++) {
                int tank = (startTank + ti) % tankCount;
                if (timedOut()) {
                    slotCursor = tank; // 璁板綍鏂偣
                    break;
                }
                FluidStack stack = src.getFluidInTank(tank);
                if (!stack.isEmpty() && filter.matchesFluid(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    long[] caps = fluidCaps(new FluidKey(stack.getFluid()));
                    long totalAccepted = probeAndAcceptFluid(stack, caps, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeFluidTransfer(src, srcContainerPos, dim, stack, caps, totalAccepted, n, offset);
                    }
                }
            }
            if (statFluidDrained > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] fluid pass @{}: drained={} inserted={} returned={} parked={} elapsed={}ms",
                        srcContainerPos.toShortString(), statFluidDrained, statFluidInserted,
                        statFluidReturned, statFluidParked, String.format("%.2f", elapsedMs()));
            }
            return moved;
        }

        /** 鎺㈡祴鍚勬祦浣撶洰鏍囧彲鏀堕噺骞舵寜鍧囧垎+carry 濉厖 accept锛堣嚜 transferFluids 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€?*/
        private long probeAndAcceptFluid(FluidStack stack, long[] caps, int n, int offset) {
                        long remaining = stack.getAmount();
                        long totalAccepted = 0L;
                        clearAccept(n);

                        for (int k = 0; k < n && remaining > 0; k++) {
                            int ci = active[(k + offset) % n];
                            long cap = caps[ci];
                            if (cap == 0L) {
                                IFluidHandler handler = fluidHandler(ci);
                                if (handler == null) {
                                    continue;
                                }
                                cap = probeFluid(handler, stack);
                                caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                                if (cap <= 0L) {
                                    continue;
                                }
                            } else if (cap < 0L) {
                                continue;
                            }
                            long share = (remaining + (n - k) - 1L) / (n - k);
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
            return totalAccepted;
        }

        /** drain 骞舵寜 accept 鍒嗗彂锛涗笉瓒冲洖婧愩€佸啀鎸傝处锛堣嚜 transferFluids 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€傝繑鍥炴槸鍚﹀噣绉诲姩銆?*/
        private boolean executeFluidTransfer(IFluidHandler src, BlockPos srcContainerPos, ResourceKey<Level> dim, FluidStack stack, long[] caps, long totalAccepted, int n, int offset) {
                        // P0-3锛氱敤銆屽甫浠嬭川绾︽潫銆嶇殑 drain(FluidStack, Action) 閲嶈浇鈥斺€旀棤鍙?drain(int)
                        // 鐢?handler 鑷璺ㄥ叏閮?tank 鍒嗛厤锛岄€?tank 寰幆閲屼細鎶藉嚭寮傜娴佷綋锛堜覆鍛?琚嫆/缁曡繃杩囨护鍣級銆?
                        FluidStack drained = src.drain(stack.copyWithAmount((int) Math.min(totalAccepted, Integer.MAX_VALUE)), IFluidHandler.FluidAction.EXECUTE);
                        if (!drained.isEmpty()) {
                            statFluidDrained += drained.getAmount();
                            // 鍘嗗彶鎸傝处琛ユ姇宸插墠绉昏嚦 pass 寮€澶达紙鎺㈡祴鍓嶆竻瀹归噺锛夛紝姝ゅ涓嶅啀琛ユ姇鈥斺€?
                            // 娑堥櫎銆屾帰娴嬪悗鎸ゅ崰 鈫?EXECUTE 宸噺 鈫?娈嬩綑鎸傝处銆嶇殑鏃跺簭寰幆銆?
                            FluidStack moving = drained;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IFluidHandler handler = fluidHandler(ci);
                                    if (handler != null) {
                                        FluidStack part = moving.copy();
                                        part.setAmount((int) Math.min(moving.getAmount(), want));
                                        int filled = handler.fill(part, IFluidHandler.FluidAction.EXECUTE);
                                        if (filled > 0) {
                                            moving.shrink(filled);
                                            statFluidInserted += filled;
                                            netMoved = true; // 姝ラ 4.3锛氫粎鍑€鎻掑叆璁＄Щ鍔?
                                            // P0-3锛欵XECUTE 澧為噺淇锛堟浛浠?T-F2 鍏ㄥけ鏁堬級鈥斺€攆ill 鍗犵敤瀹归噺鍚屾鎵ｅ噺锛?
                                            // 鏈哄櫒鑷韩娑堣€楃殑婕傜Щ鐢?TTL 鏍℃锛堟柟鍚戝畨鍏細鍋忓皬灏戞娊锛屼笉瓒呭彂锛夈€?
                                            caps[ci] = Math.max(0L, caps[ci] - filled);
                                        }
                                        if (filled < want) {
                                            long reProbe = probeFluid(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                // t3 瀹堟亽淇锛堝師缂洪櫡 :682-684锛夛細鍥炴簮 fill 杩斿洖鐨勫疄闄呭洖濉噺琚涪寮冦€?
                                // 鐜板湪锛氬厛琛ユ姇鏈珶鐩爣锛屽啀鍥炴簮锛堟秷璐硅繑鍥炲€?shrink锛夛紝
                                // 婧愪篃濉炰笉涓嬪垯鎸夋簮瀹瑰櫒鎸傝处锛屼笅涓?pass 琛ユ姇锛岀粷涓嶉潤榛樻秷澶便€?
                                FluidStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IFluidHandler handler = fluidHandler(ci);
                                    if (handler != null) {
                                        int filled = handler.fill(back, IFluidHandler.FluidAction.EXECUTE);
                                        if (filled > 0) {
                                            back.shrink(filled);
                                            statFluidInserted += filled;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    int refilled = src.fill(back, IFluidHandler.FluidAction.EXECUTE);
                                    if (refilled > 0) {
                                        statFluidReturned += refilled;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] fluid return-to-source at {}: {} mB {}",
                                                    srcContainerPos.toShortString(), refilled,
                                                    BuiltInRegistries.FLUID.getKey(back.getFluid()));
                                        }
                                        back.shrink(refilled);
                                    }
                                    if (!back.isEmpty()) {
                                        // 鐪熸鐨勬渶鍚庝竴閬撻槻绾匡細浣欓噺鎸傝处锛屼笅涓?pass 浼樺厛琛ユ姇
                                        FluidStack merged = PENDING_FLUID_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingFluidKey(dim, srcContainerPos.immutable(), back.getFluid()),
                                                        back.copy(), (a, b) -> {
                                                            a.grow(b.getAmount());
                                                            return a;
                                                        });
                                        statFluidParked += back.getAmount();
                                        ModLog.LOGGER.warn("[GL] fluid conservation: return-to-source FULL at {} 鈥?parked {} mB {} for retry ({} mB in ledger)",
                                                srcContainerPos.toShortString(), back.getAmount(),
                                                BuiltInRegistries.FLUID.getKey(back.getFluid()), merged.getAmount());
                                    }
                                }
                            }
            return true;
            }
            return false;
        }

        boolean transferChemical(IChemicalHandler src, BlockPos srcContainerPos, PipeFilter filter, int mode, int[] dests, PipeTileEntity srcTe) {
            // 杩愯鏃ュ織鍙戠幇锛?026-11-04锛夛細涓嬫父鏃犲鍙幓鏃讹紝姣?tick "鎶解啋閫€鈫掓寕璐?绌鸿浆锛?
            // 鎸傝处鍙拌处瓒婃粴瓒婂ぇ锛堝疄娴?33M+ 姘ф粸鐣欎笖鎸佺画澧為暱锛夈€傜啍鏂細璇ユ簮瀹瑰櫒鎸傝处
            // 瓒呰繃 1M 鏃惰烦杩囨湰杞娊鍙栤€斺€斿彴璐︽湁鏈轰細琚ˉ鎶曟秷鍖栵紝婧愬ご涓嶅啀鍒堕€犳柊鎸傝处銆?
            if (parkedChemicalTotal(level.dimension(), srcContainerPos) > PARKED_CIRCUIT_BREAKER) {
                parkedChemicalRetry(level, level.dimension(), srcContainerPos);
                return false;
            }
            // 鎸夐渶鎷夊彇鏃跺簭锛堝悓鐗╁搧璺緞锛夛細pass 寮€澶村厛琛ユ姇鍘嗗彶鎸傝处鈥斺€斾娇 SIMULATE 鎺㈡祴鍙嶆槧娓呰处鍚庣殑鐪熷疄瀹归噺銆?
            // caps 鎺㈡祴缂撳瓨宸茶縼绉诲埌缃戠粶绾э紙net.chemCapMap锛夛紝TTL 澶辨晥缁熶竴鍦?runNetworkPass 澶勭悊銆?
            parkedChemicalRetry(level, level.dimension(), srcContainerPos);
            int n = 0;
            for (int di : dests) {
                if (chemHandler(di) != null) {
                    active[n++] = di;
                }
            }
            if (n <= 0) {
                return false;
            }
            boolean moved = false;
            ResourceKey<Level> dim = level.dimension();
            // 妲戒綅楗ラタ淇锛氭皵浣?tank 鍚屾牱鐜舰閬嶅巻 + 鏂偣缁窇锛堜笌鐗╁搧鍏辩敤 slotCursor锛夈€?
            int chemTankCount = src.getChemicalTanks();
            int startChemTank = chemTankCount > 0 ? Math.floorMod(slotCursor, chemTankCount) : 0;
            for (int ti = 0; ti < chemTankCount; ti++) {
                int tank = (startChemTank + ti) % chemTankCount;
                if (timedOut()) {
                    slotCursor = tank; // 璁板綍鏂偣
                    break;
                }
                ChemicalStack stack = src.getChemicalInTank(tank);
                if (!stack.isEmpty() && filter.matchesChemical(stack)) {
                    int offset = mode == TRANSFER_ROUND_ROBIN ? rrOffset(n, srcTe) : 0;
                    long[] caps = chemCaps(new ChemicalKey(stack.getChemical()));
                    long totalAccepted = probeAndAcceptChemical(stack, caps, n, offset);
                    if (totalAccepted > 0L) {
                        moved |= executeChemicalTransfer(src, srcContainerPos, dim, stack, caps, totalAccepted, n, offset);
                    }
                }
            }
            if (statChemExtracted > 0 && ModLog.LOGGER.isDebugEnabled()) {
                ModLog.LOGGER.debug("[GL] chemical pass @{}: extracted={} inserted={} returned={} parked={} elapsed={}ms",
                        srcContainerPos.toShortString(), statChemExtracted, statChemInserted,
                        statChemReturned, statChemParked, String.format("%.2f", elapsedMs()));
            }
            return moved;
        }

        /** 鎺㈡祴鍚勫寲瀛︾洰鏍囧彲鏀堕噺骞舵寜鍧囧垎+carry 濉厖 accept锛堣嚜 transferChemical 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€?*/
        private long probeAndAcceptChemical(ChemicalStack stack, long[] caps, int n, int offset) {
                        long remaining = stack.getAmount();
                        long totalAccepted = 0L;
                        clearAccept(n);

                        for (int k = 0; k < n && remaining > 0L; k++) {
                            int ci = active[(k + offset) % n];
                            long cap = caps[ci];
                            if (cap == 0L) {
                                IChemicalHandler handler = chemHandler(ci);
                                if (handler == null) {
                                    continue;
                                }
                                cap = probeGas(handler, stack);
                                caps[ci] = cap > 0L ? cap : CAP_BLOCKED;
                                if (cap <= 0L) {
                                    continue;
                                }
                            } else if (cap < 0L) {
                                continue;
                            }
                            long share = (remaining + (long) (n - k) - 1L) / (n - k);
                            long offer = Math.min(share, Math.min(remaining, cap));
                            if (offer > 0L) {
                                accept[k] = offer;
                                remaining -= offer;
                                totalAccepted += offer;
                            }
                        }
            return totalAccepted;
        }

        /** extractChemical 骞舵寜 accept 鍒嗗彂锛涗笉瓒冲洖婧愩€佸啀鎸傝处锛堣嚜 transferChemical 鎷嗗嚭锛岄€昏緫鍘熸牱锛夈€傝繑鍥炴槸鍚﹀噣绉诲姩銆?*/
        private boolean executeChemicalTransfer(IChemicalHandler src, BlockPos srcContainerPos, ResourceKey<Level> dim, ChemicalStack stack, long[] caps, long totalAccepted, int n, int offset) {
                        ChemicalStack drained = src.extractChemical(stack.copyWithAmount(totalAccepted), Action.EXECUTE);
                        if (!drained.isEmpty()) {
                            statChemExtracted += drained.getAmount();
                            // 鍘嗗彶鎸傝处琛ユ姇宸插墠绉昏嚦 pass 寮€澶达紙鎺㈡祴鍓嶆竻瀹归噺锛夛紝姝ゅ涓嶅啀琛ユ姇鈥斺€?
                            // 娑堥櫎銆屾帰娴嬪悗鎸ゅ崰 鈫?EXECUTE 宸噺 鈫?娈嬩綑鎸傝处銆嶇殑鏃跺簭寰幆銆?
                            ChemicalStack moving = drained;
                            for (int k = 0; k < n && !moving.isEmpty(); k++) {
                                long want = accept[k];
                                if (want > 0L) {
                                    accept[k] = 0L;
                                    int ci = active[(k + offset) % n];
                                    IChemicalHandler handler = chemHandler(ci);
                                    if (handler != null) {
                                        ChemicalStack part = moving.copy();
                                        part.setAmount(Math.min(moving.getAmount(), want));
                                        ChemicalStack left = handler.insertChemical(part, Action.EXECUTE);
                                        long inserted = part.getAmount() - left.getAmount();
                                        if (inserted > 0L) {
                                            moving.shrink(inserted);
                                            statChemInserted += inserted;
                                            netMoved = true; // 姝ラ 4.3锛氫粎鍑€鎻掑叆璁＄Щ鍔?
                                            // P0-3锛欵XECUTE 澧為噺淇锛堟浛浠?T-F2 鍏ㄥけ鏁堬級鈥斺€旀彃鍏ュ崰鐢ㄥ閲忓悓姝ユ墸鍑忥紝
                                            // 鏈哄櫒鑷韩娑堣€楃殑婕傜Щ鐢?TTL 鏍℃锛堟柟鍚戝畨鍏細鍋忓皬灏戞娊锛屼笉瓒呭彂锛夈€?
                                            caps[ci] = Math.max(0L, caps[ci] - inserted);
                                        }
                                        if (inserted < want) {
                                            long reProbe = probeGas(handler, stack);
                                            caps[ci] = reProbe > 0 ? reProbe : CAP_BLOCKED;
                                        }
                                    }
                                }
                            }
                            if (!moving.isEmpty()) {
                                // t3 瀹堟亽淇锛堝師缂洪櫡 :767-769锛夛細鍥炴簮 insertChemical 杩斿洖鐨?
                                // 浣欓噺琚洿鎺ヤ涪寮冦€傜幇鍦細鍏堣ˉ鎶曟湭绔熺洰鏍囷紝鍐嶅洖婧愶紙娑堣垂杩斿洖鍊?shrink锛夛紝
                                // 婧愪篃濉炰笉涓嬪垯鎸夋簮瀹瑰櫒鎸傝处锛屼笅涓?pass 琛ユ姇锛岀粷涓嶉潤榛樻秷澶便€?
                                ChemicalStack back = moving;
                                for (int k = 0; k < n && !back.isEmpty(); k++) {
                                    int ci = active[(k + offset) % n];
                                    IChemicalHandler handler = chemHandler(ci);
                                    if (handler != null) {
                                        ChemicalStack left = handler.insertChemical(back, Action.EXECUTE);
                                        long inserted = back.getAmount() - left.getAmount();
                                        if (inserted > 0L) {
                                            back = left;
                                            statChemInserted += inserted;
                                            netMoved = true;
                                        }
                                    }
                                }
                                if (!back.isEmpty()) {
                                    ChemicalStack left = src.insertChemical(back, Action.EXECUTE);
                                    long returned = back.getAmount() - left.getAmount();
                                    if (returned > 0L) {
                                        statChemReturned += returned;
                                        if (ModLog.LOGGER.isDebugEnabled()) {
                                            ModLog.LOGGER.debug("[GL] chemical return-to-source at {}: {} of {}",
                                                    srcContainerPos.toShortString(), returned,
                                                    back.getChemical().getTranslationKey());
                                        }
                                        back = left;
                                    }
                                    if (!back.isEmpty()) {
                                        // 鐪熸鐨勬渶鍚庝竴閬撻槻绾匡細浣欓噺鎸傝处锛屼笅涓?pass 浼樺厛琛ユ姇
                                        ChemicalStack merged = PENDING_CHEMICAL_RETURNS
                                                .computeIfAbsent(dim, k -> new HashMap<>())
                                                .merge(new PendingChemicalKey(dim, srcContainerPos.immutable(), back.getChemical()),
                                                        back.copy(), (a, b) -> {
                                                            a.grow(b.getAmount());
                                                            return a;
                                                        });
                                        statChemParked += back.getAmount();
                                        ModLog.LOGGER.warn("[GL] chemical conservation: return-to-source FULL at {} 鈥?parked {} of {} for retry ({} in ledger)",
                                                srcContainerPos.toShortString(), back.getAmount(),
                                                back.getChemical().getTranslationKey(), merged.getAmount());
                                    }
                                }
                            }
            return true;
                        }
            return false;
        }

        static long probeGas(IChemicalHandler handler, ChemicalStack stack) {
            // T-F1锛氭帰娴嬭姹傞噺鎭掍负澶ф暟锛堜笉鍋?婧愰噺脳8 / 64000 涓嬮檺閽冲埗锛夆€斺€旈挸鍒跺€兼浘鎶?
            // 涓€瀵逛竴楂樺悶鍚愬満鏅殑 offer 閽夋锛沜ap 鐨勮涔夊氨鏄€岀洰鏍囨鍒荤殑鐪熷疄绌轰綑銆嶏紝
            // 鐢?SIMULATE 杩斿洖鍊煎喅瀹氾紝涓庤姹傞噺鏃犲叧锛堣姹傞噺鍙奖鍝嶆孩鍑烘埅鏂級銆?
            ChemicalStack full = stack.copy();
            full.setAmount(Long.MAX_VALUE / 4);
            ChemicalStack left = handler.insertChemical(full, Action.SIMULATE);
            return full.getAmount() - left.getAmount();
        }

        /**
         * 鎺㈡祴鐩爣鍙敹閲忥紙SIMULATE锛夈€?
         * <p>
         * 鎺㈤拡閲?= min(婧愭Ы瀛橀噺, 鏈疆鍓╀綑棰勭畻)锛氭帰閽堢殑鐩殑鍙槸銆屽垽鏂洰鏍囪兘鏀跺灏戙€嶏紝
         * 濉炶秴杩囥€屾湰杞渶澶氬彲鑳芥惉杩愰噺銆嶇殑鏁伴噺娌℃湁浠讳綍淇℃伅澧為噺銆?
         * <p>
         * 鏃у疄鐜扮敤 {@code max(婧愰噺脳8, 1024)} 鏀惧ぇ鎺㈤拡锛屽疄娴嬶紙56 鍙板伐鍘傦級鍑虹幇
         * {@code extracted=8192 inserted=192 returned=8000}鈥斺€?7% 鐨勬惉杩愪笌閬嶅巻鏄櫧鍋氾紝
         * 涓旀瘡娆?SIMULATE 閮借閬嶅巻鐩爣鍏ㄦЫ锛圡ek 鐨?getSlots() 姣忔閮介噸寤?ArrayList锛夈€?
         *
         * @param budgetLimit 鏈疆鍓╀綑鐗╁搧棰勭畻锛?lt;=0 鏃舵寜 1 澶勭悊锛岄伩鍏嶆帰閽堜负 0 琚鍒?BLOCKED锛?
         */
        /**
         * C 鏀归€狅細鎺㈡祴鐢ㄥ浐瀹氫笂闄愶紝涓?{@code pipePassBudget} 瀹屽叏瑙ｈ€︺€?
         * <p>
         * 鏃у疄鐜版帰閽?= {@code min(婧愰噺, budget)}鈥斺€攂udget 璋冨ぇ鎺㈤拡灏卞彉澶э紝budget 璋冨皬鎺㈤拡灏卞彉灏忥紝
         * 瀵艰嚧銆屾帰娴嬪噯纭€у彈閰嶇疆褰卞搷銆嶃€傝€?budget 鐨勮涔夊簲璇ュ彧鏄€屾瘡 pass 鏈€澶氭惉澶氬皯銆嶏紙闃插皷宄帮級锛?
         * 涓嶅簲鍙備笌瀹归噺鎺㈡祴銆?
         * <p>
         * 瀹炴祴渚濇嵁锛歿@code insertInto} 鐨勯亶鍘嗘鏁?= {@code handler.getSlots()}锛堟Ы鏁帮級锛?
         * 涓?{@code stack.getCount()} 鏃犲叧鈥斺€旀帰閽堝ぇ涓嶄細澧炲姞閬嶅巻娆℃暟锛屽彧澧炲姞鍗曟鏍堝唴璁＄畻
         * 锛圡ek 鐨?BasicInventorySlot.insertItem 鏄?min(count, needed)锛孫(1)锛夈€?
         * 鎵€浠ユ帰閽堟斁澶ф槸瀹夊叏鐨勶紝鐪熸鐨勬垚鏈潵鑷€屾帰娴嬪け鐪?鈫?鎶戒簡鍙堥€€銆嶇殑鐪熷疄鎼繍銆?
         * <p>
         * 2026-11-15锛氭敼涓哄彲閰嶇疆锛坽@code pipeProbeCap}锛屽瓧娈?{@link PipeTransferHandler#probeCap}锛夆€斺€?
         * 鎺㈤拡閲忓喅瀹氬崟 pass 鎼繍涓婇檺锛屾槸鍚炲悙鏃嬮挳鑰岄潪绾€ц兘鍙傛暟銆?
         */

        /**
         * 鎺㈡祴鐩爣鍙敹閲忥紙SIMULATE锛夈€?
         * <p>
         * 鎺㈤拡閲?= {@code min(婧愭Ы瀛橀噺, probeCap)}锛屼笌 budget 鏃犲叧銆?
         * 杩斿洖鍊间负鐩爣鐪熷疄鍙敹閲忥紝渚涗笂灞傛寜瀹归噺鍒嗛厤锛沚udget 鍙湪鎵ц灞傛埅鏂€?
         *
         * @param budgetLimit 淇濈暀鍙傛暟锛堣皟鐢ㄦ柟璇箟鍏煎锛夛紝涓嶅奖鍝嶆帰閽堥噺
         */
        /**
         * 鎺㈡祴鐩爣鍙敹閲忥紙SIMULATE锛夈€?
         * <p>
         * 鎺㈤拡閲?= {@code min(婧愭Ы瀛橀噺, probeCap)}锛屼笌 budget 鏃犲叧銆?
         *
         * @param slots 鐩爣 handler 鐨勬Ы鏁帮紙鐢?{@link Pass#cachedSlots} 缂撳瓨锛岄伩鍏嶉噸澶?getSlots锛?
         */
        static long probeItem(IItemHandler handler, ItemStack stack, int slots, long probeAmount) {
            long probe = Math.min(Math.min((long) stack.getCount(), probeCap), probeAmount);
            if (probe <= 0L) {
                return 0L;
            }
            ItemStack full = stack.copy();
            full.setCount((int) probe);
            ItemStack rest = insertInto(handler, full, true, slots);
            return probe - rest.getCount();
        }

        static long probeFluid(IFluidHandler handler, FluidStack stack) {
            // T-F1锛氬悓姘斾綋鈥斺€旀帰娴嬭姹傞噺鎭掍负澶ф暟锛圛nteger.MAX_VALUE锛夛紝绉婚櫎 婧愰噺脳8/16000 灏侀《锛?
            // 涓€瀵逛竴鐩磋繛鏈彲鏁存《鍚炲悙锛?6 妗堕挸鍒舵浘鎶?offer 閽夋鍦?16B/杞€?
            FluidStack copy = stack.copy();
            copy.setAmount(Integer.MAX_VALUE);
            return handler.fill(copy, IFluidHandler.FluidAction.SIMULATE);
        }

        /**
         * 閫愭Ы鎻掑叆锛堣仛鍚?handler 鍙皟涓€娆★級銆?
         *
         * @param slots 鐩爣妲芥暟锛堢敱 {@link Pass#cachedSlots} 缂撳瓨浼犲叆锛夈€?
         *              鎬ц兘鍔ㄦ満锛歁ek 鐨?{@code getSlots()} 姣忔璋冪敤閮?new ArrayList + addAll锛?
         *              鍗曟簮 27 妲?脳 69 鐩爣 脳 2 娆?= 3726 娆￠噸寤猴紱缂撳瓨鍚庢瘡 pass 姣忕洰鏍囧彧鍙栦竴娆°€?
         */
        static ItemStack insertInto(IItemHandler handler, ItemStack stack, boolean simulate, int slots) {
            ItemStack s = stack.copy();
            // 鑱氬悎 handler锛堝 RouterItemHandler锛夛細insertItem 蹇界暐 slot銆佹瘡娆￠兘瀵瑰叏閮ㄤ笅娓告満鍣?
            // 鍋氬畬鏁存帰娴?鍒嗛厤銆傝嫢鎸?IItemHandler 鎯緥閬嶅巻 slot锛屼細瀵瑰悓涓€鐩爣閲嶅鎵ц N 娆?
            // 锛圫IMULATE 涓嶆敼鐘舵€?鈫?姣忔閮芥帰鍒板悓鏍峰閲?鈫?绱"濉炴弧" 鈫?鎺㈡祴鍊煎け鐪熶负鎺㈤拡閲忥級銆?
            // 璇婃柇瀹炶瘉锛歩n=1024 totalCap=192 鏃讹紝6 娆¤皟鐢ㄥ悗 remaining=0锛宲robeItem 璇垽鑳芥敹 1024銆?
            if (handler instanceof com.tqls.starplan.generallogistics.api.AggregatedItemHandler) {
                return handler.insertItem(0, s, simulate);
            }
            for (int slot = 0; slot < slots && !s.isEmpty(); slot++) {
                s = handler.insertItem(slot, s, simulate);
            }
            return s;
        }

        static int rrOffset(int size, PipeTileEntity srcTe) {
            if (size <= 1) {
                return 0;
            }
            int rotation = srcTe.getAndIncrementRr() % size;
            return (size - rotation) % size;
        }

        // ---- t3 瀹堟亽淇锛氭寕璐︿綑閲忚ˉ鎶曪紙鎸夋簮瀹瑰櫒鍧愭爣娑堣垂 PENDING_*_RETURNS锛?---

        /**
         * 鎶藉彇鍓嶄紭鍏堟秷鍖栨湰婧愬鍣ㄧ殑鎸傝处鐗╁搧浣欓噺锛堟寜 slot 鍗囧簭閫愭潯鍥炵亴锛夛細
         * 涓?鍏堟娊鍚庡彂"璇箟瀵归綈锛屾寕璐︽竻绌哄悗鏈疆鐓у父鎼繍銆傛寕璐︽秷鑰椾笉缃?
         * {@code netMoved}锛堝璐︿负"褰掕繕"锛岄潪鍑€鎼繍锛夛紝涔熶笉鎵ｆ湰杞?itemBudget銆?
         */
        private void parkedItemRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos, int slot) {
            Map<PendingItemKey, ItemStack> ledger = PENDING_ITEM_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            List<PendingItemKey> keys = new ArrayList<>();
            for (PendingItemKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            keys.sort(Comparator.comparingInt(PendingItemKey::slot));
            IItemHandler dst = CapabilityCache.item(lvl, srcContainerPos, null);
            if (dst == null) {
                return;
            }
            for (PendingItemKey key : keys) {
                ItemStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    continue;
                }
                // 琛ユ姇棰戠巼浣庯紙浠呮寕璐﹀瓨鍦ㄦ椂锛夛紝妲芥暟鐩存帴鐜板彇鍗冲彲锛屼笉杩?pass 缂撳瓨銆?
                ItemStack left = insertInto(dst, parked, false, dst.getSlots());
                int settled = parked.getCount() - left.getCount();
                if (settled > 0) {
                    statItemParked -= settled;
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] item ledger retry at {} slot {}: settled {}x {}",
                                srcContainerPos.toShortString(), key.slot(), settled,
                                BuiltInRegistries.ITEM.getKey(parked.getItem()));
                    }
                }
                if (left.isEmpty()) {
                    ledger.remove(key, parked);
                } else if (settled > 0) {
                    ledger.put(key, left);
                }
            }
        }

        /** 娴佷綋鎸傝处浣欓噺琛ユ姇锛堝悓 {@link #parkedItemRetry} 璇箟锛屾寜婧愬鍣ㄦ暣鎵规秷鍖栵級銆?*/
        private void parkedFluidRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos) {
            Map<PendingFluidKey, FluidStack> ledger = PENDING_FLUID_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            // key 蹇収鍚庡啀娑堣垂锛岄伩鍏嶈凯浠?entrySet 鏈熼棿 remove锛圚ashMap 缁撴瀯鎬т慨鏀?CME锛夈€?
            List<PendingFluidKey> keys = new ArrayList<>();
            for (PendingFluidKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            IFluidHandler dst = CapabilityCache.fluid(lvl, srcContainerPos, null);
            if (dst == null) {
                return;
            }
            for (PendingFluidKey key : keys) {
                FluidStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    ledger.remove(key);
                    continue;
                }
                int filled = dst.fill(parked, IFluidHandler.FluidAction.EXECUTE);
                if (filled > 0) {
                    statFluidParked -= filled;
                    parked.shrink(filled);
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] fluid ledger retry at {}: settled {} mB {}",
                                srcContainerPos.toShortString(), filled,
                                BuiltInRegistries.FLUID.getKey(parked.getFluid()));
                    }
                }
                if (parked.isEmpty()) {
                    ledger.remove(key, parked);
                }
            }
        }

        /** 鍖栧鍝佹寕璐︿綑閲忚ˉ鎶曪紙鍚?{@link #parkedItemRetry} 璇箟锛屾寜婧愬鍣ㄦ暣鎵规秷鍖栵級銆?*/
        private void parkedChemicalRetry(Level lvl, ResourceKey<Level> dim, BlockPos srcContainerPos) {
            Map<PendingChemicalKey, ChemicalStack> ledger = PENDING_CHEMICAL_RETURNS.get(dim);
            if (ledger == null || ledger.isEmpty()) {
                return;
            }
            // key 蹇収鍚庡啀娑堣垂锛岄伩鍏嶈凯浠?entrySet 鏈熼棿 remove锛圚ashMap 缁撴瀯鎬т慨鏀?CME锛夈€?
            List<PendingChemicalKey> keys = new ArrayList<>();
            for (PendingChemicalKey key : ledger.keySet()) {
                if (key.pos().equals(srcContainerPos)) {
                    keys.add(key);
                }
            }
            if (keys.isEmpty()) {
                return;
            }
            Object dstObj = CapabilityCache.chemical(lvl, srcContainerPos, null);
            if (!(dstObj instanceof IChemicalHandler dst)) {
                return;
            }
            for (PendingChemicalKey key : keys) {
                ChemicalStack parked = ledger.get(key);
                if (parked == null || parked.isEmpty()) {
                    ledger.remove(key);
                    continue;
                }
                ChemicalStack left = dst.insertChemical(parked, Action.EXECUTE);
                long settled = parked.getAmount() - left.getAmount();
                if (settled > 0L) {
                    statChemParked -= settled;
                    if (ModLog.LOGGER.isDebugEnabled()) {
                        ModLog.LOGGER.debug("[GL] chemical ledger retry at {}: settled {} of {}",
                                srcContainerPos.toShortString(), settled,
                                parked.getChemical().getTranslationKey());
                    }
                }
                if (left.isEmpty()) {
                    ledger.remove(key, parked);
                } else if (settled > 0L) {
                    ledger.put(key, left);
                }
            }
        }
    }
}
