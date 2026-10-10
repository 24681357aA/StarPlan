package com.tqls.starplan.ecoextra.api.integration;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Objects;

public final class IntegrationInstance {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(cn.dancingsnow.neoecoae.api.integration.IntegrationInstance.class);
    private final String modid;
    private final String className;
    private Class<?> clazz;
    private Object instance;
    private MethodHandle constructor;
    private MethodHandle loader;
    private MethodHandle clientLoader;

    public IntegrationInstance(String modid, String className) {
        try {
            this.modid = modid;
            this.className = className;
        } catch (final java.lang.Throwable $ex) {
            throw lombok.Lombok.sneakyThrow($ex);
        }
    }

    public void newInstance() {
        try {
            if (this.clazz == null) {
                this.clazz = Class.forName(className);
                MethodHandles.Lookup lookup = MethodHandles.lookup();
                this.constructor = lookup.findConstructor(clazz, MethodType.methodType(void.class));
                MethodHandle loader;
                try {
                    loader = lookup.findVirtual(clazz, "apply", MethodType.methodType(void.class));
                } catch (ReflectiveOperationException e) {
                    loader = null;
                }
                this.loader = loader;
                try {
                    loader = lookup.findVirtual(clazz, "applyClient", MethodType.methodType(void.class));
                } catch (ReflectiveOperationException e) {
                    loader = null;
                }
                this.clientLoader = loader;
                if (this.loader == null && this.clientLoader == null) {
                    log.warn("Integration {} does not declare any loader method.", className);
                }
            }
            if (instance == null) {
                instance = constructor.invoke();
            }
        } catch (final java.lang.Throwable $ex) {
            throw lombok.Lombok.sneakyThrow($ex);
        }
    }

    public void invoke() {
        try {
            if (loader != null) {
                loader.invoke(instance);
            }
        } catch (final java.lang.Throwable $ex) {
            throw lombok.Lombok.sneakyThrow($ex);
        }
    }

    public void invokeClient() {
        try {
            if (clientLoader != null) {
                clientLoader.invoke(instance);
            }
        } catch (final java.lang.Throwable $ex) {
            throw lombok.Lombok.sneakyThrow($ex);
        }
    }

    public String modid() {
        return modid;
    }

    public Object instance() {
        return instance;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) return true;
        if (obj == null || obj.getClass() != this.getClass()) return false;
        var that = (IntegrationInstance) obj;
        return Objects.equals(this.modid, that.modid()) && Objects.equals(this.className, that.className);
    }

    @Override
    public int hashCode() {
        return Objects.hash(modid, className);
    }

    @Override
    public String toString() {
        return "IntegrationInstance[" + "modid=" + modid + ", " + "className=" + className + ", " + "instance=" + instance + ", " + "loader=" + loader + ", " + "clientLoader=" + clientLoader + ']';
    }
}
