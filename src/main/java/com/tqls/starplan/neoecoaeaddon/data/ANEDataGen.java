package com.tqls.starplan.neoecoaeaddon.data;

import com.tqls.starplan.neoecoaeaddon.data.recipe.ANERecipeGenerator;
import com.tterrag.registrate.providers.ProviderType;

import static com.tqls.starplan.StarPlan.REGISTRATE;

public class ANEDataGen {
    public static void configureDataGen() {
        REGISTRATE.addDataGenerator(ProviderType.RECIPE, ANERecipeGenerator::accept);
    }
}
