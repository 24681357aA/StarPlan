package com.tqls.starplan.generallogistics.compat.jade;

import mekanism.client.render.IFancyFontRenderer.TextAlignment;
import mekanism.common.integration.lookingat.LookingAtElement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.ui.Element;

/**
 * 复刻 Mekanism 私有 {@code JadeTooltipRenderer.MekElement}（包私有不可直接 new）：
 * 把一个 Mekanism {@link LookingAtElement}（FluidElement/ChemicalElement，自带 图标+进度条+“名称：数量 mB”文字）
 * 包装成 Jade {@link Element}，可选在其上方画一行标题（如“液体：水”）。
 *
 * <p>仅客户端使用；仅当 Mekanism 在场、由 tooltip provider 在 {@code isMekanismInstalled()} 守卫内实例化。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class GLMekElement extends Element {
    @Nullable
    private final Component text;
    private final LookingAtElement element;

    public GLMekElement(@Nullable Component text, LookingAtElement element) {
        this.element = element;
        this.text = text;
    }

    @Override
    public Vec2 getSize() {
        int width = element.getWidth();
        int height = element.getHeight() + 2;
        if (text != null) {
            width = Math.max(width, 96);
            height += 14;
        }
        return new Vec2(width, height);
    }

    @Override
    public void render(GuiGraphics guiGraphics, float rawX, float rawY, float maxX, float maxY) {
        int x = Mth.floor(rawX);
        int y = Mth.floor(rawY);
        if (text != null) {
            element.drawScrollingString(guiGraphics, text, x, y + 3, TextAlignment.LEFT, 0xFFFFFF, 4, false);
            y += 13;
        }
        element.render(guiGraphics, x, y + 1);
    }
}
