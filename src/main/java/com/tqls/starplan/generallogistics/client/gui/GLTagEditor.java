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
 * GL 标签编辑器共用基建（P-10 / RC-13）。为兼容不同 GUI 高度的屏（如管道 GUI 已压缩到 284 高），
 * 所有位置方法都提供"默认常量"版 + "显式坐标"重载：旧屏用默认版（行为不变），压缩版屏传新坐标。
 */
@OnlyIn(Dist.CLIENT)
public final class GLTagEditor {
    public static final int LIST_X = 8;
    public static final int LIST_Y = 232;
    public static final int LIST_W = 118;
    public static final int ROW_H = 10;
    public static final int INPUT_Y = 210;

    public static final int GHOST_X = 8;
    public static final int GHOST_Y = 116;
    public static final int GHOST_SLOT_SIZE = 18;
    public static final int GHOST_COLS = 9;
    public static final int GHOST_ROWS = 3;

    private GLTagEditor() {
    }

    // ---- tag 输入框 ----

    public static EditBox create(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier) {
        return create(font, leftPos, topPos, tagModeSupplier, INPUT_Y);
    }

    public static EditBox create(Font font, int leftPos, int topPos, BooleanSupplier tagModeSupplier, int inputY) {
        EditBox box = new EditBox(font, leftPos + LIST_X, topPos + inputY, 118, 16,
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
        for (int i = 0; i < tags.size() && i < PipeFilter.MAX_TAGS; i++) {
            String tag = tags.get(i);
            int x = leftPos + LIST_X;
            int y = topPos + listY + i * ROW_H;
            boolean editing = editingIndex != null && editingIndex == i;
            gg.drawString(font, tag, x, y, editing ? 0xFFD966 : 0xE8E8E8, false);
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
        int x = leftPos + GHOST_X;
        int y = topPos + ghostY;
        if (mouseX < x || mouseY < y) {
            return -1;
        }
        int col = (int) ((mouseX - x) / GHOST_SLOT_SIZE);
        int row = (int) ((mouseY - y) / GHOST_SLOT_SIZE);
        if (col < 0 || col >= GHOST_COLS || row < 0 || row >= GHOST_ROWS) {
            return -1;
        }
        return row * GHOST_COLS + col;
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
        int slot = ghostSlotAt(mouseX, mouseY, leftPos, topPos, ghostY);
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
