package com.tqls.starplan.generallogistics;

import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * GL 纯 setup 入口（{@code FMLCommonSetupEvent}）。
 *
 * <p>只做"非 registry 注册"的工作。<b>绝不在这里 {@code enqueueWork} 里注册任何
 * {@code DeferredRegister}</b> —— 那些已在 {@link GLModule} 构造器内完成（根治
 * "进游戏就崩"，Q3）。</p>
 *
 * <p>P0 阶段为空操作，保证 GL 默认关态下零副作用。客户端接入（{@code ClientSetup}）、
 * 网络注册（{@code ModNetwork}）在 P5/P6 建出对应类后再挂到 {@link GLModule}。</p>
 */
public final class GLCommonSetup {
    private GLCommonSetup() {
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // P0：空。P5/P6 逐步填充（网络注册 / 客户端接入 / datagen 挂点等）。
        });
    }
}
