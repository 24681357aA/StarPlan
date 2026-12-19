package com.tqls.starplan.ae2ltoverlimit.item;

import com.moakiee.ae2lt.item.OverloadCrystalItem;
import com.tqls.starplan.ae2ltoverlimit.explosion.OverlimitExplosion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

public class OverlimitCrystalItem extends OverloadCrystalItem {
    public OverlimitCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        boolean result = super.onEntityItemUpdate(stack, entity);
        if (entity.level() instanceof ServerLevel serverLevel) {
            OverlimitExplosion.tickDropped(serverLevel, entity);
        }
        return result;
    }
}
