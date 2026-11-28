package com.tqls.starplan.generallogistics.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.generallogistics.client.gui.components.GLGhostRenderer;
import com.tqls.starplan.generallogistics.client.gui.components.GLGuiColors;
import com.tqls.starplan.generallogistics.client.gui.components.GLIconStrip;
import com.tqls.starplan.generallogistics.client.gui.components.GLScrollbar;
import com.tqls.starplan.generallogistics.client.gui.components.GLSettingButton;
import com.tqls.starplan.generallogistics.client.gui.components.GLStatusLine;
import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncRouterPacket;
import com.tqls.starplan.generallogistics.network.SwitchManagerChannelPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线频道配置屏（三期 AE2 风格重设计，设计方案 v3 §5.5，176×208 浅灰紫，accent 紫）：
 * <ul>
 *   <li>顶部窄箭头页导航（◄ 频道 ►，图标化 16×12 深色按钮，icons.png 左/右箭头 sprite），
 *       保留 {@link SwitchManagerChannelPacket} 服务端换页协议（openChannelGui 重开 GUI，
 *       重开前的 {@link #onClose()} 整包回传保存当前页编辑——时序自洽）；</li>
 *   <li>{@link GLIconStrip}（背包正上方 6 枚 {@link GLSettingButton} 循环）：介质 0..2、
 *       黑白名单、NBT、耐久、过滤模式、Faces 展开——全部两态/多态专属图标 + hover 即显
 *       （AE2 SettingToggleButton 蓝本）；传输模式 validValues = {0,1,2}：服务端
 *       {@code applyChannelConfig} 按 {@code Math.min(2, Mode)} 钳三值（无线频道只露
 *       均分/最近/最远，与一期 PipeScreen 限 0..2 同款决策，不露 Router 的 3/4）；</li>
 *   <li>主体：过滤槽 8×2 @(8,16)（{@link WirelessChannelMenu#SLOT_COUNT} 27→16，
 *       ghost 序列化兼容截断）、tag 编辑（{@link GLTagEditor}，标签模式盖板遮槽）、
 *       Faces 绑定面行条目（展开时盖板遮槽，抽出橙点 / 输出蓝点）；</li>
 *   <li>状态行 {@link GLStatusLine} @55：频道号 + 抽出 x · 输出 y（Faces 统计）；
 *       标签模式 / Faces 展开时让位（tag 输入框 / 行条目占据同一带位）。</li>
 * </ul>
 *
 * <p>回写链不变：{@link #onClose()} 在 super 之前整包回传 {@link SyncRouterPacket}
 * → {@code applyChannelConfig}（五道守卫 + PipeFilter.loadPartial）；{@link #removed()}
 * 不回传（旁路关闭归属校验拒收）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class WirelessChannelScreen extends FitContainerScreen<WirelessChannelMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless_channel.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 208;
    /** 布局常量（与 WirelessChannelMenu 槽位 / wireless_channel.png 三处同步）。 */
    private static final int FILTER_Y = 16;
    private static final int STRIP_Y = 74;
    private static final int STRIP_W = 162;
    private static final int INVENTORY_LABEL_Y = GUI_HEIGHT - 94; // 114
    private static final int TAG_LIST_Y = 16;
    private static final int TAG_LIST_MAX_ROWS = 4;
    private static final int TAG_INPUT_Y = 57;
    private static final int TAG_INPUT_W = 160;
    /** 标签模式 / Faces 展开盖板：遮住 PNG 静态过滤槽槽底（槽区 16..52 + 描边缓冲）。 */
    private static final int COVER_Y0 = 15;
    private static final int COVER_Y1 = 56;
    /** Faces 行条目：行底 12px + 1px 间隙，3 行上限（更多走汇总提示）。 */
    private static final int FACE_ROW_H = 13;
    private static final int FACE_MAX_ROWS = 3;
    /**
     * 面行条目宽度（2026-11-28）：比 STRIP_W(162) 窄 14px，右侧给滚动条滑块(12px) + 2px 间隙。
     * 改这个值必须同步 {@code facesScrollbar} 的 x 坐标（= 7 + FACE_ROW_W + 2）。
     */
    private static final int FACE_ROW_W = STRIP_W - 14;
    /** 抽出橙点 / 输出蓝点（设计方案 §5.5 线框）。 */
    private static final int FACE_EXTRACT_DOT = 0xE8A33D;
    private static final int FACE_OUTPUT_DOT = 0x4A9CED;
    /** 浅底深字（0xE8E8E8 全废弃）。 */
    private static final int TEXT_MAIN = GLGuiColors.TEXT_MAIN;
    /** 无线频道 accent（紫，与 wireless_channel.png 标题竖条同色）。 */
    private static final int ACCENT = GLGuiColors.ACCENT_PURPLE;

    // GLSettingButton 外观注册表的模式标识
    private static final String SETTING_MEDIA = "channel.media";
    private static final String SETTING_TRANSFER_MODE = "channel.transfer_mode";
    private static final String SETTING_FILTER_MODE = "channel.filter_mode";
    private static final String SETTING_LIST_TYPE = "channel.list_type";
    private static final String SETTING_NBT = "channel.ignore_nbt";
    private static final String SETTING_DURABILITY = "channel.ignore_durability";
    private static final String SETTING_FACES = "channel.faces";

    private GLIconStrip iconStrip;
    private GLStatusLine statusLine;
    private GLSettingButton mediaBtn, transferBtn, filterModeBtn, listTypeBtn, nbtBtn, durabilityBtn, facesBtn;
    private ArrowButton prevBtn, nextBtn;
    private net.minecraft.client.gui.components.EditBox tagInput;
    private int editingIndex = -1;
    /** Faces 只读清单展开开关（GLSettingButton 两态，展开时盖板遮槽显示行条目）。 */
    private boolean showFaces = false;
    /**
     * 面列表滚动条（方案 B，2026-11-28）：面可绑定 256 个，远超面板可显示的 3 行，
     * 必须能滚动查看全部。滚动状态由组件自持，本类只用 getCurrentScroll() 决定渲染哪一段。
     */
    private GLScrollbar facesScrollbar;

    public WirelessChannelScreen(WirelessChannelMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // 顶部窄箭头页导航（保留服务端 SwitchManagerChannelPacket 换页协议）。
        this.prevBtn = this.addRenderableWidget(new ArrowButton(this.leftPos + 8, this.topPos + 4, 10,
                Component.translatable("gui.general_logistics.channel_prev"),
                b -> PacketDistributor.sendToServer(new SwitchManagerChannelPacket(
                        this.menu.getManagerPos(), ((this.menu.getChannel() - 2 + 64) % 64) + 1))));
        this.nextBtn = this.addRenderableWidget(new ArrowButton(this.leftPos + 152, this.topPos + 4, 11,
                Component.translatable("gui.general_logistics.channel_next"),
                b -> PacketDistributor.sendToServer(new SwitchManagerChannelPacket(
                        this.menu.getManagerPos(), (this.menu.getChannel() % 64) + 1))));

        // P-10：tagInput（仅标签模式且 Faces 未展开时可见）。
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos,
                () -> this.menu.getFilterMode() == 1 && !this.showFaces, TAG_INPUT_Y, TAG_INPUT_W);
        this.addRenderableWidget(this.tagInput);

        registerAppearances();
        this.iconStrip = new GLIconStrip(this.leftPos + 7, this.topPos + STRIP_Y, STRIP_W);
        this.mediaBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_MEDIA, this.menu.getItemType(), new int[]{0, 1, 2},
                        b -> this.menu.setType(b.getCurrentValue()))));
        this.transferBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_TRANSFER_MODE, this.menu.getTransferMode(), new int[]{0, 1, 2},
                        b -> this.menu.setTransferMode(b.getCurrentValue()))));
        this.filterModeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FILTER_MODE, this.menu.getFilterMode(), new int[]{0, 1},
                        b -> {
                            this.menu.setFilterMode(b.getCurrentValue());
                            syncPageUi();
                        })));
        this.listTypeBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_LIST_TYPE, this.menu.isBlacklist() ? 1 : 0, new int[]{0, 1},
                        b -> this.menu.setBlacklist(b.getCurrentValue() == 1))));
        this.nbtBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_NBT, this.menu.isIgnoreNbt() ? 1 : 0, new int[]{0, 1},
                        b -> this.menu.setIgnoreNbt(b.getCurrentValue() == 1))));
        this.durabilityBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_DURABILITY, this.menu.isIgnoreDurability() ? 1 : 0, new int[]{0, 1},
                        b -> this.menu.setIgnoreDurability(b.getCurrentValue() == 1))));
        this.facesBtn = this.addRenderableWidget(this.iconStrip.addButton(
                new GLSettingButton(SETTING_FACES, this.showFaces ? 1 : 0, new int[]{0, 1},
                        b -> {
                            this.showFaces = b.getCurrentValue() == 1;
                            syncPageUi();
                        })));

        this.statusLine = new GLStatusLine(this.leftPos + 7, this.topPos + 55, STRIP_W);
        // 面列表滚动条：贴在面板右内侧，与面行条目同高（FILTER_Y 起，3 行高度）。
        // 2026-11-28 修重叠：行条目收窄到 FACE_ROW_W，滑块放在其右侧留 2px 间隙
        // （原先把滑块压在行条目上，文字「west」与滑块重叠）。
        this.facesScrollbar = new GLScrollbar(
                this.leftPos + 7 + FACE_ROW_W + 2,
                this.topPos + FILTER_Y,
                FACE_MAX_ROWS * FACE_ROW_H);
        this.facesScrollbar.setVisible(false);
        syncPageUi();
    }

    /**
     * AE2 蓝本 (模式, 值) → (图标, tooltip) 注册表。介质/传输模式复用一期 13/14/15、8/10/11，
     * 过滤四开关复用一期 0..7，Faces 两态用三期新增 20/21。重复注册幂等。
     */
    private static void registerAppearances() {
        Component hint = Component.translatable("gui.general_logistics.setting.cycle_hint")
                .withStyle(ChatFormatting.GRAY);
        GLSettingButton.register(SETTING_MEDIA, 0, 13,
                Component.translatable("gui.general_logistics.setting.media"),
                Component.translatable("gui.general_logistics.type.item"), hint);
        GLSettingButton.register(SETTING_MEDIA, 1, 14,
                Component.translatable("gui.general_logistics.setting.media"),
                Component.translatable("gui.general_logistics.type.fluid"), hint);
        GLSettingButton.register(SETTING_MEDIA, 2, 15,
                Component.translatable("gui.general_logistics.setting.media"),
                Component.translatable("gui.general_logistics.type.gas"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 0, 8,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.round_robin"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 1, 10,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.nearest"), hint);
        GLSettingButton.register(SETTING_TRANSFER_MODE, 2, 11,
                Component.translatable("gui.general_logistics.transfer_mode"),
                Component.translatable("gui.general_logistics.mode.farthest"), hint);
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
        GLSettingButton.register(SETTING_FACES, 0, 20,
                Component.translatable("gui.general_logistics.bound_faces"),
                Component.translatable("gui.general_logistics.faces.collapsed"), hint);
        GLSettingButton.register(SETTING_FACES, 1, 21,
                Component.translatable("gui.general_logistics.bound_faces"),
                Component.translatable("gui.general_logistics.faces.expanded"), hint);
    }

    /** 模式变化后的统一同步：按钮图标镜像、tag 编辑态清空、状态行文本重建。 */
    private void syncPageUi() {
        this.facesBtn.setCurrentValue(this.showFaces ? 1 : 0);
        // 面列表页：只翻 isActive() 标志让 16 格自动隐藏（不动 menu.slots，
        // 否则两端槽数不一致 → ContainerSetSlot 下标错位 → 背包错位并断连）。
        this.menu.setFacesPageActive(this.showFaces);
        // 面列表滚动条：仅面列表页可见；范围 = [0, 总数-可见行数]，步长 = 可见行数（滚轮翻 3 行）。
        if (this.facesScrollbar != null) {
            this.facesScrollbar.setVisible(this.showFaces);
            int total = this.showFaces ? faceEntries().size() : 0;
            this.facesScrollbar.setRange(0, Math.max(0, total - FACE_MAX_ROWS), FACE_MAX_ROWS);
        }
        boolean tagMode = this.menu.getFilterMode() == 1 && !this.showFaces;
        GLTagEditor.syncVisible(this.tagInput, tagMode);
        this.tagInput.setValue("");
        this.editingIndex = -1;
        // 状态行：标签模式让位给 tag 输入框（y55 深带），Faces 展开让位给行条目。
        boolean statusVisible = this.menu.getFilterMode() != 1 && !this.showFaces;
        this.statusLine.setVisible(statusVisible);
        if (statusVisible) {
            int[] counts = countFaces();
            this.statusLine.setText(Component.translatable(
                    "gui.general_logistics.channel_status_summary",
                    this.menu.getChannel(), counts[0], counts[1]));
        }
    }

    /** Faces 统计：{抽出数, 输出数}（状态行「频道 N · 抽出 x · 输出 y」）。 */
    private int[] countFaces() {
        int extract = 0, output = 0;
        // 同 faceEntries()：Faces 是 ListTag，必须 getList 按索引读（原 getCompound 恒空，
        // 导致状态行的「抽出 x · 输出 y」也一直是 0 · 0）。
        var faces = this.menu.getConfig().getList("Faces", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < faces.size(); i++) {
            var entry = faces.getCompound(i);
            if (entry.isEmpty()) {
                continue;
            }
            if (entry.getBoolean("E")) {
                extract++;
            } else {
                output++;
            }
        }
        return new int[]{extract, output};
    }

    /** Faces 行条目（方向 + 坐标 + 侧面，供行条目渲染与文字层）。 */
    private record FaceEntry(boolean extract, String pos, String side) {
    }

    private List<FaceEntry> faceEntries() {
        List<FaceEntry> rows = new ArrayList<>();
        // Faces 的真相类型是 ListTag（写入端 WirelessManagerTileEntity.facesTag 用
        // `ListTag faces = new ListTag(); faces.add(compound)`），必须用 getList 按索引取。
        // 2026-11-28 修复：此前用 getCompound("Faces").getCompound("0"/"1"/...) 按复合表键读，
        // ListTag 不是 CompoundTag → getCompound 恒返回空 CompoundTag → size()=0 → rows 恒空，
        // 表现为「面其实已绑定且功能正常，但界面永远显示暂无绑定面」。
        var faces = this.menu.getConfig().getList("Faces", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < faces.size(); i++) {
            var entry = faces.getCompound(i);
            if (entry.isEmpty()) {
                continue;
            }
            String pos = net.minecraft.core.BlockPos.of(entry.getLong("P")).toShortString();
            rows.add(new FaceEntry(entry.getBoolean("E"), pos, entry.getString("S")));
        }
        return rows;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // P-10：Enter 提交——共享助手（editingIndex≥0 走 editTag，否则 addTag）。
        boolean tagMode = this.menu.getFilterMode() == 1 && !this.showFaces;
        Integer next = GLTagEditor.handleTagEnter(tagMode, this.tagInput, keyCode, this.editingIndex, this.menu);
        if (next != null) {
            this.editingIndex = next;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 面列表滚动条优先（方案 B）：点击滑块开始拖拽，点滑块上下方翻页。
        // 组件用 GUI 绝对坐标（与 GLStatusLine 一致），onGuiClick 收到的已是绝对坐标，直接用。
        if (this.showFaces && this.facesScrollbar != null
                && this.facesScrollbar.onMouseDown(mouseX, mouseY, button)) {
            return true;
        }
        // 2026-11-28 介质标记路径：流体/气体页手持罐 → 录介质。
        // 此前本屏只有物品路径，导致流体/气体页无论拿什么都标不进去（用户实测）。
        // 与 PipeScreen 同构：先走介质路径（已标记则清除），未命中再落物品路径。
        // 路径分流：只有流体/气体页才走介质路径——物品页若也走，手持「装流体的桶」
        // 会被 resolve 成 FluidStack 并吞掉事件（setGhostFluid 被页门禁拒），桶就标不进去。
        int mediaType = this.menu.getMediaType();
        boolean mediaPage = mediaType == 1 || mediaType == 2;
        boolean itemPage = mediaType == 0;
        if (mediaPage && this.menu.getFilterMode() == 0 && !this.showFaces
                && GhostContainerResolver.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                        this.leftPos, this.topPos, this.menu::setGhostFluid, this.menu::setGhostChem,
                        new GhostContainerResolver.ToggleSink() {
                            @Override
                            public boolean hasGhost(int realIndex) {
                                return WirelessChannelScreen.this.menu.hasGhost(realIndex);
                            }

                            @Override
                            public void clearGhost(int realIndex) {
                                WirelessChannelScreen.this.menu.setGhostItem(realIndex,
                                        net.minecraft.world.item.ItemStack.EMPTY);
                            }
                        },
                        this.menu.getCarried(), FILTER_Y, GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS, 0)) {
            return true;
        }
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的录入通道）。
        // 2026-11-28 交互简化为 toggle：有标记→清除、无标记→写入手持物，不分左右键。
        if (itemPage && this.menu.getFilterMode() == 0 && !this.showFaces
                && GLTagEditor.handleGhostSlotClickScrolled(mouseX, mouseY, button,
                this.leftPos, this.topPos,
                new GLTagEditor.GhostSink() {
                    @Override
                    public void setGhostItem(int index, net.minecraft.world.item.ItemStack stack) {
                        WirelessChannelScreen.this.menu.setGhostItem(index, stack);
                    }

                    @Override
                    public boolean hasGhost(int index) {
                        return WirelessChannelScreen.this.menu.hasGhost(index);
                    }
                },
                this.menu.getCarried(), FILTER_Y,
                GLTagEditor.GHOST_COLS, GLTagEditor.GHOST_ROWS, 0)) {
            return true;
        }
        // 标签模式：点击已有 tag 编辑（左键）/ 删除（右键）。
        if (this.menu.getFilterMode() == 1 && !this.showFaces) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), TAG_LIST_MAX_ROWS), TAG_LIST_Y);
            if (hit >= 0) {
                if (button == 1) {
                    this.menu.removeTag(hit);
                    if (this.editingIndex == hit) {
                        this.editingIndex = -1;
                        this.tagInput.setValue("");
                    }
                } else {
                    this.editingIndex = hit;
                    this.tagInput.setValue(this.menu.getTags().get(hit));
                    this.tagInput.setFocused(true);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 面列表滚轮滚动（方案 B）：仅面列表页生效，且鼠标需在滚动条/列表区域内。
        // 组件用 GUI 绝对坐标，故经 toGuiX/toGuiY 换算（fitScale=1 时等价于原值）。
        if (this.showFaces && this.facesScrollbar != null && scrollY != 0) {
            double lx = toGuiX(mouseX);
            double ly = toGuiY(mouseY);
            // 命中区 = 面行条目区 + 右侧滑块区（滚轮在两者上任意处都有效）。
            boolean inList = ly >= this.topPos + FILTER_Y
                    && ly < this.topPos + FILTER_Y + FACE_MAX_ROWS * FACE_ROW_H
                    && lx >= this.leftPos + 7 && lx < this.leftPos + 7 + STRIP_W;
            if (inList && this.facesScrollbar.onMouseWheel(scrollY)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.facesScrollbar != null) {
            this.facesScrollbar.onMouseUp(button);
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        // 拖拽滑块（方案 B）：滚动条自己判断是否处于拖拽态，未拖拽时返回 false 透传。
        // 组件用 GUI 绝对坐标，故传 toGuiY 换算后的值。
        if (this.facesScrollbar != null
                && this.facesScrollbar.onMouseDrag(toGuiY(mouseY))) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
        // 滚动条长按翻页驱动（方案 B）：每帧检查是否需要重复翻页。
        if (this.facesScrollbar != null) {
            this.facesScrollbar.tick();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        // 9 参 blit 显式纹理尺寸（176×208）：7 参版本硬编码 256×256 基准（t1 定论）。
        gg.blit(TEXTURE, x, y, 0, 0, this.imageWidth, this.imageHeight, GUI_WIDTH, GUI_HEIGHT);
        // 容器组件（纯 Renderable，非控件）在 renderBg 手动渲染。
        this.iconStrip.render(gg, mouseX, mouseY, partialTick);
        this.statusLine.render(gg, mouseX, mouseY, partialTick);
        if (this.menu.getFilterMode() == 1 && !this.showFaces) {
            // 标签模式：面板色盖板遮住 PNG 静态过滤槽槽底。
            gg.fill(x + 7, y + COVER_Y0, x + 7 + STRIP_W, y + COVER_Y1, 0xFF000000 | GLGuiColors.PANEL);
        } else if (this.showFaces) {
            // Faces 展开：盖板 + 绑定面行条目（行底/状态点在此画，文字在 renderLabels）。
            gg.fill(x + 7, y + COVER_Y0, x + 7 + STRIP_W, y + COVER_Y1, 0xFF000000 | GLGuiColors.PANEL);
            List<FaceEntry> rows = faceEntries();
            // 滚动偏移（方案 B）：只渲染 [offset, offset+FACE_MAX_ROWS) 这一段。
            int offset = this.facesScrollbar == null ? 0 : this.facesScrollbar.getCurrentScroll();
            for (int i = 0; i < FACE_MAX_ROWS; i++) {
                int idx = offset + i;
                if (idx >= rows.size()) {
                    break;
                }
                int fy = y + FILTER_Y + i * FACE_ROW_H;
                gg.fill(x + 7, fy, x + 7 + FACE_ROW_W, fy + FACE_ROW_H - 1, 0xFF000000 | GLGuiColors.CONTENT);
                gg.renderOutline(x + 7, fy, FACE_ROW_W, FACE_ROW_H - 1, 0xFF000000 | GLGuiColors.SLOT_DARK);
                int dot = rows.get(idx).extract() ? FACE_EXTRACT_DOT : FACE_OUTPUT_DOT;
                gg.fill(x + 11, fy + 3, x + 16, fy + 8, 0xFF000000 | dot);
            }
            // 滚动条滑块（轨道由 PNG 背景烘焙，本类只画滑块）。
            if (this.facesScrollbar != null) {
                this.facesScrollbar.render(gg, mouseX, mouseY, partialTick);
            }
        }
        // 2026-11-28 补 ghost 自绘层：流体/化学 ghost 无 ItemStack 镜像（装不下），
        // 必须自绘才看得见（物品 ghost 仍交给 vanilla 槽位）。
        // 此前本屏缺这一层，导致流体/气体页标记成功后界面上什么都不显示。
        if (!this.showFaces && this.menu.getFilterMode() == 0) {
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
        // Faces 展开行条目文字（renderBg 已画行底与状态点；盖板遮槽，槽物品不会覆盖文字）。
        if (this.showFaces) {
            List<FaceEntry> rows = faceEntries();
            // 滚动偏移（方案 B）：与 renderBg 用同一个 offset，保证行底与文字对齐。
            int offset = this.facesScrollbar == null ? 0 : this.facesScrollbar.getCurrentScroll();
            for (int i = 0; i < FACE_MAX_ROWS; i++) {
                int idx = offset + i;
                if (idx >= rows.size()) {
                    break;
                }
                FaceEntry row = rows.get(idx);
                String dirText = Component.translatable(row.extract()
                        ? "gui.general_logistics.face_extract"
                        : "gui.general_logistics.face_output").getString();
                // 2026-11-28 修重叠：行条目收窄到 FACE_ROW_W（右侧让位滚动条），文字必须裁剪，
                // 否则长坐标+面名会溢出到滑块区（截图里「west」被滑块压住的同一类问题）。
                // 文本区 = [20, 7+FACE_ROW_W-2]，超出部分用 ... 截断。
                String full = dirText + " @" + row.pos() + " · " + row.side();
                int textMaxW = 7 + FACE_ROW_W - 2 - 20;
                String shown = this.font.width(full) <= textMaxW
                        ? full
                        : this.font.plainSubstrByWidth(full, textMaxW - this.font.width("...")) + "...";
                gg.drawString(this.font, shown,
                        20, FILTER_Y + i * FACE_ROW_H + 2, TEXT_MAIN, false);
            }
            // 2026-11-28：去掉「1-3 / 共 67 条」位置提示——滚动条滑块本身已表达位置与比例，
            // 该行既占空间又冗余（用户明确要求移除）。只在「一条面都没有」时保留空态提示。
            if (rows.isEmpty()) {
                gg.drawString(this.font,
                        Component.translatable("gui.general_logistics.faces_empty"),
                        20, FILTER_Y + 2, GLGuiColors.TEXT_SECONDARY, false);
            }
        }
        // 标签模式 tag 列表（深字、4 行上限）+ 悬停行提示。
        if (this.menu.getFilterMode() == 1 && !this.showFaces) {
            GLTagEditor.renderList(gg, this.font, this.menu.getTags(), this.leftPos, this.topPos,
                    this.editingIndex, TAG_LIST_Y, TEXT_MAIN, TAG_LIST_MAX_ROWS);
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), TAG_LIST_MAX_ROWS), TAG_LIST_Y);
            if (hit >= 0) {
                // 2026-11-22 tooltip 错位修复：renderLabels 是 GUI 局部坐标系，
                // tooltip 渲染必须用 mouseX-leftPos / mouseY-topPos（二期验收同款）。
                int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
                gg.renderTooltip(this.font,
                        Component.translatable("gui.general_logistics.tip.tag_row", this.menu.getTags().get(hit)),
                        lmX, lmY);
            }
        }
        // 箭头页导航 / 图标条按钮 tooltip：图标即状态，hover 即显（局部坐标规范同上）。
        int lmX = mouseX - this.leftPos, lmY = mouseY - this.topPos;
        this.prevBtn.renderTooltip(gg, this.font, lmX, lmY);
        this.nextBtn.renderTooltip(gg, this.font, lmX, lmY);
        for (GLSettingButton b : this.iconStrip.getButtons()) {
            if (b.visible && b.isHovered()) {
                gg.renderComponentTooltip(this.font, b.getTooltipMessage(), lmX, lmY);
            }
        }
    }

    @Override
    public void onClose() {
        // 关 GUI 时把整包配置发回服务端（SyncRouterPacket → applyChannelConfig）。
        // 必须在 super.onClose() 之前发送（GUI 归属校验时序，同 PipeScreen/RouterScreen）。
        PacketDistributor.sendToServer(new SyncRouterPacket(menu.getManagerPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 旁路关闭（死亡/服务端强关）不在此回传，配置保存走 onClose()（同 1.7d 时机语义）。
    }

    /**
     * 顶部窄箭头页导航按钮（样式图标化：#413F54 深色方块 + icons.png 左/右箭头 sprite
     * 采样缩画 10×10，AE2 设置按钮同款低存在感；tooltip 由宿主 renderLabels 绘制）。
     */
    private static final class ArrowButton extends net.minecraft.client.gui.components.Button {
        private final int spriteIndex;

        private ArrowButton(int x, int y, int spriteIndex, Component tooltip,
                            net.minecraft.client.gui.components.Button.OnPress onPress) {
            super(x, y, 16, 12, tooltip, onPress, net.minecraft.client.gui.components.Button.DEFAULT_NARRATION);
            this.spriteIndex = spriteIndex;
        }

        @Override
        protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            boolean hovered = mouseX >= this.getX() && mouseY >= this.getY()
                    && mouseX < this.getX() + this.width && mouseY < this.getY() + this.height;
            int bg = hovered ? GLGuiColors.mix(GLGuiColors.BUTTON_BG, GLGuiColors.HIGHLIGHT, 0.22F)
                    : GLGuiColors.BUTTON_BG;
            gg.fill(this.getX(), this.getY(), this.getX() + this.width, this.getY() + this.height,
                    0xFF000000 | bg);
            if (hovered) {
                gg.renderOutline(this.getX(), this.getY(), this.width, this.height,
                        0xFF000000 | GLGuiColors.HIGHLIGHT);
            }
            // 2026-11-23：icons.png 已废弃，改用简单文字箭头（prev 传 10=左 "<"，next 传 11=右 ">"）。
            String arrow = (this.spriteIndex == 10) ? "<" : ">";
            gg.drawCenteredString(net.minecraft.client.Minecraft.getInstance().font, arrow,
                    this.getX() + this.width / 2, this.getY() + (this.height - 8) / 2,
                    0xFF000000 | GLGuiColors.HIGHLIGHT);
        }

        /** 宿主 renderLabels 画 tooltip 的便捷入口（局部坐标由宿主换算后传入）。 */
        private void renderTooltip(GuiGraphics gg, net.minecraft.client.gui.Font font, int lmX, int lmY) {
            if (this.visible && this.isHovered()) {
                gg.renderTooltip(font, this.getMessage(), lmX, lmY);
            }
        }
    }
}
