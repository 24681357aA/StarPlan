package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.RouterMenu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.generallogistics.network.SyncRouterPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 路由器 GUI（P-7c / RC-10 重写）——零交互空壳 → 5 控件全交互。
 *
 * <p>工具带两行（PNG y176..198 第一行，y190..202 第二行自绘压面板空白区，无槽位冲突）：
 * 方向(47,176) / 类型(111,176) / 模式(47,190) / 黑白名单(111,190)；tagInput EditBox @(47,210)
 * + tag 列表 y232 起（{@link GLTagEditor} 共用基建，零新 lang 键）。</p>
 *
 * <p>方向/类型按钮驱动 {@code menu.setDirection/setType}（Menu 内部存旧载新六视图），
 * 回调同步按钮文案与编辑态清空；关窗整包回传（RouterScreen.onClose → SyncRouterPacket，
 * 既有链路不变）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class RouterScreen extends FitContainerScreen<RouterMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/router.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 212;

    private Button directionButton;
    private Button typeButton;
    private Button modeButton;
    private Button blacklistButton;
    private Button transferModeButton;
    private net.minecraft.client.gui.components.EditBox tagInput;
    private int editingIndex = -1;

    public RouterScreen(RouterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // P-7c：方向按钮（输入/输出）——menu 内部存旧载新六视图。
        // A8 观感修正：两行按钮压成 h11，全部收进贴图工具带 y176..199（旧第二行 y190..202 超底边 3px）。
        this.directionButton = Button.builder(
                Component.translatable(this.menu.getDirection() == 0
                        ? "gui.general_logistics.direction.input" : "gui.general_logistics.direction.output"),
                b -> {
                    this.menu.setDirection(this.menu.getDirection() == 0 ? 1 : 0);
                    refreshControlLabels();
                }).bounds(this.leftPos + 8, this.topPos + 74, 60, 11).build();
        this.addRenderableWidget(this.directionButton);

        // P-7c：类型按钮（物品/流体/气体）。
        this.typeButton = Button.builder(
                Component.translatable(typeKey(this.menu.getFilterType())),
                b -> {
                    this.menu.setType((this.menu.getFilterType() + 1) % 3);
                    refreshControlLabels();
                }).bounds(this.leftPos + 72, this.topPos + 74, 60, 11).build();
        this.addRenderableWidget(this.typeButton);

        // P-7c：过滤模式按钮（列表/标签）——当前视图独立值。
        this.modeButton = Button.builder(
                Component.translatable(this.menu.getFilterMode() == 0
                        ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"),
                b -> {
                    this.menu.setFilterMode(this.menu.getFilterMode() == 0 ? 1 : 0);
                    refreshControlLabels();
                }).bounds(this.leftPos + 8, this.topPos + 86, 60, 11).build();
        this.addRenderableWidget(this.modeButton);

        // P-7c：黑白名单按钮。
        this.blacklistButton = Button.builder(
                Component.translatable(this.menu.isBlacklist()
                        ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"),
                b -> {
                    this.menu.setBlacklist(!this.menu.isBlacklist());
                    refreshControlLabels();
                }).bounds(this.leftPos + 72, this.topPos + 86, 60, 11).build();
        this.addRenderableWidget(this.blacklistButton);

        // 传输模式按钮（4 态循环）：均分(按容量比例) / 最近优先 / 最远优先 / 均分+逐台灌满。
        // 此前模式只能通过配置文件改（InputMode/OutputMode），玩家无法在 GUI 调整——此按钮补上入口。
        this.transferModeButton = Button.builder(
                Component.translatable(transferModeKey(this.menu.getTransferMode())),
                b -> {
                    this.menu.setTransferMode((this.menu.getTransferMode() + 1) % 5);
                    refreshControlLabels();
                }).bounds(this.leftPos + 8, this.topPos + 98, 124, 11).build();
        this.addRenderableWidget(this.transferModeButton);

        // P-7c：tag 编辑基建（与 PipeScreen/UniversalPipeScreen 同款）。
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos, () -> this.menu.getFilterMode() == 1, 99);
        this.addRenderableWidget(this.tagInput);
    }

    /** 传输模式 → 语言键（4 态）。 */
    private static String transferModeKey(int mode) {
        return switch (mode) {
            case 1 -> "gui.general_logistics.mode.nearest";
            case 2 -> "gui.general_logistics.mode.farthest";
            case 3 -> "gui.general_logistics.mode.balanced_fill";
            case 4 -> "gui.general_logistics.mode.slot_cache";
            default -> "gui.general_logistics.mode.round_robin";
        };
    }

    private static String typeKey(int type) {
        return switch (type) {
            case 1 -> "gui.general_logistics.type.fluid";
            case 2 -> "gui.general_logistics.type.gas";
            default -> "gui.general_logistics.type.item";
        };
    }

    /** 方向/类型切换后：按钮文案回显当前视图 + tag 编辑态清空（防跨视图残留误提交）。 */
    private void refreshControlLabels() {
        this.directionButton.setMessage(Component.translatable(this.menu.getDirection() == 0
                ? "gui.general_logistics.direction.input" : "gui.general_logistics.direction.output"));
        this.typeButton.setMessage(Component.translatable(typeKey(this.menu.getFilterType())));
        this.modeButton.setMessage(Component.translatable(this.menu.getFilterMode() == 0
                ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag"));
        this.blacklistButton.setMessage(Component.translatable(this.menu.isBlacklist()
                ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist"));
        this.transferModeButton.setMessage(Component.translatable(transferModeKey(this.menu.getTransferMode())));
        // 视图切换后 EditBox 显隐按新视图 filterMode 双开关同步，输入与编辑态清空。
        GLTagEditor.syncVisible(this.tagInput, this.menu.getFilterMode() == 1);
        this.tagInput.setValue("");
        this.editingIndex = -1;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10/P-7c：Enter 提交——editingIndex≥0 走 editTag，否则 addTag（当前视图 menu）。
        if (this.menu.getFilterMode() == 1 && GLTagEditor.submitOnEnter(this.tagInput, keyCode)) {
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
        // 问题1：幽灵过滤槽原版点击标记（列表模式；既有 JEI 拖入之外的原版通道，EMI 环境必需）。
        if (this.menu.getFilterMode() == 0 && GLTagEditor.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), 16)) {
            return true;
        }
        // P-7c：tag 列表点击（左键编辑 / 右键删除），先于 super 吞事件。
        if (this.menu.getFilterMode() == 1) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 116);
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
        // 9 参 blit 显式纹理尺寸（256×360）：7 参版本硬编码 256×256 基准（t1 核实定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);

        // 槽内物品由 AbstractContainerScreen.render 统一渲染，此处勿重复 renderSlot（否则"两份"+错位）。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, 128, 0xE8E8E8);
        // P-7c：当前视图 tag 列表 + 悬停提示。
        if (this.menu.getFilterMode() == 1) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos, this.editingIndex, 116);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos, this.menu.getTags().size(), 116);
            if (hit >= 0) {
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        mouseX, mouseY);
            }
        }
    }

    @Override
    public void onClose() {
        // 步骤 4.9 顺手项（t7/t8 移交评估结论落地）：路由器 GUI 回写链补全。
        // RouterMenu.buildConfig() 产出 {Dir,Type,InputMode,OutputMode,Filters,Config}
        // 六视图全集，与 RouterTileEntity.applyConfig 消费 schema 完全对齐（1.8 守卫在
        // SyncRouterPacket.handle 内）。必须在 super.onClose() 之前发——vanilla
        // 先发 ContainerClose 包，removed() 里发会被 GUI 归属校验拒收
        // （同 PipeScreen.onClose / WirelessChannelScreen.onClose 模式）。
        PacketDistributor.sendToServer(new SyncRouterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 死亡/服务端强关等旁路路径不在此回传（同 PipeScreen.removed 语义）：
        // containerMenu 已被重置，1.8 归属校验会拒收；主动关窗走 onClose()。
    }
}
