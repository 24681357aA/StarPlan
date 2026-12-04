package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.RouterTileEntity;
import com.tqls.starplan.generallogistics.logic.PipeFilter;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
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
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 路由器 GUI 菜单（P-7b / RC-10 重写）。
 *
 * <p>六视图编辑模型：{输入|输出}×{物品|流体|气体} 共 6 个过滤视图，方向/类型按钮切换时
 * 「存旧载新」（{@link #syncToView} → 切焦点 → {@link #syncFromView}），跨侧编辑不丢。
 * 每视图持有 tags + ghosts 真相源，关窗整包回传（键完备性契约①：编辑域全集回传，空也要写空列表）。</p>
 *
 * <p>回传协议（向后兼容双协议）：顶层 {@code Filters.<0/1/2>} = 当前视图（旧语义按 Dir 定侧）；
 * {@code Config.Input/.Output.<type>} = 双侧全部 4 开关 + Tags/Ghosts（新语义全量）。
 * 服务端 {@link RouterTileEntity#applyConfig} 优先 Config，缺省回落 Filters+Dir。</p>
 *
 * <p>假活性修正：16 个幽灵槽 {@code mayPlace=false} 保留（数据真源在视图数组，JEI 拖入经
 * {@link #setGhostItem}），{@code filterMode} 现为真值（每视图独立），isActive 语义成立。</p>
 */
public class RouterMenu extends AbstractContainerMenu implements com.tqls.starplan.generallogistics.menu.TagHost {
    /**
     * 过滤槽 128 格（8 列 × 16 行）（2026-12-03：统一到 GL_General_GUI 通用贴图，
     * 与管道同规格）。视图真相源 {@code View.ghosts[]} 按本值声明；旧存档 Ghosts
     * 16/24/27 项截断读入（{@link #loadView}），回传 {@link #viewTag} 写 128 项——
     * 向后兼容（前 N 格有值、其余为 null）。可视仅 {@link #VISIBLE_ROWS} 行，靠滚动看全。
     */
    public static final int SLOT_COUNT = 128;
    /** 每行列数（8 列，与贴图槽位格一致）。 */
    public static final int COLS = 8;
    /** 总行数（128/8 = 16 行数据）。 */
    public static final int ROWS = SLOT_COUNT / COLS;
    /** 可视行数（贴图槽位块 3 行 = 24 格窗口）。 */
    public static final int VISIBLE_ROWS = 3;
    /**
     * 过滤槽区顶 y（2026-12-03：统一 GL_General_GUI，洞 34..87，槽底第一行 36，
     * {@code slot.y = 槽底 - 1} = 35）。
     */
    public static final int FILTER_Y = 35;
    /** 玩家背包首行 / hotbar y（GL_General_GUI：背包槽底 143 / hotbar 201）。 */
    public static final int PLAYER_INV_Y = 142;
    public static final int HOTBAR_Y = 200;
    public static final MenuType<RouterMenu> TYPE = IMenuTypeExtension.create(RouterMenu::new);

    /** 单个过滤视图（方向×类型）的全部可编辑状态。 */
    private static final class View {
        int filterMode;
        boolean blacklist = true;
        boolean ignoreNbt = true;
        boolean ignoreDurability = true;
        final com.tqls.starplan.generallogistics.menu.TagList tags = new com.tqls.starplan.generallogistics.menu.TagList();
        final Object[] ghosts = new Object[SLOT_COUNT];
    }

    private final BlockPos pos;
    private final CompoundTag config;
    /** 打开 GUI 时下发的组机器清单（{@code RouterBlock.collectMachines}，只读展示用，
     *  供概览页 GLInfoRows 统计；不入 {@link #buildConfig} 回传协议）。 */
    private final CompoundTag machinesTag;
    private final SimpleContainer filter;
    /** ghost 编解码需要（对照 PipeMenu.registryAccess）。 */
    private final HolderLookup.Provider registryAccess;
    private int direction;
    private int type;
    private int inputTransferMode;
    private int outputTransferMode;
    /** 六视图（key = dir*3+type；dir 0=输入 1=输出，type 0=物品 1=流体 2=气体）。 */
    private final Map<Integer, View> views = new HashMap<>();
    /** 当前视图的镜像字段（活跃编辑面，getters/setters 直通）。 */
    private View current;
    /** 概览页标志：由 RouterScreen.switchPage 同步——概览页时过滤槽 isActive=false（纯展示页）。 */
    public boolean overviewPage = false;
    /** 过滤槽滚动偏移（首行索引，0..maxScroll）。客户端滚动改它；GLGhostSlot 按 offset*COLS+local 取 ghost。 */
    private int scrollOffset;

    /** 过滤槽最大滚动偏移（总行数 - 可视行数）。 */
    public static int maxScroll() {
        return Math.max(0, ROWS - VISIBLE_ROWS);
    }

    public int getScroll() {
        return this.scrollOffset;
    }

    public void setScroll(int s) {
        this.scrollOffset = Math.max(0, Math.min(maxScroll(), s));
    }

    public RouterMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), GuiPayloads.readNbt(buf), GuiPayloads.readNbt(buf));
    }

    public RouterMenu(int windowId, Inventory inv, BlockPos pos, CompoundTag config, CompoundTag machinesTag) {
        super(TYPE, windowId);
        this.pos = pos;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.machinesTag = machinesTag == null ? new CompoundTag() : machinesTag.copy();
        this.filter = new SimpleContainer(SLOT_COUNT);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        this.direction = Math.max(0, Math.min(1, this.config.getInt("Dir")));
        this.type = Math.max(0, Math.min(2, this.config.getInt("Type")));
        this.inputTransferMode = clampMode(this.config.contains("InputMode") ? this.config.getInt("InputMode") : 0);
        this.outputTransferMode = clampMode(this.config.contains("OutputMode") ? this.config.getInt("OutputMode") : 0);
        // 六视图装载：Input.{type} / Output.{type} 子表（7a 扩展下发），缺子表 = PipeFilter 默认值。
        for (int d = 0; d < 2; d++) {
            CompoundTag sideTag = this.config.getCompound(d == 0 ? "Input" : "Output");
            for (int t = 0; t < 3; t++) {
                View view = new View();
                loadView(view, sideTag.getCompound(String.valueOf(t)));
                views.put(viewKey(d, t), view);
            }
        }
        this.current = views.get(viewKey(direction, type));

        // Filter slots（2026-12-03 统一 GL_General_GUI）：128 格数据，可视 3 行 = 24 个
        // GLGhostSlot 窗口 + 滚动（滚动只改 scrollOffset，槽位对象/坐标不动）。
        // ghost 真相源是 current.ghosts[]（getGhost 按真实索引取），坐标与 Screen / 贴图严格同步。
        // 2026-11-22：概览页（overviewPage）或标签模式时过滤槽失活——不渲染不可点。
        for (int i = 0; i < VISIBLE_ROWS * COLS; i++) {
            addSlot(new GLGhostSlot(this::getGhost, i,
                    8 + i % COLS * 18, FILTER_Y + i / COLS * 18, COLS, this::getScroll) {
                @Override
                public boolean isActive() {
                    return !RouterMenu.this.overviewPage && RouterMenu.this.current.filterMode == 0;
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

    private static int viewKey(int dir, int type) {
        return dir * 3 + type;
    }

    /**
     * 传输模式取值范围：0=均分（按容量比例）、1=最近优先、2=最远优先、3=均分意图+逐台灌满、
     * 4=模式 3 的试验变体（每台机器槽数缓存，消除 Mek getSlots 热点；语义与模式 3 一致）。
     * <p>
     * 模式 3 语义：先按「总量/机器数」定均分目标，但每台的上限是它自己的空位——
     * 装不下的份额滚到下一台，直到所有机器塞满或总量耗尽。
     * 与模式 0 的区别：模式 0 按容量比例分配（大容量多拿），模式 3 保持均分意图（先平均分，剩余滚落）。
     */
    private static int clampMode(int m) {
        return Math.max(0, Math.min(4, m));
    }

    /** 从子表装载视图现值（缺键 = PipeFilter 默认）。 */
    private void loadView(View view, CompoundTag tag) {
        if (!tag.isEmpty()) {
            view.filterMode = Math.max(0, Math.min(1, tag.getInt("FilterMode")));
            view.blacklist = !tag.contains("Blacklist") || tag.getBoolean("Blacklist");
            view.ignoreNbt = !tag.contains("IgnoreNbt") || tag.getBoolean("IgnoreNbt");
            view.ignoreDurability = !tag.contains("IgnoreDurability") || tag.getBoolean("IgnoreDurability");
            view.tags.loadFrom(tag);
            ListTag ghostsTag = tag.getList("Ghosts", Tag.TAG_COMPOUND);
            for (int i = 0; i < ghostsTag.size() && i < SLOT_COUNT; i++) {
                Object ghost = PipeFilter.readGhost(ghostsTag.getCompound(i), registryAccess);
                if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                    view.ghosts[i] = stack.copyWithCount(1);
                } else if (ghost instanceof FluidStack fluid && !fluid.isEmpty()) {
                    view.ghosts[i] = fluid.copy();
                }
            }
        }
    }

    /** 当前镜像字段 → 视图（切焦点前存旧）。 */
    private void syncToView() {
        // current 即活跃视图，镜像直通无需拷贝；占位保证未来若引入缓存字段不漏写。
    }

    /** 视图 → 当前镜像字段（切焦点后载新）：交换活跃引用并同步 ghost 镜像槽。 */
    private void syncFromView() {
        this.current = views.get(viewKey(direction, type));
        for (int i = 0; i < SLOT_COUNT; i++) {
            Object ghost = current.ghosts[i];
            filter.setItem(i, ghost instanceof ItemStack stack && !stack.isEmpty() ? stack : ItemStack.EMPTY);
        }
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 3.3（X6 后半）：区块已加载 + 距离 ≤8 格 + 目标方块仍是路由器实体。
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        if (player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(pos) instanceof RouterTileEntity;
    }

    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }

    // ---- Getters ----
    public BlockPos getPos() { return pos; }
    public int getDirection() { return direction; }
    public int getFilterType() { return type; }
    public int getInputTransferMode() { return inputTransferMode; }
    public int getOutputTransferMode() { return outputTransferMode; }

    // ---- 概览统计（数据来自打开 GUI 时下发的 {@link #machinesTag}，只读、无假数据）----

    /** 组内机器总数（Machines 列表长度）。 */
    public int getMachineCount() {
        return machinesTag.getList("Machines", Tag.TAG_COMPOUND).size();
    }

    /** 组内机器按能力位掩码统计（mask 取 {@code RouterNetwork.CAP_*} 位组合）。 */
    public int getMachineCountByCaps(int mask) {
        int count = 0;
        for (var e : machinesTag.getList("Machines", Tag.TAG_COMPOUND)) {
            if ((e instanceof CompoundTag c && (c.getInt("C") & mask) != 0)) {
                count++;
            }
        }
        return count;
    }

    /** 组内路由器数（按 R 键路由器坐标去重）。 */
    public int getRouterCount() {
        java.util.Set<Long> routers = new java.util.HashSet<>();
        for (var e : machinesTag.getList("Machines", Tag.TAG_COMPOUND)) {
            if (e instanceof CompoundTag c) {
                routers.add(c.getLong("R"));
            }
        }
        return routers.size();
    }

    /** 当前方向视图对应的传输模式（GUI 按钮读写用，与 {@link #setTransferMode} 对称）。 */
    public int getTransferMode() {
        return direction == 0 ? inputTransferMode : outputTransferMode;
    }
    public int getFilterMode() { return current.filterMode; }
    public boolean isBlacklist() { return current.blacklist; }
    public boolean isIgnoreNbt() { return current.ignoreNbt; }
    public boolean isIgnoreDurability() { return current.ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    public List<String> getTags() { return current.tags.get(); }
    public Object getGhost(int index) {
        return (index >= 0 && index < SLOT_COUNT) ? current.ghosts[index] : null;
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
        if (g instanceof net.minecraft.world.item.ItemStack stack) {
            return !stack.isEmpty();
        }
        if (g instanceof net.neoforged.neoforge.fluids.FluidStack fluid) {
            return !fluid.isEmpty();
        }
        return true;
    }

    /**
     * 手持化学容器 ghost 录入口（2026-11-28 补，气体页）。
     *
     * <p>{@code chemicalStack} 以 Object 承载 Mek ChemicalStack（软依赖隔离，本类与
     * client 屏均不 import mekanism 类型）；真相源由 {@code PipeFilter.writeGhost}
     * 的 "c" 分支序列化，镜像物品槽置空。</p>
     *
     * <p>介质页门禁：只有停在气体页（type==2）才允许写入。null（清除）恒允许。</p>
     */
    public void setGhostChem(int index, Object chemicalStack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        if (chemicalStack != null && this.type != 2) {
            return;
        }
        current.ghosts[index] = chemicalStack;
        filter.setItem(index, ItemStack.EMPTY);
    }

    /**
     * 当前介质页（0=物品 / 1=流体 / 2=化学）（2026-11-28）。
     *
     * <p>Screen 需要它来判断该走哪条标记路径：物品页用物品路径、
     * 流体页用介质路径（手持罐→流体 ghost）。</p>
     */
    public int getMediaType() {
        return this.type;
    }

    // ---- Setters（方向/类型 = 存旧载新；其余写当前视图）----

    public void setDirection(int d) {
        int nd = Math.max(0, Math.min(1, d));
        if (nd != direction) {
            syncToView();
            direction = nd;
            syncFromView();
        }
    }

    public void setType(int t) {
        int nt = Math.max(0, Math.min(2, t));
        if (nt != type) {
            syncToView();
            type = nt;
            syncFromView();
        }
    }

    public void setFilterMode(int m) { current.filterMode = Math.max(0, Math.min(1, m)); }
    public void setBlacklist(boolean b) { current.blacklist = b; }
    public void setIgnoreNbt(boolean i) { current.ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { current.ignoreDurability = i; }

    /** 传输模式按当前方向写入对应侧。 */
    public void setTransferMode(int m) {
        int cm = clampMode(m);
        if (direction == 0) {
            inputTransferMode = cm;
        } else {
            outputTransferMode = cm;
        }
    }

    /** JEI ghost 录入口（P-7d 消费）：写当前视图真相源 + 镜像槽渲染。 */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        // 2026-11-28 介质页门禁：视图键是 (direction × type) 二维组合，但**只按 type 拦**——
        // 输入方向和输出方向都该能标物品。三介质页共用同一批可视槽，不按页拦截就会
        // 在物品页标进流体、流体页标进物品，标记被写进当前视图但服务端按介质匹配用不上。
        // 清除（空栈）恒允许，否则跨页残留删不掉。
        boolean clearing = stack == null || stack.isEmpty();
        if (!clearing && this.type != 0) {
            return;
        }
        ItemStack copy = clearing ? ItemStack.EMPTY : stack.copyWithCount(1);
        current.ghosts[index] = copy;
        filter.setItem(index, copy);
    }

    /**
     * 流体 ghost 录入口：写当前视图真相源，镜像物品槽置空。
     *
     * <p>2026-11-28 介质页门禁：只有停在流体页（type==1）才允许写入。空流体栈恒允许。</p>
     */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        boolean clearing = fluid == null || fluid.isEmpty();
        if (!clearing && this.type != 1) {
            return;
        }
        current.ghosts[index] = clearing ? null : fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
    }

    // ---- Tags API（对照 PipeMenu，作用于当前视图）----

    /** 添加 tag（去重、去空白、上限 MAX_TAGS），成功返回 true。 */
    public boolean addTag(String raw) {
        return current.tags.add(raw);
    }

    public void removeTag(int index) {
        current.tags.remove(index);
    }

    public boolean editTag(int index, String raw) {
        return current.tags.edit(index, raw);
    }

    // ---- 回传组装（键完备性契约）----

    /** 单视图 → filter 子表（4 开关 + Tags + Ghosts 27 项，全集回传）。 */
    private CompoundTag viewTag(View view) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("FilterMode", Math.max(0, Math.min(1, view.filterMode)));
        tag.putBoolean("Blacklist", view.blacklist);
        tag.putBoolean("IgnoreNbt", view.ignoreNbt);
        tag.putBoolean("IgnoreDurability", view.ignoreDurability);
        view.tags.saveTo(tag);
        ListTag ghostsTag = new ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag entry = new CompoundTag();
            PipeFilter.writeGhost(view.ghosts[i], entry, registryAccess);
            ghostsTag.add(entry);
        }
        tag.put("Ghosts", ghostsTag);
        return tag;
    }

    /**
     * 组装回传包：{Dir, Type, InputMode, OutputMode, Filters.{0/1/2}(当前视图全集),
     * Config.Input/.Output.<type>(六视图 4 开关+Tags+Ghosts 全量)}。
     * 服务端 applyConfig 优先 Config（全量、缺子键安全），回落 Filters+Dir（旧语义）。
     */
    public CompoundTag buildConfig() {
        config.putInt("Dir", direction);
        config.putInt("Type", type);
        config.putInt("InputMode", inputTransferMode);
        config.putInt("OutputMode", outputTransferMode);
        CompoundTag filters = new CompoundTag();
        for (int t = 0; t < 3; t++) {
            filters.put(String.valueOf(t), viewTag(views.get(viewKey(direction, t))));
        }
        config.put("Filters", filters);
        CompoundTag cfgRoot = new CompoundTag();
        for (int d = 0; d < 2; d++) {
            CompoundTag side = new CompoundTag();
            for (int t = 0; t < 3; t++) {
                side.put(String.valueOf(t), viewTag(views.get(viewKey(d, t))));
            }
            cfgRoot.put(d == 0 ? "Input" : "Output", side);
        }
        config.put("Config", cfgRoot);
        return config;
    }
}
