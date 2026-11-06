package com.tqls.starplan.generallogistics.blockentity;

import com.tqls.starplan.generallogistics.logic.PipeConfigSchema;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 管道方块实体基类（P0b-2）。抽取面 / 断开面 / 过滤 / 传输模式 / rr 指针，
 * 供 S1-S4 各管道子类继承。
 *
 * <p>{@link #serverTick} 驱动 {@link PipeTransferHandler#tickNetwork}（引擎，L2 根治点）；
 * NBT 走 1.21 的 {@code loadAdditional/saveAdditional(CompoundTag, HolderLookup.Provider)}。</p>
 */
public class PipeTileEntity extends BlockEntity {
    /** 介质掩码（引擎据此分支，避免 instanceof 具体管道类）。 */
    public static final int MEDIA_ITEM = 1;
    public static final int MEDIA_FLUID = 2;
    public static final int MEDIA_CHEMICAL = 4;

    protected boolean[] extractingSides = new boolean[Direction.values().length];
    protected boolean[] disconnectedSides = new boolean[Direction.values().length];
    private final PipeFilter filter = new PipeFilter();
    protected int transferMode;
    private int rrIndex;

    /**
     * 抽取面失效自检倒计时（用户实测根因修复的「加载路径」）。
     * 容器在管道区块未加载时被破坏 → 不会触发 {@code PipeBlock.neighborChanged}，
     * 重载后 {@code extractingSides} 残留（对着空气的抽取口）。这里在 BE 生命期最初的
     * 若干 tick 内自检一次；邻居区块尚未加载的面留待下 tick 重试，最多 400t（20s）后放弃。
     * transient：不入 NBT，每次新建/重载 BE 均为初值。
     */
    private int sideRecheckTicks = 400;

    public PipeTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 结构变更 → 引擎失效该网络 + 清能力缓存。 */
    public static void markPipesDirty(Level world, BlockPos pos) {
        PipeTransferHandler.bumpStructure(world, pos);
    }

    public boolean isExtracting(Direction side) {
        return extractingSides[side.get3DDataValue()];
    }

    /** 只读视图（渲染器读取，步骤 1.4）；索引见 {@link Direction#get3DDataValue()}。 */
    public boolean[] extractingSides() {
        return extractingSides;
    }

    public boolean isExtracting() {
        for (boolean e : extractingSides) {
            if (e) {
                return true;
            }
        }
        return false;
    }

    public boolean hasReasonToStay() {
        if (isExtracting()) {
            return true;
        }
        for (boolean d : disconnectedSides) {
            if (d) {
                return true;
            }
        }
        // P-2（RC-9/LP-2）：配置过过滤器的管道同样值得保留 BE——否则关掉最后一个
        // 抽取面时 BE 被回收，重开抽取后过滤器配置归零（用户配置静默丢失）。
        return hasFilterContent();
    }

    /**
     * 过滤器是否存有内容（tags 非空或任一 ghost 非空即 true）。
     * 单 filter 管道（S1/S2/S3）默认检查 {@link #filterFor} 返回的主过滤器；
     * 通用管道（S4）覆写遍历三套过滤器。模式位/黑白名单不算内容。
     */
    public boolean hasFilterContent() {
        return filter.hasContent();
    }

    public void setExtracting(Direction side, boolean extracting) {
        extractingSides[side.get3DDataValue()] = extracting;
        if (extracting) {
            PipeTransferHandler.bumpStructure(level, getBlockPos());
        }
        // 审计 P1#8：配置变更立即跑一轮（不再等 4~40 tick 退避）
        PipeTransferHandler.forceNetworkRun(level, getBlockPos());
        setChanged();
    }

    public boolean isDisconnected(Direction side) {
        return disconnectedSides[side.get3DDataValue()];
    }

    public void setDisconnected(Direction side, boolean disconnected) {
        disconnectedSides[side.get3DDataValue()] = disconnected;
        setChanged();
    }

    public PipeFilter getFilter() {
        return filter;
    }

    /**
     * 本管道搬运的介质掩码（引擎据此分支，避免 instanceof 具体管道类）。
     * 基类默认 0；S1-S4 子类覆写：
     * 物品管道 {@code MEDIA_ITEM}、流体管道 {@code MEDIA_FLUID}、气体管道 {@code MEDIA_CHEMICAL}、
     * 通用管道 {@code MEDIA_ITEM|MEDIA_FLUID|MEDIA_CHEMICAL}。
     */
    public int mediaMask() {
        return 0;
    }

    /**
     * 取指定介质的过滤器。单 filter 管道（S1/S2/S3）默认返回 {@link #getFilter()}；
     * 通用管道（S4）覆写按介质返回 {@code filters[0/1/2]}。
     */
    public PipeFilter filterFor(int media) {
        return filter;
    }

    public int getTransferMode() {
        return transferMode;
    }

    public void setTransferMode(int mode) {
        transferMode = mode;
        // 审计 P1#8：配置变更立即跑一轮
        PipeTransferHandler.forceNetworkRun(level, getBlockPos());
        setChanged();
    }

    /** 轮转指针（引擎公平分配用）。 */
    public int getAndIncrementRr() {
        return rrIndex++;
    }

    /**
     * 供 GUI 打开时读取现值 / 网络包回传配置。统一 schema 见 {@link PipeConfigSchema}：
     * {@code {GLConfigVersion:1, TransferMode:int, Filters:{0:…}}}。
     *
     * <p>S1-S3 单一过滤器只导出 {@code Filters.0}；S4 通用管道在子类覆写为三套齐备。</p>
     */
    @Nullable
    public CompoundTag getConfigNbt() {
        HolderLookup.Provider provider = level != null ? level.registryAccess() : null;
        CompoundTag cfg = PipeConfigSchema.newConfig(transferMode);
        PipeConfigSchema.putFilter(cfg, PipeConfigSchema.MEDIA_ITEM, filter.save(new CompoundTag(), provider));
        return cfg;
    }

    /**
     * 写回 GUI 配置（步骤 1.7b/1.8）。只认 {@link PipeConfigSchema} 整包：{@code Filters.<media>}
     * 按下标分发；缺失的下标保持现值（空包/半包不会清空过滤）。
     */
    public void applyConfig(CompoundTag cfg) {
        if (cfg == null) {
            return;
        }
        PipeConfigSchema.warnIfUnknownVersion(cfg);
        HolderLookup.Provider provider = level != null ? level.registryAccess() : null;
        if (PipeConfigSchema.hasFilters(cfg)) {
            for (int media = 0; media <= PipeConfigSchema.MEDIA_CHEMICAL; media++) {
                CompoundTag filterTag = PipeConfigSchema.filter(cfg, media);
                if (filterTag != null) {
                    filterFor(media).load(filterTag, provider);
                }
            }
        }
        if (cfg.contains(PipeConfigSchema.KEY_TRANSFER_MODE)) {
            transferMode = PipeConfigSchema.clampTransferMode(cfg.getInt(PipeConfigSchema.KEY_TRANSFER_MODE));
        }
        setChanged();
        // 步骤 1.3（X4①）：让 syncData() 不再是死代码——GUI/包写回配置后立即下发客户端，
        // 客户端 TE 的过滤器/模式与渲染读取的数据保持一致。
        syncData();
    }

    public void serverTick(Level level, BlockPos pos, BlockState state) {
        // 加载路径自检（容器在管道区块未加载时被破坏，neighborChanged 收不到）：
        // 仅生命期最初若干 tick 生效；全部面可判定即归零止损。
        if (this.sideRecheckTicks > 0) {
            if (revalidateExtractingSides(level, pos)) {
                this.sideRecheckTicks = 0;
            } else {
                this.sideRecheckTicks--;
            }
        }
        PipeTransferHandler.tickNetwork(this, level, pos);
    }

    /**
     * 逐面校验"仍标记抽取但已不可连"的面并清除（配套 {@code PipeBlock.neighborChanged} 的即时自检）。
     *
     * @return true = 所有抽取面都已可判定（无需再试）；false = 存在未加载邻居，需下 tick 重试。
     */
    private boolean revalidateExtractingSides(Level level, BlockPos pos) {
        if (!(level.getBlockState(pos).getBlock()
                instanceof com.tqls.starplan.generallogistics.blocks.PipeBlock pipeBlock)) {
            return true;
        }
        boolean pending = false;
        boolean cleared = false;
        for (Direction dir : Direction.values()) {
            if (!isExtracting(dir)) {
                continue;
            }
            if (!level.isLoaded(pos.relative(dir))) {
                pending = true; // 邻居区块未加载：无法判定，切勿误清
                continue;
            }
            if (!pipeBlock.isAbleToConnect(level, pos, dir)) {
                setExtracting(dir, false);
                cleared = true;
            }
        }
        if (cleared) {
            syncData();
            PipeTransferHandler.bumpStructure(level, pos);
        }
        return !pending;
    }

    @Override
    public void loadAdditional(CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        extractingSides = new boolean[Direction.values().length];
        ListTag extractingList = compound.getList("ExtractingSides", Tag.TAG_BYTE);
        for (int i = 0; i < extractingSides.length && i < extractingList.size(); i++) {
            extractingSides[i] = ((ByteTag) extractingList.get(i)).getAsByte() != 0;
        }
        disconnectedSides = new boolean[Direction.values().length];
        ListTag disconnectedList = compound.getList("DisconnectedSides", Tag.TAG_BYTE);
        for (int i = 0; i < disconnectedSides.length && i < disconnectedList.size(); i++) {
            disconnectedSides[i] = ((ByteTag) disconnectedList.get(i)).getAsByte() != 0;
        }
        if (compound.contains("FilterConfig")) {
            filter.load(compound.getCompound("FilterConfig"), provider);
        }
        transferMode = compound.getInt("TransferMode");
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag compound, HolderLookup.@NotNull Provider provider) {
        ListTag extractingList = new ListTag();
        for (boolean b : extractingSides) {
            extractingList.add(ByteTag.valueOf(b));
        }
        compound.put("ExtractingSides", extractingList);
        ListTag disconnectedList = new ListTag();
        for (boolean b : disconnectedSides) {
            disconnectedList.add(ByteTag.valueOf(b));
        }
        compound.put("DisconnectedSides", disconnectedList);
        compound.put("FilterConfig", filter.save(new CompoundTag(), provider));
        compound.putInt("TransferMode", transferMode);
    }

    @Override
    public @NotNull CompoundTag getUpdateTag(HolderLookup.@NotNull Provider provider) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, provider);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public void syncData(ServerPlayer player) {
        player.connection.send(getUpdatePacket());
    }

    public void syncData() {
        if (level == null || level.isClientSide) {
            return;
        }
        for (net.minecraft.world.entity.player.Player p : level.players()) {
            if (p instanceof ServerPlayer sp) {
                syncData(sp);
            }
        }
    }
}
