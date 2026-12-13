package com.tqls.starplan.generallogistics.menu;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * GL 幽灵过滤槽（2026-11-28，对齐 AE2 {@code appeng.client.gui.me.common.RepoSlot}）。
 *
 * <p><b>为什么需要这个类</b>：过滤槽是「标记」而非真实存储——真相源是
 * {@code PipeMenu.ghosts[]}，原版槽位只负责<b>显示</b>。用普通 {@code Slot} 时，
 * 滚动要靠 {@code getContainerSlot()} 换映射，但原版渲染/点击走 {@code slots} 列表下标
 * （{@code AbstractContainerMenu.clicked} 用 {@code this.slots.get(slotId)}），两者不一致，
 * 表现就是「拖了滑块但槽里物品不变」。</p>
 *
 * <p><b>AE2 的解法</b>：槽位用<b>空容器</b>占位（防止其他 mod 基于 slot 的 inventory/index
 * 做交互），所有写操作封死，{@link #getItem()} 直接从真相源按
 * {@code scrollOffset * cols + offset} 取——滚动只改偏移，槽位对象与坐标永远不动。</p>
 *
 * <p><b>⚠ 必须两端都创建</b>：本类<b>不能</b>加 {@code @OnlyIn(Dist.CLIENT)}。
 * 若只在客户端创建，客户端 slots 会比服务端多出这些槽，导致
 * {@code ServerboundContainerClickPacket} 的 slotId 在两端指向不同东西——
 * 轻则物品乱跑（手持物品点格子 → 物品落进背包），重则背包错位断连。</p>
 *
 * <p><b>点击路径</b>：本类不接受原版点击（{@link #mayPlace}/{@link #mayPickup} 恒 false、
 * {@link #set}/{@link #remove} 空实现）。录入走 Screen 里的自定义逻辑
 * （{@code GLTagEditor.handleGhostSlotClickScrolled} → {@code PipeMenu.setGhostItem}）。</p>
 */
public class GLGhostSlot extends Slot {
    /**
     * 空容器占位：AE2 {@code ClientReadOnlySlot} 同款做法——
     * 防止第三方 mod 基于本槽的 container/index 尝试读写。
     */
    private static final Container EMPTY_INVENTORY = new SimpleContainer(0);

    /** 取 ghost 真相源的函数（通常传 {@code ghosts::get} 或 {@code menu::getGhost}）。 */
    private final IntFunction<Object> ghostAt;
    /** 本槽在可视网格中的局部序号（0..cols*rows-1），屏幕位置固定不变。 */
    private final int offset;
    /** 每行格数（换算滚动偏移用）。 */
    private final int cols;
    /** 当前滚动偏移（首行索引）提供者，每次取用现算。 */
    private final IntSupplier scrollSupplier;

    /**
     * @param ghostAt        真相源取值函数（入参=真实数据索引）
     * @param offset         可视网格局部序号
     * @param x              屏幕 x
     * @param y              屏幕 y
     * @param cols           每行格数
     * @param scrollSupplier 当前滚动偏移（首行索引）
     */
    public GLGhostSlot(IntFunction<Object> ghostAt, int offset, int x, int y, int cols,
                       IntSupplier scrollSupplier) {
        super(EMPTY_INVENTORY, 0, x, y);
        this.ghostAt = ghostAt;
        this.offset = offset;
        this.cols = cols;
        this.scrollSupplier = scrollSupplier;
    }

    /** 本槽当前对应的真实数据索引（滚动偏移 × 每行格数 + 局部序号）。 */
    public int realIndex() {
        return this.scrollSupplier.getAsInt() * this.cols + this.offset;
    }

    /**
     * 显示用物品栈：从真相源取，流体/化学 ghost 返回空（它们由
     * {@code GLGhostRenderer} 自绘层负责，原版槽位画不了）。
     */
    @Override
    public @NotNull ItemStack getItem() {
        Object ghost = this.ghostAt.apply(realIndex());
        return ghost instanceof ItemStack stack ? stack : ItemStack.EMPTY;
    }

    @Override
    public boolean hasItem() {
        return this.ghostAt.apply(realIndex()) instanceof ItemStack stack && !stack.isEmpty();
    }

    // ---- 原版写路径全封死（AE2 ClientReadOnlySlot 同款）----

    @Override
    public boolean mayPlace(@NotNull ItemStack stack) {
        return false;
    }

    @Override
    public void set(@NotNull ItemStack stack) {
        // 空实现：真相源只经 setGhostItem 写入。
    }

    @Override
    public int getMaxStackSize() {
        return 0;
    }

    @Override
    public @NotNull ItemStack remove(int amount) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean mayPickup(@NotNull Player player) {
        return false;
    }

    @Override
    public boolean isActive() {
        return true;   // 默认恒真；子类/匿名类可覆写做显隐（如路由器概览页/标签模式）
    }
}
