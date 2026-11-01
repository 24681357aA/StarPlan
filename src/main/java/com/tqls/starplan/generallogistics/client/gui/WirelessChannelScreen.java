package com.tqls.starplan.generallogistics.client.gui;
import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import com.tqls.starplan.generallogistics.network.SyncRouterPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 无线频道配置 GUI（阶段 3 偏差 3 收尾，本任务补充项 1）。
 *
 * <p>回写链与 PipeScreen/UniversalPipeScreen 同款：{@link #onClose()} 在
 * {@code super.onClose()}（内部先发 ServerboundContainerClosePacket）<b>之前</b>
 * 把整包配置发回服务端——{@code SyncRouterPacket.handle} 的 GUI 归属校验要求
 * {@code player.containerMenu} 仍是本菜单，TCP 顺序保证本包先于关闭包被处理；
 * {@code removed()} 不回传（旁路关闭场景归属校验会拒收，见 t3/1.7d 的时机纠偏）。</p>
 *
 * <p>服务端消费：{@code SyncRouterPacket.handle}（五道守卫同款）→
 * {@code WirelessManagerTileEntity.applyChannelConfig(channel, cfg)}（本批补接的
 * 无线分支，与 Router 分支并列、互不穿透）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class WirelessChannelScreen extends FitContainerScreen<WirelessChannelMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("starplan", "textures/gui/wireless_channel.png");
    private static final int GUI_WIDTH = 176;
    private static final int GUI_HEIGHT = 208;

    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** A8：Faces 只读清单展示开关（原 payload 有 Faces 键但 GUI 零消费）。 */
    private boolean showFaces = false;
    private Button rrBtn, nearestBtn, farthestBtn;
    private Button modeBtn, sideBtn, ignoreNbtBtn, ignoreDurabilityBtn, tagAddBtn;
    private net.minecraft.client.gui.components.EditBox tagInput;
    private int editingIndex = -1;

    public WirelessChannelScreen(WirelessChannelMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = GUI_WIDTH;
        this.imageHeight = GUI_HEIGHT;
        // 读菜单现值（菜单构造已从服务端 payload 初始化，不再硬编码）
        this.type = menu.getItemType();
        this.transferMode = menu.getTransferMode();
        this.filterMode = menu.getFilterMode();
        this.blacklist = menu.isBlacklist();
        this.ignoreNbt = menu.isIgnoreNbt();
        this.ignoreDurability = menu.isIgnoreDurability();
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = (this.imageWidth - this.font.width(this.title)) / 2;

        // A8 观感修正（用户截图反馈）：全部控件收进贴图工具带（y176..199 两行），
        // 此前散在面板中部 y82/y98 压装饰标签线、工具带整条空置。布局：
        //   第一行 y176：prev(8) | 介质(47) | 绑定面(111) | next(232)
        //   第二行 y190：模式(47) | 黑白名单(111)
        Button prevBtn = Button.builder(Component.literal("<"), b -> {
            PacketDistributor.sendToServer(new com.tqls.starplan.generallogistics.network.SwitchManagerChannelPacket(
                    this.menu.getManagerPos(), ((this.menu.getChannel() - 2 + 64) % 64) + 1));
        }).bounds(this.leftPos + 8, this.topPos + 74, 16, 12).build();
        this.addRenderableWidget(prevBtn);

        // 遗留项 A8②：介质切换按钮（原 GUI 无任何介质切换 UI，Type 键死值恒 0）。
        Button typeBtn = Button.builder(typeLabel(), b -> {
            this.type = (this.type + 1) % 3;
            this.menu.setType(this.type);
            b.setMessage(typeLabel());
        }).bounds(this.leftPos + 32, this.topPos + 74, 52, 12).build();
        this.addRenderableWidget(typeBtn);

        // 遗留项 A8④：Faces 只读清单展开/收起按钮。
        Button facesBtn = Button.builder(
                Component.translatable("gui.general_logistics.bound_faces"),
                b -> this.showFaces = !this.showFaces)
                .bounds(this.leftPos + 92, this.topPos + 74, 56, 12).build();
        this.addRenderableWidget(facesBtn);

        Button nextBtn = Button.builder(Component.literal(">"), b -> {
            PacketDistributor.sendToServer(new com.tqls.starplan.generallogistics.network.SwitchManagerChannelPacket(
                    this.menu.getManagerPos(), (this.menu.getChannel() % 64) + 1));
        }).bounds(this.leftPos + 152, this.topPos + 74, 16, 12).build();
        this.addRenderableWidget(nextBtn);

        // 过滤模式（列表/标签）
        this.modeBtn = this.addRenderableWidget(Button.builder(modeLabel(), b -> {
            this.filterMode = (this.filterMode == 0) ? 1 : 0;
            this.menu.setFilterMode(this.filterMode);
            syncChannelMode();
        }).bounds(this.leftPos + 8, this.topPos + 86, 40, 12).build());
        // 黑白名单
        this.sideBtn = this.addRenderableWidget(Button.builder(sideLabel(), b -> {
            this.blacklist = !this.blacklist;
            this.menu.setBlacklist(this.blacklist);
            refreshChannelButtons();
        }).bounds(this.leftPos + 48, this.topPos + 86, 40, 12).build());
        // 忽略 NBT
        this.ignoreNbtBtn = this.addRenderableWidget(Button.builder(nbtLabel(), b -> {
            this.ignoreNbt = !this.ignoreNbt;
            this.menu.setIgnoreNbt(this.ignoreNbt);
            refreshChannelButtons();
        }).bounds(this.leftPos + 88, this.topPos + 86, 40, 12).build());
        // 忽略耐久
        this.ignoreDurabilityBtn = this.addRenderableWidget(Button.builder(durabilityLabel(), b -> {
            this.ignoreDurability = !this.ignoreDurability;
            this.menu.setIgnoreDurability(this.ignoreDurability);
            refreshChannelButtons();
        }).bounds(this.leftPos + 128, this.topPos + 86, 40, 12).build());

        // Tag 输入框 + 添加按钮（标签模式显示）
        this.tagInput = GLTagEditor.create(this.font, this.leftPos, this.topPos, () -> this.filterMode == 1, 99);
        this.addRenderableWidget(this.tagInput);
        this.tagAddBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.tag_add"),
                b -> {
                    if (this.tagInput != null && !this.tagInput.getValue().isEmpty()) {
                        if (this.menu.addTag(this.tagInput.getValue())) {
                            this.tagInput.setValue("");
                        }
                    }
                }).bounds(this.leftPos + 128, this.topPos + 104, 40, 16).build());
        refreshChannelButtons();

        // 传输模式：均分 / 最近优先 / 最远优先（参考版 WirelessChannelScreen 三 TAB，Menu 已有 transferMode）
        this.rrBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.round_robin"),
                b -> { this.transferMode = 0; this.menu.setTransferMode(0); refreshModeButtons(); })
                .bounds(this.leftPos + 8, this.topPos + 102, 52, 12).build());
        this.nearestBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.nearest"),
                b -> { this.transferMode = 1; this.menu.setTransferMode(1); refreshModeButtons(); })
                .bounds(this.leftPos + 60, this.topPos + 102, 52, 12).build());
        this.farthestBtn = this.addRenderableWidget(Button.builder(
                Component.translatable("gui.general_logistics.mode.farthest"),
                b -> { this.transferMode = 2; this.menu.setTransferMode(2); refreshModeButtons(); })
                .bounds(this.leftPos + 112, this.topPos + 102, 52, 12).build());
        refreshModeButtons();
    }

    private void refreshModeButtons() {
        if (this.rrBtn != null) this.rrBtn.setMessage(Component.literal(this.transferMode == 0 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.round_robin")));
        if (this.nearestBtn != null) this.nearestBtn.setMessage(Component.literal(this.transferMode == 1 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.nearest")));
        if (this.farthestBtn != null) this.farthestBtn.setMessage(Component.literal(this.transferMode == 2 ? "▶ " : "").append(Component.translatable("gui.general_logistics.mode.farthest")));
    }

    private void syncChannelMode() {
        if (this.filterMode != 1) {
            if (this.tagInput != null) {
                this.tagInput.setValue("");
            }
            this.editingIndex = -1;
        }
        refreshChannelButtons();
    }

    private void refreshChannelButtons() {
        if (this.modeBtn != null) this.modeBtn.setMessage(modeLabel());
        if (this.sideBtn != null) this.sideBtn.setMessage(sideLabel());
        if (this.ignoreNbtBtn != null) this.ignoreNbtBtn.setMessage(nbtLabel());
        if (this.ignoreDurabilityBtn != null) this.ignoreDurabilityBtn.setMessage(durabilityLabel());
        if (this.tagInput != null) GLTagEditor.syncVisible(this.tagInput, this.filterMode == 1);
        if (this.tagAddBtn != null) this.tagAddBtn.visible = this.filterMode == 1;
    }

    private Component nbtLabel() {
        return Component.translatable(this.ignoreNbt
                ? "gui.general_logistics.ignore_nbt" : "gui.general_logistics.enable_nbt");
    }

    private Component durabilityLabel() {
        return Component.translatable(this.ignoreDurability
                ? "gui.general_logistics.ignore_durability" : "gui.general_logistics.enable_durability");
    }

    private Component typeLabel() {
        return Component.translatable(switch (this.type) {
            case 1 -> "gui.general_logistics.type.fluid";
            case 2 -> "gui.general_logistics.type.gas";
            default -> "gui.general_logistics.type.item";
        });
    }

    private Component modeLabel() {
        return Component.translatable(this.filterMode == 0
                ? "gui.general_logistics.filter_mode.list" : "gui.general_logistics.filter_mode.tag");
    }

    private Component sideLabel() {
        return Component.translatable(this.blacklist
                ? "gui.general_logistics.blacklist" : "gui.general_logistics.whitelist");
    }

    protected boolean onGuiClick(double mouseX, double mouseY, int button) {
        // 问题1：幽灵过滤槽原版点击标记（列表模式；EMI 环境无 JEI 拖放的录入通道）。
        if (this.filterMode == 0 && GLTagEditor.handleGhostSlotClick(mouseX, mouseY, button,
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), 16)) {
            return true;
        }
        // 标签模式：点击已有 tag 编辑 / 右键删除
        if (this.filterMode == 1) {
            int hit = GLTagEditor.handleClick(mouseX, mouseY, this.leftPos, this.topPos,
                    Math.min(this.menu.getTags().size(), 2), 116);
            if (hit >= 0) {
                if (button == 1) {
                    this.menu.removeTag(hit);
                } else {
                    this.tagInput.setValue(this.menu.getTags().get(hit));
                    this.tagInput.setFocused(true);
                    this.editingIndex = hit;
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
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

        // 槽内物品由 AbstractContainerScreen.render 统一渲染，此处勿重复 renderSlot（否则"两份"+错位）。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        // 频道副标题：画在标题栏右侧（过滤槽从 y16 起、无副标题空位，原 y36 会压进第二行槽）。
        gg.drawString(this.font,
                Component.translatable("gui.general_logistics.channel_subtitle", this.menu.getChannel()),
                116, 6, 0xE8E8E8, false);
        // 遗留项 A8④：Faces 只读清单——改画在贴图预留的标签线区（y54/76/98 三行锚线），
        // 与过滤槽标签线对齐；此前画在 y30 起压 accent 横带与标签线之间空白区。
        if (this.showFaces) {
            var faces = this.menu.getConfig().getCompound("Faces");
            int row = 0;
            int[] anchorY = {55, 77, 99};
            for (int i = 0; i < faces.size() && row < 3; i++) {
                var entry = faces.getCompound(String.valueOf(i));
                if (entry.isEmpty()) {
                    continue;
                }
                String pos = net.minecraft.core.BlockPos.of(entry.getLong("P")).toShortString();
                String kind = entry.getBoolean("E") ? "抽出" : "输出";
                gg.drawString(this.font, kind + " @" + pos + " · " + entry.getString("S"),
                        50, anchorY[row], 0xB0B0B0, false);
                row++;
            }
            if (row == 0) {
                gg.drawString(this.font,
                        Component.translatable("gui.general_logistics.faces_empty"), 50, 55, 0xB0B0B0, false);
            }
        }
        if (this.filterMode == 1) {
            var shown = this.menu.getTags().size() > 3 ? this.menu.getTags().subList(0, 2) : this.menu.getTags();
            GLTagEditor.renderList(gg, this.font, shown, this.leftPos, this.topPos, this.editingIndex, 104);
        }
        gg.drawString(this.font, this.playerInventoryTitle, 8, 128, 0xE8E8E8);
    }

    @Override
    public void onClose() {
        // 阶段 3 偏差 3 收尾：关 GUI 时把整包配置发回服务端（SyncRouterPacket → applyChannelConfig）。
        // 必须在 super.onClose() 之前发送（GUI 归属校验时序，同 PipeScreen/UniversalPipeScreen）。
        PacketDistributor.sendToServer(new SyncRouterPacket(menu.getManagerPos(), menu.buildConfig()));
        super.onClose();
    }

    @Override
    public void removed() {
        super.removed();
        // 旁路关闭（死亡/服务端强关）不在此回传，配置保存走 onClose()（同 1.7d 时机语义）。
    }
}
