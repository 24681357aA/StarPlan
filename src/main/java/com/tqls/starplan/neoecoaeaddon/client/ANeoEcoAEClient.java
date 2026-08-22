package com.tqls.starplan.neoecoaeaddon.client;

import com.tqls.starplan.neoecoaeaddon.api.AECOCellModels;
import com.tqls.starplan.neoecoaeaddon.client.all.ANEExtraModels;

public class ANeoEcoAEClient {
    public static void register() {
        ANEExtraModels.register();
    }

    public static void onClientSetup() {
        AECOCellModels.runDeferredRegistration();
    }
}
