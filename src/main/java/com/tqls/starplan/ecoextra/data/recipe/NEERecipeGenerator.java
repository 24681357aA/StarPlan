package com.tqls.starplan.ecoextra.data.recipe;

import com.tterrag.registrate.providers.RegistrateRecipeProvider;

public class NEERecipeGenerator {
    public static void accept(RegistrateRecipeProvider provider) {
        ECOEMachineRecipes.init(provider);
    }
}
