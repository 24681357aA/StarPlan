package com.tqls.starplan.ae2ltaddon.registry;

import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T1SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T2SEOControllerBlockEntity;
import com.tqls.starplan.ae2ltaddon.blockentity.SEOCBlockEntity.T3SEOControllerBlockEntity;
import com.tqls.starplan.register.SPBlockEntities;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 特殊过载控制器 BlockEntityType 注册器。复用 SPBlockEntities 共享注册器。 */
public class ModABlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            SPBlockEntities.BLOCK_ENTITY_TYPES;

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<T1SEOControllerBlockEntity>>
            SPECIAL_OVERLOADED_CONTROLLER_T1 = BLOCK_ENTITY_TYPES.register(
                    "special_overloaded_controller_t1",
                    () -> BlockEntityType.Builder.of(
                            T1SEOControllerBlockEntity::new,
                            ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<T2SEOControllerBlockEntity>>
            SPECIAL_OVERLOADED_CONTROLLER_T2 = BLOCK_ENTITY_TYPES.register(
                    "special_overloaded_controller_t2",
                    () -> BlockEntityType.Builder.of(
                            T2SEOControllerBlockEntity::new,
                            ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T2.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<T3SEOControllerBlockEntity>>
            SPECIAL_OVERLOADED_CONTROLLER_T3 = BLOCK_ENTITY_TYPES.register(
                    "special_overloaded_controller_t3",
                    () -> BlockEntityType.Builder.of(
                            T3SEOControllerBlockEntity::new,
                            ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get()).build(null));

    public static void register() {
        // 静态初始化即可。
    }
}
