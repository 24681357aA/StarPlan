package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

/**
 * GL 垂直滚动条（设计方案 v3 §4 组件库第 9 件，对齐 AE2 {@code appeng.client.gui.widgets.Scrollbar}）。
 *
 * <p><b>职责边界</b>：本类只负责「滚动状态 + 交互 + 绘制滑块」，<b>不持有列表数据</b>。
 * 调用方用 {@link #setRange} 告知数据范围，用 {@link #getCurrentScroll()} 决定渲染哪一段、
 * 命中哪一行。这样同一组件可被任意列表复用（无线频道面列表 / 无线连接器频道列表 / 未来
 * 路由器下游机器列表），避免每处各抄一份滚动逻辑（双实现副本陷阱）。</p>
 *
 * <p><b>坐标系</b>：全部使用 <b>GUI 绝对坐标</b>（即 {@code leftPos + 本地偏移}，与
 * {@link GLStatusLine} 等组件一致——构造时传绝对坐标、{@code render} 直接绘制）。
 * 调用方从 {@code onGuiClick}/{@code mouseDragged} 拿到坐标后必须先经
 * {@code toGuiX/toGuiY} 换算（{@code FitContainerScreen} 提供），<b>不要再减 leftPos/topPos</b>——
 * 否则会出现「组件存绝对坐标、命中判定收相对坐标」的错配，表现为滑块完全点不中（2026-11-28 踩坑）。</p>
 *
 * <p><b>贴图</b>：复用 vanilla 创造模式物品栏的滑块 sprite（{@code container/creative_inventory/scroller}），
 * 轨道底由各 Screen 的 PNG 背景预先烘焙——本类只画滑块，不画轨道。</p>
 *
 * <p><b>交互</b>（对齐 AE2 语义）：</p>
 * <ul>
 *   <li>滑块上按下 → 进入拖拽，拖动时按比例换算滚动位置；</li>
 *   <li>滑块上方按下 → 向上翻一页（长按持续翻页）；</li>
 *   <li>滑块下方按下 → 向下翻一页（长按持续翻页）；</li>
 *   <li>滚轮 → 按 pageSize 滚动（{@code delta} 正=向上/负=向下）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class GLScrollbar implements Renderable {

    /** vanilla 滑块 sprite（12×15）。 */
    private static final ResourceLocation SPRITE_ENABLED =
            ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller");
    private static final ResourceLocation SPRITE_DISABLED =
            ResourceLocation.withDefaultNamespace("container/creative_inventory/scroller_disabled");

    /** 滑块原始尺寸（vanilla sprite 固定 12×15）。 */
    public static final int HANDLE_W = 12;
    public static final int HANDLE_H = 15;

    /** 长按翻页：首次延迟与重复间隔（毫秒，对齐 AE2 EventRepeater 的 250/150）。 */
    private static final long REPEAT_INITIAL_MS = 250L;
    private static final long REPEAT_INTERVAL_MS = 150L;

    private final int x;
    private final int y;
    /** 轨道内高（不含上下边距）——滑块在 [y, y+height] 区间内滑动。 */
    private final int height;

    private int minScroll;
    private int maxScroll;
    private int pageSize = 1;
    private int currentScroll;

    private boolean visible = true;
    private boolean dragging;
    /** 抓取滑块时鼠标相对滑块上沿的偏移，拖动时保持该偏移不跳。 */
    private int dragYOffset;
    /** 滑块实际宽高（2026-12-04：默认 12×15；小滑块等变体可由实例覆盖）。 */
    private int handleW = HANDLE_W;
    private int handleH = HANDLE_H;
    /** 滑块子贴图（从大图取 src 区域绘制；null = 用整图 texNormal/texDrag 或 vanilla sprite）。 */
    private ResourceLocation spriteTex;
    private int spriteTexW, spriteTexH, spriteSrcX, spriteSrcYNorm, spriteSrcYSel;
    /** 选中/拖动态的 srcX（-1 = 与常态同 X，仅 Y 不同；用于左右排列的两态 sprite）。 */
    private int spriteSrcXSel = -1;
    /** 选中/拖动态的滑块高（<=0 = 与常态同高）。 */
    private int handleHSel = 0;

    /** 是否自绘轨道（2026-11-28）：背景 PNG 已烘焙轨道的屏传 false。 */
    private boolean drawTrack = true;
    /** 自定义滑块贴图（正常态 / 拖动态）；为 null 时退回 vanilla sprite。 */
    private ResourceLocation texNormal;
    private ResourceLocation texDrag;

    /** 关闭自绘轨道（宿主背景已烘焙轨道时用，如 pipe.png 的 x=160..163）。 */
    public void setDrawTrack(boolean draw) {
        this.drawTrack = draw;
    }

    /**
     * 设置自定义滑块贴图。
     *
     * @param normal 正常态（如 btn/big_scroller.png）
     * @param drag   拖动态（如 btn/big_scroller_disabled.png）；传 null 则拖动时也用 normal
     */
    public void setHandleTexture(ResourceLocation normal, ResourceLocation drag) {
        this.texNormal = normal;
        this.texDrag = drag;
    }

    /**
     * 设置「子贴图」滑块：从大图 {@code tex} 的 (srcX, srcYNorm / srcYSel) 取 w×h 区域绘制。
     * 常态用 {@code srcYNorm}，拖动态用 {@code srcYSel}（传 -1 则两态同图）。同时覆盖滑块宽高。
     * 用于贴图内置的小滑块 sprite（如 gl_general_gui 的 7×15 条纹滑块）。
     */
    public void setHandleSprite(ResourceLocation tex, int texW, int texH,
                                int srcX, int srcYNorm, int srcYSel, int w, int h) {
        this.spriteTex = tex;
        this.spriteTexW = texW;
        this.spriteTexH = texH;
        this.spriteSrcX = srcX;
        this.spriteSrcYNorm = srcYNorm;
        this.spriteSrcYSel = srcYSel;
        this.handleW = Math.max(1, w);
        this.handleH = Math.max(1, h);
    }

    /**
     * 两态「左右排列」的滑块：常态 (srcXNorm,srcYNorm, w×hNorm)、
     * 选中/拖动态 (srcXSel,srcYSel, w×hSel)。用于贴图里常态与选中态靠 X 区分的 sprite
     * （如 gl_general_gui 的小滑块：常态 x=180 / 选中 x=189，均 y≈22/23）。
     */
    public void setHandleSpriteDual(ResourceLocation tex, int texW, int texH,
                                    int srcXNorm, int srcYNorm, int w, int hNorm,
                                    int srcXSel, int srcYSel, int hSel) {
        this.spriteTex = tex;
        this.spriteTexW = texW;
        this.spriteTexH = texH;
        this.spriteSrcX = srcXNorm;
        this.spriteSrcYNorm = srcYNorm;
        this.handleW = Math.max(1, w);
        this.handleH = Math.max(1, hNorm);
        this.spriteSrcXSel = srcXSel;
        this.spriteSrcYSel = srcYSel;
        this.handleHSel = Math.max(1, hSel);
    }

    /** 长按翻页方向：0=无，-1=向上，+1=向下。 */
    private int repeatDir;
    /** 下一次重复翻页的时间戳（System.currentTimeMillis）。 */
    private long repeatNextAt;

    /**
     * @param x      GUI 本地 x（滑块左沿）
     * @param y      GUI 本地 y（轨道上沿）
     * @param height 轨道内高（滑块可滑动的高度范围）
     */
    public GLScrollbar(int x, int y, int height) {
        this.x = x;
        this.y = y;
        this.height = Math.max(HANDLE_H, height);
    }

    // ── 数据范围 ──────────────────────────────────────────────

    /**
     * 设置滚动范围。
     *
     * @param min      最小滚动值（通常 0）
     * @param max      最大滚动值（通常 {@code itemCount - visibleRows}）
     * @param pageSize 每次滚轮/翻页的步长（通常 = 可见行数）
     */
    public void setRange(int min, int max, int pageSize) {
        this.minScroll = min;
        this.maxScroll = Math.max(min, max);
        this.pageSize = Math.max(1, pageSize);
        clampCurrent();
    }

    public int getCurrentScroll() {
        return this.currentScroll;
    }

    public void setCurrentScroll(int scroll) {
        this.currentScroll = scroll;
        clampCurrent();
    }

    /** 是否有可滚动余量（false 时滑块显示为禁用态且不响应滚轮）。 */
    public boolean isScrollable() {
        return this.maxScroll > this.minScroll;
    }

    private int getRange() {
        return this.maxScroll - this.minScroll;
    }

    private void clampCurrent() {
        this.currentScroll = Mth.clamp(this.currentScroll, this.minScroll, this.maxScroll);
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public boolean isVisible() {
        return this.visible;
    }

    // ── 命中与交互（全部 GUI 本地坐标）────────────────────────

    /** 鼠标是否落在滚动条滑块/轨道区域（x 允许 ±2 容差，便于点中）。 */
    public boolean isHovered(double guiMouseX, double guiMouseY) {
        return this.visible
                && guiMouseX >= this.x - 2 && guiMouseX < this.x + this.handleW + 2
                && guiMouseY >= this.y && guiMouseY < this.y + this.height;
    }

    /** 滑块上沿相对轨道上沿的偏移（按当前滚动比例）。 */
    private int getHandleYOffset() {
        int range = getRange();
        if (range <= 0) {
            return 0;
        }
        int available = this.height - this.handleH;
        return (this.currentScroll - this.minScroll) * available / range;
    }

    /**
     * 左键按下：滑块上 → 开始拖拽；滑块上/下方 → 翻页并启动长按重复。
     *
     * @return true 表示事件已被本组件消费（调用方应 return true，不要再透传给父类）
     */
    public boolean onMouseDown(double guiMouseX, double guiMouseY, int button) {
        if (button != 0 || !isHovered(guiMouseX, guiMouseY)) {
            return false;
        }
        this.dragging = false;
        if (!isScrollable()) {
            return true;   // 无余量：吞掉事件但不做任何事
        }
        int relY = (int) guiMouseY - this.y;
        int handleOffset = getHandleYOffset();
        if (relY < handleOffset) {
            pageUp();
            startRepeat(-1);
        } else if (relY < handleOffset + this.handleH) {
            this.dragging = true;
            this.dragYOffset = relY - handleOffset;
        } else {
            pageDown();
            startRepeat(1);
        }
        return true;
    }

    /** 左键抬起：停止拖拽与长按重复。 */
    public void onMouseUp(int button) {
        if (button == 0) {
            this.dragging = false;
            stopRepeat();
        }
    }

    /** 拖拽中（仅当 {@link #onMouseDown} 命中滑块时生效）。 */
    public boolean onMouseDrag(double guiMouseY) {
        if (!this.dragging || !isScrollable()) {
            return false;
        }
        double handleUpperEdge = guiMouseY - this.y - this.dragYOffset;
        double available = this.height - this.handleH;
        double ratio = available <= 0 ? 0.0 : Mth.clamp(handleUpperEdge / available, 0.0, 1.0);
        this.currentScroll = this.minScroll + (int) Math.round(ratio * getRange());
        clampCurrent();
        return true;
    }

    /**
     * 滚轮：{@code delta} 正=向上滚（减小滚动值），负=向下滚。
     *
     * @return true 表示已消费
     */
    public boolean onMouseWheel(double delta) {
        if (!this.visible || !isScrollable()) {
            return false;
        }
        int dir = delta > 0 ? -1 : 1;
        this.currentScroll += dir * this.pageSize;
        clampCurrent();
        return true;
    }

    /**
     * 每帧调用（驱动长按翻页重复）。Screen 的 {@code containerTick} 或 render 里调用均可。
     */
    public void tick() {
        if (this.repeatDir == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now >= this.repeatNextAt) {
            if (this.repeatDir < 0) {
                pageUp();
            } else {
                pageDown();
            }
            this.repeatNextAt = now + REPEAT_INTERVAL_MS;
        }
    }

    private void startRepeat(int dir) {
        this.repeatDir = dir;
        this.repeatNextAt = System.currentTimeMillis() + REPEAT_INITIAL_MS;
    }

    private void stopRepeat() {
        this.repeatDir = 0;
    }

    private void pageUp() {
        this.currentScroll -= this.pageSize;
        clampCurrent();
    }

    private void pageDown() {
        this.currentScroll += this.pageSize;
        clampCurrent();
    }

    // ── 绘制 ──────────────────────────────────────────────────

    @Override
    public void render(@NotNull GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (!this.visible) {
            return;
        }
        // 轨道（2026-11-28 补）：AE2 原版把轨道烘焙进背景 PNG，但 GL 的 wireless_channel.png /
        // wireless.png 里没有预留滚动条轨道，只画滑块会显得「悬空」。这里用色板自绘：
        // 轨道（2026-11-28：默认自绘；若宿主已把轨道烘焙进背景 PNG，可 setDrawTrack(false)）。
        if (this.drawTrack) {
            int trackInset = 3;   // 轨道比滑块窄，露出滑块两侧边缘，视觉上像凹槽
            int trackX = this.x + trackInset;
            int trackW = this.handleW - trackInset * 2;
            gg.fill(trackX, this.y, trackX + trackW, this.y + this.height,
                    0xFF000000 | GLGuiColors.SLOT_DARK);
            gg.fill(trackX + 1, this.y, trackX + trackW - 1, this.y + this.height,
                    0xFF000000 | GLGuiColors.CONTENT);
        }
        // 滑块：有余量 → 按比例定位；无余量 → 置顶且用禁用态贴图。
        // 2026-11-28：贴图可配置（宿主传 btn/big_scroller.png 等）；未配置时退回 vanilla sprite。
        int handleY = this.y + (isScrollable() ? getHandleYOffset() : 0);
        if (this.spriteTex != null) {
            // 子贴图滑块：拖动态用 sel 态（srcXSel/srcYSel/hSel），其余用常态（srcX/srcYNorm/h）。
            boolean sel = isScrollable() && this.dragging && this.spriteSrcYSel >= 0;
            int srcX = (sel && this.spriteSrcXSel >= 0) ? this.spriteSrcXSel : this.spriteSrcX;
            int srcY = sel ? this.spriteSrcYSel : this.spriteSrcYNorm;
            int h = sel ? this.handleHSel : this.handleH;
            gg.blit(this.spriteTex, this.x, handleY, srcX, srcY,
                    this.handleW, h, this.spriteTexW, this.spriteTexH);
        } else if (this.texNormal != null) {
            ResourceLocation tex = (isScrollable() && !this.dragging) || (isScrollable() && this.texDrag == null)
                    ? this.texNormal
                    : (this.texDrag != null ? this.texDrag : this.texNormal);
            gg.blit(tex, this.x, handleY, 0, 0, this.handleW, this.handleH, this.handleW, this.handleH);
        } else {
            ResourceLocation sprite = isScrollable() ? SPRITE_ENABLED : SPRITE_DISABLED;
            gg.blitSprite(sprite, this.x, handleY, this.handleW, this.handleH);
        }
    }
}
