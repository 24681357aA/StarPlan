package com.tqls.starplan.generallogistics.menu;

import com.tqls.starplan.generallogistics.blockentity.WirelessManagerTileEntity;
import com.tqls.starplan.generallogistics.network.GuiPayloads;
import net.minecraft.core.BlockPos;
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

public class WirelessChannelMenu extends AbstractContainerMenu implements com.tqls.starplan.generallogistics.menu.TagHost {
    /**
     * 过滤槽总数（2026-12-04：16 → 128，与 Pipe/Router/UniversalPipe 统一）。
     * 16 行 × 8 列 = 128 格固定挂载，靠滚动查看；可视 3 行。
     * 旧存档 Ghosts 按本值截断读入（{@link #loadGhosts}），协议格式不变。
     */
    public static final int SLOT_COUNT = 128;
    public static final int COLS = 8;
    public static final int ROWS = SLOT_COUNT / COLS;
    public static final int VISIBLE_ROWS = 3;
    /** 过滤槽区顶 y（gl_general_gui.png 洞 34..87）。 */
    public static final int FILTER_Y = 35;
    /** 玩家背包首行 / hotbar y（2026-12-04 统一 GL_General_GUI：142/200）。 */
    public static final int PLAYER_INV_Y = 142;
    public static final int HOTBAR_Y = 200;
    public static final MenuType<WirelessChannelMenu> TYPE = IMenuTypeExtension.create(WirelessChannelMenu::new);
    
    private final BlockPos managerPos;
    private final int channel;
    private final CompoundTag config;
    private final SimpleContainer filter;
    /** P-12：双端构造菜单都可取到 player level 的注册表访问器（ghost 编解码需要）。 */
    private final net.minecraft.core.HolderLookup.Provider registryAccess;
    private int type;
    private int transferMode;
    private int filterMode;
    private boolean blacklist;
    private boolean ignoreNbt;
    private boolean ignoreDurability;
    /** P-12：Tag 过滤串真相源（随整包往返服务端），对照 PipeMenu.tags。 */
    private final com.tqls.starplan.generallogistics.menu.TagList tags = new com.tqls.starplan.generallogistics.menu.TagList();
    /**
     * P-12：ghost 真相源（对照 PipeMenu.ghosts[]）——流体/化学 ghost 无法在物品槽呈现，
     * 容器只做物品 ghost 的镜像渲染，序列化以本数组为准，防止关窗时把非物品 ghost 覆盖清掉。
     */
    private final Object[] ghosts = new Object[SLOT_COUNT];
    /**
     * 面列表页开关（2026-11-28）。
     *
     * <p><b>为什么不用「增删 menu.slots」</b>：menu 在客户端与服务端是<b>两个独立实例</b>，
     * 而切页只发生在客户端。若客户端单方面移除 16 个 Slot，两端 slots 列表长度就不一致
     * （服务端 52 / 客户端 36），服务端下发的 {@code ClientboundContainerSetSlotPacket}
     * 用的是服务端下标，客户端按自己的下标去取就会<b>整体错位 16 格</b>（点第 1 格操作第 17 格），
     * 拿起放下即触发状态不一致 → 断开连接。此前正是这样崩的。</p>
     *
     * <p><b>正确做法</b>：slots 结构两端永远一致，只让 {@code Slot.isActive()} 在面列表页返回
     * false——{@code AbstractContainerScreen.render} 本身就是
     * {@code if (slot.isActive()) renderSlot(...)}，格子自然不画，且完全不影响同步。</p>
     */
    private boolean facesPageActive;
    /** 过滤槽滚动偏移（首行索引，0..ROWS-VISIBLE_ROWS）：纯客户端视图状态。 */
    private int filterScroll;
    /** 是否处于概览页（纯展示页：过滤槽失活不渲染）。 */
    private boolean overviewPage;

    public WirelessChannelMenu(int windowId, Inventory inv, FriendlyByteBuf buf) {
        this(windowId, inv, buf.readBlockPos(), buf.readInt(), GuiPayloads.readNbt(buf));
    }

    public WirelessChannelMenu(int windowId, Inventory inv, BlockPos managerPos, int channel, CompoundTag config) {
        super(TYPE, windowId);
        this.managerPos = managerPos;
        this.channel = channel;
        this.config = config == null ? new CompoundTag() : config.copy();
        this.filter = new SimpleContainer(SLOT_COUNT);
        this.registryAccess = inv.player != null ? inv.player.level().registryAccess() : null;
        // 阶段 3 偏差 3 收尾 + 问题12（P-12/RC-15）：从服务端现值初始化过滤器/黑白名单，
        // 并补 tags + ghosts 真相源装载（对照 PipeMenu.loadTags/loadGhosts）——
        // 此前只读 4 开关，tags/ghosts 现值根本没进 Menu，即使 buildConfig 补键也是凭空清空。
        // payload 唯一生产者是 WirelessManagerTileEntity.getChannelConfigNbt(channel)
        // （{Channel, Filters.0/1/2, Mode, Faces}），缺 Filters.0 时保持旧默认值。
        // P0-1：先解析 type，读取侧按「当前介质下标」取过滤器——
        // 此前恒读 "0"，导致流体/气体页显示的是物品过滤器。
        this.type = Math.max(0, Math.min(2, this.config.contains("Type") ? this.config.getInt("Type") : 0));
        CompoundTag itemFilter = this.config.getCompound("Filters").getCompound(String.valueOf(this.type));
        if (!itemFilter.isEmpty()) {
            this.filterMode = Math.max(0, Math.min(1, itemFilter.getInt("FilterMode")));
            this.blacklist = !itemFilter.contains("Blacklist") || itemFilter.getBoolean("Blacklist");
            this.ignoreNbt = !itemFilter.contains("IgnoreNbt") || itemFilter.getBoolean("IgnoreNbt");
            this.ignoreDurability = !itemFilter.contains("IgnoreDurability") || itemFilter.getBoolean("IgnoreDurability");
            loadTags(itemFilter);
            loadGhosts(itemFilter);
        }
        // （type 已在读取过滤器之前解析，见上方 P0-1）
        this.transferMode = Math.max(0, Math.min(2, this.config.contains("Mode") ? this.config.getInt("Mode") : 0));
        
        // Filter slots（三期：16 格 8×2 @(8,16)，与 wireless_channel.png / Screen 常量三处同步）
        // 2026-11-28：这 16 格与「面列表」共用同一块区域（均从 y=16 起），切到面列表页时
        // 必须让格子消失。用 Slot.isActive() 控制——AbstractContainerScreen.render 只对
        // isActive() 为 true 的槽调 renderSlot，格子自然不画；且 slots 结构两端一致，
        // 不破坏 ContainerSetSlot 的下标同步（增删 slots 会错位 16 格并断开连接）。
        for (int i = 0; i < VISIBLE_ROWS * COLS; i++) {
            addSlot(new GLGhostSlot(this::getGhost, i,
                    8 + i % COLS * 18, FILTER_Y + i / COLS * 18,
                    COLS, this::getFilterScroll) {
                @Override
                public boolean isActive() {
                    // ① 列表过滤模式；② 不在面列表页；③ 不在概览页。
                    return WirelessChannelMenu.this.filterMode == 0
                            && !WirelessChannelMenu.this.facesPageActive
                            && !WirelessChannelMenu.this.overviewPage;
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

    /**
     * 切换「面列表页」显示态（2026-11-28）。
     *
     * <p>只改一个布尔标志，{@code Slot.isActive()} 随之变化，格子自动显示/隐藏。
     * <b>绝不增删 {@code menu.slots}</b>——那会让客户端与服务端槽数不一致，
     * 服务端按自己的下标下发 ContainerSetSlot，客户端按错位的下标取 → 背包物品错位 → 断连。</p>
     *
     * @param active true=当前是面列表页（隐藏 16 格）
     */
    public void setFacesPageActive(boolean active) {
        this.facesPageActive = active;
    }

    @Override
    public boolean stillValid(@NotNull Player player) {
        // 步骤 3.3（X6 后半，阶段 3 范围）：区块已加载 + 距离 ≤8 格 + 目标仍是无线管理器实体。
        Level level = player.level();
        if (!level.isLoaded(managerPos)) {
            return false;
        }
        if (player.distanceToSqr(managerPos.getX() + 0.5D, managerPos.getY() + 0.5D, managerPos.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        return level.getBlockEntity(managerPos) instanceof WirelessManagerTileEntity;
    }
    
    @Override
    public @NotNull ItemStack quickMoveStack(@NotNull Player player, int index) { return ItemStack.EMPTY; }
    
    /**
     * JEI ghost 录入口（问题12 P-12：对照 PipeMenu.setGhostItem 改「写真相源 + 镜像槽渲染」——
     * 旧实现只写镜像槽，关窗整包无从序列化 =「只渲染不保存」）。
     */
    public void setGhostItem(int index, ItemStack stack) {
        if (index < 0 || index >= SLOT_COUNT) {
            return;
        }
        // 2026-11-28 介质页门禁：只有停在物品页（type==0）才允许写入物品标记。
        // 三介质页共用同一批可视槽，不按页拦截就会在物品页标进流体、流体页标进物品，
        // 而该标记会被写进当前页的 Filters.<type>，服务端按介质匹配时用不上（死数据）。
        // 清除（空栈）恒允许，否则跨页残留删不掉。
        boolean clearing = stack == null || stack.isEmpty();
        if (!clearing && this.type != 0) {
            return;
        }
        ItemStack copy = clearing ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.ghosts[index] = copy;
        filter.setItem(index, copy);
        storeCurrentTo(this.config, this.type);
    }

    /**
     * 流体 ghost 录入口：写真相源，镜像物品槽置空。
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
        this.ghosts[index] = clearing ? null : fluid.copy();
        filter.setItem(index, ItemStack.EMPTY);
        storeCurrentTo(this.config, this.type);
    }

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
        this.ghosts[index] = chemicalStack;
        filter.setItem(index, ItemStack.EMPTY);
        storeCurrentTo(this.config, this.type);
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

    private void loadGhosts(CompoundTag filterTag) {
        var ghostsTag = filterTag.getList("Ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ghostsTag.size() && i < SLOT_COUNT; i++) {
            Object ghost = com.tqls.starplan.generallogistics.logic.PipeFilter.readGhost(ghostsTag.getCompound(i), registryAccess);
            if (ghost instanceof ItemStack stack && !stack.isEmpty()) {
                this.ghosts[i] = stack.copyWithCount(1);
                filter.setItem(i, (ItemStack) this.ghosts[i]);
            } else if (ghost instanceof net.neoforged.neoforge.fluids.FluidStack fluid && !fluid.isEmpty()) {
                this.ghosts[i] = fluid.copy();
            }
        }
    }

    /**
     * W-1 修复：把当前 GUI 编辑值（四开关 + tags + ghosts[] 真相源）写入
     * config 的 {@code Filters.<media>}。三介质页共用 ghosts[]，序列化以真相源为准。
     */
    private void storeCurrentTo(CompoundTag cfg, int media) {
        CompoundTag filterTag = new CompoundTag();
        filterTag.putInt("FilterMode", Math.max(0, Math.min(1, filterMode)));
        filterTag.putBoolean("Blacklist", blacklist);
        filterTag.putBoolean("IgnoreNbt", ignoreNbt);
        filterTag.putBoolean("IgnoreDurability", ignoreDurability);
        tags.saveTo(filterTag);
        var ghostsTag = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < SLOT_COUNT; i++) {
            CompoundTag entry = new CompoundTag();
            com.tqls.starplan.generallogistics.logic.PipeFilter.writeGhost(this.ghosts[i], entry, registryAccess);
            ghostsTag.add(entry);
        }
        filterTag.put("Ghosts", ghostsTag);
        com.tqls.starplan.generallogistics.logic.PipeConfigSchema.putFilter(cfg, media, filterTag);
    }

    private void loadTags(CompoundTag filterTag) {
        tags.loadFrom(filterTag);
    }

    public java.util.List<String> getTags() {
        return tags.get();
    }

    /** 添加 tag（去重、去空白、上限 {@link com.tqls.starplan.generallogistics.logic.PipeFilter#MAX_TAGS}），成功返回 true。 */
    public boolean addTag(String raw) {
        return tags.add(raw);
    }

    public void removeTag(int index) {
        tags.remove(index);
    }

    public boolean editTag(int index, String raw) {
        return tags.edit(index, raw);
    }

    // Getters
    public BlockPos getManagerPos() { return managerPos; }
    public int getChannel() { return channel; }
    public CompoundTag getConfig() { return config; }
    public int getItemType() { return type; }
    public int getTransferMode() { return transferMode; }
    public int getFilterMode() { return filterMode; }
    public boolean isBlacklist() { return blacklist; }
    public boolean isIgnoreNbt() { return ignoreNbt; }
    public boolean isIgnoreDurability() { return ignoreDurability; }
    public SimpleContainer getFilter() { return filter; }

    /** 最大滚动偏移（首行索引上限）。 */
    public static int maxFilterScroll() {
        return Math.max(0, ROWS - VISIBLE_ROWS);
    }

    public int getFilterScroll() {
        return this.filterScroll;
    }

    /** 设置滚动偏移（Slot 的 realIndex 每次取用读它，无需改 Slot 坐标）。 */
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
    
    // Setters
    /**
     * 切换介质页（0=物品 / 1=流体 / 2=化学）（2026-11-28 修复）。
     *
     * <p><b>为什么必须重载过滤器</b>：payload 里的 {@code Filters} 是三个下标的完整集合，
     * 但 Menu 构造时只按当时的 {@code type} 装载了一个。此前 setType 只改字段不重载，
     * 导致切到流体/气体页后界面上显示/编辑的仍是物品页的 tags 与 ghost——用户看到的就是
     * 「标签过滤不显示过滤了哪些标签」。</p>
     */
    public void setType(int t) {
        int nt = Math.max(0, Math.min(2, t));
        if (nt == this.type) {
            return;
        }
        // W-1 修复：切页前先把当前页 store 回 config，避免被下面的 loadGhosts 覆盖丢失。
        storeCurrentTo(this.config, this.type);
        this.type = nt;
        // 从 payload 里取出该介质的过滤器并重载 tags/ghosts/四开关。
        CompoundTag f = this.config.getCompound("Filters").getCompound(String.valueOf(nt));
        if (!f.isEmpty()) {
            this.filterMode = Math.max(0, Math.min(1, f.getInt("FilterMode")));
            this.blacklist = !f.contains("Blacklist") || f.getBoolean("Blacklist");
            this.ignoreNbt = !f.contains("IgnoreNbt") || f.getBoolean("IgnoreNbt");
            this.ignoreDurability = !f.contains("IgnoreDurability") || f.getBoolean("IgnoreDurability");
            loadTags(f);
            loadGhosts(f);
        } else {
            // 该介质页从未配置过：清空界面状态，避免残留上一页的 tags/ghosts。
            this.tags.clear();
            java.util.Arrays.fill(this.ghosts, null);
            for (int i = 0; i < SLOT_COUNT; i++) {
                this.filter.setItem(i, ItemStack.EMPTY);
            }
        }
    }
    public void setTransferMode(int m) { transferMode = m; }
    public void setFilterMode(int m) { filterMode = m; }
    public void setBlacklist(boolean b) { blacklist = b; }
    public void setIgnoreNbt(boolean i) { ignoreNbt = i; }
    public void setIgnoreDurability(boolean i) { ignoreDurability = i; }
    
    /**
     * 组装回传包（问题12 P-12：键完备性契约——编辑域全集回传，空也要写空列表 = 故意清空）。
     * 服务端消费方 {@code WirelessManagerTileEntity.applyChannelConfig(channel, cfg)}
     * 走 {@code PipeFilter.loadPartial}（缺子键跳过、键存在即完整意图）。
     * Ghosts 以真相源 {@link #ghosts} 序列化（含流体 ghost，与容器槽镜像无关）；
     * Tags 以真相源 {@link #tags} 序列化——空 GUI 开/关窗原样往返 = 零副作用。
     */
    public CompoundTag buildConfig() {
        // W-1 修复：先把当前介质页写回 config（Filters 三页都齐全），再整体回传，
        // 避免「只序列化当前页」导致此前切过的介质页 ghost 丢失。
        // 服务端 applyChannelConfig 遍历 Filters.0/1/2 且键存在即 loadPartial，三页齐全即完整更新。
        storeCurrentTo(this.config, this.type);
        this.config.putInt("Channel", channel);
        this.config.putInt("Mode", Math.max(0, Math.min(2, transferMode)));
        // 遗留项 A8：介质焦点态随整包往返（服务端 applyChannelConfig 不消费 Type）。
        this.config.putInt("Type", Math.max(0, Math.min(2, type)));
        return this.config;
    }
}
