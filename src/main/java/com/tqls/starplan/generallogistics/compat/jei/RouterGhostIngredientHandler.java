package com.tqls.starplan.generallogistics.compat.jei;

import com.tqls.starplan.generallogistics.menu.RouterMenu;
import com.tqls.starplan.generallogistics.client.gui.RouterScreen;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class RouterGhostIngredientHandler implements IGhostIngredientHandler<RouterScreen> {
    @Override
    public <INGREDIENT> @NotNull List<Target<INGREDIENT>> getTargetsTyped(RouterScreen screen, @NotNull ITypedIngredient<INGREDIENT> ingredient, boolean doStart) {
        RouterMenu menu = (RouterMenu) screen.getMenu();
        List<Target<INGREDIENT>> targets = new ArrayList<>();

        // P-7d：类型过滤——只对物品 ghost 暴露目标（VanillaTypes.ITEM_STACK 语义）。
        if (!(ingredient.getIngredient() instanceof net.minecraft.world.item.ItemStack)) {
            return targets;
        }
        for (int i = 0; i < 27; i++) {
            if (menu.getSlot(i).isActive()) {
                targets.add(new RouterTarget<>(screen, i));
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

    private static class RouterTarget<INGREDIENT> implements Target<INGREDIENT> {
        private final Rect2i area;
        private final RouterScreen screen;
        private final int index;

        RouterTarget(RouterScreen screen, int index) {
            this.screen = screen;
            this.index = index;
            RouterMenu menu = (RouterMenu) screen.getMenu();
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
            // P-7d（RC-10）：JEI 拖入 → 写当前视图 ghost 真相源 + 镜像槽渲染。
            // 不调 broadcastChanges——ghost 槽 mayPlace=false，服务端统一走关窗整包
            // （RouterScreen.onClose → SyncRouterPacket → applyConfig）。
            if (ingredient instanceof net.minecraft.world.item.ItemStack stack) {
                RouterMenu menu = (RouterMenu) screen.getMenu();
                menu.setGhostItem(index, stack);
            }
        }
    }
}
