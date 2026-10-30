package com.tqls.starplan.generallogistics.logic;

import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * 管道 GUI 配置的统一 NBT schema（步骤 1.7a，X14）。
 *
 * <pre>
 * { GLConfigVersion: int (=1), TransferMode: int, Filters: { 0: …, 1: …, 2: … } }
 * </pre>
 *
 * <ul>
 *   <li>{@code Filters} 子表的每个下标即介质下标：{@code 0}=物品 / {@code 1}=流体 / {@code 2}=化学。
 *       S1-S3 单过滤器管道只有 {@code 0} 一项；S4 通用管道三项齐备。</li>
 *   <li>每个 {@code Filters[i]} 的内部键由 {@link PipeFilter#save}/{@link PipeFilter#load} 定义
 *       （FilterMode/Blacklist/IgnoreNbt/IgnoreDurability/Tags/Ghosts），本 schema 只统一外层容器。</li>
 *   <li>本 schema 同时用于：菜单打开时的 payload（{@code PipeTileEntity#getConfigNbt}）、
 *       C→S 包（{@code SyncFilterPacket}）、以及菜单/屏幕回传的整包。服务端 {@code applyConfig}
 *       只认本 schema，不认散落的顶层 {@code FilterMode/Blacklist/…} 键。</li>
 * </ul>
 *
 * <p>解析容忍度：{@code GLConfigVersion} 缺失（旧数据/空 tag）按 1 处理；{@code Filters} 缺失或
 * 下标缺失时对应过滤器保持现值不动（避免空包/半包把既存过滤清空）。</p>
 */
public final class PipeConfigSchema {
    private PipeConfigSchema() {
    }

    /** 当前 schema 版本。 */
    public static final int VERSION = 1;

    public static final String KEY_VERSION = "GLConfigVersion";
    public static final String KEY_TRANSFER_MODE = "TransferMode";
    public static final String KEY_FILTERS = "Filters";

    /** 介质下标（与 {@code UniversalPipeTileEntity.TYPE_*} 一致）。 */
    public static final int MEDIA_ITEM = 0;
    public static final int MEDIA_FLUID = 1;
    public static final int MEDIA_CHEMICAL = 2;

    /** 新建一个只含版本号的空包。 */
    public static CompoundTag newConfig(int transferMode) {
        CompoundTag cfg = new CompoundTag();
        cfg.putInt(KEY_VERSION, VERSION);
        cfg.putInt(KEY_TRANSFER_MODE, transferMode);
        return cfg;
    }

    /**
     * 传输模式钳位：引擎只认 0/1/2（{@code PipeTransferHandler.TRANSFER_ROUND_ROBIN/NEAREST/FARTHEST}），
     * 越界（伪造包/坏档）回退轮转。GUI 与服务端 applyConfig 共用本函数，保证双端值一致。
     */
    public static int clampTransferMode(int mode) {
        return (mode >= 0 && mode <= 2) ? mode : 0;
    }

    public static int version(CompoundTag cfg) {
        return cfg != null && cfg.contains(KEY_VERSION, Tag.TAG_ANY_NUMERIC) ? cfg.getInt(KEY_VERSION) : VERSION;
    }

    public static boolean hasFilters(CompoundTag cfg) {
        return cfg != null && cfg.contains(KEY_FILTERS, Tag.TAG_COMPOUND);
    }

    /** 取 {@code Filters.<media>}；不存在时返回 {@code null}（调用方据此跳过，保持现值）。 */
    public static CompoundTag filter(CompoundTag cfg, int media) {
        if (!hasFilters(cfg)) {
            return null;
        }
        CompoundTag filters = cfg.getCompound(KEY_FILTERS);
        String key = String.valueOf(media);
        return filters.contains(key, Tag.TAG_COMPOUND) ? filters.getCompound(key) : null;
    }

    /** 写入 {@code Filters.<media>}（就地修改 {@code filters} 子表，不存在则建）。 */
    public static void putFilter(CompoundTag cfg, int media, CompoundTag filterTag) {
        CompoundTag filters = cfg.contains(KEY_FILTERS, Tag.TAG_COMPOUND) ? cfg.getCompound(KEY_FILTERS) : new CompoundTag();
        filters.put(String.valueOf(media), filterTag);
        cfg.put(KEY_FILTERS, filters);
    }

    /**
     * 本包是否带可写内容（{@code Filters} 或 {@code TransferMode}）。全空的包不应触发 TE 重载，
     * 否则 {@link PipeFilter#load} 会把现值重置为默认。
     */
    public static boolean hasWritableContent(CompoundTag cfg) {
        return cfg != null && (hasFilters(cfg) || cfg.contains(KEY_TRANSFER_MODE));
    }

    /** 版本不符仅记录日志（当前只有 v1，无迁移逻辑）。 */
    public static void warnIfUnknownVersion(CompoundTag cfg) {
        if (cfg == null) {
            return;
        }
        int v = version(cfg);
        if (v != VERSION) {
            ModLog.LOGGER.warn("[GL] pipe config schema version {} (expected {}), reading as v{}", v, VERSION, VERSION);
        }
    }
}
