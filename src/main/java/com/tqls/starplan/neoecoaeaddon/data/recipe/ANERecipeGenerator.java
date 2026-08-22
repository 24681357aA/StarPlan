package com.tqls.starplan.neoecoaeaddon.data.recipe;

import com.tterrag.registrate.providers.RegistrateRecipeProvider;

public class ANERecipeGenerator {
    public static void accept(RegistrateRecipeProvider provider) {
        AEcoMachineRecipes.init(provider);
    }
}
