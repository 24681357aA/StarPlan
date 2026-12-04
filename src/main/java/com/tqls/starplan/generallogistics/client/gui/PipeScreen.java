package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.blocks.FluidPipeBlock;
import com.tqls.starplan.generallogistics.blocks.GasPipeBlock;
import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.StarPlanConfig;
import com.tqls.starplan.generallogistics.client.gui.components.GLGhostRenderer;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconStrip;
import com.tqls.starplan.generallogistics.client.gui.components.GLScrollbar;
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
 *       {@coe PipeConfigSchema.clampTransferMode} 钳 0..2（协议现状，硬约束不动），
 *       UI 与服务端值域必须一致；icons.png 的槽缓存/灌满图标（9/12）为引擎扩展
 *       与二期屏预留；</ldi>
 *   <li>onClose 整包回传 {@link SyncFilterPacket} 时序不变（回传先于 closeContainer）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class PipeScreen extends FitContainerScreen<PipeMenu> {
    /** 列表过滤模式贴图（槽位 8×2）。 */
    /** 统一通用背景（480×272：左面板 176 + 右物料区 163，覆盖所有模式）。 */
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/gl_general_gui.png");
    /** 整图真实像素尺寸（blit 的 texWidth/texHeight 必须用真实尺寸）。 */
    private static final int TEX_W = 480;
    private static final int TEX_H = 272;

    private static final int GUI_WIDTH = 176;
    /** 2026-12-04：本屏无页签，裁掉贴图顶部 19px 页签区 → 从 y=19 起画 176×216。 */
    private static final int GUI_HEIGHT = 216;

    // ---- 过滤槽整块素材（从右物料区 blit 到左面板透明洞）----
    // 注意：源坐标是贴图绝对坐标，裁顶只影响「目标屏幕 y」，源 v 仍为 83（不能减 19）。
    private static final int SLOT_SRC_X = 180;
    private static final int SLOT_SRC_Y = 83;
    private static final int SLOT_SRC_W = 163;
    private static final int SLOT_SRC_H = 54;
    private static final int SLOT_DST_X = 7;
    private static final int SLOT_DST_Y = 15;

    /** 布局常量（与 PipeMenu 槽位 / gl_general_gui.png 三处同步，裁顶后全部 -19）。 */
    private static final int FILTER_Y = PipeMenu.FILTER_Y;      // 16
    private static final int STATUS_Y = 75;                     // 状态带（原 94 - 19）
    private static final int STRIP_Y = 89;                      // 图标条（原 108 - 19）
    private static final int STRIP_W = 162;
    private static final int INVENTORY_LABEL_Y = GUI_HEIGHT - 105; // 216-105 = 111
    /**
     * 标签模式：tag 列表占左面板洞区（y=34..87，槽隐藏，面板色盖板遮洞）。
     * 3 行 × 17 从 y=34 起排（与 Router TAG_LIST_Y 一致），行底纯文字（rowTexture=null）。
     */
    private static final int FRAME_SRC_Y = 141;
    private static final int FRAME_ROW_SRC_Y_NORM = 41;
    private static final int FRAME_ROW_SRC_Y_SEL = 62;
    private static final int FRAME_ROW_W = 152;
    private static final int TAG_LIST_Y = SLOT_DST_Y + 2;
    private static final int TAG_LIST_MAX_ROWS = GLTagEditor.VISIBLE_ROWS;   // 3
    /**
     * 本屏 ghost 命中网格行数（2026-11-28）。
     *
     * <p>pipe.png 画了 8×3 槽位格，而 {@link GLTagEditor#GHOST_ROWS}=2 是给另外三个
     * 只有 16 格（8×2）的屏用的公共常量——直接改它会让那三屏多出空命中区。
     * 所以本屏单独传 3 行，第 3 排才能录入标记。</p>
     */
    private static final int GHOST_ROWS = 3;
    /** 输入框：列表下方（洞区内 y=38 起）。 */
    private static final int TAG_INPUT_Y = 76;   // 贴图自绘凹槽（原94..104 上移19 = 75..85），文字偏下
    private static final int TAG_INPUT_X = 8;    // 凹槽左沿（源 x=8）
    private static final int TAG_INPUT_W = 160;  // 凹槽宽（x=8..167）
    // 2026-11-28：原 TAG_COVER_Y0/Y1 盖板常量已删除——标签模式改为整张换图
    // （pipe_tag.png 本身就没有槽位格），不再需要代码叠色遮盖。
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
    /** 过滤槽滚动条（2026-11-28）：128 格 / 可视 3 行，轨道由 pipe.png 预烘焙（x=160..163）。 */
    private GLScrollbar filterScrollbar;
    /** 标签页小滑块（贴图内置 7×15；轨道由标签框自带；标签 3 行不滚动→禁用态）。 */
    private GLScrollbar overviewScrollbar;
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

        this.tagInput = GLTagEditor.createTransparent(this.font, this.leftPos, this.topPos,
                () -> this.filterMode == 1, TAG_INPUT_X, TAG_INPUT_Y, TAG_INPUT_W);
        this.addRenderableWidget(this.tagInput);

        registerAppearances();
        // 2026-11-28 新布局：图标条放进空白区 y=88..122（高 35）。
        // 按钮垂直位置：原 +8 偏下 → 用户两次反馈后定为 +3（累计上移 5px）。
        this.iconStrip = new GLIconStrip(this.leftPos + 7, this.topPos + STRIP_Y, STRIP_W);
        this.filterModeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FILTER_MODE, this.filterMode, new int[]{0, 1},
                        b -> {
                            // 2026-11-28：标签过滤暂不对正常游戏开放，列入 debug。
                            // debug=false 时按钮照常显示，但点击无效（切不过去也切不回来）。
                            if (!StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()) {
                                // 回滚按钮显示值，避免视觉上「切了但没生效」。
                                b.setCurrentValue(this.filterMode);
                                return;
                            }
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

        // 状态行：对齐 GL_General_GUI 状态带 y=94..104（x=7..169 宽 162，高 11）。
        this.statusLine = new GLStatusLine(this.leftPos + 7, this.topPos + STATUS_Y, 162, 11);
        this.statusLine.setTextOffsetY(0);
        // 过滤槽滚动条（2026-11-28）：轨道由 pipe.png 预烘焙（x=160..163, y=16..69），
        // 滑块 12px 居中盖在 4px 轨道上 → x = 160 - (12-4)/2 = 156。
        this.filterScrollbar = new GLScrollbar(
                this.leftPos + 156, this.topPos + FILTER_Y,
                PipeMenu.VISIBLE_ROWS * 18 - 2);   // 轨道内高 = 3 行 × 18 - 2px 边距
        this.filterScrollbar.setDrawTrack(false);  // 背景已画轨道
        this.filterScrollbar.setHandleSpriteDual(TEX, TEX_W, TEX_H, 224, 22, 12, 15, 238, 23, 14);
        this.filterScrollbar.setRange(0, PipeMenu.maxFilterScroll(), 1);
        // 标签页小滑块（7×15 sprite，轨道由标签框自带；标签 3 行不滚动 → 禁用态置顶）。
        this.overviewScrollbar = new GLScrollbar(this.leftPos + 164, this.topPos + TAG_LIST_Y, SLOT_SRC_H - 3);
        this.overviewScrollbar.setDrawTrack(false);
        this.overviewScrollbar.setHandleSpriteDual(TEX, TEX_W, TEX_H, 180, 22, 7, 15, 189, 23, 14);
        this.overviewScrollbar.setRange(0, 0, 1);
        // 2026-11-28：幽灵过滤槽由 PipeMenu 构造器创建（两端都建，槽数一致）。
        // 此处不再往 slots 里塞——那会让客户端多出 24 个槽，slotId 两端错位。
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
        // 滚动条优先（2026-11-28）：拖滑块或点轨道翻页。
        if (this.filterMode == 0 && this.filterScrollbar != null
                && this.filterScrollbar.onMouseDown(toGuiX(mouseX), toGuiY(mouseY), button)) {
            this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
            return true;
        }
        // 问题2：手持流体/化学容器点 ghost 槽 → 录介质。
        // 2026-11-28：改用 Scrolled + Toggle 版本——与物品路径同口径加滚动偏移，
        // 且「已标记则清除」对所有介质统一生效（否则手持流体罐左键只能覆盖、删不掉）。
        // 2026-11-28 路径分流：只有流体/气体管道才走介质路径。物品管道若也走，
        // 手持「装流体的桶」会被 resolve 成 FluidStack 并吞掉事件（setGhostFluid 被门禁拒），
        // 结果是桶标不进去、物品路径也没机会执行——用户实测「物品管道标不了桶」。
        boolean mediaPipe = this.menu.supportsMedia(PipeTileEntity.MEDIA_FLUID)
                || this.menu.supportsMedia(PipeTileEntity.MEDIA_CHEMICAL);
        if (mediaPipe && this.filterMode == 0
                && GhostContainerResolver.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostFluid, this.menu::setGhostChem,
                new GhostContainerResolver.ToggleSink() {
                    @Override
                    public boolean hasGhost(int realIndex) {
                        return PipeScreen.this.menu.hasGhost(realIndex);
                    }

                    @Override
                    public void clearGhost(int realIndex) {
                        PipeScreen.this.menu.setGhostItem(realIndex, net.minecraft.world.item.ItemStack.EMPTY);
                    }
                },
                this.menu.getCarried(), FILTER_Y, GLTagEditor.GHOST_COLS, GHOST_ROWS,
                this.menu.getFilterScroll())) {
            return true;
        }
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的主录入通道）。
        // 2026-11-28：改用 Scrolled 版本——命中局部索引会加滚动偏移换算成真实数据索引。
        // 2026-11-28 交互简化为 toggle：有标记→清除、无标记→写入手持物，不分左右键。
        // 路径分流：只有物品管道才走物品路径（见上，避免「装流体的桶」被当成流体 ghost）。
        boolean itemPipe = this.menu.supportsMedia(PipeTileEntity.MEDIA_ITEM);
        if (itemPipe && this.filterMode == 0 && GLTagEditor.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos,
                new GLTagEditor.GhostSink() {
                    @Override
                    public void setGhostItem(int index, net.minecraft.world.item.ItemStack stack) {
                        PipeScreen.this.menu.setGhostItem(index, stack);
                    }

                    @Override
                    public boolean hasGhost(int index) {
                        return PipeScreen.this.menu.hasGhost(index);
                    }
                },
                this.menu.getCarried(), FILTER_Y,
                GLTagEditor.GHOST_COLS, GHOST_ROWS, this.menu.getFilterScroll())) {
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
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 过滤槽滚动（2026-11-28）：列表模式下，鼠标在槽位区或滚动条上滚轮即滚动。
        if (this.filterMode == 0 && this.filterScrollbar != null && scrollY != 0) {
            double ly = toGuiY(mouseY);
            double lx = toGuiX(mouseX);
            boolean inList = ly >= this.topPos + FILTER_Y
                    && ly < this.topPos + FILTER_Y + PipeMenu.VISIBLE_ROWS * 18
                    && lx >= this.leftPos + 7 && lx < this.leftPos + 164;
            if (inList) {
                int before = this.menu.getFilterScroll();
                if (this.filterScrollbar.onMouseWheel(scrollY)) {
                    this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
                    if (this.menu.getFilterScroll() != before) {
                        this.syncScrollbarToMenu();
                    }
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** 菜单滚动值变化后回写滚动条（保持两者一致）。 */
    private void syncScrollbarToMenu() {
        if (this.filterScrollbar != null) {
            this.filterScrollbar.setCurrentScroll(this.menu.getFilterScroll());
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.filterScrollbar != null) {
            this.filterScrollbar.onMouseUp(button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.filterMode == 0 && this.filterScrollbar != null
                && this.filterScrollbar.onMouseDrag(toGuiY(mouseY))) {
            this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 2026-12-04：裁掉顶部 19px 页签区（本屏无页签），从贴图 y=19 起画。
        gg.blit(TEX, x, y, 0, 19, GUI_WIDTH, GUI_HEIGHT, TEX_W, TEX_H);
        if (this.filterMode == 1) {
            // 标签模式：整块贴「标签框」，行底+文字由 renderLabels（最上层、局部坐标）逐行叠。
            gg.blit(TEX, x + SLOT_DST_X, y + SLOT_DST_Y,
                    180, FRAME_SRC_Y, SLOT_SRC_W, SLOT_SRC_H, TEX_W, TEX_H);
            if (this.overviewScrollbar != null) {
                this.overviewScrollbar.tick();
                this.overviewScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        } else {
            // 列表模式：把右物料区的过滤槽整块（8列×3行槽位格 + 滚动条轨道）blit 到左侧透明洞。
            gg.blit(TEX, x + SLOT_DST_X, y + SLOT_DST_Y,
                    SLOT_SRC_X, SLOT_SRC_Y, SLOT_SRC_W, SLOT_SRC_H, TEX_W, TEX_H);
        }
        // 容器组件（纯 Renderable，非控件）在 renderBg 手动渲染：深带先于按钮/槽位。
        // （addRenderableWidget 要求 GuiEventListener+Renderable+NarratableEntry 三接口，
        //  背景/状态行只画不交互，不需要注册成控件。）
        this.iconStrip.render(gg, mouseX, mouseY, partialTick);
        this.statusLine.render(gg, mouseX, mouseY, partialTick);
        // 槽内物品由 AbstractContainerScreen.render 统一渲染；此处切勿再手动画 slot。
        // 2026-11-23：流体/化学 ghost 无 ItemStack 镜像（装不下），补自绘层
        // （流体=AE2 FluidBlitter 同款、化学=Mek 官方纹理；物品 ghost 仍交给 vanilla 槽位）。
        if (this.filterMode == 0) {
            GLGhostRenderer.drawGridScrolled(gg, this.menu::getGhost,
                    this.leftPos, this.topPos, FILTER_Y, GLTagEditor.GHOST_COLS, GHOST_ROWS,
                    this.menu.getFilterScroll());
            // 滚动条滑块（轨道已在 pipe.png 里预烘焙，故 setDrawTrack(false)）。
            if (this.filterScrollbar != null) {
                this.filterScrollbar.tick();
                this.filterScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // AE2 浅灰紫：浅底深字 #2F2F3A（设计方案 §6-9，0xE8E8E8 全废弃）。
        gg.drawString(this.font, this.title, this.titleLabelX, 4, TEXT_MAIN, false);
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
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), 1, 0,
                    this.editingIndex, TAG_LIST_Y, TEXT_MAIN, TAG_LIST_MAX_ROWS,
                    new GLTagEditor.RowSkin(TEX, TEX_W, TEX_H, 180, FRAME_ROW_SRC_Y_NORM, FRAME_ROW_SRC_Y_SEL, FRAME_ROW_W, 17));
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
                    GLTagEditor.GHOST_COLS, GHOST_ROWS);
            if (hs >= 0) {
                // 2026-11-28：局部索引 + 滚动偏移 = 真实数据索引（否则悬停显示错格子）。
                int real = this.menu.getFilterScroll() * GLTagEditor.GHOST_COLS + hs;
                GLGhostRenderer.drawTooltip(gg, this.font, this.menu.getGhost(real), lmX, lmY);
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
