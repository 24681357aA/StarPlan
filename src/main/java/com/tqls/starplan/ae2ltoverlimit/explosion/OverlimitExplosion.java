package com.tqls.starplan.ae2ltoverlimit.explosion;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.ae2ltoverlimit.item.OverlimitCrystalItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;

/**
 * 超限水晶「每 10 秒爆炸」的爆炸本体。
 *
 * <p>固定 1000 伤害（自定义 {@link ExplosionDamageCalculator#getEntityDamageAmount}）、
 * 半径 3（原版 radius 参数，命中判定 dist/(radius*2) <= 1 → 实际波及 ~6 格）、
 * 不破坏方块（{@link Level.ExplosionInteraction#NONE} → BlockInteraction.KEEP）、不点火。
 * 伤害用自定义 damage type {@code starplan:overlimit_explosion}（bypasses_armor 等 tag）
 * → 无视护甲/附魔/抗性/无敌帧的真伤。
 */
public final class OverlimitExplosion {
    /** 固定伤害值（entity.hurt 的 amount）。 */
    public static final float DAMAGE = 1000.0F;
    /** 原版 explosion radius 参数（实际波及半径 = radius * 2 = 6 格）。 */
    public static final float RADIUS = 3.0F;
    /** 与 AE2LT 闪电同节奏：每 4 tick 采样一次。 */
    public static final int TICK_STEP = 4;
    /** 阈值：200 tick = 10s，与 AE2LT 闪电一致。 */
    public static final int EXPLODE_INTERVAL_TICKS = 200;
    /** 掉落态（ItemEntity）专用计数器 NBT key。 */
    public static final String DROPPED_TICKS_TAG = "starplan.overlimit_explode_dropped_ticks";

    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(StarPlan.MODID, "overlimit_explosion"));

    private static final ExplosionDamageCalculator CALCULATOR = new ExplosionDamageCalculator() {
        @Override
        public float getEntityDamageAmount(Explosion explosion, Entity entity) {
            return DAMAGE;
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            // 掉落的超限水晶不被自己的爆炸炸死（否则 ItemEntity 血量 5 被 1000 一打就 discard，
            // 只能炸一次）。其余实体照常吃 1000。
            if (entity instanceof ItemEntity itemEntity
                    && itemEntity.getItem().getItem() instanceof OverlimitCrystalItem) {
                return false;
            }
            return true;
        }
    };

    private OverlimitExplosion() {
    }

    /** 在 (x,y,z) 引爆一次：固定 1000 真伤 / 半径 3 / 不破方块 / 不点火。 */
    public static void detonate(ServerLevel level, double x, double y, double z) {
        DamageSource source = level.damageSources().source(DAMAGE_TYPE);
        level.explode(null, source, CALCULATOR, x, y, z, RADIUS, false, Level.ExplosionInteraction.NONE);
    }

    /**
     * 掉落态（ItemEntity）计时：与 AE2LT 的 {@code OverloadCrystalItem.onEntityItemUpdate}
     * 同款 4 tick 步进 + entity.getPersistentData() 计数，阈值同为 200 tick。
     */
    public static void tickDropped(ServerLevel level, ItemEntity entity) {
        if ((entity.tickCount % TICK_STEP) != 0) {
            return;
        }
        int ticks = entity.getPersistentData().getInt(DROPPED_TICKS_TAG) + TICK_STEP;
        if (ticks < EXPLODE_INTERVAL_TICKS) {
            entity.getPersistentData().putInt(DROPPED_TICKS_TAG, ticks);
            return;
        }
        entity.getPersistentData().putInt(DROPPED_TICKS_TAG, 0);
        detonate(level, entity.getX(), entity.getY(), entity.getZ());
    }
}
