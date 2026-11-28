package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.blocks.FluidPipeBlock;
import com.tqls.starplan.generallogistics.blocks.GasPipeBlock;
import com.tqls.starplan.generallogistics.client.gui.components.GLGhostRenderer;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconStrip;
import com.tqls.starplan.generallogistics.client.gui.components.GLSettingButton;
import com.tqls.starplan.generallogistics.client.gui.components.GLStatusLine;
import com.tqls.starplan.generallogistics.menu.PipeMenu;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import com.tqls.starplan.generallogistics.network.SyncFilterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 物品管道配置屏（一期 AE2 风格重设计，设计方案 v3 §5.1，176×196 浅灰紫）：
 * <ul>
 *   <li>主体只放内容：过滤槽 8×2 @(8,16)；一切模式/开关收进背包正上方
 *       {@link GLIconStrip}（5 枚 {@link GLSettingButton} 循环按钮，图标即状态、
 *       不再使用任何文字按钮）；状态行 {@link GLStatusLine} 显示
 *       "物品 · 已连接 · 当前传输模式"；</li>
 *   <li>过滤模式=标签时：过滤槽隐藏（Menu isActive 控制 + renderBg 盖板遮槽底），
 *       tag 列表占该区（4 行）、tagInput 置于隐藏的状态行区 y=57；GLTagEditor
 *       焦点防线（X30）与交互逻辑原样保留；</li>
 *   <li>传输模式按钮 validValues 仅 {0,1,2}：服务端 applyConfig 按
 *       {@code PipeConfigSchema.clampTransferMode} 钳 0..2（协议现状，硬约束不动），
 *       UI 与服务端值域必须一致；icons.png 的槽缓存/灌满图标（9/12）为引擎扩展
 *       与二期屏预留；</li>
 *   <li>onClose 整包回传 {@link SyncFilterPacket} 时序不变（回传先于 closeContainer）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class PipeScreen extends FitContainerScreen<PipeMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/pipe.png");
    private static final int GUI_WIDTH = 176;
    /** 2026-11-28：pipe.png 已更新为 176×208（原 196）。尺寸必须与贴图一致，否则 blit 拉伸/裁切。 */
    private static final int GUI_HEIGHT = 208;
    /**
     * 布局常量（与 PipeMenu 槽位 / pipe.png 三处同步，改一处必改三处）。
     * 新版 pipe.png 实测：过滤槽 8列×3行，槽 16×16 @(8,18) 起、列距 18、行距 18；
     * 右侧滚动条轨道 x=160..163 (4px 宽) y=16..69；状态行深带 y=74..86。
     */
    private static final int FILTER_Y = PipeMenu.FILTER_Y;      // 17
    private static final int STATUS_Y = 74;                     // 状态行深带（原 55）
    private static final int STRIP_Y = 90;                      // 图标条（原 74）
    private static final int STRIP_W = 152;                     // 与过滤槽总宽一致（8..149 + 余量）
    /** 大片空白区 y=88..122（高 35）——按钮/状态行的可用空间。 */
    private static final int BLANK_Y = 88;
    private static final int BLANK_H = 35;
    private static final int INVENTORY_LABEL_Y = GUI_HEIGHT - 94; // 208-94 = 114
    /**
     * 标签模式：tag 列表占过滤槽区（槽隐藏）。几何按 pipe_tag.png 实测：
     * 行底 152×17、首行 y=23、行间 4px → 步进 21。3 行占 23..86（正好落在空白区上方）。
     */
    private static final int TAG_LIST_Y = GLTagEditor.LIST_Y;      // 23
    private static final int TAG_LIST_MAX_ROWS = 3;                // 3 行 × 21 = 63 → 23..86
    private static final int TAG_INPUT_Y = 90;                     // 空白区内（88..122），列表下方
    private static final int TAG_INPUT_W = 152;
    /** 标签模式盖板：遮住过滤槽区 + 状态行深带（15..87）。 */
    private static final int TAG_COVER_Y0 = 15;
    private static final int TAG_COVER_Y1 = 87;
    /** 浅底深字（0xE8E8E8 全废弃）。 */
    private static final int TEXT_MAIN = GLGuiColors.TEXT_MAIN;

    // GLSettingButton 外观注册表的模式标识
    private static final String SETTING_FILTER_MODE = "pipe.filter_mode";
    private static final String SETTING_LIST_TYPE = "pipe.list_type";
    private static final String SETTING_NBT = "pipe.ignore_nbt";
    private static final String SETTING_DURABILITY = "pipe.ignore_durability";
    private static final String SETTING_TRANSFER_MODE = "pipe.transfer_mode";

    private EditBox tagInput;
    /** 问题1：状态行介质名（init 按管道方块类型解析；流体/气体管道共用本屏）。 */
    private Component mediaLabel = Component.translatable("gui.general_logistics.type.item");
    private GLIconStrip iconStrip;
    private GLStatusLine statusLine;
    private GLSettingButton filterModeBtn, listTypeBtn, nbtBtn, durabilityBtn, transferBtn;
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
        // 问题1：先解析介质名再刷新状态行（updateStatusLine 依赖本字段）。
        this.mediaLabel = resolveMediaLabel();
        // 步骤 1.7e（X30）：tagInput 从未 init → 现在初始化；模式开关写菜单，
        // 关 GUI 时随 buildConfig 整包回传（协议不变）。
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos,
                () -> this.filterMode == 1, TAG_INPUT_Y, TAG_INPUT_W);
        this.addRenderableWidget(this.tagInput);

        registerAppearances();
        // 2026-11-28 新布局：图标条放进空白区 y=88..122（高 35）。
        // 按钮垂直位置：原 +8 偏下 → 用户两次反馈后定为 +3（累计上移 5px）。
        this.iconStrip = new GLIconStrip(this.leftPos + 8, this.topPos + BLANK_Y + 3, STRIP_W);
        this.filterModeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FILTER_MODE, this.filterMode, new int[]{0, 1},
                        b -> {
                            this.filterMode = b.getCurrentValue();
                            this.menu.setFilterMode(this.filterMode);
                            syncPipeMode();
                        })));
        this.listTypeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_LIST_TYPE, this.blacklist ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.blacklist = b.getCurrentValue() == 1;
                            this.menu.setBlacklist(this.blacklist);
                        })));
        this.nbtBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_NBT, this.ignoreNbt ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.ignoreNbt = b.getCurrentValue() == 1;
                            this.menu.setIgnoreNbt(this.ignoreNbt);
                        })));
        this.durabilityBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_DURABILITY, this.ignoreDurability ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.ignoreDurability = b.getCurrentValue() == 1;
                            this.menu.setIgnoreDurability(this.ignoreDurability);
                        })));
        this.transferBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_TRANSFER_MODE, this.transferMode, new int[]{0, 1, 2},
                        b -> {
                            this.transferMode = b.getCurrentValue();
                            this.menu.setTransferMode(this.transferMode);
                            updateStatusLine();
                        })));

        // 状态行：对齐 pipe.png 深带 y=74..86（x=8..167 宽 160，高 13）。
        // 文字 +1px 微调（用户实测偏上 1px）。
        this.statusLine = new GLStatusLine(this.leftPos + 8, this.topPos + STATUS_Y, 160, 13);
        this.statusLine.setTextOffsetY(1);
        updateStatusLine();
        syncPipeMode();
    }

    /**
     * AE2 蓝本的 (模式, 值) → (图标, tooltip) 注册表：tooltip = 模式名 + 当前值 +
     * 灰字提示（hover 即显当前状态，未按下也显示）。重复注册覆盖，幂等。
     */
    private static void registerAppearances() {
        Component hint = Component.translatable("gui.general_logistics.setting.cycle_hint")
                .withStyle(ChatFormatting.GRAY);
        GLSettingButton.register(SETTING_FILTER_MODE, 0, 0,
                Component.translatable("gui.general_logistics.setting.filter_mode"),
                Component.translatable("gui.general_logistics.filter_mode.list"), hint);
        GLSettingButton.register(SETTING_FILTER_MODE, 1, 1,
                Component.translatable("gui.general_logistics.setting.filter_mode"),
                Component.translatable("gui.general_logistics.filter_mode.tag"), hint);
        GLSettingButton.register(SETTING_LIST_TYPE, 0, 2,
                Component.translatable("gui.general_logistics.setting.list_type"),
                Component.translatable("gui.general_logistics.whitelist"), hint);
        GLSettingButton.register(SETTING_LIST_TYPE, 1, 3,
                Component.translatable("gui.general_logistics.setting.list_type"),
                Component.translatable("gui.general_logistics.blacklist"), hint);
        GLSettingButton.register(SETTING_NBT, 0, 4,
                Component.translatable("gui.general_logistics.setting.nbt"),
                Component.translatable("gui.general_logistics.enable_nbt"), hint);
        GLSettingButton.register(SETTING_NBT, 1, 5,
                Component.translatable("gui.general_logistics.setting.nbt"),
                Component.translatable("gui.general_logistics.ignore_nbt"), hint);
        GLSettingButton.register(SETTING_DURABILITY, 0, 6,
                Component.translatable("gui.general_logistics.setting.durability"),
                Component.translatable("gui.general_logistics.enable_durability"), hint);
        GLSettingButton.register(SETTING_DURABILITY, 1, 7,
                Component.translatable("gui.general_logistics.setting.durability"),
                Component.translatable("gui.general_logistics.ignore_durability"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 0, 8,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.round_robin"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 1, 10,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.nearest"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 2, 11,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.farthest"), hint);
    }

    private static Component transferModeLabel(int mode) {
        String key = switch (mode) {
            case 1 -> "gui.general_logistics.mode.nearest";
            case 2 -> "gui.general_logistics.mode.farthest";
            default -> "gui.general_logistics.mode.round_robin";
        };
        return Component.translatable(key);
    }

    /** 状态行："[介质] · 已连接 · 当前传输模式"，介质名按管道方块类型（问题1），图标随传输模式状态。 */
    private void updateStatusLine() {
        this.statusLine.setText(Component.empty()
                .append(this.mediaLabel)
                .append(Component.literal(" · "))
                .append(Component.translatable("gui.general_logistics.connected"))
                .append(Component.literal(" · "))
                .append(transferModeLabel(this.transferMode)));
        this.statusLine.setIconIndex(this.transferBtn == null ? -1 : this.transferBtn.getSpriteIndex());
    }

    /** 问题1：按 menu.pos 的 BlockState 解析介质名（流体/气体管道共用本屏，物品管道兜底）。 */
    private Component resolveMediaLabel() {
        if (this.minecraft != null && this.minecraft.level != null) {
            BlockState state = this.minecraft.level.getBlockState(this.menu.getPos());
            if (state.getBlock() instanceof FluidPipeBlock) {
                return Component.translatable("gui.general_logistics.type.fluid");
            }
            if (state.getBlock() instanceof GasPipeBlock) {
                return Component.translatable("gui.general_logistics.type.gas");
            }
        }
        return Component.translatable("gui.general_logistics.type.item");
    }

    private void syncPipeMode() {
        GLTagEditor.syncVisible(this.tagInput, this.filterMode == 1);
        if (this.filterMode != 1) {
            this.tagInput.setValue("");
            this.editingIndex = -1;
        }
        // 标签模式：状态行让位给 tag 列表（图标条常驻，过滤模式按钮可切回）。
        this.statusLine.setVisible(this.filterMode == 0);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交（257/335）——共享助手（editingIndex≥0 走 editTag，否则 addTag）。
        Integer next = GLTagEditor.handleTagEnter(this.filterMode == 1, this.tagInput, keyCode, this.editingIndex, this.menu);
        if (next != null) {
            this.editingIndex = next;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 问题2：手持流体/化学容器左键 ghost 槽 → 录介质（右键清除与物品 ghost 仍走 GLTagEditor）。
        if (this.filterMode == 0 && GhostContainerResolver.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostFluid, this.menu::setGhostChem,
                this.menu.getCarried(), FILTER_Y, GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS)) {
            return true;
        }
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的主录入通道）。
        if (this.filterMode == 0 && GLTagEditor.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), FILTER_Y,
                GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS)) {
            return true;
        }
        // P-10：tag 列表点击（左键编辑 / 右键删除）——先于 super 吞事件，防槽位误触。
        if (this.filterMode == 1) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), TAG_LIST_MAX_ROWS), TAG_LIST_Y);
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
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 9 参 blit 显式纹理尺寸（176×196）：7 参版本硬编码 256×256 基准（t1 定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
        // 容器组件（纯 Renderable，非控件）在 renderBg 手动渲染：深带先于按钮/槽位。
        // （addRenderableWidget 要求 GuiEventListener+Renderable+NarratableEntry 三接口，
        //  背景/状态行只画不交互，不需要注册成控件。）
        this.iconStrip.render(gg, mouseX, mouseY, partialTick);
        this.statusLine.render(gg, mouseX, mouseY, partialTick);
        // 标签模式：面板色盖板遮住 PNG 静态过滤槽槽底，让位给 tag 列表。
        if (this.filterMode == 1) {
            int gx = (this.width - this.imageWidth) / 2;
            int gy = (this.height - this.imageHeight) / 2;
            gg.fill(gx + 7, gy + TAG_COVER_Y0, gx + 7 + STRIP_W, gy + TAG_COVER_Y1,
                    0xFF000000 | GLGuiColors.PANEL);
        }
        // 槽内物品由 AbstractContainerScreen.render 统一渲染；此处切勿再手动画 slot。
        // 2026-11-23：流体/化学 ghost 无 ItemStack 镜像（装不下），补自绘层
        // （流体=AE2 FluidBlitter 同款、化学=Mek 官方纹理；物品 ghost 仍交给 vanilla 槽位）。
        if (this.filterMode == 0) {
            GLGhostRenderer.drawGrid(gg, this.menu::getGhost,
                    this.leftPos, this.topPos, FILTER_Y, GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // AE2 浅灰紫：浅底深字 #2F2F3A（设计方案 §6-9，0xE8E8E8 全废弃）。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, TEXT_MAIN, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, INVENTORY_LABEL_Y, TEXT_MAIN, false);
        // 图标条按钮 tooltip：图标即状态，hover 即显当前值（未按下也显示）。
        // 2026-11-22 修复 tooltip 错位：renderLabels 在 GUI 局部坐标系，mouseX/mouseY
        // 是屏幕绝对坐标——渲染前换算回局部（同 RouterScreen）。
        int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
        for (GLSettingButton b : this.iconStrip.getButtons()) {
            if (b.isHovered()) {
                gg.renderComponentTooltip(this.font, b.getTooltipMessage(), lmX, lmY);
            }
        }
        // P-10：tag 列表（带 pipe_tag.png 行底贴图，编辑中行用选中态）+ 悬停行提示。
        if (this.filterMode == 1) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos,
                    this.editingIndex, TAG_LIST_Y, TEXT_MAIN, TAG_LIST_MAX_ROWS, GLTagEditor.TEX_TAG);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), TAG_LIST_MAX_ROWS), TAG_LIST_Y);
            if (hit >= 0) {
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        lmX, lmY);
            }
        }
        // ghost hover tooltip：流体/化学自绘条目需自补提示（物品 ghost 走 vanilla 槽位 tooltip）。
        if (this.filterMode == 0) {
            int hs = GLTagEditor.ghostSlotAt(mouseX, mouseY, this.leftPos, this.topPos, FILTER_Y,
                    GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS);
            if (hs >= 0) {
                GLGhostRenderer.drawTooltip(gg, this.font, this.menu.getGhost(hs), lmX, lmY);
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
