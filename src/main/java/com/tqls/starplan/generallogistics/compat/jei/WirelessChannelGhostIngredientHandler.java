package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.client.gui.WirelessChannelScreen;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public class WirelessChannelGhostIngredientHandler implements IGhostIngredientHandler<WirelessChannelScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(@NotNull WirelessChannelScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        // For wireless channel, we don't have filter slots like pipes
        // This handler is a placeholder for future implementation
        return List.of();
    }

    @Override
    public void onComplete() {}

    @Override
    public boolean shouldHighlightTargets() {
        return false;
    }
}
