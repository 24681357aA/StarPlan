package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.menu.WirelessChannelMenu;
import com.tqls.starplan.generallogistics.client.gui.WirelessChannelScreen;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线频道 GUI 的 JEI ghost 录入（阶段 3 偏差 3 收尾，本任务补充项 1 的录入侧）：
 * 从 JEI 拖物品到 27 格过滤槽，走 {@link WirelessChannelMenu#setGhostItem}
 * （写镜像槽渲染；服务端落库统一走关窗时 SyncRouterPacket 整包回传）。
 * 与 PipeGhostIngredientHandler 同款实现（槽位矩形高亮 + 单击写入单件 ghost）。
 */
@OnlyIn(Dist.CLIENT)
public class WirelessChannelGhostIngredientHandler implements IGhostIngredientHandler<WirelessChannelScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(WirelessChannelScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        WirelessChannelMenu menu = screen.getMenu();
        List<Target<INGREDIENT>> targets = new ArrayList<>();
        var type = ingredient.getType();
        if (type != VanillaTypes.ITEM_STACK && type != NeoForgeTypes.FLUID_STACK) {
            return targets;
        }
        for (int i = 0; i < WirelessChannelMenu.SLOT_COUNT; i++) {
            if (menu.getSlot(i).isActive()) {
                targets.add(new ChannelTarget<>(screen, i));
            }
        }
        return targets;
    }

    @Override
    public void onComplete() {}

    @Override
    public boolean shouldHighlightTargets() {
        return true;
    }

    private static class ChannelTarget<INGREDIENT> implements Target<INGREDIENT> {
        private final Rect2i area;
        private final WirelessChannelScreen screen;
        private final int index;

        ChannelTarget(WirelessChannelScreen screen, int index) {
            this.screen = screen;
            this.index = index;
            WirelessChannelMenu menu = screen.getMenu();
            int x = screen.getGuiLeft() + menu.getSlot(index).x;
            int y = screen.getGuiTop() + menu.getSlot(index).y;
            this.area = new Rect2i(x, y, 18, 18);
        }

        @Override
        public @NotNull Rect2i getArea() {
            return area;
        }

        @Override
        public void accept(@NotNull INGREDIENT ingredient) {
            WirelessChannelMenu menu = screen.getMenu();
            if (ingredient instanceof ItemStack stack && !stack.isEmpty()) {
                // 镜像容器槽渲染即可；ghost 槽 mayPlace=false，不 broadcastChanges
                // （防服务端回滚清 ghost），落库走关窗整包（与 1.7e 同语义）。
                menu.setGhostItem(index, stack);
            } else if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                menu.setGhostFluid(index, fluid);
            }
        }
    }
}
