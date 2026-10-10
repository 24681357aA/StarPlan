package com.tqls.starplan.generallogistics.blocks.tileentity;

import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class GasPipeTileEntity extends PipeTileEntity implements IChemicalHandler {
    public GasPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        super(null, pos, state);
    }

    public IChemicalHandler getChemicalHandler() {
        return this;
    }

    @Override
    public int getChemicalTanks() { return 0; }

    @Override
    public @NotNull ChemicalStack getChemicalInTank(int tank) { return ChemicalStack.EMPTY; }

    @Override
    public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) { }

    @Override
    public long getChemicalTankCapacity(int tank) { return 0; }

    @Override
    public boolean isValid(int tank, @NotNull ChemicalStack stack) { return false; }

    @Override
    public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) { return stack; }

    @Override
    public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) { return ChemicalStack.EMPTY; }
}
