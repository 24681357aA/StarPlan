package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.PipeMenu;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import com.tqls.starplan.generallogistics.network.SyncFilterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public class PipeScreen extends FitContainerScreen<PipeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/pipe.png");
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 284;
    
    private EditBox tagInput;
    /** P-10：编辑中的 tag 下标（-1 = 非编辑态，回车走 addTag）。 */
    private int editingIndex = -1;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;

    public PipeScreen(PipeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
        this.transferMode = menu.getTransferMode();
    }

    @Override
    protected void init() {
        super.init();
        // 步骤 1.7e（X30）：tagInput 从未 init → 现在初始化；模式/黑白名单按钮写入菜单，
        // 关 GUI 时随 buildConfig 整包回传。
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // P-9（RC-12）：tagInput 从 (47,116)（与过滤槽第一行完全重叠）迁至 PNG 工具带下方
        // (47,210)；显隐双开关经 GLTagEditor.create 初始化（焦点防线）。
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos, () -> this.filterMode == 1, 98);
        this.addRenderableWidget(this.tagInput);

        // P-9：模式/黑白名单按钮 (47,104)/(111,104) 迁至 PNG 工具带 y176（原 104 偏离工具带）。
        this.addRenderableWidget(Button.builder(
                Component.translatable(this.filterMode == 0 ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"),
                b -> {
                    this.filterMode = (this.filterMode == 0) ? 1 : 0;
                    this.menu.setFilterMode(this.filterMode);
                    // P-9 焦点防线 + P-10 防残留：退出 tag 模式清输入与编辑态。
                    GLTagEditor.syncVisible(this.tagInput, this.filterMode == 1);
                    if (this.filterMode != 1) {
                        this.tagInput.setValue("");
                        this.editingIndex = -1;
                    }
                    if (b instanceof Button btn) {
                        btn.setMessage(Component.translatable(this.filterMode == 0 ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"));
                    }
                }).bounds(this.leftPos + 47, this.topPos + 82, 60, 12).build());

        this.addRenderableWidget(Button.builder(
                Component.translatable(this.blacklist ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"),
                b -> {
                    this.blacklist = !this.blacklist;
                    this.menu.setBlacklist(this.blacklist);
                    if (b instanceof Button btn) {
                        btn.setMessage(Component.translatable(this.blacklist ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"));
                    }
                }).bounds(this.leftPos + 111, this.topPos + 82, 60, 12).build());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交（257/335）——editingIndex≥0 走 editTag，否则 addTag。
        if (this.filterMode == 1 && GLTagEditor.submitOnEnter(this.tagInput, keyCode)) {
            String value = this.tagInput.getValue();
            boolean ok = this.editingIndex >= 0 ? this.menu.editTag(this.editingIndex, value)
                    : this.menu.addTag(value);
            if (ok) {
                this.tagInput.setValue("");
                this.editingIndex = -1;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的主录入通道）。
        if (this.filterMode == 0 && GLTagEditor.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), 22)) {
            return true;
        }
        // P-10：tag 列表点击（左键编辑 / 右键删除）——先于 super 吞事件，防槽位误触。
        if (this.filterMode == 1) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 118);
            if (hit >= 0) {
                if (button == 0) {
                    this.editingIndex = hit;
                    this.tagInput.setValue(this.menu.getTags().get(hit));
                    this.tagInput.setFocused(true);
                } else if (button == 1) {
                    this.menu.removeTag(hit);
                    if (this.editingIndex == hit) {
                        this.editingIndex = -1;
                        this.tagInput.setValue("");
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 9 参 blit 显式纹理尺寸（256×360）：7 参版本硬编码 256×256 基准，
        // v=360/256>1 超界 + REPEAT 回卷导致下半区重复显示上半区（t1 核实定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
        // 槽内物品由 AbstractContainerScreen.render 统一渲染（它在 translate(leftPos) 后遍历
        // renderSlot）。此处切勿再手动画 slot，否则会与 vanilla 叠加 → 物品"两份"且手动画那份错位飞出。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, 177, 0xE8E8E8);
        // P-10：tag 列表（y232 起，编辑中行高亮）+ 悬停行提示（点击编辑 · 右键删除）。
        if (this.filterMode == 1) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos, this.editingIndex, 118);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 118);
            if (hit >= 0) {
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        mouseX, mouseY);
            }
        }
    }

    @Override
    public void onClose() {
        // 步骤 1.7d：关 GUI 时把整包配置发回服务端（SyncFilterPacket → applyConfig）。
        // 必须在 super.onClose()（内部 player.closeContainer() 会先发
        // ServerboundContainerClosePacket）之前发送：服务端 handler 的 GUI 归属校验
        // （1.8）要求 containerMenu 仍是本菜单，TCP 顺序保证本包先于关闭包被处理。
        PacketDistributor.sendToServer(new SyncFilterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 死亡/服务端强关等旁路路径不在此回传：那些场景 containerMenu 已被重置，
        // 1.8 归属校验会拒收；用户主动关窗的配置保存走 onClose()。
    }
}
