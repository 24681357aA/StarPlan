package com.tqls.starplan.generallogistics.menu;

/**
 * 标签编辑宿主（P-10 共享化）——GUI 侧（如 {@code GLTagEditor.handleTagEnter}）通过此接口
 * 回调 add/edit，四个过滤菜单（Pipe/Router/UniversalPipe/WirelessChannel）已天然满足签名，
 * 实现本接口零新增方法。
 */
public interface TagHost {
    /** 添加 tag（去空白、拒绝空串与含空格、去重、上限 MAX_TAGS），成功返回 true。 */
    boolean addTag(String raw);

    /** 编辑 tag（去空白、拒绝空串与含空格），成功返回 true。 */
    boolean editTag(int index, String raw);
}
