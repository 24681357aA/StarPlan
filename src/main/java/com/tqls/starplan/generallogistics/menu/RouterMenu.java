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
 * <p>假活性修正：27 个幽灵槽 {@code mayPlace=false} 保留（数据真源在视图数组，JEI 拖入经
 * {@link #setGhostItem}），{@code filterMode} 现为真值（每视图独立），isActive 语义成立。</p>
 */
public class RouterMenu extends AbstractContainerMenu {
    public static final int SLOT_COUNT = 27;
    public static final MenuType<RouterMenu> TYPE = IMenuTypeExtension.create(RouterMenu::new);

    /** 单个过滤视图（方向×类型）的全部可编辑状态。 */
    private static final class View {
        int filterMode;
        boolean blacklist = true;
        boolean ignoreNbt = true;
        boolean ignoreDurability = true;
        final List<String> tags = new ArrayList<>();
        final Object[] ghosts = new Object[SLOT_COUNT];
    }

    private final BlockPos pos;
    private final CompoundTag config;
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

    public RouterMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), GuiPayloads.readNbt(buf), GuiPayloads.readNbt(buf));
    }

    public RouterMenu(int windowId, Inventory inv, BlockPos pos, CompoundTag config, CompoundTag machinesTag) {
        super(TYPE, windowId);
        this.pos = pos;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(27);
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

        // Filter slots (27)：mayPlace=false 保留（ghost 经 setGhostItem 录入，全批关窗回传）。
        for (int i = 0; i < 27; i++) {
            addSlot(new Slot(filter, i, 8 + i % 9 * 18, 16 + i / 9 * 18) {
                @Override
                public boolean mayPlace(@NotNull ItemStack stack) { return false; }
                @Override
                public boolean mayPickup(@NotNull Player player) { return false; }
                @Override
                public boolean isActive() { return RouterMenu.this.current.filterMode == 0; }
            });
        }

        // Player inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, 9 + col + row * 9, 8 + col * 18, 138 + row * 18));
            }
        }

        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, 194));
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
            ListTag list = tag.getList("Tags", Tag.TAG_STRING);
            for (int i = 0; i < list.size() && i < PipeFilter.MAX_TAGS; i++) {
                view.tags.add(list.getString(i));
            }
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

    /** 当前方向视图对应的传输模式（GUI 按钮读写用，与 {@link #setTransferMode} 对称）。 */
    public int getTransferMode() {
        return direction == 0 ? inputTransferMode : outputTransferMode;
    }
    public int getFilterMode() { return current.filterMode; }
    public boolean isBlacklist() { return current.blacklist; }
    public boolean isIgnoreNbt() { return current.ignoreNbt; }
    public boolean isIgnoreDurability() { return current.ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }
    public List<String> getTags() { return java.util.Collections.unmodifiableList(current.tags); }
    public Object getGhost(int index) {
        return (index >= 0 && index < SLOT_COUNT) ? current.ghosts[index] : null;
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
        ItemStack copy = stack.copyWithCount(1);
        current.ghosts[index] = copy;
        filter.setItem(index, copy);
    }

    /** JEI 流体 ghost 录入口：写当前视图真相源，镜像物品槽置空。 */
    public void setGhostFluid(int index, net.neoforged.neoforge.fluids.FluidStack fluid) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        current.ghosts[index] = fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
    }

    // ---- Tags API（对照 PipeMenu，作用于当前视图）----

    /** 添加 tag（去重、去空白、上限 MAX_TAGS），成功返回 true。 */
    public boolean addTag(String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (tag.isEmpty() || tag.contains(" ") || current.tags.size() >= PipeFilter.MAX_TAGS) {
            return false;
        }
        for (String existing : current.tags) {
            if (existing.equalsIgnoreCase(tag)) {
                return false;
            }
        }
        current.tags.add(tag);
        return true;
    }

    public void removeTag(int index) {
        if (index >= 0 && index < current.tags.size()) {
            current.tags.remove(index);
        }
    }

    public boolean editTag(int index, String raw) {
        String tag = raw == null ? "" : raw.trim();
        if (index < 0 || index >= current.tags.size() || tag.isEmpty() || tag.contains(" ")) {
            return false;
        }
        current.tags.set(index, tag);
        return true;
    }

    // ---- 回传组装（键完备性契约）----

    /** 单视图 → filter 子表（4 开关 + Tags + Ghosts 27 项，全集回传）。 */
    private CompoundTag viewTag(View view) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("FilterMode", Math.max(0, Math.min(1, view.filterMode)));
        tag.putBoolean("Blacklist", view.blacklist);
        tag.putBoolean("IgnoreNbt", view.ignoreNbt);
        tag.putBoolean("IgnoreDurability", view.ignoreDurability);
        ListTag tagsTag = new ListTag();
        for (String t : view.tags) {
            tagsTag.add(StringTag.valueOf(t));
        }
        tag.put("Tags", tagsTag);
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
