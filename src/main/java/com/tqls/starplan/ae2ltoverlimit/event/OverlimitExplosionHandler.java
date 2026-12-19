package com.tqls.starplan.ae2ltoverlimit.event;

import com.moakiee.ae2lt.config.AE2LTCommonConfig;
import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2ltoverlimit.explosion.OverlimitExplosion;
import com.tqls.starplan.ae2ltoverlimit.item.OverlimitCrystalItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 超限水晶「携带时每 10 秒爆炸」：与 AE2LT 的 ArtificialLightningHandler 同构——
 * PlayerTickEvent.Pre 上做 4 tick 步进的持久化计数，满 200 tick 在玩家位置引爆。
 *
 * <p>判定同样沿用 AE2LT 的两个 config 开关（triggerFromHotbar 默认 true：快捷栏 0-8 + 副手；
 * triggerFromBackpack 默认 false：主背包 9-35），但只认 {@link OverlimitCrystalItem}
 * （不能照抄 {@code isCarryingConfiguredCrystal} 的 {@code instanceof OverloadCrystalItem}，
 * 否则普通过载水晶也会触发爆炸）。
 *
 * <p>计数用 player.getPersistentData() 的自有 key，不与 AE2LT 的
 * {@code ae2lt.overload_held_ticks} 共用（避免互相污染）。
 */
@EventBusSubscriber(modid = StarPlan.MODID)
public final class OverlimitExplosionHandler {
    private static final String HELD_TICKS_TAG = "starplan.overlimit_explode_held_ticks";

    private OverlimitExplosionHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        // 软依赖守卫：@EventBusSubscriber 的类会被 NeoForge 自动注册（不看 isLoaded 门），
        // 未装 ae2lt 时下面的 AE2LTCommonConfig 调用会 NoClassDefFoundError → 必须先挡掉。
        if (!ModList.get().isLoaded("ae2lt")) {
            return;
        }
        Player player = event.getEntity();
        if (!(player.level() instanceof ServerLevel serverLevel) || player.isSpectator()) {
            return;
        }
        if ((player.tickCount % OverlimitExplosion.TICK_STEP) != 0) {
            return;
        }

        if (!isCarryingOverlimitCrystal(player)) {
            player.getPersistentData().remove(HELD_TICKS_TAG);
            return;
        }

        int heldTicks = player.getPersistentData().getInt(HELD_TICKS_TAG) + OverlimitExplosion.TICK_STEP;
        if (heldTicks < OverlimitExplosion.EXPLODE_INTERVAL_TICKS) {
            player.getPersistentData().putInt(HELD_TICKS_TAG, heldTicks);
            return;
        }

        player.getPersistentData().putInt(HELD_TICKS_TAG, 0);
        OverlimitExplosion.detonate(serverLevel, player.getX(), player.getY(), player.getZ());
    }

    private static boolean isCarryingOverlimitCrystal(Player player) {
        if (AE2LTCommonConfig.artificialLightningTriggerFromHotbar()) {
            if (player.getOffhandItem().getItem() instanceof OverlimitCrystalItem) {
                return true;
            }
            for (int slot = 0; slot < 9; slot++) {
                if (player.getInventory().items.get(slot).getItem() instanceof OverlimitCrystalItem) {
                    return true;
                }
            }
        }
        if (AE2LTCommonConfig.artificialLightningTriggerFromBackpack()) {
            for (int slot = 9; slot < player.getInventory().items.size(); slot++) {
                if (player.getInventory().items.get(slot).getItem() instanceof OverlimitCrystalItem) {
                    return true;
                }
            }
        }
        return false;
    }
}
