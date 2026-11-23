package com.tqls.starplan.generallogistics.client.gui.components;

import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 化学（气体）ghost 图标渲染 —— <b>Mekanism 软依赖隔离类</b>（2026-11-23）。
 *
 * <p>本类直接 import mekanism 类，因此<b>只能</b>在
 * {@code MekanismUtils.isMekanismInstalled()} 返回 true 时被加载/调用
 * （调用方 {@link GLGhostRenderer#drawGhost} 已做守卫；无 Mek 环境绝不解发本类，
 * 不会 {@code NoClassDefFoundError}）。</p>
 *
 * <p>画法依据 Mek 自己的 GUI（{@code GuiChemicalGauge}）：
 * {@code MekanismRenderer.getChemicalTexture(stack)} 取 BLOCK_ATLAS 上的 sprite，
 * 再以 {@code Chemical.getTint()} 染色（Mek 的化学贴图是无色水纹，必须 tint 上色）。</p>
 */
@OnlyIn(Dist.CLIENT)
final class GLChemicalIconRenderer {

    private GLChemicalIconRenderer() {
    }

    /** @return true = 已绘制；空栈/sprite 缺失返回 false（调用方安全退化） */
    static boolean draw(GuiGraphics gg, Object chemicalStack, int x, int y, int size) {
        if (!(chemicalStack instanceof mekanism.api.chemical.ChemicalStack chem) || chem.isEmpty()) {
            return false;
        }
        var sprite = mekanism.client.render.MekanismRenderer.getChemicalTexture(chem);
        if (sprite == null) {
            return false;
        }
        int tint = 0xFF000000 | (chem.getChemicalHolder().value().getTint() & 0xFFFFFF);
        GLGhostRenderer.drawAtlasSprite(gg, sprite, x, y, size, tint, false);
        return true;
    }

    /** 化学 hover tooltip：名称 + 量（Mek ChemicalStack 的显示名组件）。 */
    static void tooltip(GuiGraphics gg, net.minecraft.client.gui.Font font, Object chemicalStack,
                        int x, int y) {
        if (!(chemicalStack instanceof mekanism.api.chemical.ChemicalStack chem) || chem.isEmpty()) {
            return;
        }
        String name = chem.getChemicalHolder().value().getTextComponent().getString();
        gg.renderTooltip(font, net.minecraft.network.chat.Component.literal(
                name + " " + chem.getAmount()), x, y);
    }
}
