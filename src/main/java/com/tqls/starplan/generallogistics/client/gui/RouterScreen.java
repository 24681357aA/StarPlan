package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.generallogistics.client.gui.components.GLInfoRows;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.client.gui.components.GLGhostRenderer;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconStrip;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconTabs;
import com.tqls.starplan.generallogistics.client.gui.components.GLSettingButton;
import com.tqls.starplan.generallogistics.menu.RouterMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncRouterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

/**
 * 路由器配置屏（二期 AE2 风格重设计，设计方案 v3 §5.3 + §2.1 要素，176×208 浅灰紫）：
 * <ul>
 *   <li>{@link GLIconTabs} 四页签（概览/物品/流体/气体）置于面板上缘之外（y=-18）。
 *       页签只表达介质视图（{@link RouterMenu} 现有 dir×type 六视图模型不动）：
 *       概览页为纯展示（{@link GLInfoRows} 信息行，数据来自 {@code RouterMenu}
 *       现有 getter 与打开 GUI 时下发的 machinesTag 统计，缺的项不做假数据），
 *       物品/流体/气体页 = 过滤视图（菜单 {@code setType} 存旧载新）；</li>
 *   <li>方向（输入/输出）与传输模式沿用 {@link GLSettingButton} 循环，作用于
 *       {@link RouterMenu#setDirection}/{@link RouterMenu#setTransferMode}；
 *       传输模式 validValues = {0..4}：服务端 {@code RouterTileEntity.applyConfig}
 *       按 {@code Math.clamp(x,0,4)} 钳五值（与 RouterMenu.clampMode 一致），
 *       其中 3=均分+逐台灌满、4=槽缓存试验变体（图标 12/9 为一期预留）；</li>
 *   <li>过滤视图复用一期 {@link PipeScreen} 布局：过滤槽 8×2 @(8,16)、tag 编辑区、
 *       {@link GLIconStrip}（6 枚循环按钮）@(7,74)、背包 3×9 @(8,132)、hotbar @(8,184)；
 *       imageWidth 恒 176 不缩放（EMI 铁律）；</li>
 *   <li>onClose 整包回传 {@link SyncRouterPacket}（六视图键完备性契约）时序不变。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public class RouterScreen extends FitContainerScreen<RouterMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/router.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 208;
    /** 布局常量（与 RouterMenu 槽位 / router.png 三处同步，改一处必改三处）。 */
    private static final int FILTER_Y = RouterMenu.FILTER_Y;
    private static final int STRIP_Y = 74;
    private static final int STRIP_W = 162;
    private static final int INVENTORY_LABEL_Y = GUI_HEIGHT - 94; // vanilla 相对几何 = 114
    private static final int TAG_LIST_Y = 16;
    private static final int TAG_LIST_MAX_ROWS = 4;
    private static final int TAG_INPUT_Y = 57;
    private static final int TAG_INPUT_W = 160;
    /** 标签模式盖板：遮住 PNG 静态过滤槽槽底（槽区 16..52 + 1px 描边缓冲）。 */
    private static final int TAG_COVER_Y0 = 15;
    private static final int TAG_COVER_Y1 = 56;
    /** 页签：面板上缘之外；概览页信息行区（4 行 × 14 = 56，覆盖 16..72）。 */
    private static final int TABS_Y = -18;
    private static final int INFO_Y = 16;
    private static final int INFO_W = 162;
    private static final String PAGE_OVERVIEW = "overview";
    /** 浅底深字（0xE8E8E8 全废弃）。 */
    private static final int TEXT_MAIN = GLGuiColors.TEXT_MAIN;
    /** 路由器 accent（金，与 router.png 标题竖条同色）。 */
    private static final int ACCENT = GLGuiColors.ACCENT_GOLD;

    // GLSettingButton 外观注册表的模式标识
    private static final String SETTING_DIRECTION = "router.direction";
    private static final String SETTING_TRANSFER_MODE = "router.transfer_mode";
    private static final String SETTING_FILTER_MODE = "router.filter_mode";
    private static final String SETTING_LIST_TYPE = "router.list_type";
    private static final String SETTING_NBT = "router.ignore_nbt";
    private static final String SETTING_DURABILITY = "router.ignore_durability";

    private GLIconTabs tabs;
    private GLInfoRows infoRows;
    private GLIconStrip iconStrip;
    private GLSettingButton directionBtn, transferBtn, filterModeBtn, listTypeBtn, nbtBtn, durabilityBtn;
    private net.minecraft.client.gui.components.EditBox tagInput;
    /** P-10：编辑中的 tag 下标（-1 = 非编辑态）。 */
    private int editingIndex = -1;
    /** 当前页：概览（纯展示）或介质过滤视图（物品/流体/气体）。 */
    private String page = PAGE_OVERVIEW;

    public RouterScreen(RouterMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // 页签：概览/物品/流体/气体（sprite 16/13/14/15，icons.png 二期新增）。
        this.tabs = new GLIconTabs(this.leftPos + 7, this.topPos + TABS_Y, List.of(
                new GLIconTabs.Tab(PAGE_OVERVIEW, 16,
                        Component.translatable("gui.general_logistics.tab.overview")),
                new GLIconTabs.Tab("item", 13,
                        Component.translatable("gui.general_logistics.type.item")),
                new GLIconTabs.Tab("fluid", 14,
                        Component.translatable("gui.general_logistics.type.fluid")),
                new GLIconTabs.Tab("gas", 15,
                        Component.translatable("gui.general_logistics.type.gas"))),
                PAGE_OVERVIEW, ACCENT);

        // 概览信息行（纯展示组件，renderBg 手动渲染）。
        this.infoRows = new GLInfoRows(this.leftPos + 7, this.topPos + INFO_Y, INFO_W);

        // P-10/X30：tagInput 初始化（仅过滤视图 tag 模式可见）。
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos,
                () -> !"overview".equals(this.page) && this.menu.getFilterMode() == 1,
                TAG_INPUT_Y, TAG_INPUT_W);
        this.addRenderableWidget(this.tagInput);

        registerAppearances();
        this.iconStrip = new GLIconStrip(this.leftPos + 7, this.topPos + STRIP_Y, STRIP_W);
        this.directionBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_DIRECTION, this.menu.getDirection(), new int[]{0, 1},
                        b -> {
                            this.menu.setDirection(b.getCurrentValue());
                            syncPageUi();
                        })));
        // 2026-11-23：传输模式 3(均分+逐台灌满)/4(槽缓存试验变体) 属实验档位，
        // 仅 debug 开关打开时进循环；正式环境只暴露稳定档 0/1/2。
        final int[] transferModes = com.tqls.starplan.StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()
                ? new int[]{0, 1, 2, 3, 4}
                : new int[]{0, 1, 2};
        int initialMode = this.menu.getTransferMode();
        if (!containsMode(transferModes, initialMode)) {
            // 存档里残留实验档（debug 关闭时）：规整回稳定档 0，避免按钮初始值落在循环外。
            initialMode = 0;
            this.menu.setTransferMode(0);
        }
        this.transferBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_TRANSFER_MODE, initialMode,
                        transferModes,
                        b -> {
                            this.menu.setTransferMode(b.getCurrentValue());
                            syncPageUi();
                        })));
        this.filterModeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FILTER_MODE, this.menu.getFilterMode(), new int[]{0, 1},
                        b -> {
                            this.menu.setFilterMode(b.getCurrentValue());
                            syncPageUi();
                        })));
        this.listTypeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_LIST_TYPE, this.menu.isBlacklist() ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.menu.setBlacklist(b.getCurrentValue() == 1);
                        })));
        this.nbtBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_NBT, this.menu.isIgnoreNbt() ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.menu.setIgnoreNbt(b.getCurrentValue() == 1);
                        })));
        this.durabilityBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_DURABILITY, this.menu.isIgnoreDurability() ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.menu.setIgnoreDurability(b.getCurrentValue() == 1);
                        })));

        syncPageUi();
    }

    /**
     * AE2 蓝本的 (模式, 值) → (图标, tooltip) 注册表。方向 2 态（sprite 17/18 二期新增）、
     * 传输模式 5 态（0/1/2 复用一期 8/10/11，3/4 用一期预留的 12 灌满 / 9 槽缓存）、
     * 过滤四开关复用一期 0..7。重复注册幂等。
     */
    private static void registerAppearances() {
        Component hint = Component.translatable("gui.general_logistics.setting.cycle_hint")
                .withStyle(ChatFormatting.GRAY);
        GLSettingButton.register(SETTING_DIRECTION, 0, 17,
                Component.translatable("gui.general_logistics.setting.direction"),
                Component.translatable("gui.general_logistics.direction.input"),
                Component.translatable("gui.general_logistics.tip.direction.input").withStyle(ChatFormatting.GRAY),
                hint);
        GLSettingButton.register(SETTING_DIRECTION, 1, 18,
                Component.translatable("gui.general_logistics.setting.direction"),
                Component.translatable("gui.general_logistics.direction.output"),
                Component.translatable("gui.general_logistics.tip.direction.output").withStyle(ChatFormatting.GRAY),
                hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 0, 8,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.round_robin"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 1, 10,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.nearest"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 2, 11,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.farthest"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 3, 12,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.balanced_fill"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 4, 9,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.slot_cache"), hint);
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
    }

    private static String typeKey(int type) {
        return switch (type) {
            case 1 -> "gui.general_logistics.type.fluid";
            case 2 -> "gui.general_logistics.type.gas";
            default -> "gui.general_logistics.type.item";
        };
    }

    private static int typeOf(String tabId) {
        return switch (tabId) {
            case "fluid" -> 1;
            case "gas" -> 2;
            default -> 0;
        };
    }

    /**
     * 页面/方向/传输模式变化后的统一同步：过滤视图镜像刷新、按钮图标与可见性
     * （概览页隐藏 4 枚过滤开关，保留方向/传输模式入口）、tag 编辑态清空
     * （P-10 防残留）、概览信息行重建。
     */
    private void syncPageUi() {
        boolean filterPage = !PAGE_OVERVIEW.equals(this.page);
        // 过滤视图镜像（menu.setDirection/setType 的存旧载新已生效）。
        this.filterModeBtn.setCurrentValue(this.menu.getFilterMode());
        this.listTypeBtn.setCurrentValue(this.menu.isBlacklist() ? 1 : 0);
        this.nbtBtn.setCurrentValue(this.menu.isIgnoreNbt() ? 1 : 0);
        this.durabilityBtn.setCurrentValue(this.menu.isIgnoreDurability() ? 1 : 0);
        this.directionBtn.setCurrentValue(this.menu.getDirection());
        this.transferBtn.setCurrentValue(this.menu.getTransferMode());
        // 概览页隐藏过滤四开关（方向/传输模式全页可操作）。
        this.filterModeBtn.visible = filterPage;
        this.listTypeBtn.visible = filterPage;
        this.nbtBtn.visible = filterPage;
        this.durabilityBtn.visible = filterPage;
        // tag 编辑态清空：仅过滤视图 tag 模式可见。
        GLTagEditor.syncVisible(this.tagInput, filterPage && this.menu.getFilterMode() == 1);
        this.tagInput.setValue("");
        this.editingIndex = -1;
        rebuildInfoRows();
    }

    /** 概览信息行重建（数据全来自 RouterMenu 现有 getter / machinesTag 统计）。 */
    private void rebuildInfoRows() {
        this.infoRows.clear();
        this.infoRows.addRow(
                Component.translatable("gui.general_logistics.info.direction"),
                Component.translatable(this.menu.getDirection() == 0
                        ? "gui.general_logistics.direction.input"
                        : "gui.general_logistics.direction.output"));
        this.infoRows.addRow(
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable(transferModeLabel(this.menu.getTransferMode())));
        // 2026-11-22 修正口径：Machines 列表含全部邻接方块（无能力装饰块也计入），
        // 「已连接机器」按物流能力位（物品|流体|化学）过滤——与玩家预期的 256 台口径一致。
        this.infoRows.addRow(
                Component.translatable("gui.general_logistics.info.machines"),
                Component.literal(String.valueOf(
                        this.menu.getMachineCountByCaps(
                                RouterNetwork.CAP_ITEM | RouterNetwork.CAP_FLUID | RouterNetwork.CAP_CHEMICAL))));
        this.infoRows.addRow(
                Component.translatable("gui.general_logistics.info.routers"),
                Component.literal(String.valueOf(this.menu.getRouterCount())));
    }

    /** 值是否在允许档位数组内（debug 门控用）。 */
    private static boolean containsMode(int[] modes, int v) {
        for (int m : modes) {
            if (m == v) {
                return true;
            }
        }
        return false;
    }

    private static String transferModeLabel(int mode) {        return switch (mode) {
            case 1 -> "gui.general_logistics.mode.nearest";
            case 2 -> "gui.general_logistics.mode.farthest";
            case 3 -> "gui.general_logistics.mode.balanced_fill";
            case 4 -> "gui.general_logistics.mode.slot_cache";
            default -> "gui.general_logistics.mode.round_robin";
        };
    }

    /** 页签切换：过滤页走 menu.setType 存旧载新；概览页不动菜单（纯展示）。 */
    private void switchPage(String id) {
        if (PAGE_OVERVIEW.equals(id)) {
            this.page = PAGE_OVERVIEW;
        } else {
            this.menu.setType(typeOf(id));
            this.page = id;
        }
        // 2026-11-22：概览页过滤槽失活（Menu 侧 isActive 联动，不渲染不可点）。
        this.menu.overviewPage = PAGE_OVERVIEW.equals(this.page);
        this.tabs.setSelected(id);
        syncPageUi();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交——共享助手（editingIndex≥0 走 editTag，否则 addTag，当前视图 menu）。
        boolean tagMode = !PAGE_OVERVIEW.equals(this.page) && this.menu.getFilterMode() == 1;
        Integer next = GLTagEditor.handleTagEnter(tagMode, this.tagInput, keyCode, this.editingIndex, this.menu);
        if (next != null) {
            this.editingIndex = next;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 页签命中（先于槽位，页签在面板外无冲突）。
        int tab = this.tabs.tabAt(mouseX, mouseY);
        if (tab >= 0) {
            switchPage(this.tabs.getId(tab));
            return true;
        }
        boolean filterPage = !PAGE_OVERVIEW.equals(this.page);
        // 2026-11-28 介质标记路径：流体/气体页手持罐 → 录介质。
        // 此前本屏只有物品路径，导致流体/气体页无论拿什么都标不进去（用户实测）。
        // 与 PipeScreen 同构：先走介质路径（已标记则清除），未命中再落物品路径。
        // 路径分流：只有流体/气体页才走介质路径——物品页若也走，手持「装流体的桶」
        // 会被 resolve 成 FluidStack 并吞掉事件（setGhostFluid 被页门禁拒），桶就标不进去。
        int mediaType = this.menu.getMediaType();
        boolean mediaPage = mediaType == 1 || mediaType == 2;
        boolean itemPage = mediaType == 0;
        if (filterPage && mediaPage && this.menu.getFilterMode() == 0
                && GhostContainerResolver.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                        this.leftPos, this.topPos, this.menu::setGhostFluid, this.menu::setGhostChem,
                        new GhostContainerResolver.ToggleSink() {
                            @Override
                            public boolean hasGhost(int realIndex) {
                                return RouterScreen.this.menu.hasGhost(realIndex);
                            }

                            @Override
                            public void clearGhost(int realIndex) {
                                RouterScreen.this.menu.setGhostItem(realIndex,
                                        net.minecraft.world.item.ItemStack.EMPTY);
                            }
                        },
                        this.menu.getCarried(), FILTER_Y, GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS, 0)) {
            return true;
        }
        // 问题1：幽灵过滤槽原版点击标记（过滤视图列表模式；EMI 环境必需）。
        // 2026-11-28 交互简化为 toggle：有标记→清除、无标记→写入手持物，不分左右键。
        if (filterPage && itemPage && this.menu.getFilterMode() == 0 && GLTagEditor.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos,
                new GLTagEditor.GhostSink() {
                    @Override
                    public void setGhostItem(int index, net.minecraft.world.item.ItemStack stack) {
                        RouterScreen.this.menu.setGhostItem(index, stack);
                    }

                    @Override
                    public boolean hasGhost(int index) {
                        return RouterScreen.this.menu.hasGhost(index);
                    }
                },
                this.menu.getCarried(), FILTER_Y,
                GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS, 0)) {
            return true;
        }
        // P-10：tag 列表点击（左键编辑 / 右键删除），先于 super 吞事件。
        if (filterPage && this.menu.getFilterMode() == 1) {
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
        // 9 参 blit 显式纹理尺寸（176×208）：7 参版本硬编码 256×256 基准（t1 定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
        // 容器组件（纯 Renderable，非控件）在 renderBg 手动渲染。
        this.tabs.render(gg, mouseX, mouseY, partialTick);
        this.iconStrip.render(gg, mouseX, mouseY, partialTick);
        if (PAGE_OVERVIEW.equals(this.page)) {
            // 概览页：面板色盖板覆盖 PNG 槽底格（过滤槽已 isActive=false 不渲染），
            // 信息行行底（不透明 CONTENT）叠于其上。
            int gx = (this.width - this.imageWidth) / 2;
            int gy = (this.height - this.imageHeight) / 2;
            gg.fill(gx + 7, gy + TAG_COVER_Y0, gx + 7 + STRIP_W, gy + TAG_COVER_Y1,
                    0xFF000000 | GLGuiColors.PANEL);
            this.infoRows.render(gg, mouseX, mouseY, partialTick);
        } else if (this.menu.getFilterMode() == 1) {
            // 过滤视图标签模式：面板色盖板遮住 PNG 静态过滤槽槽底。
            int gx = (this.width - this.imageWidth) / 2;
            int gy = (this.height - this.imageHeight) / 2;
            gg.fill(gx + 7, gy + TAG_COVER_Y0, gx + 7 + STRIP_W, gy + TAG_COVER_Y1,
                    0xFF000000 | GLGuiColors.PANEL);
        }
        // 2026-11-28 补 ghost 自绘层：流体/化学 ghost 无 ItemStack 镜像（装不下），
        // 必须自绘才看得见（物品 ghost 仍交给 vanilla 槽位）。
        // 此前本屏缺这一层，导致流体/气体页标记成功后界面上什么都不显示。
        if (!PAGE_OVERVIEW.equals(this.page) && this.menu.getFilterMode() == 0) {
            GLGhostRenderer.drawGrid(gg, this.menu::getGhost, x, y, FILTER_Y,
                    GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS);
        }
        // 槽内物品由 AbstractContainerScreen.render 统一渲染；此处切勿再手动画 slot。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // AE2 浅灰紫：浅底深字 #2F2F3A（设计方案 §6-9，0xE8E8E8 全废弃）。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, TEXT_MAIN, false);
        gg.drawString(this.font, this.playerInventoryTitle, 8, INVENTORY_LABEL_Y, TEXT_MAIN, false);
        // 页签 / 图标条按钮 tooltip：图标即状态，hover 即显（隐藏的按钮不画）。
        // 2026-11-22 修复 tooltip 错位：renderLabels 在 GUI 局部坐标系执行，
        // mouseX/mouseY 是屏幕绝对坐标——tooltip 渲染必须换算回局部（减 leftPos/topPos），
        // 否则坐标被二次偏移（截图实证：tooltip 出现在鼠标位置+GUI 偏移处）。
        int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
        // 页签 tooltip：GLIconTabs 内部存绝对屏坐标，命中测试必须用绝对 mouse；
        // 渲染在局部系（renderLabels 已 translate）——命中与渲染分开用坐标。
        Component tabTip = this.tabs.tooltipAt(mouseX, mouseY);
        if (tabTip != null) {
            gg.renderTooltip(this.font, tabTip, lmX, lmY);
        }
        for (GLSettingButton b : this.iconStrip.getButtons()) {
            if (b.visible && b.isHovered()) {
                gg.renderComponentTooltip(this.font, b.getTooltipMessage(), lmX, lmY);
            }
        }
        // P-10：过滤视图 tag 列表（深字、4 行上限）+ 悬停行提示。
        if (!PAGE_OVERVIEW.equals(this.page) && this.menu.getFilterMode() == 1) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos,
                    this.editingIndex, TAG_LIST_Y, TEXT_MAIN, TAG_LIST_MAX_ROWS);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), TAG_LIST_MAX_ROWS), TAG_LIST_Y);
            if (hit >= 0) {
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        lmX, lmY);
            }
        }
    }

    @Override
    public void onClose() {
        // 步骤 4.9：路由器 GUI 回写链——RouterMenu.buildConfig() 产出
        // {Dir,Type,InputMode,OutputMode,Filters,Config} 六视图全集，服务端 1.8 守卫
        // 在 SyncRouterPacket.handle 内。必须在 super.onClose() 之前发（vanilla 先发
        // ContainerClose 包，removed() 里发会被 GUI 归属校验拒收）。
        PacketDistributor.sendToServer(new SyncRouterPacket(menu.getPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 死亡/服务端强关等旁路路径不在此回传（同 PipeScreen.removed 语义）。
    }
}
