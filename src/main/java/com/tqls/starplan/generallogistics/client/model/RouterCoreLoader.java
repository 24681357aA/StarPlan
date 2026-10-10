package com.tqls.starplan.generallogistics.client.model;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import org.jetbrains.annotations.NotNull;

public class RouterCoreLoader implements IGeometryLoader<RouterCoreGeometry> {
    public static final RouterCoreLoader INSTANCE = new RouterCoreLoader();

    private RouterCoreLoader() {
    }

    @NotNull
    @Override
    public RouterCoreGeometry read(@NotNull JsonObject json, @NotNull JsonDeserializationContext context) {
        return new RouterCoreGeometry();
    }
}
