package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.menu.RouterMenu;
import com.tqls.starplan.generallogistics.client.gui.RouterScreen;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class RouterGhostIngredientHandler implements IGhostIngredientHandler<RouterScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(RouterScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        RouterMenu menu = (RouterMenu) screen.getMenu();
        List<Target<INGREDIENT>> targets = new ArrayList<>();

        // 物品 + 流体 ghost（参考 1.20.1 双类型支持）
        Object ing = ingredient.getIngredient();
        if (!(ing instanceof net.minecraft.world.item.ItemStack) && !(ing instanceof FluidStack)) {
            return targets;
        }
        for (int i = 0; i < RouterMenu.SLOT_COUNT; i++) {
            if (menu.getSlot(i).isActive()) {
                targets.add(new RouterTarget<>(screen, i));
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

    private static class RouterTarget<INGREDIENT> implements Target<INGREDIENT> {
        private final Rect2i area;
        private final RouterScreen screen;
        private final int index;

        RouterTarget(RouterScreen screen, int index) {
            this.screen = screen;
            this.index = index;
            RouterMenu menu = (RouterMenu) screen.getMenu();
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
            // P-7d（RC-10）：JEI 拖入 → 写当前视图 ghost 真相源 + 镜像槽渲染。
            // 不调 broadcastChanges——ghost 槽 mayPlace=false，服务端统一走关窗整包
            // （RouterScreen.onClose → SyncRouterPacket → applyConfig）。
            RouterMenu menu = (RouterMenu) screen.getMenu();
            if (ingredient instanceof net.minecraft.world.item.ItemStack stack) {
                menu.setGhostItem(index, stack);
            } else if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                menu.setGhostFluid(index, fluid);
            }
        }
    }
}
