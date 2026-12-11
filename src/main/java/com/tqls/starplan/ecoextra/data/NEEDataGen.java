package com.tqls.starplan.ecoextra.data;

import com.tqls.starplan.ecoextra.data.recipe.NEERecipeGenerator;
import com.tterrag.registrate.providers.ProviderType;

import static com.tqls.starplan.ecoextra.ECOExtra.REGISTRATE;


public class NEEDataGen {
    public static void configureDataGen() {
        //REGISTRATE.addDataGenerator(ProviderType.LANG, NELangGenerator::accept);
        REGISTRATE.addDataGenerator(ProviderType.RECIPE, NEERecipeGenerator::accept);
    }
}
