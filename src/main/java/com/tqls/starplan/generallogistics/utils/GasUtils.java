package com.tqls.starplan.generallogistics.utils;

import com.tqls.starplan.generallogistics.capabilities.ModCapabilities;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class GasUtils {
    private static @Nullable Class<?> chemicalHandlerClass = null;

    private GasUtils() {}

    public static boolean hasChemicalCapability(BlockEntity be, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled() || be == null) return false;
        try {
            IChemicalHandler handler = null;
            if (be.getLevel() != null) {
                handler = be.getLevel().getCapability(
                        ModCapabilities.GAS_HANDLER, be.getBlockPos(),
                        be.getLevel().getBlockState(be.getBlockPos()), be, facing);
            }
            return handler != null;
        } catch (Exception e) {
            return false;
        }
    }

    public static IChemicalHandler resolveChemicalHandler(BlockEntity be, Direction facing) {
        if (!MekanismUtils.isMekanismInstalled() || be == null) return null;
        try {
            if (be.getLevel() != null) {
                return be.getLevel().getCapability(
                        ModCapabilities.GAS_HANDLER, be.getBlockPos(),
                        be.getLevel().getBlockState(be.getBlockPos()), be, facing);
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    private static @Nullable Class<?> chemicalHandlerClass() {
        if (chemicalHandlerClass == null && MekanismUtils.isMekanismInstalled()) {
            try {
                chemicalHandlerClass = Class.forName("mekanism.api.chemical.IChemicalHandler");
            } catch (Throwable e) {
                chemicalHandlerClass = null;
            }
        }
        return chemicalHandlerClass;
    }
}
