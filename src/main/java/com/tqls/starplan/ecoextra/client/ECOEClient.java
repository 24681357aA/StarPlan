package com.tqls.starplan.ecoextra.client;

import com.tqls.starplan.ecoextra.api.ECOECellModels;
import com.tqls.starplan.ecoextra.client.all.NEEExtraModels;

public class ECOEClient {
    public static void register() {
        NEEExtraModels.register();
    }

    public static void onClientSetup() {
        ECOECellModels.runDeferredRegistration();
    }
}
