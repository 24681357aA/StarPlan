package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.menu.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeScreen;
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
 * S4 通用管道 GUI 的 JEI ghost 录入（步骤 1.7e）。物品页（{@code type==0}）接受
 * 物品 ghost；流体/化学页暂无对应槽容器（JEI 拖拽只有 ItemStack 目标实现，
 * 流体过滤走 Tag 输入），与非物品页返回空目标集。
 */
@OnlyIn(Dist.CLIENT)
public class UniversalPipeGhostIngredientHandler implements IGhostIngredientHandler<UniversalPipeScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(UniversalPipeScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        UniversalPipeMenu menu = screen.getMenu();
        boolean itemTab = menu.getItemType() == UniversalPipeMenu.TYPE_ITEM;
        boolean fluidTab = menu.getItemType() == UniversalPipeMenu.TYPE_FLUID;
        // Check if ingredient matches current filter type
        var type = ingredient.getType();
        if ((type == VanillaTypes.ITEM_STACK && itemTab) || (type == NeoForgeTypes.FLUID_STACK && fluidTab)) {
            return targets(screen, menu);
        }

        return List.of();
    }

    private <INGREDIENT> List<Target<INGREDIENT>> targets(UniversalPipeScreen screen, UniversalPipeMenu menu) {
        List<Target<INGREDIENT>> targets = new ArrayList<>();

        for (int i = 0; i < UniversalPipeMenu.SLOT_COUNT; i++) {
            if (menu.getSlot(i).isActive()) {
                targets.add(new UniversalTarget<>(screen, i));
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

    private static class UniversalTarget<INGREDIENT> implements Target<INGREDIENT> {
        private final Rect2i area;
        private final UniversalPipeScreen screen;
        private final int index;

        UniversalTarget(UniversalPipeScreen screen, int index) {
            this.screen = screen;
            this.index = index;
            UniversalPipeMenu menu = screen.getMenu();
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
            UniversalPipeMenu menu = screen.getMenu();
            if (ingredient instanceof ItemStack stack && !stack.isEmpty()) {
                // 只写客户端菜单（ghost 真相源 + 槽渲染 + config 同步）。
                // 不 broadcastChanges：ghost 槽 mayPlace=false，槽位同步会被服务端拒发回滚。
                menu.setGhostItem(index, stack);
            } else if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                menu.setGhostFluid(index, fluid);
            }
        }
    }
}
