package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.menu.PipeMenu;
import com.tqls.starplan.generallogistics.client.gui.PipeScreen;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * S1-S3 管道 GUI 的 JEI ghost 录入（步骤 1.7e）：从 JEI 拖物品到过滤槽，
 * 以"槽位单击写入单件 ghost"的方式录入菜单容器，关 GUI 随整包回传服务端。
 */
@OnlyIn(Dist.CLIENT)
public class PipeGhostIngredientHandler implements IGhostIngredientHandler<PipeScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(PipeScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        PipeMenu menu = screen.getMenu();
        List<Target<INGREDIENT>> targets = new ArrayList<>();
        // 物品 + 流体 ghost（参考 1.20.1 双类型支持）
        var type = ingredient.getType();
        if (type != VanillaTypes.ITEM_STACK && type != NeoForgeTypes.FLUID_STACK) {
            return targets;
        }
        for (int i = 0; i < PipeMenu.SLOT_COUNT; i++) {
            if (menu.getSlot(i).isActive()) {
                targets.add(new PipeTarget<>(screen, i));
            }
        }
        return targets;
    }

    @Override
    public void onComplete() {}

    @Override
    public boolean shouldHighlightTargets() {
        return true;
    }

    private static class PipeTarget<INGREDIENT> implements Target<INGREDIENT> {
        private final Rect2i area;
        private final PipeScreen screen;
        private final int index;

        PipeTarget(PipeScreen screen, int index) {
            this.screen = screen;
            this.index = index;
            PipeMenu menu = screen.getMenu();
            int x = screen.getGuiLeft() + menu.getSlot(index).x;
            int y = screen.getGuiTop() + menu.getSlot(index).y;
            this.area = new Rect2i(x, y, 18, 18);
        }

        @Override
        public @NotNull Rect2i getArea() {
            return area;
        }

        @Override
        public void accept(@NotNull INGREDIENT ingredient) {
            PipeMenu menu = screen.getMenu();
            if (ingredient instanceof ItemStack stack && !stack.isEmpty()) {
                // 写真相源 ghosts[] + 镜像容器槽渲染（对照 1.20.1 参考 accept→setGhostItem）。
                // 不调 broadcastChanges：ghost 槽 mayPlace=false，客户端向服务端同步槽位会被
                // 拒发/回滚清掉 ghost；服务端落库统一走关窗时的 SyncFilterPacket 整包（applyConfig）。
                menu.setGhostItem(index, stack);
            } else if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                menu.setGhostFluid(index, fluid);
            }
        }
    }
}
