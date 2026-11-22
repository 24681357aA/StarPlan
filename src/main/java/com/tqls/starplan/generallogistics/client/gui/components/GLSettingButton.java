package com.tqls.starplan.generallogistics.client.gui.components;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tqls.starplan.StarPlan;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * GL 循环设置按钮（AE2 {@code SettingToggleButton} 蓝本移植，设计方案 v3 §4.1）：
 * <ul>
 *   <li><b>外观注册表</b>：{@link #register} 按 (模式, 值) 注册"专属图标 + tooltip 行"
 *       （AE2 {@code appearances} 同构）——每个状态一枚专属图标，不存在"同一图标+角标"；</li>
 *   <li><b>图标随状态切换</b>：渲染时取当前值的注册外观，从 icons.png sprite 集（16×16 格）
 *       按索引 blit；</li>
 *   <li><b>hover 即显状态</b>：{@link #getTooltipMessage()} 返回 模式名+当前值+灰字提示
 *       （未按下也显示当前状态）；</li>
 *   <li><b>左键正向 / 右键反向循环</b>：{@link #getNextValue(boolean)} 在有效值集合内循环，
 *       {@code validValues} 即 AE2 的 {@code EnumSet validValues} 有效值过滤（上下文可动态
 *       禁用部分值，不参与循环）；</li>
 *   <li>纯 int 值域（GL 现有配置全是 int/boolean，不做 AE2 的 Enum 泛型）。</li>
 * </ul>
 *
 * <p>tooltip 由宿主 Screen 在 renderLabels 中调用 {@link #getTooltipMessage()} +
 * {@code gg.renderComponentTooltip} 绘制（组件不自持 tooltip 生命周期）。</p>
 */
@OnlyIn(Dist.CLIENT)
public class GLSettingButton extends Button {
    /** 图标 sprite 集（datagen GLGuiTextureProvider 程序化生成，16×16 格 × 352 宽，
     *  22 枚；一期 13 枚 + 二期新增 13..18 + 三期新增 19..21：加号/绑定面收起/展开）。 */
    public static final ResourceLocation ICONS =
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "textures/gui/icons.png");
    public static final int SIZE = 18;
    public static final int ICON_SIZE = 16;
    public static final int TEX_W = 352;
    public static final int TEX_H = 16;

    /** 模式外观：sprite 集图标索引 + tooltip 行（AE2 ButtonAppearance 蓝本）。 */
    public record GLModeAppearance(int spriteIndex, List<Component> tooltipLines) {
    }

    /** 点击回调（方向循环已由按钮内部消费，回调方读 {@link #getCurrentValue()} 同步外部状态）。 */
    @FunctionalInterface
    public interface Handler {
        void handle(GLSettingButton button);
    }

    /** (模式, 值) → 外观 注册表（静态共享，跨屏复用；AE2 appearances 同构）。 */
    private static final Map<String, Map<Integer, GLModeAppearance>> APPEARANCES = new HashMap<>();

    /** 注册 (模式, 值) 的专属图标 + tooltip 行（重复注册覆盖，幂等）。 */
    public static void register(String setting, int value, int spriteIndex, Component... tooltipLines) {
        APPEARANCES.computeIfAbsent(setting, k -> new HashMap<>())
                .put(value, new GLModeAppearance(spriteIndex, List.of(tooltipLines)));
    }

    private final String setting;
    private final List<Integer> validValues;
    private final Handler handler;
    private int currentValue;

    /**
     * @param setting     模式标识（注册表键）
     * @param validValues 有序有效值集合（参与循环；集合外的值不参与，AE2 isValidValue 过滤）
     */
    public GLSettingButton(String setting, int initialValue, int[] validValues, Handler handler) {
        super(0, 0, SIZE, SIZE, Component.empty(),
                b -> ((GLSettingButton) b).triggerPress(false),
                Button.DEFAULT_NARRATION);
        this.setting = setting;
        this.currentValue = initialValue;
        this.validValues = Arrays.stream(validValues).boxed().toList();
        this.handler = handler;
    }

    public String getSetting() {
        return this.setting;
    }

    public int getCurrentValue() {
        return this.currentValue;
    }

    /** 外部同步当前值（值不在有效集合内则忽略）。 */
    public void setCurrentValue(int value) {
        if (this.validValues.contains(value)) {
            this.currentValue = value;
        }
    }

    /** 有效值内双向循环（AE2 EnumCycler.rotateEnum 语义：正向 +1 回绕，反向 -1 回绕）。 */
    public int getNextValue(boolean backwards) {
        int n = this.validValues.size();
        if (n == 0) {
            return this.currentValue;
        }
        int idx = this.validValues.indexOf(this.currentValue);
        if (idx < 0) {
            return this.validValues.get(0);
        }
        int next = backwards ? (idx - 1 + n) % n : (idx + 1) % n;
        return this.validValues.get(next);
    }

    /** 当前值的注册图标索引（未注册返回 -1）。 */
    public int getSpriteIndex() {
        GLModeAppearance app = appearance();
        return app == null ? -1 : app.spriteIndex();
    }

    /** hover tooltip：模式名 + 当前值 + 灰字提示（AE2 getTooltipMessage 蓝本）。 */
    public List<Component> getTooltipMessage() {
        GLModeAppearance app = appearance();
        return app == null ? List.of() : app.tooltipLines();
    }

    private GLModeAppearance appearance() {
        Map<Integer, GLModeAppearance> byValue = APPEARANCES.get(this.setting);
        return byValue == null ? null : byValue.get(this.currentValue);
    }

    private void triggerPress(boolean backwards) {
        this.currentValue = getNextValue(backwards);
        this.handler.handle(this);
    }

    /** 右键反向循环（AE2 isHandlingRightClick 的等价实现：右键在按钮上即拦截）。 */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.active && this.visible && button == 1 && this.clicked(mouseX, mouseY)) {
            this.playDownSound(Minecraft.getInstance().getSoundManager());
            this.triggerPress(true);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderWidget(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        boolean hovered = mouseX >= this.getX() && mouseY >= this.getY()
                && mouseX < this.getX() + this.width && mouseY < this.getY() + this.height;
        // AE2 设置按钮：#413F54 深色小方块，hover 提亮 + 亮色描边（低存在感）。
        int bg = hovered ? GLGuiColors.mix(GLGuiColors.BUTTON_BG, GLGuiColors.HIGHLIGHT, 0.22F)
                : GLGuiColors.BUTTON_BG;
        gg.fill(this.getX(), this.getY(), this.getX() + this.width, this.getY() + this.height,
                0xFF000000 | bg);
        if (hovered) {
            gg.renderOutline(this.getX(), this.getY(), this.width, this.height,
                    0xFF000000 | GLGuiColors.HIGHLIGHT);
        }
        GLModeAppearance app = appearance();
        if (app != null && app.spriteIndex() >= 0) {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            // 9 参显式纹理尺寸（icons.png 256×16）；每格 16×16，按索引取 u。
            gg.blit(ICONS, this.getX() + 1, this.getY() + 1,
                    app.spriteIndex() * ICON_SIZE, 0, ICON_SIZE, ICON_SIZE, TEX_W, TEX_H);
        }
    }
}
