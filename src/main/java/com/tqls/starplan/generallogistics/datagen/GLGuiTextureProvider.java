package com.tqls.starplan.generallogistics.datagen;

import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * GUI 贴图 datagen（含兜底恢复器）：
 * <ul>
 *   <li><b>pipe.png（一期 AE2 风格）176×196 浅灰紫</b>（设计方案 v3 §3/§5.1，像素实测色板）；
 *       布局与 PipeScreen 常量 / PipeMenu 槽位三处同步：过滤槽 8×2 @(8,16)、状态行深带
 *       @(7,55) 162×14、图标条深带 @(7,74) 162×20（按钮占位 @(9+i*20,75) 18×18）、
 *       背包 3×9 @(8,120)、hotbar @(8,172)；标题 accent 竖条（蓝 0x4A9CED）。</li>
 *   <li><b>universal_pipe.png / router.png（二期 AE2 风格）176×208 浅灰紫</b>
 *       （设计方案 v3 §5.2/§5.3）：布局同 pipe、背包区整体下移 12px（分隔线 107 /
 *       背包 3×9 @(8,132)、hotbar @(8,184)）；accent：universal 青 0x2BBFA3、
 *       router 金 0xE8A33D。布局与 UniversalPipeMenu/RouterMenu 槽位及两 Screen
 *       常量三处同步。</li>
 *   <li><b>icons.png</b> 352×16 sprite 集：22 枚 16×16 设置按钮图标（GLSettingButton 按
 *       索引 blit）。索引：0=列表过滤 1=标签过滤 2=白名单（空心块） 3=黑名单（实心块）
 *       4=匹配NBT（亮N） 5=忽略NBT（暗N） 6=匹配耐久（亮锤） 7=忽略耐久（暗锤）
 *       8=均分 9=槽缓存 10=最近（左箭头） 11=最远（右箭头） 12=灌满（向下满箭头）
 *       13=物品 14=流体（水滴） 15=气体（气泡） 16=概览（信息行面板） 17=输入（向内箭头）
 *       18=输出（向外箭头） 19=创建频道（加号，三期） 20=绑定面收起（面板+下三角）
 *       21=绑定面展开（面板+上三角）。风格对齐 AE2 states.png（简单几何、无渐变、
 *       #413F54 底 + 浅色图形）。</li>
 *   <li><b>wireless_channel.png（三期 AE2 风格）176×208</b>：与 router 同布局
 *       （{@link #renderAeStyle} 参数化复用，accent 紫 0xB58CE8）；<b>wireless.png（三期）
 *       176×231</b>：连接器专用布局（{@link #renderConnector}：状态行深带 @(7,17)、
 *       列表区留白（行条目由 Screen 代码绘制）、搜索框浅底 @(8,95) 118×16、
 *       "+" 按钮占位 @(130,95) 18×18、背包 3×9 @(8,141)、hotbar @(8,199)）。</li>
 * </ul>
 *
 * <p><b>为什么是 datagen provider 而不是手工放文件</b>：文件沙箱历史上拒绝向
 * {@code textures/gui} 写二进制，而 runData 由用户真实进程执行；GUI 贴图挂进
 * runData 可重复、可兜底。</p>
 *
 * <p><b>写入目标：src/main/resources（非 generated 树）</b>。理由：两棵树同属
 * main sourceSet，重复资源 Gradle 按目录顺序 main 优先；生成的是静态美术占位
 * （非数据驱动 JSON），归属 main 树符合"手工资源进 main"惯例。</p>
 *
 * <p><b>保护规则</b>：目标文件已存在且 PNG IHDR 尺寸与该目标的目标尺寸相符时跳过
 * （不覆盖将来的手绘美术）；缺失或尺寸不符才写入。universal_pipe/router 新目标
 * 176×208 与旧 256×360 尺寸不同、icons 320×16 与旧 256×16 尺寸不同，故首次
 * runData 会正常写入新样式。</p>
 */
public class GLGuiTextureProvider implements DataProvider {
    /** 旧深色面板目标尺寸（wireless 两屏沿用，三期重绘前不动）。 */
    private static final int LEGACY_W = 256;
    private static final int LEGACY_H = 360;
    /** AE2 风格目标尺寸：一期 pipe 176×196，二期/三期频道 176×208。 */
    private static final int PIPE_W = 176;
    private static final int PIPE_H = 196;
    private static final int AE2_W = 176;
    private static final int AE2_H = 208;
    /** 三期连接器专用尺寸（现状 Menu 背包槽位 141/199 不动）。 */
    private static final int CONNECTOR_W = 176;
    private static final int CONNECTOR_H = 231;
    /** icons sprite 集尺寸（22 枚 16×16 → 画布 352×16）。 */
    private static final int ICONS_W = 352;
    private static final int ICONS_H = 16;
    private static final int ICON_COUNT = 22;

    // ---- AE2 浅灰紫色板（设计方案 v3 §3 实测值，与 GLGuiColors 一致） ----
    private static final Color AE_PANEL = new Color(0xADB0C4);
    private static final Color AE_CONTENT = new Color(0xCBCCD4);
    private static final Color AE_HIGHLIGHT = new Color(0xF2F2F2);
    private static final Color AE_TOOL_BG = new Color(0x9A9FB4);
    private static final Color AE_BUTTON_BG = new Color(0x413F54);
    private static final Color AE_DIVIDER = new Color(0x878FA5);
    private static final Color AE_SLOT_DARK = new Color(0x696D88);
    /** 图标"禁用/忽略"态图形色（暗于启用态）。 */
    private static final Color ICON_DIM = new Color(0x878FA5);
    /** 图标"启用/匹配"态图形色。 */
    private static final Color ICON_FG = new Color(0xF2F2F2);

    /** AE2 风格目标（176×208，accent 与 GLGuiColors 的 5 色识别色一致）。 */
    private record Ae2Target(String fileName, int accentRgb) {
    }

    private static final List<Ae2Target> AE2_TARGETS = List.of(
            new Ae2Target("universal_pipe.png", 0x2BBFA3),      // 青 — 通用管道
            new Ae2Target("router.png", 0xE8A33D),              // 金 — 路由器
            new Ae2Target("wireless_channel.png", 0xB58CE8)     // 紫 — 无线频道（三期）
    );

    private final Path outputDir;

    /** 主构造：传入 src/main/resources/assets/starplan/textures/gui 目录绝对路径。 */
    public GLGuiTextureProvider(Path guiTextureDir) {
        this.outputDir = guiTextureDir;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return CompletableFuture.runAsync(() -> {
            try {
                Files.createDirectories(outputDir);
                List<String> written = new ArrayList<>();
                List<String> skipped = new ArrayList<>();

                // 一期 pipe.png：176×196 浅灰紫（新尺寸与旧 256×360 不同 → 首次正常写入）
                Path pipe = outputDir.resolve("pipe.png");
                if (Files.exists(pipe) && isExactSize(pipe, PIPE_W, PIPE_H)) {
                    skipped.add("pipe.png");
                } else {
                    Files.write(pipe, renderPipe());
                    written.add("pipe.png");
                }
                // 二/三期 universal_pipe/router/wireless_channel.png：176×208 浅灰紫
                for (Ae2Target target : AE2_TARGETS) {
                    Path file = outputDir.resolve(target.fileName());
                    if (Files.exists(file) && isExactSize(file, AE2_W, AE2_H)) {
                        skipped.add(target.fileName());
                        continue;
                    }
                    Files.write(file, renderAeStyle(AE2_W, AE2_H, target.accentRgb(), 107, 132, 184));
                    written.add(target.fileName());
                }
                // 三期 wireless.png：176×231 连接器专用布局（珊瑚红 accent）
                Path wireless = outputDir.resolve("wireless.png");
                if (Files.exists(wireless) && isExactSize(wireless, CONNECTOR_W, CONNECTOR_H)) {
                    skipped.add("wireless.png");
                } else {
                    Files.write(wireless, renderConnector());
                    written.add("wireless.png");
                }
                // icons.png：13 枚 16×16 设置按钮图标 sprite 集
                Path icons = outputDir.resolve("icons.png");
                if (Files.exists(icons) && isExactSize(icons, ICONS_W, ICONS_H)) {
                    skipped.add("icons.png");
                } else {
                    Files.write(icons, renderIcons());
                    written.add("icons.png");
                }
                GLDataGen.LOG.info("[GL] GUI textures: written {}, skipped(size-ok) {}", written, skipped);
            } catch (Exception e) {
                throw new IllegalStateException("[GL] GUI texture generation failed", e);
            }
        });
    }

    /** PNG IHDR 读取：宽高恰为目标尺寸视为"已是正确美术"，跳过。 */
    private static boolean isExactSize(Path file, int w, int h) {
        try {
            byte[] head = new byte[24];
            try (var in = Files.newInputStream(file)) {
                int read = in.readNBytes(head, 0, head.length);
                if (read < head.length) {
                    return false;
                }
            }
            if ((head[0] & 0xFF) != 0x89 || head[1] != 'P' || head[2] != 'N' || head[3] != 'G') {
                return false;
            }
            int pw = ((head[16] & 0xFF) << 24) | ((head[17] & 0xFF) << 16) | ((head[18] & 0xFF) << 8) | (head[19] & 0xFF);
            int ph = ((head[20] & 0xFF) << 24) | ((head[21] & 0xFF) << 16) | ((head[22] & 0xFF) << 8) | (head[23] & 0xFF);
            return pw == w && ph == h;
        } catch (Exception e) {
            return false;
        }
    }

    /** c1*(1-t)+c2*t 的银行家舍入（与 Python round 一致）。 */
    private static Color mix(Color c1, Color c2, double t) {
        return new Color(
                (int) Math.rint(c1.getRed() * (1 - t) + c2.getRed() * t),
                (int) Math.rint(c1.getGreen() * (1 - t) + c2.getGreen() * t),
                (int) Math.rint(c1.getBlue() * (1 - t) + c2.getBlue() * t));
    }

    @Override
    public String getName() {
        return "GL GUI Textures";
    }

    // ==================== 三期 wireless.png：176×231 连接器 AE2 浅灰紫 ====================

    /**
     * 渲染 wireless.png（设计方案 v3 §5.4，三期布局）：176×231，accent 珊瑚红。
     * 布局与 WirelessConnectorScreen 常量三处同步：状态行深带 @(7,17) 162×14、
     * 列表区 @(7,35) 162×56 留白（行条目/滚动条由 Screen 代码绘制，accent 竖条
     * 与行底不进贴图以便滚动重绘）、搜索框浅底 @(8,95) 118×16（#F2F2F2 底 +
     * 暗描边，区别于槽位以示可输入）、"+" 按钮占位 @(130,95) 18×18、
     * 背包 3×9 @(8,141)、hotbar @(8,199)。
     */
    static byte[] renderConnector() throws Exception {
        BufferedImage img = new BufferedImage(CONNECTOR_W, CONNECTOR_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            // 面板主底 + 双层外框（亮 #F2F2F2 内 + 暗 #413F54 外）
            g.setColor(AE_PANEL);
            g.fillRect(0, 0, CONNECTOR_W, CONNECTOR_H);
            g.setColor(AE_BUTTON_BG);
            g.drawRect(0, 0, CONNECTOR_W - 1, CONNECTOR_H - 1);
            g.setColor(AE_HIGHLIGHT);
            g.drawRect(1, 1, CONNECTOR_W - 3, CONNECTOR_H - 3);
            // 标题 accent 竖条（珊瑚红）
            g.setColor(new Color(0xE06C75));
            g.fillRect(7, 5, 2, 9);
            // 状态行深带 @(7,17) 162×14
            g.setColor(AE_TOOL_BG);
            g.fillRect(7, 17, 162, 14);
            // 搜索框浅底 @(8,95) 118×16（#F2F2F2 底 + 上/左暗描边 + 下/右白高光）
            g.setColor(AE_HIGHLIGHT);
            g.fillRect(8, 95, 118, 16);
            g.setColor(AE_SLOT_DARK);
            g.drawLine(8, 95, 125, 95);
            g.drawLine(8, 95, 8, 110);
            g.setColor(AE_PANEL);
            g.drawLine(8, 110, 125, 110);
            g.drawLine(125, 95, 125, 110);
            // "+" 创建按钮占位底（控件自绘覆盖，画占位保观感）
            g.setColor(AE_BUTTON_BG);
            g.fillRect(130, 95, 18, 18);
            // 背包 3×9 @(8,141) + hotbar @(8,199)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    drawLightSlot(g, 8 + col * 18, 141 + row * 18);
                }
            }
            for (int col = 0; col < 9; col++) {
                drawLightSlot(g, 8 + col * 18, 199);
            }
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    // ==================== 一期 pipe.png：176×196 AE2 浅灰紫 ====================

    /**
     * 渲染 pipe.png（设计方案 v3 §5.1，一期布局）：176×196，分隔线 95、
     * 背包 3×9 @(8,120)、hotbar @(8,172)。
     */
    static byte[] renderPipe() throws Exception {
        return renderAeStyle(PIPE_W, PIPE_H, 0x4A9CED, 95, 120, 172);
    }

    /**
     * 渲染 AE2 浅灰紫面板（一期/二期通用绘制）：过滤槽 8×2 @(8,16)、状态行深带
     * @(7,55) 162×14、图标条深带 @(7,74) 162×20（按钮 18×18 @(9+i*20,75)）、
     * 背包区细分隔线 {@code dividerY}、背包 3×9 @(8,{@code invY})、
     * hotbar @(8,{@code hotbarY})。vanilla 浅槽样式：#CBCCD4 底 + 上/左暗描边 +
     * 下/右白高光。布局与对应 Menu 槽位 / Screen 常量三处同步。
     */
    static byte[] renderAeStyle(int w, int h, int accentRgb, int dividerY, int invY, int hotbarY) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            // 面板主底 + 双层外框（亮 #F2F2F2 内 + 暗 #413F54 外）
            g.setColor(AE_PANEL);
            g.fillRect(0, 0, w, h);
            g.setColor(AE_BUTTON_BG);
            g.drawRect(0, 0, w - 1, h - 1);
            g.setColor(AE_HIGHLIGHT);
            g.drawRect(1, 1, w - 3, h - 3);
            // 标题 accent 竖条（accent 用量节制：仅标题竖条/状态行图标）
            g.setColor(new Color(accentRgb));
            g.fillRect(7, 5, 2, 9);
            // 过滤槽 8×2 @(8,16)
            for (int row = 0; row < 2; row++) {
                for (int col = 0; col < 8; col++) {
                    drawLightSlot(g, 8 + col * 18, 16 + row * 18);
                }
            }
            // 状态行深带 @(7,55) 162×14
            g.setColor(AE_TOOL_BG);
            g.fillRect(7, 55, 162, 14);
            // 图标条深带 @(7,74) 162×20 + 5 个按钮占位（与 GLIconStrip 排位一致；
            // router 图标条 6 枚为控件态，占位只画 5 枚底，第 6 枚按钮自绘底色覆盖）
            g.fillRect(7, 74, 162, 20);
            g.setColor(AE_BUTTON_BG);
            for (int i = 0; i < 5; i++) {
                g.fillRect(9 + i * 20, 75, 18, 18);
            }
            // 背包区细分隔线（AE2 式留白分区，不画框）
            g.setColor(AE_DIVIDER);
            g.drawLine(4, dividerY, w - 5, dividerY);
            // 背包 3×9 @(8,invY) + hotbar @(8,hotbarY)
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    drawLightSlot(g, 8 + col * 18, invY + row * 18);
                }
            }
            for (int col = 0; col < 9; col++) {
                drawLightSlot(g, 8 + col * 18, hotbarY);
            }
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    /** vanilla 浅槽样式槽位：#CBCCD4 底 + 上/左暗描边 + 下/右白高光。 */
    private static void drawLightSlot(Graphics2D g, int x0, int y0) {
        g.setColor(AE_CONTENT);
        g.fillRect(x0, y0, 18, 18);
        g.setColor(AE_SLOT_DARK);
        g.drawLine(x0, y0, x0 + 17, y0);
        g.drawLine(x0, y0, x0, y0 + 17);
        g.setColor(AE_HIGHLIGHT);
        g.drawLine(x0 + 1, y0 + 17, x0 + 17, y0 + 17);
        g.drawLine(x0 + 17, y0 + 1, x0 + 17, y0 + 17);
    }

    // ==================== icons.png：13 枚 16×16 设置按钮图标 ====================

    /**
     * 渲染 icons.png sprite 集（GLSettingButton 按索引 blit，每格 16×16、
     * 画布 352×16）。#413F54 底 + 浅色简单几何图形，风格对齐 AE2 states.png。
     * 索引表见类注释。忽略/禁用态图形用暗色 {@link #ICON_DIM}、启用/匹配态用
     * 亮色 {@link #ICON_FG}，形态相同时靠明暗区分。
     */
    static byte[] renderIcons() throws Exception {
        BufferedImage img = new BufferedImage(ICONS_W, ICONS_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            for (int i = 0; i < ICON_COUNT; i++) {
                int ox = i * 16;
                g.setColor(AE_BUTTON_BG);
                g.fillRect(ox, 0, 16, 16);
                g.translate(ox, 0);
                drawIcon(g, i);
                g.translate(-ox, 0);
            }
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    /** 在 16×16 本地坐标系内画第 {@code index} 枚图标（简单几何，无渐变）。 */
    private static void drawIcon(Graphics2D g, int index) {
        switch (index) {
            case 0 -> { // 列表过滤：横线 ×3
                g.setColor(ICON_FG);
                for (int i = 0; i < 3; i++) {
                    g.fillRect(3, 5 + i * 3, 10, 1);
                }
            }
            case 1 -> { // 标签过滤：书签形（顶边横条 + 底部 V 缺口）
                g.setColor(ICON_FG);
                g.fillPolygon(new int[]{5, 10, 10, 7, 5}, new int[]{3, 3, 12, 9, 12}, 5);
            }
            case 2 -> { // 白名单：空心方块（描边）
                g.setColor(ICON_FG);
                g.drawRect(4, 4, 8, 8);
            }
            case 3 -> { // 黑名单：实心方块
                g.setColor(ICON_FG);
                g.fillRect(4, 4, 9, 9);
            }
            case 4 -> drawN(g, ICON_FG);   // 匹配 NBT：亮 N
            case 5 -> drawN(g, ICON_DIM);  // 忽略 NBT：暗 N
            case 6 -> drawHammer(g, ICON_FG);  // 匹配耐久：亮锤
            case 7 -> drawHammer(g, ICON_DIM); // 忽略耐久：暗锤
            case 8 -> { // 均分：三分箭头（三列向下小箭头）
                g.setColor(ICON_FG);
                for (int cx : new int[]{4, 7, 10}) {
                    g.fillRect(cx, 4, 1, 5);
                    g.fillRect(cx - 1, 9, 3, 2);
                }
            }
            case 9 -> { // 槽缓存：2×2 网格
                g.setColor(ICON_FG);
                g.fillRect(4, 4, 3, 3);
                g.fillRect(9, 4, 3, 3);
                g.fillRect(4, 9, 3, 3);
                g.fillRect(9, 9, 3, 3);
            }
            case 10 -> drawArrow(g, false); // 最近：左箭头
            case 11 -> drawArrow(g, true);  // 最远：右箭头
            case 12 -> { // 灌满：向下满箭头 + 底部横线
                g.setColor(ICON_FG);
                g.fillRect(6, 2, 4, 5);
                g.fillPolygon(new int[]{3, 13, 8}, new int[]{8, 8, 13}, 3);
                g.fillRect(3, 13, 10, 1);
            }
            case 13 -> { // 物品：菱形（俯视方块）
                g.setColor(ICON_FG);
                g.fillPolygon(new int[]{8, 13, 8, 3}, new int[]{3, 8, 13, 8}, 4);
            }
            case 14 -> { // 流体：水滴（上尖下圆）
                g.setColor(ICON_FG);
                g.fillOval(4, 7, 8, 7);
                g.fillPolygon(new int[]{8, 11, 5}, new int[]{3, 8, 8}, 3);
            }
            case 15 -> { // 气体：三气泡
                g.setColor(ICON_FG);
                g.fillOval(3, 3, 6, 6);
                g.fillOval(9, 6, 5, 5);
                g.fillOval(5, 10, 4, 4);
            }
            case 16 -> { // 概览：信息行面板（描边小面板 + 两横线）
                g.setColor(ICON_FG);
                g.drawRect(3, 4, 10, 8);
                g.fillRect(5, 6, 6, 1);
                g.fillRect(5, 9, 6, 1);
            }
            case 17 -> { // 输入：向下箭头进入开口盒
                g.setColor(ICON_FG);
                g.fillRect(7, 2, 2, 4);
                g.fillPolygon(new int[]{4, 12, 8}, new int[]{6, 6, 9}, 3);
                g.fillRect(3, 10, 10, 1);
                g.fillRect(3, 10, 1, 3);
                g.fillRect(12, 10, 1, 3);
            }
            case 18 -> { // 输出：向上箭头离开开口盒
                g.setColor(ICON_FG);
                g.fillRect(7, 7, 2, 4);
                g.fillPolygon(new int[]{4, 12, 8}, new int[]{6, 6, 3}, 3);
                g.fillRect(3, 10, 10, 1);
                g.fillRect(3, 10, 1, 3);
                g.fillRect(12, 10, 1, 3);
            }
            case 19 -> { // 创建频道：加号（三期）
                g.setColor(ICON_FG);
                g.fillRect(7, 3, 2, 10);
                g.fillRect(3, 7, 10, 2);
            }
            case 20 -> { // 绑定面收起：描边面板 + 向下小三角（三期）
                g.setColor(ICON_FG);
                g.drawRect(3, 3, 10, 8);
                g.fillRect(5, 5, 6, 1);
                g.fillRect(6, 12, 4, 1);
                g.fillRect(7, 11, 2, 1);
            }
            case 21 -> { // 绑定面展开：描边面板 + 向上小三角（三期）
                g.setColor(ICON_FG);
                g.drawRect(3, 5, 10, 8);
                g.fillRect(5, 7, 6, 1);
                g.fillRect(6, 3, 4, 1);
                g.fillRect(7, 4, 2, 1);
            }
            default -> { }
        }
    }

    /** 像素 N 字（两竖 + 对角）。 */
    private static void drawN(Graphics2D g, Color color) {
        g.setColor(color);
        g.fillRect(4, 3, 1, 10);
        g.fillRect(11, 3, 1, 10);
        for (int i = 0; i < 8; i++) {
            g.fillRect(5 + i, 3 + i, 1, 2);
        }
    }

    /** 锤形（锤头 + 斜柄简化为竖柄）。 */
    private static void drawHammer(Graphics2D g, Color color) {
        g.setColor(color);
        g.fillRect(3, 3, 10, 4);
        g.fillRect(7, 7, 2, 6);
    }

    /** 水平箭头（Polygon 多边形，{@code right=true} 向右、尖朝右）。 */
    private static void drawArrow(Graphics2D g, boolean right) {
        g.setColor(ICON_FG);
        // 顶点序（右箭头）：杆左上(3,6)→杆右上(8,6)→头上(8,4)→尖(13,8)→头下(8,12)→杆右下(8,10)→杆左下(3,10)
        int[] points = right
                ? new int[]{3, 6, 8, 6, 8, 4, 13, 8, 8, 12, 8, 10, 3, 10}
                : new int[]{12, 6, 7, 6, 7, 4, 2, 8, 7, 12, 7, 10, 12, 10};
        int n = points.length / 2;
        int[] px = new int[n];
        int[] py = new int[n];
        for (int i = 0; i < n; i++) {
            px[i] = points[i * 2];
            py[i] = points[i * 2 + 1];
        }
        g.fillPolygon(px, py, n);
    }
}
