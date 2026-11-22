package com.tqls.starplan.generallogistics.client.gui;

import com.tqls.starplan.generallogistics.logic.PipeFilter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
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
    public static final int LIST_X = 8;
    /** 一期新布局：tag 列表占过滤槽区（8×2 槽隐藏后空出，5 行 MAX_TAGS 完整显示）。 */
    public static final int LIST_Y = 16;
    public static final int LIST_W = 118;
    public static final int ROW_H = 10;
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

    /** 显式坐标+文字色+可见行数上限版（空间受限屏防越界渲染，如一期 PipeScreen 限 4 行）。 */
    public static void renderList(GuiGraphics gg, Font font, List<String> tags, int leftPos, int topPos,
                                  @Nullable Integer editingIndex, int listY, int textColor, int maxRows) {
        for (int i = 0; i < tags.size() && i < PipeFilter.MAX_TAGS && i < maxRows; i++) {
            String tag = tags.get(i);
            int x = leftPos + LIST_X;
            int y = topPos + listY + i * ROW_H;
            boolean editing = editingIndex != null && editingIndex == i;
            gg.drawString(font, tag, x, y, editing ? 0xFFD966 : textColor, false);
        }
    }

    public static int handleClick(double mouseX, double mouseY, int leftPos, int topPos, int tagCount) {
        return handleClick(mouseX, mouseY, leftPos, topPos, tagCount, LIST_Y);
    }

    public static int handleClick(double mouseX, double mouseY, int leftPos, int topPos, int tagCount, int listY) {
        int rows = Math.min(tagCount, PipeFilter.MAX_TAGS);
        for (int i = 0; i < rows; i++) {
            int x = leftPos + LIST_X;
            int y = topPos + listY + i * ROW_H;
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
}
