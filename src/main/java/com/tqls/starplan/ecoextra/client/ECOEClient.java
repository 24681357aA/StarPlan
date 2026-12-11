package com.tqls.starplan.ecoextra.client;

import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.client.all.NEEExtraModels;
import net.neoforged.fml.ModContainer;

public class ECOEClient {
    public static void register(ModContainer container) {
        NEEExtraModels.register();
        container.getEventBus().addListener(NEEExtraModels::onRegisterExtraModels);
    }

    public static void onClientSetup() {
        ECOECellModels.runDeferredRegistration();
    }
}
