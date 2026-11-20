package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.logic.PipeConfigSchema;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.utils.ModLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 通用管道实体（S4）。三介质（物/流/气）合一，{@code MEDIA_ITEM|MEDIA_FLUID|MEDIA_CHEMICAL}。
 * 三套独立过滤器 {@code filters[0]=物品 / [1]=流体 / [2]=化学}，引擎按介质经
 * {@link #filterFor} 取用；NBT 在 {@code Filters} 子表持久化。
 */
public class UniversalPipeTileEntity extends PipeTileEntity implements IItemHandler, IFluidHandler {
    private static final int TYPE_ITEM = 0;
    private static final int TYPE_FLUID = 1;
    private static final int TYPE_GAS = 2;

    private final PipeFilter[] filters = new PipeFilter[3];

    /**
     * 主构造器：由注册工厂以真实 BE type 调用（{@code super(type,…)} 修复旧实现在构造器里传 null
     * type、首次建实体即 NPE 的缺陷，X1）。
     */
    public UniversalPipeTileEntity(@NotNull BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        for (int i = 0; i < filters.length; i++) {
            filters[i] = new PipeFilter();
        }
    }

    /** 兼容旧签名（方块 createTileEntity 等既有调用点）；委托到真实 BE type。 */
    public UniversalPipeTileEntity(@Nullable BlockPos pos, @Nullable BlockState state) {
        this(ModBlockEntities.UNIVERSAL_PIPE_BE.get(), pos, state);
    }

    public PipeFilter getFilter(int type) {
        return filters[type];
    }

    @Override
    public int mediaMask() {
        return MEDIA_ITEM | MEDIA_FLUID | MEDIA_CHEMICAL;
    }

    @Override
    public PipeFilter filterFor(int media) {
        return switch (media) {
            case MEDIA_ITEM -> filters[TYPE_ITEM];
            case MEDIA_FLUID -> filters[TYPE_FLUID];
            case MEDIA_CHEMICAL -> filters[TYPE_GAS];
            default -> getFilter();
        };
    }

    /** 通用管道：任一套过滤器有内容即保留 BE（P-2 / RC-9）。 */
    @Override
    public boolean hasFilterContent() {
        for (PipeFilter filter : filters) {
            if (filter.hasContent()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int getSlots() {
        return 0;
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return stack;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return true;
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

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.loadAdditional(compound, provider);
        if (compound.contains("Filters", Tag.TAG_COMPOUND)) {
            CompoundTag filtersTag = compound.getCompound("Filters");
            for (int i = 0; i < filters.length; i++) {
                if (filtersTag.contains(String.valueOf(i), Tag.TAG_COMPOUND)) {
                    filters[i].load(filtersTag.getCompound(String.valueOf(i)), provider);
                }
            }
        }
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        super.saveAdditional(compound, provider);
        CompoundTag filtersTag = new CompoundTag();
        for (int i = 0; i < filters.length; i++) {
            filtersTag.put(String.valueOf(i), filters[i].save(new CompoundTag(), provider));
        }
        compound.put("Filters", filtersTag);
    }

    @Nullable
    @Override
    public CompoundTag getConfigNbt() {
        // 步骤 1.7b（X14）：三套过滤器齐备导出（旧实现只导出 filters[0]，流体/气体页
        // 打开 GUI 时拿不到服务端现值）。统一 schema：{GLConfigVersion, TransferMode, Filters:{0,1,2}}。
        HolderLookup.Provider provider = level != null ? level.registryAccess() : null;
        CompoundTag cfg = PipeConfigSchema.newConfig(transferMode);
        for (int i = 0; i < filters.length; i++) {
            PipeConfigSchema.putFilter(cfg, i, filters[i].save(new CompoundTag(), provider));
        }
        return cfg;
    }

    /**
     * 步骤 1.7b：覆写基类 {@code applyConfig}——旧继承实现把整包写进基类 {@code filter}，
     * 而引擎读的是 {@link #filterFor}（{@code filters[0/1/2]}），GUI 改动永远不生效。
     * 统一 schema 下按 {@code Filters.0/1/2} 分发到对应过滤器；缺失下标保持现值。
     */
    @Override
    public void applyConfig(CompoundTag cfg) {
        if (cfg == null) {
            return;
        }
        PipeConfigSchema.warnIfUnknownVersion(cfg);
        HolderLookup.Provider provider = level != null ? level.registryAccess() : null;
        if (PipeConfigSchema.hasFilters(cfg)) {
            for (int i = 0; i < filters.length; i++) {
                CompoundTag filterTag = PipeConfigSchema.filter(cfg, i);
                if (filterTag != null) {
                    // P2-5：GUI 回传必须走 loadPartial（PipeFilter:256-263 不变式）——
                    // 全量 load 会在部分回传时把未传字段清空（RC-15 关窗清数据复发）。
                    filters[i].loadPartial(filterTag, provider);
                }
            }
        } else {
            ModLog.LOGGER.debug("[GL] universal pipe applyConfig at {} ignored config without Filters sub-compound", getBlockPos());
        }
        if (cfg.contains(PipeConfigSchema.KEY_TRANSFER_MODE)) {
            transferMode = PipeConfigSchema.clampTransferMode(cfg.getInt(PipeConfigSchema.KEY_TRANSFER_MODE));
        }
        setChanged();
        // 与基类一致：GUI 写回后立即下发客户端（步骤 1.3，X4①）。
        syncData();
    }
}
