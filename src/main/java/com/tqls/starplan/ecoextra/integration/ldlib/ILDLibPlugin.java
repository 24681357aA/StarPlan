package com.tqls.starplan.ecoextra.integration.ldlib;

import cn.dancingsnow.neoecoae.all.NERegistries;
import cn.dancingsnow.neoecoae.api.IECOTier;
import cn.dancingsnow.neoecoae.api.storage.ECOCellType;
import com.lowdragmc.lowdraglib2.plugin.LDLibPlugin;
import com.lowdragmc.lowdraglib2.syncdata.AccessorRegistries;
import com.lowdragmc.lowdraglib2.syncdata.accessor.direct.RegistryAccessor;
import com.tqls.starplan.ecoextra.all.NEERegistries;

@LDLibPlugin
public class ILDLibPlugin {
    public void onLoad() {
        AccessorRegistries.setPriority(101);
        AccessorRegistries.registerAccessor(RegistryAccessor.of(ECOCellType.class, NERegistries.CELL_TYPE));
        AccessorRegistries.registerAccessor(RegistryAccessor.of(IECOTier.class, NEERegistries.ECO_TIER));
    }
}
