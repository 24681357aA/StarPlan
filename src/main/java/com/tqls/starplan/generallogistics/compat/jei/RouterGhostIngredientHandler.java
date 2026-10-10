package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.client.gui.RouterMenu;
import com.tqls.starplan.generallogistics.client.gui.RouterScreen;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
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

        for (int i = 0; i < 27; i++) {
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
            // TODO: Implement router filter logic
        }
    }
}
