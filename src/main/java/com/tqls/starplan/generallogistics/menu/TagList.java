package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tag 过滤串的共享编辑状态（P-10 共享化）。
 * <p>
 * 原 {@code PipeMenu} / {@code UniversalPipeMenu} / {@code WirelessChannelMenu} 三份逐行等价的
 * add/remove/edit/load/save 逻辑、以及 {@code RouterMenu} 的 per-view 变体，收拢到这一处维护，
 * 消除「口径改动要同步四份、漏一处即分裂」的隐患（先例：P1-9 只同步了 probeItem 漏了 probeFluid）。
 * <p>
 * 校验规则：去首尾空白、拒绝空串与含空格、大小写不敏感去重、上限 {@link PipeFilter#MAX_TAGS}。
 */
public final class TagList {
    private final List<String> tags = new ArrayList<>();

    /** 只读视图（GUI 渲染 / JEI 同步用）。 */
    public List<String> get() {
        return Collections.unmodifiableList(tags);
    }

    public void clear() {
        tags.clear();
    }

    /** 从 filter 子表装载（"Tags" 字符串列表，上限 MAX_TAGS）。 */
    public void loadFrom(CompoundTag filterTag) {
        clear();
        ListTag list = filterTag.getList("Tags", Tag.TAG_STRING);
        for (int i = 0; i < list.size() && i < PipeFilter.MAX_TAGS; i++) {
            tags.add(list.getString(i));
        }
    }

    /** 写入 filter 子表（"Tags" 字符串列表，键完备性契约：全集回传，空也要写空列表）。 */
    public void saveTo(CompoundTag filterTag) {
        ListTag tagsTag = new ListTag();
        for (String t : tags) {
            tagsTag.add(StringTag.valueOf(t));
        }
        filterTag.put("Tags", tagsTag);
    }

    /** 添加 tag（去空白、拒绝空串与含空格、大小写不敏感去重、上限 MAX_TAGS），成功返回 true。 */
    public boolean add(String raw) {
        String tag = normalize(raw);
        if (tag.isEmpty() || tag.contains(" ") || tags.size() >= PipeFilter.MAX_TAGS) {
            return false;
        }
        for (String existing : tags) {
            if (existing.equalsIgnoreCase(tag)) {
                return false;
            }
        }
        tags.add(tag);
        return true;
    }

    public void remove(int index) {
        if (index >= 0 && index < tags.size()) {
            tags.remove(index);
        }
    }

    /** 编辑 tag（去空白、拒绝空串与含空格），成功返回 true。 */
    public boolean edit(int index, String raw) {
        String tag = normalize(raw);
        if (index < 0 || index >= tags.size() || tag.isEmpty() || tag.contains(" ")) {
            return false;
        }
        tags.set(index, tag);
        return true;
    }

    public int size() {
        return tags.size();
    }

    public String get(int index) {
        return tags.get(index);
    }

    private static String normalize(String raw) {
        return raw == null ? "" : raw.trim();
    }
}
