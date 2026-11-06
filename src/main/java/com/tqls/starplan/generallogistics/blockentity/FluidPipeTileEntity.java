package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 流体管道实体（S2）。{@link #mediaMask()} = {@link #MEDIA_FLUID}（只搬流体）。
 * 实现 {@link IFluidHandler} 仅作 0 罐直通；真实搬运由引擎在相邻容器间完成。
 */
public class FluidPipeTileEntity extends PipeTileEntity implements IFluidHandler {
    /**
     * 主构造器：由注册工厂以真实 BE type 调用（{@code super(type,…)} 修复旧实现在构造器里传 null
     * type、首次建实体即 NPE 的缺陷，X1）。
     */
    public FluidPipeTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 兼容旧签名（方块 createTileEntity 等既有调用点）；委托到真实 BE type。 */
    public FluidPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(ModBlockEntities.FLUID_PIPE_BE.get(), pos, state);
    }

    @Override
    public int mediaMask() {
        return MEDIA_FLUID;
    }

    @Override
    public int getTanks() {
        return 0;
    }

    @Override
    public @NotNull FluidStack getFluidInTank(int tank) {
        return FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return 0;
    }

    @Override
    public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
        return false;
    }

    @Override
    public int fill(@NotNull FluidStack resource, @NotNull FluidAction action) {
        return 0;
    }

    @Override
    public @NotNull FluidStack drain(@NotNull FluidStack resource, @NotNull FluidAction action) {
        return FluidStack.EMPTY;
    }

    @Override
    public @NotNull FluidStack drain(int maxDrain, @NotNull FluidAction action) {
        return FluidStack.EMPTY;
    }
}
