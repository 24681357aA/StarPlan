package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.generallogistics.client.gui.components.GLGhostRenderer;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconStrip;
import com.tqls.starplan.generallogistics.client.gui.components.GLInfoRows;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconTabs;
import com.tqls.starplan.generallogistics.client.gui.components.GLScrollbar;
import com.tqls.starplan.generallogistics.client.gui.components.GLSettingButton;
import com.tqls.starplan.generallogistics.client.gui.components.GLStatusLine;
import com.tqls.starplan.generallogistics.menu.UniversalPipeMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncFilterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/**
 * 通用管道配置屏（二期 AE2 风格重设计，设计方案 v3 §5.2，176×208 浅灰紫）：
 * <ul>
 *   <li>{@link GLIconTabs} 三页签（物品/流体/气体）置于面板上缘之外（y=-18）；
 *       切页走 {@link UniversalPipeMenu#setType} 内建的「存旧载新」协议
 *       （storeCurrentTo → loadFrom，关 GUI 三套整包回传不变）；</li>
 *   <li>主体复用一期 {@link PipeScreen} 布局：过滤槽 8×2 @(8,16)、
 *       {@link GLStatusLine} @(7,55)、{@link GLIconStrip}（5 枚 {@link GLSettingButton}）
 *       @(7,74)、背包区整体下移 12px（分隔线 107 / 标题 114 / 背包 132 / hotbar 184）；
 *       imageWidth 恒 176 不缩放（EMI 铁律）；</li>
 *   <li>传输模式按钮 validValues 仅 {0,1,2}：服务端统一 schema 按
 *       {@code PipeConfigSchema.clampTransferMode} 钳 0..2（协议现状，硬约束不动），
 *       UI 与服务端值域一致（一期 PipeScreen 同款决策）；</li>
 *   <li>onClose 整包回传 {@link SyncFilterPacket} 时序不变（先于 super.onClose 发送）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class UniversalPipeScreen extends FitContainerScreen<UniversalPipeMenu> {
    /** 统一通用背景（480×272）。 */
    private static final ResourceLocation TEX =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/gl_general_gui.png");
    private static final int TEX_W = 480;
    private static final int TEX_H = 272;
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 235;
    // ---- 过滤槽整块素材（从右物料区 blit 到左面板透明洞，同 Router）----
    private static final int SLOT_SRC_X = 180;
    private static final int SLOT_SRC_Y = 83;
    private static final int SLOT_SRC_W = 163;
    private static final int SLOT_SRC_H = 54;
    private static final int SLOT_DST_X = 7;
    private static final int SLOT_DST_Y = 34;
    /** 布局常量（与 UniversalPipeMenu 槽位 / gl_general_gui.png 三处同步）。 */
    private static final int FILTER_Y = UniversalPipeMenu.FILTER_Y;
    private static final int STATUS_Y = 94;                     // 状态带 y=94..104
    private static final int STRIP_Y = 108;                     // 图标条
    private static final int STRIP_W = 162;
    private static final int INVENTORY_LABEL_Y = GUI_HEIGHT - 105; // 235-105 = 130
    /** 标签/概览背景「框」素材（同 Router）：源 y=141 的 163×54，内主体 152×51 + 自带轨道。 */
    private static final int FRAME_SRC_Y = 141;
    private static final int FRAME_ROW_SRC_Y_NORM = 41;
    private static final int FRAME_ROW_SRC_Y_SEL = 62;
    /** 框内行底宽（= 框内主体宽 152，不含右侧轨道列）。 */
    private static final int FRAME_ROW_W = 152;
    /** 标签模式：tag 列表占洞区（框顶 + 2px 内边，与 Router 一致）。 */
    private static final int TAG_LIST_Y = SLOT_DST_Y + 2;
    private static final int TAG_LIST_MAX_ROWS = 3;
    private static final int TAG_INPUT_Y = 95;   // 贴图自绘凹槽（深色带 94..104），文字偏下
    private static final int TAG_INPUT_X = 8;    // 凹槽左沿（源 x=8）
    private static final int TAG_INPUT_W = 160;  // 凹槽宽（x=8..167）
    /** 页签：面板内顶部（GL_General_GUI 格顶 y=0）。 */
    private static final int TABS_Y = 0;
    /** 概览页信息行（框内首行 = 框顶 + 2px 内边）。 */
    private static final int INFO_Y = SLOT_DST_Y + 2;
    private static final int INFO_W = FRAME_ROW_W;   // = 框内主体宽 152
    private static final String PAGE_OVERVIEW = "overview";
    /** 浅底深字（0xE8E8E8 全废弃）。 */
    private static final int TEXT_MAIN = GLGuiColors.TEXT_MAIN;
    /** 通用管道 accent（青，与 universal_pipe.png 标题竖条同色）。 */
    private static final int ACCENT = GLGuiColors.ACCENT_TEAL;

    // GLSettingButton 外观注册表的模式标识
    private static final String SETTING_FILTER_MODE = "universal.filter_mode";
    private static final String SETTING_LIST_TYPE = "universal.list_type";
    private static final String SETTING_NBT = "universal.ignore_nbt";
    private static final String SETTING_DURABILITY = "universal.ignore_durability";
    private static final String SETTING_TRANSFER_MODE = "universal.transfer_mode";

    private GLIconTabs tabs;
    private net.minecraft.client.gui.components.EditBox tagInput;
    private GLIconStrip iconStrip;
    private GLStatusLine statusLine;
    /** 过滤槽滚动条（128 格 / 可视 3 行）。 */
    private GLScrollbar filterScrollbar;
    /** 概览/标签页的小滑块滚动条（贴图内置 7×15；轨道由标签框自带）。 */
    private GLScrollbar overviewScrollbar;
    /** 概览页信息行（纯展示，非控件）。 */
    private GLInfoRows infoRows;
    /** 当前页：概览（纯展示）或介质过滤页。 */
    private String page = PAGE_OVERVIEW;
    private GLSettingButton filterModeBtn, listTypeBtn, nbtBtn, durabilityBtn, transferBtn;
    /** P-10：编辑中的 tag 下标（-1 = 非编辑态，回车走 addTag）。 */
    private int editingIndex = -1;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;

    public UniversalPipeScreen(UniversalPipeMenu menu, Inventory inv, Component title) {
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
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // 页签：概览/物品/流体/气体（一体页签，与 Router 一致，取贴图顶部 4 格）。
        this.tabs = new GLIconTabs(this.leftPos, this.topPos + TABS_Y, List.of(
                new GLIconTabs.Tab(PAGE_OVERVIEW, 16,
                        Component.translatable("gui.general_logistics.tab.overview")),
                new GLIconTabs.Tab("item", 13,
                        Component.translatable("gui.general_logistics.type.item")),
                new GLIconTabs.Tab("fluid", 14,
                        Component.translatable("gui.general_logistics.type.fluid")),
                new GLIconTabs.Tab("gas", 15,
                        Component.translatable("gui.general_logistics.type.gas"))),
                PAGE_OVERVIEW, ACCENT,
                23, 20, 23,
                new GLIconTabs.Style(() -> TEX, TEX_W, TEX_H,
                        0, -1, 240, 23,    // 常态交给整图(-1 不叠)、选中整格 y=240、每格源步进 23
                        -1, 0, 0,           // 一体页签：无独立图标层
                        23, 20));
        this.infoRows = new GLInfoRows(this.leftPos + 7, this.topPos + INFO_Y, INFO_W);
        this.infoRows.setBgOffsetX(1);      // 概览行背景横条右移 1px（文字不动）
        this.infoRows.setRowHeight(17);
        this.infoRows.setVisibleRows(3);
        this.infoRows.setRowTexture(TEX, TEX_W, TEX_H, 180, FRAME_ROW_SRC_Y_NORM, FRAME_ROW_W, 17);

        // P-10/X30：tagInput 初始化（三页共用一个 EditBox，切页清空防跨页残留误提交）。
        this.tagInput = GLTagEditor.createTransparent(this.font, this.leftPos, this.topPos,
                () -> !PAGE_OVERVIEW.equals(this.page) && this.filterMode == 1,
                TAG_INPUT_X, TAG_INPUT_Y, TAG_INPUT_W);
        this.addRenderableWidget(this.tagInput);

        registerAppearances();
        this.iconStrip = new GLIconStrip(this.leftPos + 7, this.topPos + STRIP_Y, STRIP_W);
        this.filterModeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FILTER_MODE, this.filterMode, new int[]{0, 1},
                        b -> {
                            // 标签过滤暂不对正常游戏开放，列入 debug：debug=false 时点击无效并回滚显示。
                            if (!com.tqls.starplan.StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()) {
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

        this.statusLine = new GLStatusLine(this.leftPos + 7, this.topPos + STATUS_Y, STRIP_W, 11);
        // 初始停在概览页（menu 侧让过滤槽失活，与 Router 一致）。
        this.menu.setOverviewPage(true);
        // 过滤槽滚动条（128 格 / 可视 3 行）：轨道烘焙在贴图洞区素材块里。
        this.filterScrollbar = new GLScrollbar(
                this.leftPos + 156, this.topPos + FILTER_Y,
                UniversalPipeMenu.VISIBLE_ROWS * 18 - 2);
        this.filterScrollbar.setDrawTrack(false);
        this.filterScrollbar.setHandleSpriteDual(TEX, TEX_W, TEX_H, 224, 22, 12, 15, 238, 23, 14);
        this.filterScrollbar.setRange(0, UniversalPipeMenu.maxFilterScroll(), 1);
        // 概览/标签页小滑块（7×15 sprite，轨道由标签框自带；界面 x=164）。
        this.overviewScrollbar = new GLScrollbar(this.leftPos + 164, this.topPos + INFO_Y, SLOT_SRC_H - 3);
        this.overviewScrollbar.setDrawTrack(false);
        this.overviewScrollbar.setHandleSpriteDual(TEX, TEX_W, TEX_H, 180, 22, 7, 15, 189, 23, 14);
        this.overviewScrollbar.setRange(0, 0, 1);
        updateStatusLine();
        syncPipeMode();
    }

    /**
     * AE2 蓝本的 (模式, 值) → (图标, tooltip) 注册表。setting 键用
     * {@code universal.*} 独立命名空间，与 {@code GLSettingButton} 的静态注册表
     * （跨屏共享）互不覆盖；重复注册幂等。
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

    /** 传输模式 → 语言键（0 均分 / 1 最近 / 2 最远；与服务端 clamp 0..2 一致）。 */
    private static String transferModeKey(int mode) {
        return switch (mode) {
            case 1 -> "gui.general_logistics.mode.nearest";
            case 2 -> "gui.general_logistics.mode.farthest";
            default -> "gui.general_logistics.mode.round_robin";
        };
    }

    private static String tabId(int type) {
        return switch (type) {
            case UniversalPipeMenu.TYPE_FLUID -> "fluid";
            case UniversalPipeMenu.TYPE_GAS -> "gas";
            default -> "item";
        };
    }

    private static int typeOf(String tabId) {
        return switch (tabId) {
            case "fluid" -> UniversalPipeMenu.TYPE_FLUID;
            case "gas" -> UniversalPipeMenu.TYPE_GAS;
            default -> UniversalPipeMenu.TYPE_ITEM;
        };
    }

    /** 状态行："当前介质 · 已连接 · 当前传输模式"，图标随传输模式状态。 */
    private void updateStatusLine() {
        this.statusLine.setText(Component.empty()
                .append(Component.translatable(typeKey(this.menu.getItemType())))
                .append(Component.literal(" · "))
                .append(Component.translatable("gui.general_logistics.connected"))
                .append(Component.literal(" · "))
                .append(Component.translatable(transferModeKey(this.transferMode))));
        this.statusLine.setIconIndex(this.transferBtn == null ? -1 : this.transferBtn.getSpriteIndex());
    }

    private static String typeKey(int type) {
        return switch (type) {
            case UniversalPipeMenu.TYPE_FLUID -> "gui.general_logistics.type.fluid";
            case UniversalPipeMenu.TYPE_GAS -> "gui.general_logistics.type.gas";
            default -> "gui.general_logistics.type.item";
        };
    }

    private void syncPipeMode() {
        boolean filterPage = !PAGE_OVERVIEW.equals(this.page);
        GLTagEditor.syncVisible(this.tagInput, filterPage && this.filterMode == 1);
        if (!filterPage || this.filterMode != 1) {
            this.tagInput.setValue("");
            this.editingIndex = -1;
        }
        // 标签模式/概览页：状态行让位（图标条常驻，过滤模式按钮可切回）。
        this.statusLine.setVisible(filterPage && this.filterMode == 0);
        // 概览页隐藏过滤四开关，保留传输模式入口（与 Router 概览一致）。
        this.filterModeBtn.visible = filterPage;
        this.listTypeBtn.visible = filterPage;
        this.nbtBtn.visible = filterPage;
        this.durabilityBtn.visible = filterPage;
        rebuildInfoRows();
        // 滚动条按页切换：概览 = 小滑块（overviewScrollbar），标签页禁用态置顶。
        if (this.overviewScrollbar != null) {
            if (!filterPage) {
                this.infoRows.setScroll(0);
                this.overviewScrollbar.setRange(0, this.infoRows.maxScroll(), 1);
                this.overviewScrollbar.setCurrentScroll(0);
            } else {
                this.overviewScrollbar.setRange(0, 0, 1);
                this.overviewScrollbar.setCurrentScroll(0);
            }
        }
    }

    /** 概览信息行重建（介质 / 传输模式）。 */
    private void rebuildInfoRows() {
        this.infoRows.clear();
        this.infoRows.addRow(Component.translatable("gui.general_logistics.setting.media"),
                Component.translatable(typeKey(this.menu.getItemType())));
        this.infoRows.addRow(Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable(transferModeKey(this.transferMode)));
    }

    /**
     * 页签切换（切页前 Menu 内部把当前页编辑值存回 config，再载入新页现值——
     * 既有「存旧载新」协议，不破坏）。本地镜像状态与按钮图标同步刷新，
     * 输入框与编辑态清空（P-10 防残留）。
     */
    private void switchTab(String id) {
        if (PAGE_OVERVIEW.equals(id)) {
            this.page = PAGE_OVERVIEW;
        } else {
            this.menu.setType(typeOf(id));
            this.page = id;
        }
        this.menu.setOverviewPage(PAGE_OVERVIEW.equals(this.page));
        this.tabs.setSelected(id);
        // 切页重置滚动（各页 128 格，回顶更直观）。
        this.menu.setFilterScroll(0);
        if (this.filterScrollbar != null) {
            this.filterScrollbar.setCurrentScroll(0);
        }
        this.filterMode = this.menu.getFilterMode();
        this.blacklist = this.menu.isBlacklist();
        this.ignoreNbt = this.menu.isIgnoreNbt();
        this.ignoreDurability = this.menu.isIgnoreDurability();
        this.filterModeBtn.setCurrentValue(this.filterMode);
        this.listTypeBtn.setCurrentValue(this.blacklist ? 1 : 0);
        this.nbtBtn.setCurrentValue(this.ignoreNbt ? 1 : 0);
        this.durabilityBtn.setCurrentValue(this.ignoreDurability ? 1 : 0);
        // 切页后菜单 tag 现值已载新页，输入框与编辑态必须清空，防上一页编辑内容误提交。
        this.tagInput.setValue("");
        this.editingIndex = -1;
        updateStatusLine();
        syncPipeMode();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交（257/335）——共享助手（editingIndex≥0 走 editTag，否则 addTag）。
        boolean tagMode = !PAGE_OVERVIEW.equals(this.page) && this.filterMode == 1;
        Integer next = GLTagEditor.handleTagEnter(tagMode, this.tagInput, keyCode, this.editingIndex, this.menu);
        if (next != null) {
            this.editingIndex = next;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 页签命中（先于槽位/其他区域，页签在面板外无冲突）。
        int tab = this.tabs.tabAt(mouseX, mouseY);
        if (tab >= 0) {
            switchTab(this.tabs.getId(tab));
            return true;
        }
        // 概览页：信息行小滑块优先。
        if (PAGE_OVERVIEW.equals(this.page) && this.overviewScrollbar != null
                && this.overviewScrollbar.onMouseDown(toGuiX(mouseX), toGuiY(mouseY), button)) {
            this.infoRows.setScroll(this.overviewScrollbar.getCurrentScroll());
            return true;
        }
        // 滚动条优先（列表模式）：拖滑块或点轨道翻页。
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 0 && this.filterScrollbar != null
                && this.filterScrollbar.onMouseDown(toGuiX(mouseX), toGuiY(mouseY), button)) {
            this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
            return true;
        }
        // 问题2：手持流体/化学容器点 ghost 槽 → 录介质（流体页走 setGhostFluid、气体页走 setGhostChem）。
        // 三介质页共享同一批过滤槽，容器探测按手持物自动分流（流体→FluidStack，气体→ChemicalStack）。
        // 2026-11-28：加 ToggleSink——已标记则任意键清除（与物品路径语义一致）。
        // 2026-11-28 路径分流：只有流体/气体页才走介质路径。物品页若也走，
        // 手持「装流体的桶」会被 resolve 成 FluidStack 并吞掉事件（setGhostFluid 被页门禁拒），
        // 结果是桶标不进去、物品路径也没机会执行——与 PipeScreen 同一 bug。
        int mediaType = this.menu.getMediaType();
        boolean mediaPage = mediaType == UniversalPipeMenu.TYPE_FLUID
                || mediaType == UniversalPipeMenu.TYPE_GAS;
        if (!PAGE_OVERVIEW.equals(this.page) && mediaPage && this.filterMode == 0
                && GhostContainerResolver.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostFluid, this.menu::setGhostChem,
                new GhostContainerResolver.ToggleSink() {
                    @Override
                    public boolean hasGhost(int realIndex) {
                        return UniversalPipeScreen.this.menu.hasGhost(realIndex);
                    }

                    @Override
                    public void clearGhost(int realIndex) {
                        UniversalPipeScreen.this.menu.setGhostItem(realIndex,
                                net.minecraft.world.item.ItemStack.EMPTY);
                    }
                },
                this.menu.getCarried(), FILTER_Y, GLTagEditor.GHOST_COLS, UniversalPipeMenu.VISIBLE_ROWS, this.menu.getFilterScroll())) {
            return true;
        }
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的主录入通道）。
        // 2026-11-28 交互简化为 toggle：有标记→清除、无标记→写入手持物，不分左右键。
        // 路径分流：只有物品页才走物品路径（见上，避免「装流体的桶」被当成流体 ghost）。
        boolean itemPage = mediaType == UniversalPipeMenu.TYPE_ITEM;
        if (!PAGE_OVERVIEW.equals(this.page) && itemPage && this.filterMode == 0 && GLTagEditor.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos,
                new GLTagEditor.GhostSink() {
                    @Override
                    public void setGhostItem(int index, net.minecraft.world.item.ItemStack stack) {
                        UniversalPipeScreen.this.menu.setGhostItem(index, stack);
                    }

                    @Override
                    public boolean hasGhost(int index) {
                        return UniversalPipeScreen.this.menu.hasGhost(index);
                    }
                },
                this.menu.getCarried(), FILTER_Y,
                GLTagEditor.GHOST_COLS, UniversalPipeMenu.VISIBLE_ROWS, this.menu.getFilterScroll())) {
            return true;
        }
        // P-10：tag 列表点击（左键编辑 / 右键删除）——先于 super 吞事件，防槽位误触。
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 1) {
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
        // 概览页：滚轮滚信息行（小滑块）。
        if (PAGE_OVERVIEW.equals(this.page) && this.overviewScrollbar != null && scrollY != 0) {
            double ly = toGuiY(mouseY);
            double lx = toGuiX(mouseX);
            boolean inList = ly >= this.topPos + SLOT_DST_Y && ly < this.topPos + SLOT_DST_Y + SLOT_SRC_H
                    && lx >= this.leftPos + 7 && lx < this.leftPos + 164;
            if (inList && this.overviewScrollbar.onMouseWheel(scrollY)) {
                this.infoRows.setScroll(this.overviewScrollbar.getCurrentScroll());
                return true;
            }
        }
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 0 && this.filterScrollbar != null && scrollY != 0) {
            double ly = toGuiY(mouseY);
            double lx = toGuiX(mouseX);
            boolean inList = ly >= this.topPos + FILTER_Y
                    && ly < this.topPos + FILTER_Y + UniversalPipeMenu.VISIBLE_ROWS * 18
                    && lx >= this.leftPos + 7 && lx < this.leftPos + 164;
            if (inList && this.filterScrollbar.onMouseWheel(scrollY)) {
                this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.overviewScrollbar != null) {
            this.overviewScrollbar.onMouseUp(button);
        }
        if (this.filterScrollbar != null) {
            this.filterScrollbar.onMouseUp(button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // 概览页：拖动信息行滚动条。
        if (PAGE_OVERVIEW.equals(this.page) && this.overviewScrollbar != null
                && this.overviewScrollbar.onMouseDrag(toGuiY(mouseY))) {
            this.infoRows.setScroll(this.overviewScrollbar.getCurrentScroll());
            return true;
        }
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 0 && this.filterScrollbar != null
                && this.filterScrollbar.onMouseDrag(toGuiY(mouseY))) {
            this.menu.setFilterScroll(this.filterScrollbar.getCurrentScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    private static String tabIdOf(int index) {
        return switch (index) {
            case 1 -> "fluid";
            case 2 -> "gas";
            default -> "item";
        };
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 2026-12-04：统一 GL_General_GUI（480×272），texWidth/texHeight 传真实像素尺寸。
        gg.blit(TEX, x, y, 0, 0, GUI_WIDTH, GUI_HEIGHT, TEX_W, TEX_H);
        this.tabs.render(gg, mouseX, mouseY, partialTick);
        this.iconStrip.render(gg, mouseX, mouseY, partialTick);
        this.statusLine.render(gg, mouseX, mouseY, partialTick);
        if (PAGE_OVERVIEW.equals(this.page)) {
            // 概览页：整块贴「标签框」（主体 #9A9FB4 + 自带轨道），再框内逐行叠行底。
            gg.blit(TEX, x + SLOT_DST_X, y + SLOT_DST_Y,
                    180, FRAME_SRC_Y, SLOT_SRC_W, SLOT_SRC_H, TEX_W, TEX_H);
            this.infoRows.render(gg, mouseX, mouseY, partialTick);
            if (this.overviewScrollbar != null) {
                this.overviewScrollbar.tick();
                this.overviewScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        } else if (this.filterMode == 1) {
            // 标签模式：先整块贴「标签框」，行底+文字由 renderLabels（最上层、局部坐标）逐行叠。
            gg.blit(TEX, x + SLOT_DST_X, y + SLOT_DST_Y,
                    180, FRAME_SRC_Y, SLOT_SRC_W, SLOT_SRC_H, TEX_W, TEX_H);
            if (this.overviewScrollbar != null) {
                this.overviewScrollbar.tick();
                this.overviewScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        } else {
            // 列表模式：把右物料区的过滤槽整块 blit 到左侧透明洞。
            gg.blit(TEX, x + SLOT_DST_X, y + SLOT_DST_Y,
                    SLOT_SRC_X, SLOT_SRC_Y, SLOT_SRC_W, SLOT_SRC_H, TEX_W, TEX_H);
        }
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 0) {
            GLGhostRenderer.drawGridScrolled(gg, this.menu::getGhost,
                    this.leftPos, this.topPos, FILTER_Y, GLTagEditor.GHOST_COLS, UniversalPipeMenu.VISIBLE_ROWS,
                    this.menu.getFilterScroll());
            if (this.filterScrollbar != null) {
                this.filterScrollbar.tick();
                this.filterScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // AE2 浅灰紫：浅底深字 #2F2F3A（设计方案 §6-9，0xE8E8E8 全废弃）。
        gg.drawString(this.font, this.title, this.titleLabelX, 23, TEXT_MAIN, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, INVENTORY_LABEL_Y, TEXT_MAIN, false);
        // 页签 / 图标条按钮 tooltip：图标即状态，hover 即显（未按下也显示）。
        // 2026-11-22 修复 tooltip 错位：renderLabels 在 GUI 局部坐标系，mouseX/mouseY
        // 是屏幕绝对坐标——渲染前换算回局部（同 RouterScreen/PipeScreen 二期验收修复）。
        int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
        // 页签 tooltip：命中用绝对坐标（GLIconTabs 内部绝对存储），渲染用局部坐标。
        Component tabTip = this.tabs.tooltipAt(mouseX, mouseY);
        if (tabTip != null) {
            gg.renderTooltip(this.font, tabTip, lmX, lmY);
        }
        for (GLSettingButton b : this.iconStrip.getButtons()) {
            if (b.isHovered()) {
                gg.renderComponentTooltip(this.font, b.getTooltipMessage(), lmX, lmY);
            }
        }
        // P-10：tag 列表（深字、3 行上限，编辑中行高亮）+ 悬停行提示。
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 1) {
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
        if (!PAGE_OVERVIEW.equals(this.page) && this.filterMode == 0) {
            int hs = GLTagEditor.ghostSlotAt(mouseX, mouseY, this.leftPos, this.topPos, FILTER_Y,
                    GLTagEditor.GHOST_COLS, UniversalPipeMenu.VISIBLE_ROWS);
            if (hs >= 0) {
                // 局部索引 + 滚动偏移 = 真实数据索引（否则悬停显示错格子）。
                int real = this.menu.getFilterScroll() * GLTagEditor.GHOST_COLS + hs;
                GLGhostRenderer.drawTooltip(gg, this.font, this.menu.getGhost(real), lmX, lmY);
            }
        }
    }

    @Override
    public void onClose() {
        // 步骤 1.7d：关 GUI 时把三套过滤器整包发回服务端（统一 schema，服务端按 Filters.0/1/2 分发）。
        // 必须在 super.onClose()（内部先发 ServerboundContainerClosePacket）之前发送，
        // 否则服务端 1.8 的 GUI 归属校验会因 containerMenu 已重置而拒收。
        PacketDistributor.sendToServer(new SyncFilterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 旁路关闭（死亡/服务端强关）不在此回传，配置保存走 onClose()。
    }
}
