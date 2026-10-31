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
    private static final int GUI_WIDTH = 256;
    private static final int GUI_HEIGHT = 284;

    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** A8：Faces 只读清单展示开关（原 payload 有 Faces 键但 GUI 零消费）。 */
    private boolean showFaces = false;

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
        }).bounds(this.leftPos + 8, this.topPos + 82, 16, 12).build();
        this.addRenderableWidget(prevBtn);

        // 遗留项 A8②：介质切换按钮（原 GUI 无任何介质切换 UI，Type 键死值恒 0）。
        Button typeBtn = Button.builder(typeLabel(), b -> {
            this.type = (this.type + 1) % 3;
            this.menu.setType(this.type);
            b.setMessage(typeLabel());
        }).bounds(this.leftPos + 47, this.topPos + 82, 60, 12).build();
        this.addRenderableWidget(typeBtn);

        // 遗留项 A8④：Faces 只读清单展开/收起按钮。
        Button facesBtn = Button.builder(
                Component.translatable("gui.general_logistics.bound_faces"),
                b -> this.showFaces = !this.showFaces)
                .bounds(this.leftPos + 111, this.topPos + 82, 60, 12).build();
        this.addRenderableWidget(facesBtn);

        Button nextBtn = Button.builder(Component.literal(">"), b -> {
            PacketDistributor.sendToServer(new com.tqls.starplan.generallogistics.network.SwitchManagerChannelPacket(
                    this.menu.getManagerPos(), (this.menu.getChannel() % 64) + 1));
        }).bounds(this.leftPos + 232, this.topPos + 82, 16, 12).build();
        this.addRenderableWidget(nextBtn);

        // 模式按钮（列表/标签过滤切换，写回菜单；关 GUI 随 buildConfig 整包回传）
        Button modeBtn = Button.builder(modeLabel(), b -> {
            this.filterMode = (this.filterMode == 0) ? 1 : 0;
            this.menu.setFilterMode(this.filterMode);
            b.setMessage(modeLabel());
        }).bounds(this.leftPos + 47, this.topPos + 94, 60, 12).build();
        this.addRenderableWidget(modeBtn);

        // 黑白名单按钮
        Button sideBtn = Button.builder(sideLabel(), b -> {
            this.blacklist = !this.blacklist;
            this.menu.setBlacklist(this.blacklist);
            b.setMessage(sideLabel());
        }).bounds(this.leftPos + 111, this.topPos + 94, 60, 12).build();
        this.addRenderableWidget(sideBtn);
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
                this.leftPos, this.topPos, this.menu::setGhostItem, this.menu.getCarried(), 22)) {
            return true;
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

        // 槽内物品由 AbstractContainerScreen.render 统一渲染，此处勿重复 renderSlot（否则"两份"+错位）。
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        // 背景贴图为深色面板（t2 重绘），标签用浅色保证可读。
        gg.drawString(this.font, this.title, this.titleLabelX, 6, 0xE8E8E8, false);
        // 频道副标题：移到 accent 淡染横带（y34..45）上、竖条右侧（x24 起）——
        // 旧位置 (8,18) 被标题栏 accent 竖条（x12..17）穿过（用户截图反馈）。
        gg.drawString(this.font,
                Component.translatable("gui.general_logistics.channel_subtitle", this.menu.getChannel()),
                24, 36, 0xE8E8E8, false);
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
        gg.drawString(this.font, this.playerInventoryTitle, 8, 177, 0xE8E8E8);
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
