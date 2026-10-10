package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.client.gui.PipeScreen;
import com.tqls.starplan.generallogistics.client.gui.RouterScreen;
import com.tqls.starplan.generallogistics.client.gui.UniversalPipeScreen;
import com.tqls.starplan.generallogistics.client.gui.WirelessChannelScreen;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

@OnlyIn(Dist.CLIENT)
@JeiPlugin
public class JeiCompatPlugin implements IModPlugin {
    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("general_logistics", "jei");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(PipeScreen.class, new PipeGhostIngredientHandler());
        registration.addGhostIngredientHandler(RouterScreen.class, new RouterGhostIngredientHandler());
        registration.addGhostIngredientHandler(UniversalPipeScreen.class, new UniversalPipeGhostIngredientHandler());
        registration.addGhostIngredientHandler(WirelessChannelScreen.class, new WirelessChannelGhostIngredientHandler());
    }
}
