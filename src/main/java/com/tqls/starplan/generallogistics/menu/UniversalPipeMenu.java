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
 * 通用管道 GUI（S4）。三套过滤器在统一 schema 下按下标 {@code Filters.0/1/2} 分组；
 * {@link #type} 表示 GUI 当前编辑的是哪一套（0 物品 / 1 流体 / 2 化学），由界面切换。
 * 构造时读取服务端现值（步骤 1.7c），{@link #stillValid} 同 {@link PipeMenu}（步骤 1.8）。
 */
public class UniversalPipeMenu extends AbstractContainerMenu implements com.tqls.starplan.generallogistics.menu.TagHost {
    /**
     * 过滤槽总数（2026-12-04：16 → 128，与 PipeMenu/Router 统一）。
     * 16 行 × 8 列 = 128 格全部固定挂载，靠滚动查看；可视 3 行。
     * 旧存档 Ghosts 按本值截断读入（{@link #loadFrom}），协议格式不变。
     */
    public static final int SLOT_COUNT = 128;
    /** 每行格数（与 gl_general_gui.png 的 8 列一致）。 */
    public static final int COLS = 8;
    /** 总行数 = SLOT_COUNT / COLS。 */
    public static final int ROWS = SLOT_COUNT / COLS;
    /** 可视行数（洞区 34..87 高 54 ÷ 行距 18 = 3 行）。 */
    public static final int VISIBLE_ROWS = 3;
    /** 过滤槽区顶 y（与 UniversalPipeScreen / gl_general_gui.png 三处同步）。 */
    public static final int FILTER_Y = 35;
    /** 玩家背包首行 / hotbar y（2026-12-04 统一 GL_General_GUI：142/200）。 */
    public static final int PLAYER_INV_Y = 142;
    public static final int HOTBAR_Y = 200;
    /** GUI 介质页下标：0=物品 / 1=流体 / 2=化学（与统一 schema 的 Filters 下标一致）。 */
    public static final int TYPE_ITEM = 0;
    public static final int TYPE_FLUID = 1;
    public static final int TYPE_GAS = 2;
    public static final MenuType<UniversalPipeMenu> TYPE = IMenuTypeExtension.create(UniversalPipeMenu::new);

    private final BlockPos pos;
    private final Direction side;
    private final CompoundTag config;
    private final SimpleContainer filter;
    /** 当前介质页的 ghost 真相源（ItemStack/FluidStack），与镜像容器槽并存；流体 ghost 不进物品槽。 */
    private final Object[] ghosts = new Object[SLOT_COUNT];
    /** 双端构造菜单都可取到 player level 的注册表访问器（ghost 编解码需要，不能传 null）。 */
    private final net.minecraft.core.HolderLookup.Provider registryAccess;
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** 当前介质页的 Tag 模式过滤串（最多 {@link PipeFilter#MAX_TAGS} 个），随整包往返服务端。 */
    private final com.tqls.starplan.generallogistics.menu.TagList tags = new com.tqls.starplan.generallogistics.menu.TagList();
    /** 过滤槽滚动偏移（首行索引，0..ROWS-VISIBLE_ROWS）：纯客户端视图状态，Slot 每次取用读它。 */
    private int filterScroll;
    /** 是否处于概览页（纯展示页：过滤槽失活不渲染，与 Router 一致）。 */
    private boolean overviewPage;

    public UniversalPipeMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readEnum(Direction.class), GuiPayloads.readNbt(buf));
    }

    public UniversalPipeMenu(int windowId, Inventory inv, BlockPos pos, Direction side, CompoundTag config) {
        super(TYPE, windowId);
        this.pos = pos;
        this.side = side;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(SLOT_COUNT);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        // 步骤 1.7c：去掉对旧幽灵键 "Type" 的误读（那是 GUI 编辑中的介质下标，不是服务端数据），
        // 默认展示物品页（0）。
        this.type = 0;
        this.transferMode = PipeMenu.clampTransferMode(this.config.getInt(PipeConfigSchema.KEY_TRANSFER_MODE));
        // 从统一 schema 读当前介质页的过滤器现值
        loadFrom(this.config, this.type);

        // Filter slots：可视 24 格（8×3），真相源 ghosts[] 按滚动偏移取（同 PipeMenu）。
        // ⚠ 必须两端都建（Menu 构造器内），只建客户端会让 slotId 两端错位。
        for (int i = 0; i < VISIBLE_ROWS * COLS; i++) {
            addSlot(new GLGhostSlot(this::getGhost, i,
                    8 + i % COLS * 18, FILTER_Y + i / COLS * 18,
                    COLS, this::getFilterScroll) {
                @Override
                public boolean isActive() {
                    return UniversalPipeMenu.this.filterMode == 0
                            && !UniversalPipeMenu.this.overviewPage;
                }
            });
        }

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    /** 把 {@code Filters.<media>} 的现值载入菜单字段与槽位（缺失下标重置为默认，避免残留上一页的值）。 */
    private void loadFrom(CompoundTag cfg, int media) {
        CompoundTag filterTag = PipeConfigSchema.filter(cfg, media);
        this.filterMode = 0;
        this.blacklist = true;
        this.ignoreNbt = true;
        this.ignoreDurability = true;
        this.tags.clear();
        for (int i = 0; i < SLOT_COUNT; i++) {
            filter.setItem(i, ItemStack.EMPTY);
            this.ghosts[i] = null;
        }
        if (filterTag == null) {
            return;
        }
        this.filterMode = Math.max(0, Math.min(1, filterTag.getInt("FilterMode")));
        this.blacklist = !filterTag.contains("Blacklist") || filterTag.getBoolean("Blacklist");
        this.ignoreNbt = !filterTag.contains("IgnoreNbt") || filterTag.getBoolean("IgnoreNbt");
        this.ignoreDurability = !filterTag.contains("IgnoreDurability") || filterTag.getBoolean("IgnoreDurability");
        tags.loadFrom(filterTag);

        var ghosts = filterTag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ghosts.size() && i < SLOT_COUNT; i++) {
            var ghost = PipeFilter.readGhost(ghosts.getCompound(i), registryAccess);
            if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                ItemStack copy = stack.copyWithCount(1);
                this.ghosts[i] = copy;
                filter.setItem(i, copy);
            } else if (ghost instanceof net.neoforged.neoforge.fluids.FluidStack fluid && !fluid.isEmpty()) {
                this.ghosts[i] = fluid.copy();
            } else {
                // 化学 ghost（Mek ChemicalStack 经 Object 承载，Menu 不 import mekanism 类型）——
                // 不镜像物品槽；缺此分支则切页/重开时会把化学页 ghost 清掉。
                Object chem = PipeFilter.copyChemicalGhost(ghost);
                if (chem != null) {
                    this.ghosts[i] = chem;
                }
            }
        }
    }

    /** 界面切介质页时调用：先把当前页写回 config，再载入新介质页现值。 */
    public void switchType(int newType) {
        if (newType < PipeConfigSchema.MEDIA_ITEM || newType > PipeConfigSchema.MEDIA_CHEMICAL) {
            return;
        }
        if (newType == this.type) {
            return;
        }
        storeCurrentTo(this.config, this.type);
        this.type = newType;
        loadFrom(this.config, newType);
        broadcastChanges();
    }

    /** 把当前 GUI 编辑值写入 {@code cfg} 的 {@code Filters.<media>}。
     *  仅物品页（media==0）的槽容器代表 ghost 列表；流体/化学页的 ghost 是 FluidStack，
     *  无法在物品槽呈现——切页时原样保留 config 里已有的 Ghosts 列表，防止被空槽覆盖清掉。 */
    private void storeCurrentTo(CompoundTag cfg, int media) {
        CompoundTag filterTag = new CompoundTag();
        filterTag.putInt("FilterMode", Math.max(0, Math.min(1, filterMode)));
        filterTag.putBoolean("Blacklist", blacklist);
        filterTag.putBoolean("IgnoreNbt", ignoreNbt);
        filterTag.putBoolean("IgnoreDurability", ignoreDurability);
        tags.saveTo(filterTag);

        if (media == TYPE_ITEM || media == TYPE_FLUID || media == TYPE_GAS) {
            // 三页全走真相源 ghosts[] 序列化（writeGhost 支持 i/f/c）——化学页原走
            // "保留旧值"分支，是因为 writeGhost 当时无化学分支；问题2 修复后化学 ghost
            // 必须随切页/关窗落 config，否则录入即丢。
            var ghosts = new net.minecraft.nbt.ListTag();
            for (int i = 0; i < SLOT_COUNT; i++) {
                CompoundTag entry = new CompoundTag();
                PipeFilter.writeGhost(this.ghosts[i], entry, registryAccess);
                ghosts.add(entry);
            }
            filterTag.put("Ghosts", ghosts);
        } else {
            CompoundTag existing = PipeConfigSchema.filter(cfg, media);
            if (existing != null && existing.contains("Ghosts", net.minecraft.nbt.Tag.TAG_LIST)) {
                filterTag.put("Ghosts", existing.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND).copy());
            }
        }
        PipeConfigSchema.putFilter(cfg, media, filterTag);
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 1.8：与 PipeMenu 相同的 8 格 + 管道 BE 判定。
        // 通用管道的服务端 BE 固定是 UniversalPipeTileEntity；openFilterGui 只对
        // extracting 面开 GUI，面/方块在会话中不会被更换类型。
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

    // Getters
    public BlockPos getPos() { return pos; }
    public Direction getSide() { return side; }
    public int getItemType() { return type; }
    public int getTransferMode() { return transferMode; }
    public int getFilterMode() { return filterMode; }
    public boolean isBlacklist() { return blacklist; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    public CompoundTag getConfig() { return config; }
    public java.util.List<String> getTags() { return tags.get(); }

    /** 最大滚动偏移（首行索引上限）。 */
    public static int maxFilterScroll() {
        return Math.max(0, ROWS - VISIBLE_ROWS);
    }

    public int getFilterScroll() {
        return this.filterScroll;
    }

    /** 设置滚动偏移（Slot 的 realIndex 每次取用都读它，无需改 Slot 坐标）。 */
    public void setFilterScroll(int scroll) {
        this.filterScroll = Math.max(0, Math.min(maxFilterScroll(), scroll));
    }

    /** 是否概览页（过滤槽失活）。 */
    public boolean isOverviewPage() {
        return this.overviewPage;
    }

    public void setOverviewPage(boolean v) {
        this.overviewPage = v;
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

    // Setters
    public void setType(int t) {
        switchType(t);
    }
    public void setTransferMode(int m) { transferMode = PipeMenu.clampTransferMode(m); }
    public void setFilterMode(int m) { filterMode = m; }
    public void setBlacklist(boolean b) { blacklist = b; }
    public void setIgnoreNbt(boolean i) { ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { ignoreDurability = i; }

    /**
     * 物品 ghost 录入口（物品页）：写容器槽 + 同步 config 的 Filters.0 ghost 列表。
     *
     * <p>2026-11-28 页门禁：只有当前停在物品页（{@code type == TYPE_ITEM}）时才允许写入。
     * 通用管道三介质共用同一批可视槽，若不按页拦截，在物品页拿流体罐也能标进去——
     * 而该标记会被写进 {@code Filters.0}（物品页），服务端匹配物品时用不上，纯死数据。
     * 清除（空栈）恒允许，否则跨页残留删不掉。</p>
     */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        boolean clearing = stack == null || stack.isEmpty();
        if (!clearing && this.type != TYPE_ITEM) {
            return;
        }
        ItemStack copy = clearing ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.ghosts[index] = copy;
        filter.setItem(index, copy);
        // 2026-11-28：同步到 config 时用**当前页**而不是固定 TYPE_ITEM——
        // 清除操作可能在流体/气体页触发（toggle 统一走 setGhostItem），
        // 固定写 TYPE_ITEM 会把当前页数据存错位置，且原页旧 ghost 残留。
        storeCurrentTo(this.config, this.type);
    }

    /**
     * 流体 ghost 录入口（流体页）：写真相源 + 同步 config 流体页 ghost 列表。
     *
     * <p>2026-11-28 页门禁：只有当前停在流体页时才允许写入（见 {@link #setGhostItem}）。
     * 空流体栈（清除）恒允许。</p>
     */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        boolean clearing = fluid == null || fluid.isEmpty();
        if (!clearing && this.type != TYPE_FLUID) {
            return;
        }
        this.ghosts[index] = clearing ? null : fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
        // 按当前页同步（清除可能在任意页触发，见 setGhostItem 注释）。
        storeCurrentTo(this.config, this.type);
    }

    /**
     * 手持化学容器 ghost 录入口（问题2，气体页，经 {@code GhostContainerResolver} 调用）：
     * {@code chemicalStack} 以 Object 承载 Mek ChemicalStack（软依赖隔离，本类与
     * client 屏均不 import mekanism 类型）；真相源写入后同步 config 气体页 ghost 列表，
     * 保证切页/关窗不丢。
     *
     * <p>2026-11-28 页门禁：只有当前停在气体页时才允许写入（见 {@link #setGhostItem}）。
     * null（清除）恒允许。</p>
     */
    public void setGhostChem(int index, Object chemicalStack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        if (chemicalStack != null && this.type != TYPE_GAS) {
            return;
        }
        this.ghosts[index] = chemicalStack;
        filter.setItem(index, ItemStack.EMPTY);
        // 按当前页同步（清除可能在任意页触发，见 setGhostItem 注释）。
        storeCurrentTo(this.config, this.type);
    }

    /** ghost 读取（渲染自绘用：fluid/chem 无 ItemStack 镜像，Screen 需要真相源）。 */
    public Object getGhost(int index) {
        return (index >= 0 && index < SLOT_COUNT) ? ghosts[index] : null;
    }

    /**
     * 指定格子是否已有标记（2026-11-28，供 GUI toggle 交互用）。
     *
     * <p>三种介质都算「有标记」：物品/流体判空，化学栈非 null 即可。</p>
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
        return true;
    }

    /**
     * 当前介质页（{@link #TYPE_ITEM} / {@link #TYPE_FLUID} / {@link #TYPE_GAS}）。
     *
     * <p>命名注意：不能叫 {@code getType()}——那会与 {@code AbstractContainerMenu.getType()}
     * （返回 {@code MenuType<?>}）冲突。</p>
     */
    public int getMediaType() {
        return this.type;
    }

    /**
     * 组装回传包：先把当前介质页写入 config（其余两页保持服务端下发时的原样），
     * 顶层带 {@code GLConfigVersion} + {@code TransferMode}（步骤 1.7a 统一 schema）。
     */
    public CompoundTag buildConfig() {
        storeCurrentTo(this.config, this.type);
        this.config.putInt(PipeConfigSchema.KEY_VERSION, PipeConfigSchema.VERSION);
        this.config.putInt(PipeConfigSchema.KEY_TRANSFER_MODE, transferMode);
        return this.config;
    }
}
