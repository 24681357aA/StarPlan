package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.client.gui.PipeMenu;
import com.tqls.starplan.generallogistics.client.gui.PipeScreen;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class PipeGhostIngredientHandler implements IGhostIngredientHandler<PipeScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(PipeScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        PipeMenu menu = (PipeMenu) screen.getMenu();
        List<Target<INGREDIENT>> targets = new ArrayList<>();

        for (int i = 0; i < 27; i++) {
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
            PipeMenu menu = (PipeMenu) screen.getMenu();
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
            // TODO: Implement ghost filter logic
        }
    }
}
