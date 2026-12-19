package com.tqls.starplan.ae2ltoverlimit.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.moakiee.ae2lt.event.ArtificialLightningHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把 AE2LT 的「人工闪电」伤害从默认 5 提到 100。
 *
 * <p>注入 AE2LT 唯一的造雷点 {@code ArtificialLightningHandler#spawnArtificialLightning}
 * ——携带 10s 雷与掉落 10s 雷都走它，一个注入点两种雷全改（自然雷/其它 mod 的雷不动）。
 * <p>依据：{@code LightningBolt.damage} 默认 5.0F，{@code getDamage()/setDamage(float)} 是
 * NeoForge 补的 API；{@code Entity.thunderHit()} 用 {@code lightning.getDamage()} 走
 * {@code hurt(damageSources().lightningBolt(), x)}。
 */
@Mixin(ArtificialLightningHandler.class)
public class OverlimitLightningDamageMixin {
    private static final float OVERLIMIT_LIGHTNING_DAMAGE = 100.0F;

    @Inject(
            method = "spawnArtificialLightning",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static void starplan$setLightningDamage(ServerLevel level, Vec3 position, ServerPlayer cause,
                                                    CallbackInfo ci, @Local LightningBolt bolt) {
        bolt.setDamage(OVERLIMIT_LIGHTNING_DAMAGE);
    }
}
