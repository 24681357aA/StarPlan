package com.tqls.starplan.ecoextra.data;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ecoextra.data.recipe.NEERecipeGenerator;
import com.tterrag.registrate.providers.ProviderType;
import net.neoforged.fml.common.EventBusSubscriber;

import static com.tqls.starplan.StarPlan.REGISTRATE;

public class NEEDataGen {
    public static void configureDataGen() {
        //REGISTRATE.addDataGenerator(ProviderType.LANG, NELangGenerator::accept);
        REGISTRATE.addDataGenerator(ProviderType.RECIPE, NEERecipeGenerator::accept);
    }
}
