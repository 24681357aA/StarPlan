package com.tqls.starplan.generallogistics.client.gui;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * GL 标签编辑器共用基建（P-10 / RC-13）。为兼容不同 GUI 高度的屏，
 * 所有位置方法都提供"默认常量"版 + "显式坐标"重载：旧屏（Router/UniversalPipe/
 * WirelessChannel 仍是 256×360 深色面板）用显式坐标版（行为不变），默认常量已按
 * 一期 AE2 风格 PipeScreen 的新布局（176×196）更新。
 */
@OnlyIn(Dist.CLIENT)
public final class GLTagEditor {
    /**
     * 行条目几何（2026-11-28 按 pipe_tag.png 实测重设）。
     *
     * <p>背景实测：pipe_tag.png 左侧面板的列表深色区是 <b>y=18..68（高 51）</b>，
     * 且 <b>3 行 × 17 = 51 正好填满</b> —— 所以行间无间隙，行步进 = 行高 = 17。
     * 首行 y=18（贴图深色区上沿）。</p>
     *
     * <p>素材区（x=180 起）的两条行底 y=23..39 / 44..60 只是素材摆放位置（留了 4px 间隔
     * 便于辨识），<b>不代表实际行间距</b>。实际渲染时按 ROW_STEP=17 紧密排列。</p>
     */
    public static final int LIST_X = 7;
    /** 首行 y（贴图深色列表区上沿 18）。 */
    public static final int LIST_Y = 18;
    /** 行底宽度（贴图 152，覆盖面板可用区 4..156）。 */
    public static final int LIST_W = 152;
    /** 行高（贴图 17，含顶/底各 1px 描边）。 */
    public static final int ROW_H = 17;
    /** 行间距：0——3 行×17 正好填满深色区 18..68，无间隙。 */
    public static final int ROW_GAP = 0;
    /** 行步进（渲染下一行时的 y 增量）。 */
    public static final int ROW_STEP = ROW_H + ROW_GAP;   // 17
    /** 可见行数：深色区高 51 ÷ 行高 17 = 3 行。 */
    public static final int VISIBLE_ROWS = 3;

    /**
     * 行底贴图（pipe_tag.png，2026-11-28）。该图 480×208：左 176 是面板本体，
     * 右侧 x=180 起是标签列表素材区。源矩形实测：
     * <ul>
     *   <li>普通行底 (180, 23, 152, 17)</li>
     *   <li>选中/编辑行底 (180, 44, 152, 17)</li>
     *   <li>拖拽手柄 (180, 4, 7, 15) / hover (189, 4, 7, 15)</li>
     *   <li>删除按钮 (200, 4, 9, 15) / hover (211, 4, 9, 15)</li>
     * </ul>
     */
    public static final ResourceLocation TEX_TAG =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/pipe_tag.png");
    public static final int TEX_W = 480;
    public static final int TEX_H = 208;
    public static final int TEX_ROW_X = 180;
    public static final int TEX_ROW_Y = 23;
    public static final int TEX_ROW_SEL_Y = 44;
    public static final int TEX_HANDLE_X = 180;
    public static final int TEX_HANDLE_HOVER_X = 189;
    public static final int TEX_DELETE_X = 200;
    public static final int TEX_DELETE_HOVER_X = 211;
    public static final int TEX_ICON_Y = 4;
    public static final int TEX_HANDLE_W = 7;
    public static final int TEX_DELETE_W = 9;
    public static final int TEX_ICON_H = 15;
    /** 一期新布局：tag 输入框置于标签模式下隐藏的状态行区（y=57，IconStrip 上方）。 */
    public static final int INPUT_Y = 57;

    public static final int GHOST_X = 8;
    /** 一期新布局：过滤槽 8×2 @(8,16)（供显式重载传参）。 */
    public static final int GHOST_Y = 16;
    public static final int GHOST_SLOT_SIZE = 18;
    public static final int GHOST_COLS = 8;
    public static final int GHOST_ROWS = 2;
    /** 旧屏（256×360 深色面板）过滤槽 9×3——默认签名版沿用，保证 Router/
     *  UniversalPipe/WirelessChannel 三屏（二期重绘前）ghost 点击行为不变。 */
    private static final int LEGACY_GHOST_COLS = 9;
    private static final int LEGACY_GHOST_ROWS = 3;

    private GLTagEditor() {
    }

    // ---- tag 输入框 ----

    public static EditBox create(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier) {
        return create(font, leftPos, topPos, tagModeSupplier, INPUT_Y, 118);
    }

    public static EditBox create(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier, int inputY) {
        return create(font, leftPos, topPos, tagModeSupplier, inputY, 118);
    }

    /** 显式坐标+宽度版（一期 PipeScreen 底部行用全宽 160）。 */
    public static EditBox create(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier,
                                 int inputY, int inputWidth) {
        EditBox box = new EditBox(font, leftPos + LIST_X, topPos + inputY, inputWidth, 16,
                Component.translatable("gui.general_logistics.tag_input_hint"));
        box.setMaxLength(64);
        box.setHint(Component.translatable("gui.general_logistics.tag_input_hint"));
        boolean tagMode = tagModeSupplier.getAsBoolean();
        box.visible = tagMode;
        box.active = tagMode;
        return box;
    }

    /**
     * 透明背景版输入框：无黑底、无边框（setBordered(false)），只显示文字与光标，
     * 用于贴在贴图自绘的凹槽（如 gl_general_gui 的深色状态带）里。x 用相对 leftPos 的偏移显式给出。
     * 注意 bordered=false 时原版 EditBox 文字从 box.x 起画（不再 +4），故 relX 需自行留内缩。
     */
    public static EditBox createTransparent(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier,
                                            int relX, int inputY, int inputWidth) {
        EditBox box = new EditBox(font, leftPos + relX, topPos + inputY, inputWidth, 16,
                Component.translatable("gui.general_logistics.tag_input_hint"));
        box.setMaxLength(64);
        box.setHint(Component.translatable("gui.general_logistics.tag_input_hint"));
        box.setBordered(false);
        boolean tagMode = tagModeSupplier.getAsBoolean();
        box.visible = tagMode;
        box.active = tagMode;
        return box;
    }

    public static void syncVisible(EditBox box, boolean tagMode) {
        box.visible = tagMode;
        box.active = tagMode;
        if (!tagMode) {
            box.setFocused(false);
        }
    }

    public static boolean submitOnEnter(@Nullable EditBox box, int keyCode) {
        return box != null && box.isFocused() && (keyCode == 257 || keyCode == 335);
    }

    /**
     * Enter 提交 tag（P-10 共享化，原四 Screen keyPressed 内逐行重复的提交段）：
     * editingIndex≥0 走 editTag，否则 addTag；成功清空输入并退回 -1。
     *
     * @return 按键已消费返回新 editingIndex（失败也返回原值——原语义失败同样消费按键）；
     *         未处于 tag 模式或非 Enter 返回 {@code null}（调用方走 super.keyPressed）。
     */
    @Nullable
    public static Integer handleTagEnter(boolean tagMode, @Nullable EditBox box, int keyCode,
                                         int editingIndex, com.tqls.starplan.generallogistics.menu.TagHost menu) {
        if (!tagMode || !submitOnEnter(box, keyCode)) {
            return null;
        }
        String value = box.getValue();
        boolean ok = editingIndex >= 0 ? menu.editTag(editingIndex, value) : menu.addTag(value);
        if (ok) {
            box.setValue("");
            return -1;
        }
        return editingIndex;
    }

    // ---- tag 列表 ----

    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex) {
        renderList(gg, font, tags, leftPos, topPos, editingIndex, LIST_Y);
    }

    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY) {
        // 深色面板旧屏沿用浅字（0xE8E8E8）；一期 AE2 风格浅底屏用带色重载传深字。
        renderList(gg, font, tags, leftPos, topPos, editingIndex, listY, 0xE8E8E8);
    }

    /** 显式坐标+文字色版（浅底深字 #2F2F3A，设计方案 §6-9）。 */
    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY, int textColor) {
        renderList(gg, font, tags, leftPos, topPos, editingIndex, listY, textColor, PipeFilter.MAX_TAGS);
    }

    /** 显式坐标+文字色+可见行数上限版（空间受限屏防越界渲染，如一期 PipeScreen 限 3 行）。 */
    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY, int textColor, int maxRows) {
        renderList(gg, font, tags, leftPos, topPos, editingIndex, listY, textColor, maxRows,
                (ResourceLocation) null);
    }

    /**
     * 带贴图行底的完整版（2026-11-28）。
     *
     * <p>{@code rowTexture} 为 null 时退化为「只画文字」（旧屏行为不变）；非 null 时
     * 每行先 blit 行底贴图，再画文字。行底源矩形取自 pipe_tag.png 素材区实测：
     * 普通行底 (180,23,152,17)、选中行底 (180,44,152,17)。</p>
     *
     * @param rowTexture 行底贴图；null = 纯文字（兼容旧屏）
     */
    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY, int textColor, int maxRows,
                                  @Nullable ResourceLocation rowTexture) {
        renderList(gg, font, tags, leftPos, topPos, editingIndex, listY, textColor, maxRows,
                rowTexture == null ? null
                        : new RowSkin(rowTexture, TEX_W, TEX_H, TEX_ROW_X, TEX_ROW_Y, TEX_ROW_SEL_Y,
                                LIST_W, ROW_H));
    }

    /** 行底皮肤（2026-12-04）：通用贴图行底素材，srcYNorm=常态源 y、srcYSel=选中源 y。 */
    public record RowSkin(ResourceLocation tex, int texW, int texH, int srcX, int srcYNorm, int srcYSel,
                          int w, int h) {
    }

    /** 带自定义行底皮肤的版本（行底源矩形/尺寸由 skin 指定，不受 pipe_tag.png 常量约束）。 */
    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY, int textColor, int maxRows,
                                  @Nullable RowSkin skin) {
        int rows = Math.min(Math.min(tags.size(), PipeFilter.MAX_TAGS), maxRows);
        for (int i = 0; i < rows; i++) {
            String tag = tags.get(i);
            int x = leftPos + LIST_X;
            int y = topPos + listY + i * ROW_STEP;
            boolean editing = editingIndex != null && editingIndex == i;
            if (skin != null) {
                int srcY = editing ? skin.srcYSel() : skin.srcYNorm();
                gg.blit(skin.tex(), x, y, skin.srcX(), srcY, skin.w(), skin.h(), skin.texW(), skin.texH());
            }
            int textY = y + (ROW_H - 9) / 2;
            gg.drawString(font, tag, x + 12, textY, editing ? 0xFFD966 : textColor, false);
        }
    }

    public static int handleClick(double mouseX, double mouseY, int leftPos, int topPos, int tagCount) {
        return handleClick(mouseX, mouseY, leftPos, topPos, tagCount, LIST_Y);
    }

    public static int handleClick(double mouseX, double mouseY, int leftPos, int topPos, int tagCount, int listY) {
        int rows = Math.min(tagCount, PipeFilter.MAX_TAGS);
        for (int i = 0; i < rows; i++) {
            int x = leftPos + LIST_X;
            int y = topPos + listY + i * ROW_STEP;
            if (mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    // ---- 幽灵过滤槽原版点击录入 ----

    public static int ghostSlotAt(double mouseX, double mouseY, int leftPos, int topPos) {
        return ghostSlotAt(mouseX, mouseY, leftPos, topPos, GHOST_Y);
    }

    public static int ghostSlotAt(double mouseX, double mouseY, int leftPos, int topPos, int ghostY) {
        // 默认版按旧屏 9×3 布局命中（一期新布局屏走带 cols/rows 的显式重载）。
        return ghostSlotAt(mouseX, mouseY, leftPos, topPos, ghostY, LEGACY_GHOST_COLS, LEGACY_GHOST_ROWS);
    }

    /** 显式布局版（cols×rows 按屏的过滤槽网格）。 */
    public static int ghostSlotAt(double mouseX, double mouseY, int leftPos, int topPos, int ghostY,
                                  int cols, int rows) {
        int x = leftPos + GHOST_X;
        int y = topPos + ghostY;
        if (mouseX < x || mouseY < y) {
            return -1;
        }
        int col = (int) ((mouseX - x) / GHOST_SLOT_SIZE);
        int row = (int) ((mouseY - y) / GHOST_SLOT_SIZE);
        if (col < 0 || col >= cols || row < 0 || row >= rows) {
            return -1;
        }
        return row * cols + col;
    }

    public interface GhostSink {
        void setGhostItem(int index, net.minecraft.world.item.ItemStack stack);

        /**
         * 查询指定格子是否已有标记（2026-11-28）。
         *
         * <p>用于「已标记的格子，任何键都清除」的交互：有内容时点击即清空，
         * 无内容时才按当前手持物写入。默认返回 false（视为空），
         * 这样未实现本方法的旧 sink 行为不变（左键写入/右键清除）。</p>
         */
        default boolean hasGhost(int index) {
            return false;
        }
    }

    public static boolean handleGhostSlotClick(double mouseX, double mouseY, int button,
                                               int leftPos, int topPos,
                                               GhostSink sink,
                                               net.minecraft.world.item.ItemStack carried) {
        return handleGhostSlotClick(mouseX, mouseY, button, leftPos, topPos, sink, carried, GHOST_Y);
    }

    public static boolean handleGhostSlotClick(double mouseX, double mouseY, int button,
                                               int leftPos, int topPos,
                                               GhostSink sink,
                                               net.minecraft.world.item.ItemStack carried,
                                               int ghostY) {
        // 默认版按旧屏 9×3 布局命中（一期新布局屏走带 cols/rows 的显式重载）。
        return handleGhostSlotClick(mouseX, mouseY, button, leftPos, topPos, sink, carried, ghostY,
                LEGACY_GHOST_COLS, LEGACY_GHOST_ROWS);
    }

    /** 显式布局版（cols×rows 按屏的过滤槽网格，一期 PipeScreen 传 8×2）。 */
    public static boolean handleGhostSlotClick(double mouseX, double mouseY, int button,
                                               int leftPos, int topPos,
                                               GhostSink sink,
                                               net.minecraft.world.item.ItemStack carried,
                                               int ghostY, int cols, int rows) {
        int slot = ghostSlotAt(mouseX, mouseY, leftPos, topPos, ghostY, cols, rows);
        if (slot < 0) {
            return false;
        }
        // 2026-11-28：slot 是「可视窗口内的局部索引」，需加上滚动偏移换算成真实数据索引。
        // 不换算的话，滚到第 5 行时点第 1 行会写到索引 0（而不是 32）。
        if (button == 0) {
            sink.setGhostItem(slot, carried == null ? net.minecraft.world.item.ItemStack.EMPTY : carried);
            return true;
        }
        if (button == 1) {
            sink.setGhostItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    /**
     * 带滚动偏移的 ghost 点击（2026-11-28）。
     *
     * <p>与上面的区别：命中的局部索引会加上 {@code scrollOffset * cols} 再写入，
     * 用于 128 格窗口滚动场景。{@code GhostSink} 收到的永远是<b>真实数据索引</b>。</p>
     *
     * <p><b>2026-11-28 交互简化为 toggle</b>：不分左右键——
     * <ul>
     *   <li>格子里<b>已有</b>标记 → 清除</li>
     *   <li>格子里<b>没有</b>标记 → 写入手持物</li>
     * </ul>
     * 理由：原来左键写入/右键清除，想删一个标记得先确认没拿着东西、还要记着用右键，
     * 一个标记操作没必要这么繁琐；且左右键语义在本屏没有冲突（无原版槽位交互）。</p>
     *
     * @param scrollOffset 当前滚动偏移（首行索引），局部索引 + scrollOffset*cols = 真实索引
     */
    public static boolean handleGhostSlotClickScrolled(double mouseX, double mouseY, int button,
            int leftPos, int topPos,
            GhostSink sink,
            net.minecraft.world.item.ItemStack carried,
            int ghostY, int cols, int rows, int scrollOffset) {
        int local = ghostSlotAt(mouseX, mouseY, leftPos, topPos, ghostY, cols, rows);
        if (local < 0) {
            return false;
        }
        int real = scrollOffset * cols + local;
        // toggle：有标记 → 清除（任意键）；无标记 → 写入手持物（任意键）。
        if (sink.hasGhost(real)) {
            sink.setGhostItem(real, net.minecraft.world.item.ItemStack.EMPTY);
            return true;
        }
        sink.setGhostItem(real, carried == null ? net.minecraft.world.item.ItemStack.EMPTY : carried);
        return true;
    }
}
