package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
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
 *
 * <p><b>软依赖 Mekanism</b>：本类<strong>不再 implements {@link IChemicalHandler}</strong>（否则类加载即需
 * Mekanism，无 Mekanism 时注册 BE / 加载类会崩）。改为内部懒创建空 0 罐直通 handler，
 * 由 {@link #getChemicalHandler()} 提供；仅 {@code GLCapabilities.registerGasHandlers}（已由
 * isMekanismInstalled 守卫）会取用。化学搬运仍由引擎在相邻化学容器间完成。</p>
 */
public class GasPipeTileEntity extends PipeTileEntity {
    /** 懒创建空 handler（Object 持有，类加载不触碰 Mekanism）。 */
    private Object chemicalHandler;

    /**
     * 主构造器：由注册工厂以真实 BE type 调用（{@code super(type,…)} 修复旧实现在构造器里传 null
     * type、首次建实体即 NPE 的缺陷，X1）。
     */
    public GasPipeTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 兼容旧签名（方块 createTileEntity 等既有调用点）；委托到真实 BE type。 */
    public GasPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(ModBlockEntities.GAS_PIPE_BE.get(), pos, state);
    }

    @Override
    public int mediaMask() {
        return MEDIA_CHEMICAL;
    }

    /** 空 0 罐直通化学 handler（原"自身即 handler"行为，移入内部懒类以隔离 Mekanism 类加载）。 */
    public IChemicalHandler getChemicalHandler() {
        if (chemicalHandler == null) {
            chemicalHandler = new EmptyChemicalHandler();
        }
        return (IChemicalHandler) chemicalHandler;
    }

    private static final class EmptyChemicalHandler implements IChemicalHandler {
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
}
