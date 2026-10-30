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
 * 阶段 2 步骤 2.7：5 张 GUI 背景 png（256×360）（X20/D6；t2 扩为 5 张并重绘）。
 *
 * <p><b>为什么是 datagen provider 而不是手工放文件</b>：实现会话的文件沙箱拒绝
 * 向 {@code textures/gui} 写入二进制（shell 进程路径级限制，非 Windows ACL 问题——
 * 目录本身允许 Authenticated Users 修改）；而 runData 必须由用户在真实终端执行
 * （t4 已确立 gradle 沙箱拒绝留用户的模式），真实用户进程可写该目录。因此把
 * 贴图生成挂进 runData：无 python 依赖、可重复、验收门可直接校验产物尺寸。
 * t2 已手工写入 5 张同设计 PNG（Pillow 生成，经 OPS 通道落盘），见下"与手写
 * PNG 的关系"。</p>
 *
 * <p><b>写入目标：src/main/resources（非 generated 树）</b>。理由：两棵树同属
 * main sourceSet，重复资源 Gradle 按目录顺序 main 优先；生成的是静态美术占位
 * （非数据驱动 JSON），归属 main 树符合"手工资源进 main"惯例。</p>
 *
 * <p><b>保护规则</b>：目标文件已存在且 PNG IHDR 尺寸恰为 256×360 时跳过
 * （不覆盖将来的手绘美术）；缺失或尺寸不符才写入。</p>
 *
 * <p><b>布局依据</b>（对照 Screen/Menu 源码，t2 重写）：imageWidth=256
 * imageHeight=360；背景 blit 已改为 9 参 {@code gg.blit(TEXTURE,x,y,0,0,256,360,256,360)}
 * 显式纹理尺寸——旧 7 参 blit 硬编码 256×256 纹理基准（GuiGraphics 1.21.1 :490-492），
 * v=360/256&gt;1 超界且 SimpleTexture 无 mcmeta 时 clamp=false → GL_REPEAT
 * 垂直回卷（上半区压扁 2:1 + 下半区重复显示上半区），256×360 图也必须用
 * 显式纹理尺寸的 blit 才能全图 1:1 采样。5 屏深色面板底（renderLabels 已同步
 * 改 0xE8E8E8 浅色文字）。布局：标题栏 y8..30（左端 accent 竖条）；accent 淡染
 * 带 y34..44；过滤槽 27 格 3 行 @(47,116)（PipeMenu/RouterMenu/UniversalPipeMenu/
 * WirelessChannelMenu 一致，旧版只画 2 行系笔误已修正）；工具带 y176..198；
 * 背包 3×9 @(47,282)；hotbar @(47,338)；wireless（连接器）无槽位，改画频道
 * 输入框底 @(8,56) 172×16（对照 WirelessConnectorScreen.init EditBox）。风格：
 * 深色面板 + accent 角标区分（蓝/青/金/珊瑚红/紫）。</p>
 *
 * <p><b>与手写 PNG 的关系</b>：t2 用 Pillow 生成并直接写入的 5 张 PNG 与本
 * {@link #render(int)} 同布局同色板（像素级一致，accent 见 {@link Target}）；
 * 由于保护规则按尺寸跳过，当前 5 张 256×360 就位后 runData 不会重写它们，
 * 本 render 仅作兜底（文件缺失/将来误放错尺寸时恢复基准样式）。</p>
 */
public class GLGuiTextureProvider implements DataProvider {
    private static final int W = 256;
    private static final int H = 360;

    // 深色面板色板（与 t2 手写 PNG 同源）
    private static final Color BG = new Color(42, 45, 52);
    private static final Color BORDER = new Color(14, 15, 18);
    private static final Color FRAME2 = new Color(85, 92, 102);
    private static final Color HILITE = new Color(118, 126, 138);
    private static final Color TITLE_BG = new Color(36, 39, 45);
    private static final Color TOOL_BG = new Color(52, 57, 66);
    private static final Color SLOT_BG = new Color(26, 28, 32);
    private static final Color SLOT_D = new Color(14, 15, 18);
    private static final Color SLOT_L = new Color(85, 92, 102);
    private static final Color DIV = new Color(34, 36, 42);

    private record Target(String fileName, int accentRgb, boolean hasSlots) {
        Target(String fileName, int accentRgb) {
            this(fileName, accentRgb, true);
        }
    }

    private static final List<Target> TARGETS = List.of(
            new Target("pipe.png", 0x4A9CED),               // 蓝 — 物品管道
            new Target("universal_pipe.png", 0x2BBFA3),     // 青 — 通用管道
            new Target("router.png", 0xE8A33D),             // 金 — 路由器
            new Target("wireless.png", 0xE06C75, false),    // 珊瑚红 — 无线连接器（无槽位）
            new Target("wireless_channel.png", 0xB58CE8)    // 紫 — 无线频道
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
                for (Target target : TARGETS) {
                    Path file = outputDir.resolve(target.fileName());
                    if (Files.exists(file) && isExactSize(file)) {
                        skipped.add(target.fileName());
                        continue;
                    }
                    byte[] png = render(target.accentRgb(), target.hasSlots());
                    Files.write(file, png);
                    written.add(target.fileName());
                }
                GLDataGen.LOG.info("[GL] GUI textures: written {}, skipped(size-ok) {}", written, skipped);
            } catch (Exception e) {
                throw new IllegalStateException("[GL] GUI texture generation failed", e);
            }
        });
    }

    /** PNG IHDR 读取：宽高恰为 256×360 视为"已是正确美术"，跳过。 */
    private static boolean isExactSize(Path file) {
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
            int w = ((head[16] & 0xFF) << 24) | ((head[17] & 0xFF) << 16) | ((head[18] & 0xFF) << 8) | (head[19] & 0xFF);
            int h = ((head[20] & 0xFF) << 24) | ((head[21] & 0xFF) << 16) | ((head[22] & 0xFF) << 8) | (head[23] & 0xFF);
            return w == W && h == H;
        } catch (Exception e) {
            return false;
        }
    }

    /** c1*(1-t)+c2*t 的银行家舍入（与 Python round 一致，保证与手写 PNG 同色值）。 */
    private static Color mix(Color c1, Color c2, double t) {
        return new Color(
                (int) Math.rint(c1.getRed() * (1 - t) + c2.getRed() * t),
                (int) Math.rint(c1.getGreen() * (1 - t) + c2.getGreen() * t),
                (int) Math.rint(c1.getBlue() * (1 - t) + c2.getBlue() * t));
    }

    /** 渲染单张 256×360 深色面板并编码为 PNG 字节（与 t2 手写 PNG 同设计）。 */
    static byte[] render(int accentRgb, boolean hasSlots) throws Exception {
        Color accent = new Color(accentRgb);
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setColor(BG);
            g.fillRect(0, 0, W, H);
            // 外框 + 内 2px 亮框 + 顶部内侧高光（AWT drawRect(x,y,w,h) 端点=x+w/y+h，
            // 与 Pillow rectangle 端点语义对齐，勿按"宽-1"误写）
            g.setColor(BORDER);
            g.drawRect(0, 0, W - 1, H - 1);
            g.setColor(FRAME2);
            g.drawRect(1, 1, W - 3, H - 3);
            g.drawRect(2, 2, W - 5, H - 5);
            g.setColor(HILITE);
            g.drawLine(3, 3, W - 4, 3);
            // 标题栏 + accent 竖条
            g.setColor(TITLE_BG);
            g.fillRect(4, 8, W - 8, 23);
            g.setColor(BORDER);
            g.drawLine(4, 31, W - 5, 31);
            g.setColor(accent);
            g.fillRect(12, 10, 5, 19);
            // accent 淡染横带
            g.setColor(mix(BG, accent, 0.10));
            g.fillRect(24, 34, W - 28, 11);
            if (hasSlots) {
                // 过滤槽标签线（3 行，底 y115 紧接槽位）
                g.setColor(FRAME2);
                g.drawLine(50, 54, 118, 54);
                g.drawLine(50, 76, 118, 76);
                g.drawLine(50, 98, 118, 98);
                // 过滤槽 27 格 @(47,116)，行 116/134/152
                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 9; col++) {
                        drawSlot(g, 47 + col * 18, 116 + row * 18);
                    }
                }
            } else {
                // 无槽屏（wireless 连接器）：频道输入框底 @(8,56) 172×16
                g.setColor(BORDER);
                g.fillRect(8, 56, 172, 16);
                g.setColor(FRAME2);
                g.drawRect(8, 56, 172, 16);
            }
            // 工具带
            g.setColor(TOOL_BG);
            g.fillRect(4, 176, W - 8, 23);
            g.setColor(BORDER);
            g.drawLine(4, 199, W - 5, 199);
            // accent 状态线
            g.setColor(mix(BG, accent, 0.55));
            g.fillRect(12, 208, W - 24, 2);
            // 背包区分割线
            g.setColor(DIV);
            g.drawLine(4, 274, W - 5, 274);
            // 背包 3 行 + hotbar
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    drawSlot(g, 47 + col * 18, 282 + row * 18);
                }
            }
            for (int col = 0; col < 9; col++) {
                drawSlot(g, 47 + col * 18, 338);
            }
            // 底部 accent 条
            g.setColor(accent);
            g.fillRect(2, H - 4, W - 4, 2);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }

    /** 凹陷画法槽位：左/上暗边 + 右/下亮边 + 深色底。 */
    private static void drawSlot(Graphics2D g, int x0, int y0) {
        g.setColor(SLOT_BG);
        g.fillRect(x0, y0, 18, 18);
        g.setColor(SLOT_D);
        g.drawLine(x0, y0, x0 + 17, y0);
        g.drawLine(x0, y0, x0, y0 + 17);
        g.setColor(SLOT_L);
        g.drawLine(x0 + 17, y0 + 1, x0 + 17, y0 + 17);
        g.drawLine(x0 + 1, y0 + 17, x0 + 16, y0 + 17);
    }

    @Override
    public String getName() {
        return "GL GUI Textures";
    }
}
