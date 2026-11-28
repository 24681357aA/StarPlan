package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.PipeTileEntity;
import com.tqls.starplan.generallogistics.logic.PipeConfigSchema;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import org.jetbrains.annotations.NotNull;

/**
 * 单一过滤器管道 GUI（S1/S2/S3）。构造时从服务端下发的统一 schema
 * {@link PipeConfigSchema}（{@code Filters.0}）读取现值，不再硬编码默认（步骤 1.7c）；
 * {@link #stillValid} 按"8 格内 + 目标仍是管道"判定（步骤 1.8）。
 */
public class PipeMenu extends AbstractContainerMenu implements com.tqls.starplan.generallogistics.menu.TagHost {
    /**
     * 过滤槽总数（2026-11-28：16 → 128）。
     *
     * <p>16 行 × 8 列 = 128 格，<b>全部固定挂载</b>，靠滚动查看——不做「填满自动加行」
     * 的动态增减，因为动态改 {@code slots} 长度会让两端索引不一致（背包错位断连的成因）。
     * 可视 3 行（{@link #VISIBLE_ROWS}），其余靠滚轮/滚动条。</p>
     *
     * <p>旧存档 Ghosts 数组按本值截断读入（{@link #loadGhosts}），协议格式不变；
     * 旧档只有 16 个条目，后 112 个读为空。</p>
     */
    public static final int SLOT_COUNT = 128;
    /** 每行格数（与 pipe.png 的 8 列一致）。 */
    public static final int COLS = 8;
    /** 总行数 = SLOT_COUNT / COLS。 */
    public static final int ROWS = SLOT_COUNT / COLS;
    /** 可视行数（pipe.png 槽位区 y=18..68 高 51 ÷ 行距 18 ≈ 3 行）。 */
    public static final int VISIBLE_ROWS = 3;
    /**
     * 过滤槽区顶 y（与 PipeScreen/pipe.png 三处同步）。
     * 2026-11-28 新版贴图实测：槽位 16×16 @(8,18) 起、列距 18、行距 18。
     * 注意：贴图预留了 8×3 槽位格，但本菜单只挂 16 格（8×2）——第 3 行是贴图留白，
     * 供将来扩容；当前不挂槽，视觉上空着。
     * 用户实测槽位视觉偏下 1px → 17。
     */
    public static final int FILTER_Y = 17;
    /** 玩家背包首行 / hotbar y（2026-11-28 pipe.png 176×208 实测：125/143/161 + 183，各上移 1px 对齐）。 */
    public static final int PLAYER_INV_Y = 124;
    public static final int HOTBAR_Y = 182;
    public static final MenuType<PipeMenu> TYPE = IMenuTypeExtension.create(PipeMenu::new);

    private final BlockPos pos;
    private final Direction side;
    private final SimpleContainer filter;
    /** 双端构造菜单都可取到 player level 的注册表访问器（ghost 编解码需要，不能传 null）。 */
    private final net.minecraft.core.HolderLookup.Provider registryAccess;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    private int transferMode;
    /**
     * 过滤槽滚动偏移（首行索引，0..ROWS-VISIBLE_ROWS）（2026-11-28）。
     *
     * <p>纯客户端视图状态，但必须放在 Menu 里——因为 {@code Slot} 的 y 坐标由 Menu 持有，
     * 滚动的本质是「重算各槽 y + 改 isActive」。服务端不需要它（服务端不看坐标），
     * 但两端 Menu 是同一份代码，故保留字段，由客户端滚动时改。</p>
     */
    private int filterScroll;
    /**
     * 本管道支持的介质位掩码（2026-11-28）。
     *
     * <p>取值来自 {@link PipeTileEntity#mediaMask()}：物品管道 {@code MEDIA_ITEM}、
     * 流体管道 {@code MEDIA_FLUID}、气体管道 {@code MEDIA_CHEMICAL}、
     * 通用管道三者按位或。</p>
     *
     * <p>用途：GUI 只启用对应类型的标记路径，避免「物品管道标流体」这类跨介质死数据。</p>
     */
    private int mediaMask;
    /** Tag 模式过滤串（最多 {@link PipeFilter#MAX_TAGS} 个），随整包往返服务端。 */
    private final com.tqls.starplan.generallogistics.menu.TagList tags = new com.tqls.starplan.generallogistics.menu.TagList();
    /**
     * ghost 真相源（对照 1.20.1 参考 PipeMenu.ghosts[]）：S2/S3 管道的 ghost 是
     * {@code FluidStack}/化学栈，无法在物品槽呈现——容器只做物品 ghost 的镜像渲染，
     * 序列化以本数组为准，防止关 GUI 时把非物品 ghost 覆盖清掉。
     */
    private final Object[] ghosts = new Object[SLOT_COUNT];

    public PipeMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readEnum(Direction.class), GuiPayloads.readNbt(buf));
    }

    public PipeMenu(int windowId, Inventory inv, BlockPos pos, Direction side, CompoundTag config) {
        super(TYPE, windowId);
        this.pos = pos;
        this.side = side;
        this.filter = new SimpleContainer(SLOT_COUNT);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        // 2026-11-28：解析本管道的介质掩码（物品/流体/气体各一位）。
        // GUI 据此只启用对应类型的标记路径——否则物品管道能标流体、流体管道能标物品，
        // 标记会写进 ghosts[] 但服务端匹配时用不上（死数据）。
        this.mediaMask = resolveMediaMask(inv, pos);
        // 步骤 1.7c：从服务端现值初始化。payload 唯一生产者是 PipeTileEntity.getConfigNbt()
        // （统一 schema），config 为空/缺 Filters.0 时保持与旧实现相同的默认值。
        CompoundTag filterTag = PipeConfigSchema.filter(config, PipeConfigSchema.MEDIA_ITEM);
        if (filterTag != null) {
            this.filterMode = clamp(filterTag.getInt("FilterMode"), 0, 1);
            this.blacklist = !filterTag.contains("Blacklist") || filterTag.getBoolean("Blacklist");
            this.ignoreNbt = !filterTag.contains("IgnoreNbt") || filterTag.getBoolean("IgnoreNbt");
            this.ignoreDurability = !filterTag.contains("IgnoreDurability") || filterTag.getBoolean("IgnoreDurability");
            loadTags(filterTag);
            loadGhosts(filterTag);
        }
        this.transferMode = clampTransferMode(config != null ? config.getInt(PipeConfigSchema.KEY_TRANSFER_MODE) : 0);

        // Filter slots（2026-11-28，对齐 AE2 RepoSlot 模式）
        //
        // 过滤槽是「标记」不是真实存储：真相源是 ghosts[]，GLGhostSlot 只负责显示。
        // ⚠ 必须在这里（Menu 构造器）建，两端都执行——若只在客户端 Screen 里建，
        // 客户端 slots 会比服务端多，ServerboundContainerClickPacket 的 slotId
        // 在两端指向不同槽位 → 手持物品点格子时物品会错位落进背包。
        for (int i = 0; i < VISIBLE_ROWS * COLS; i++) {
            addSlot(new GLGhostSlot(this::getGhost, i,
                    8 + i % COLS * 18, FILTER_Y + i / COLS * 18,
                    COLS, this::getFilterScroll));
        }

        // Player inventory (3 rows of 9)：vanilla 相对几何（hotbar = imageHeight-24）
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }

        // Hotbar (1 row of 9)
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    // ---- 介质掩码（2026-11-28）----

    /**
     * 从方块实体解析介质掩码。
     *
     * <p>客户端进 GUI 时方块实体通常已同步，{@code mediaMask()} 是常量返回（各子类覆写），
     * 不依赖同步字段，两端都可靠。</p>
     *
     * <p>兜底：拿不到实体时按「物品管道」处理——这与本类长期以来的默认行为一致
     * （{@link PipeConfigSchema#MEDIA_ITEM} 硬编码），不会让老场景突然失去标记能力。</p>
     */
    private static int resolveMediaMask(Inventory inv, BlockPos pos) {
        if (inv.player != null && inv.player.level() != null) {
            if (inv.player.level().getBlockEntity(pos) instanceof PipeTileEntity te) {
                int mask = te.mediaMask();
                if (mask != 0) {
                    return mask;
                }
            }
        }
        return PipeTileEntity.MEDIA_ITEM;
    }

    /** 本管道支持的介质位掩码（{@link PipeTileEntity#MEDIA_ITEM} 等按位或）。 */
    public int getMediaMask() {
        return this.mediaMask;
    }

    /** 是否支持指定介质（GUI 用它决定哪条标记路径可用）。 */
    public boolean supportsMedia(int mediaBit) {
        return (this.mediaMask & mediaBit) != 0;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    // ---- 过滤槽滚动（2026-11-28）----

    /** 最大滚动偏移（首行索引上限）。 */
    public static int maxFilterScroll() {
        return Math.max(0, ROWS - VISIBLE_ROWS);
    }

    public int getFilterScroll() {
        return this.filterScroll;
    }

    /**
     * 设置滚动偏移。
     *
     * <p>只改字段——{@link Slot#getContainerSlot()} 每次取用都会读它，所以下一帧渲染
     * 与点击就自动指向新窗口。不需要（也无法）改 Slot 坐标：{@code Slot.x/y} 是 final。</p>
     */
    public void setFilterScroll(int scroll) {
        this.filterScroll = clamp(scroll, 0, maxFilterScroll());
    }

    /** 引擎只认 0/1/2（{@code PipeTransferHandler.TRANSFER_*}），包伪造越界值回退轮转。 */
    public static int clampTransferMode(int mode) {
        return PipeConfigSchema.clampTransferMode(mode);
    }

    private void loadGhosts(CompoundTag filterTag) {
        var ghostsTag = filterTag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ghostsTag.size() && i < SLOT_COUNT; i++) {
            Object ghost = PipeFilter.readGhost(ghostsTag.getCompound(i), registryAccess);
            if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                this.ghosts[i] = stack.copyWithCount(1);
                filter.setItem(i, (ItemStack) this.ghosts[i]);
            } else if (ghost instanceof net.neoforged.neoforge.fluids.FluidStack fluid && !fluid.isEmpty()) {
                this.ghosts[i] = fluid.copy();
            } else {
                // 化学 ghost（Mek ChemicalStack 经 Object 承载，Menu 不 import mekanism 类型）
                Object chem = PipeFilter.copyChemicalGhost(ghost);
                if (chem != null) {
                    this.ghosts[i] = chem;
                }
            }
        }
    }

    /**
     * 物品 ghost 录入口（参考 1.20.1 setGhostItem）：写真相源 + 镜像到容器槽渲染。
     *
     * <p>2026-11-28 介质门禁：本管道不支持物品时拒绝写入。这是<b>最后一道防线</b>——
     * GUI 点击路径与 JEI/EMI 拖放路径都会经过这里，在此统一拦截可覆盖所有入口。
     * 否则物品管道能标流体、流体管道能标物品，标记会写进 {@code ghosts[]} 但服务端
     * 匹配时 {@code instanceof} 判断用不上（死数据）。</p>
     *
     * <p><b>⚠ 空栈（清除）不受门禁限制</b>：右键清除走的也是本方法（传 EMPTY），
     * 若一并挡掉，流体/化学管道上就永远删不掉已有 ghost。清除是无害操作，任何介质
     * 管道都应允许。</p>
     */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        // 清除（空栈）恒允许；写入才校验介质。
        boolean clearing = stack == null || stack.isEmpty();
        if (!clearing && !supportsMedia(PipeTileEntity.MEDIA_ITEM)) {
            return;
        }
        ItemStack copy = stack == null ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.ghosts[index] = copy;
        filter.setItem(index, copy);
    }

    /**
     * 流体 ghost 录入口（参考 1.20.1 setGhostFluid）：写真相源，镜像物品槽置空。
     *
     * <p>2026-11-28 介质门禁：本管道不支持流体时拒绝写入（见 {@link #setGhostItem}）。
     * 空流体栈（清除）恒允许。</p>
     */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        boolean clearing = fluid == null || fluid.isEmpty();
        if (!clearing && !supportsMedia(PipeTileEntity.MEDIA_FLUID)) {
            return;
        }
        this.ghosts[index] = clearing ? null : fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
    }

    /**
     * 手持化学容器 ghost 录入口（问题2，经 {@code GhostContainerResolver} 调用）：
     * {@code chemicalStack} 以 Object 承载 Mek ChemicalStack（软依赖隔离，本类与
     * client 屏均不 import mekanism 类型）；真相源 {@link #ghosts} 由
     * {@code PipeFilter.writeGhost} 的 "c" 分支序列化，镜像物品槽置空。
     *
     * <p>2026-11-28 介质门禁：本管道不支持化学介质时拒绝写入（见 {@link #setGhostItem}）。
     * null（清除）恒允许。</p>
     */
    public void setGhostChem(int index, Object chemicalStack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        if (chemicalStack != null && !supportsMedia(PipeTileEntity.MEDIA_CHEMICAL)) {
            return;
        }
        this.ghosts[index] = chemicalStack;
        filter.setItem(index, ItemStack.EMPTY);
    }

    public Object getGhost(int index) {
        return (index >= 0 && index < SLOT_COUNT) ? ghosts[index] : null;
    }

    /**
     * 指定格子是否已有标记（2026-11-28）。
     *
     * <p>供 GUI 的 toggle 交互使用：有标记则点击清除、无标记则写入。
     * 三种介质都算「有标记」——物品/流体/化学分别由不同类型承载，
     * 只判空不够（流体和化学都不是 {@code ItemStack}）。</p>
     */
    public boolean hasGhost(int index) {
        Object g = getGhost(index);
        if (g == null) {
            return false;
        }
        if (g instanceof ItemStack stack) {
            return !stack.isEmpty();
        }
        if (g instanceof net.neoforged.neoforge.fluids.FluidStack fluid) {
            return !fluid.isEmpty();
        }
        // 化学栈（Mek ChemicalStack，软依赖隔离）：非 null 即视为已标记。
        return true;
    }

    private void loadTags(CompoundTag filterTag) {
        tags.loadFrom(filterTag);
    }

    public java.util.List<String> getTags() {
        return tags.get();
    }

    /** 添加 tag（去重、去空白、上限 {@link PipeFilter#MAX_TAGS}），成功返回 true。 */
    public boolean addTag(String raw) {
        return tags.add(raw);
    }

    public void removeTag(int index) {
        tags.remove(index);
    }

    public boolean editTag(int index, String raw) {
        return tags.edit(index, raw);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 1.8（X30/X6）：替换恒 true——距离 ≤8 格 + 目标方块仍是管道 BE。
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(pos) instanceof PipeTileEntity;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }

    // Getters/Setters
    public BlockPos getPos() { return pos; }
    public Direction getSide() { return side; }
    public SimpleContainer getFilter() { return filter; }
    public int getFilterMode() { return filterMode; }
    public void setFilterMode(int mode) { filterMode = mode; }
    public boolean isBlacklist() { return blacklist; }
    public void setBlacklist(boolean bl) { blacklist = bl; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public void setIgnoreNbt(boolean ign) { ignoreNbt = ign; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public void setIgnoreDurability(boolean ign) { ignoreDurability = ign; }
    public int getTransferMode() { return transferMode; }
    public void setTransferMode(int mode) { transferMode = mode; }

    /**
     * 组装回传包（{@code PipeScreen.onClose()} 发 {@code SyncFilterPacket}）。
     * ghost 序列化以真相源 {@link #ghosts} 为准（含流体/化学 ghost）。
     */
    public CompoundTag buildConfig() {
        CompoundTag cfg = PipeConfigSchema.newConfig(transferMode);
        CompoundTag filterTag = new CompoundTag();
        filterTag.putInt("FilterMode", clamp(filterMode, 0, 1));
        filterTag.putBoolean("Blacklist", blacklist);
        filterTag.putBoolean("IgnoreNbt", ignoreNbt);
        filterTag.putBoolean("IgnoreDurability", ignoreDurability);
        tags.saveTo(filterTag);
        var ghosts = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag entry = new CompoundTag();
            // 以真相源 ghosts[] 序列化（保留流体/化学 ghost），不是容器槽
            PipeFilter.writeGhost(this.ghosts[i], entry, registryAccess);
            ghosts.add(entry);
        }
        filterTag.put("Ghosts", ghosts);
        PipeConfigSchema.putFilter(cfg, PipeConfigSchema.MEDIA_ITEM, filterTag);
        return cfg;
    }
}
