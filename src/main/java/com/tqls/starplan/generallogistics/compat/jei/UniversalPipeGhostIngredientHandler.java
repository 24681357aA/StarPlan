package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.client.gui.UniversalPipeMenu;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeScreen;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class UniversalPipeGhostIngredientHandler implements IGhostIngredientHandler<UniversalPipeScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(UniversalPipeScreen screen, ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        UniversalPipeMenu menu = (UniversalPipeMenu) screen.getMenu();
        boolean itemTab = menu.getItemType() == 0;
        
        // Check if ingredient matches current filter type
        if (ingredient.getType() == VanillaTypes.ITEM_STACK && itemTab) {
            return targets(screen, menu);
        }
        
        return List.of();
    }

    private <INGREDIENT> List<Target<INGREDIENT>> targets(UniversalPipeScreen screen, UniversalPipeMenu menu) {
        List<Target<INGREDIENT>> targets = new ArrayList<>();
        
        for (int i = 0; i < 27; i++) {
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
            UniversalPipeMenu menu = (UniversalPipeMenu) screen.getMenu();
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
            UniversalPipeMenu menu = (UniversalPipeMenu) screen.getMenu();
            // TODO: Implement ghost filter logic for universal pipe
        }
    }
}
