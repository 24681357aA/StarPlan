package com.tqls.starplan.generallogistics.blocks.tileentity;

import com.tqls.starplan.generallogistics.GLRegistries;
import mekanism.api.Action;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 气体管道实体（S3，Mekanism）。{@link #mediaMask()} = {@link #MEDIA_CHEMICAL}。
 * 实现 {@link IChemicalHandler} 仅作 0 罐直通；化学搬运由引擎在相邻化学容器间完成。
 */
public class GasPipeTileEntity extends PipeTileEntity implements IChemicalHandler {
    /**
     * 主构造器：由注册工厂以真实 BE type 调用（{@code super(type,…)} 修复旧实现在构造器里传 null
     * type、首次建实体即 NPE 的缺陷，X1）。
     */
    public GasPipeTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 兼容旧签名（方块 createTileEntity 等既有调用点）；委托到真实 BE type。 */
    public GasPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(GLRegistries.GAS_PIPE_BE.get(), pos, state);
    }

    @Override
    public int mediaMask() {
        return MEDIA_CHEMICAL;
    }

    @Override
    public int getChemicalTanks() {
        return 0;
    }

    @Override
    public @NotNull ChemicalStack getChemicalInTank(int tank) {
        return ChemicalStack.EMPTY;
    }

    @Override
    public void setChemicalInTank(int tank, @NotNull ChemicalStack stack) {
    }

    @Override
    public long getChemicalTankCapacity(int tank) {
        return 0;
    }

    @Override
    public boolean isValid(int tank, @NotNull ChemicalStack stack) {
        return false;
    }

    @Override
    public @NotNull ChemicalStack insertChemical(int tank, @NotNull ChemicalStack stack, @NotNull Action action) {
        return stack;
    }

    @Override
    public @NotNull ChemicalStack extractChemical(int tank, long amount, @NotNull Action action) {
        return ChemicalStack.EMPTY;
    }
}
