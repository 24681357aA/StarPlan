package com.tqls.starplan;

import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.registry.ModBlocks;
import com.tqls.starplan.generallogistics.registry.ModCreativeTabs;
import com.tqls.starplan.generallogistics.registry.ModItems;
import com.tqls.starplan.generallogistics.registry.ModMenuTypes;
import com.tqls.starplan.register.SPBlockEntities;
import com.tqls.starplan.register.SPBlocks;
import com.tqls.starplan.register.SPItems;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

/**
 * 统一注册入口：全项目所有 {@code DeferredRegister} 在此各绑定事件总线一次，
 * 各模块 registry 类的静态初始化也集中在此触发。
 *
 * <p>为什么需要它：此前 {@code SPBlocks.BLOCK} / {@code SPItems.ITEMS} 这两个**共享注册器**
 * 只由 {@code AE2LTAddon} 负责注册，而 AE2LTAddon 整体被 {@code isLoaded("ae2lt")} 守卫包着。
 * 一旦将来别的模块复用共享注册器、而玩家未安装 ae2lt，该注册器就永远不会绑到总线 → 静默漏注册。
 * 现在把「触发静态初始化」与「register(bus)」全部收敛到本类，由主类构造底部统一调用一次。
 *
 * <p><b>时序要求</b>：必须在主类构造器内调用（早于 NeoForge {@code RegisterEvent}），
 * 否则注册不生效——GLModule 曾因把注册塞进 {@code commonSetup.enqueueWork} 而冻结崩溃。
 *
 * <p><b>铁律</b>：每个 {@code DeferredRegister} 实例全项目只允许 {@code register(modEventBus)} 一次。
 */
public final class ModuleRegistry {

    private ModuleRegistry() {
    }

    /**
     * 统一注册入口。分两阶段：
     * <ol>
     *   <li>触发各 registry 类静态初始化——把其 {@code DeferredRegister.register(name, supplier)}
     *       的 entry 全部塞进对应注册器（必须早于阶段 2，否则后加的 entry 可能漏掉）；</li>
     *   <li>每个 {@code DeferredRegister} 实例各 {@code register(modEventBus)} 一次。</li>
     * </ol>
     */
    public static void registerAll(IEventBus modEventBus) {
        final boolean ae2ltLoaded = ModList.get().isLoaded("ae2lt");

        // ── 阶段 1：触发静态初始化（只触发，不绑定总线）──────────────────
        if (ae2ltLoaded) {
            // ae2lt 软依赖守卫：未装 ae2lt 时不得触发（其方块继承 AE2LT 的类 → NoClassDefFoundError）
            com.tqls.starplan.ae2ltaddon.registry.ModABlocks.register();
            com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities.register();
        }
        ModBlocks.init();
        ModItems.init();
        ModBlockEntities.init();
        ModMenuTypes.init();
        ModCreativeTabs.init();

        // ── 阶段 2：每个 DeferredRegister 全项目只 register 一次 ──────────
        // 共享注册器（starplan 命名空间，多个模块可能复用）——全项目仅此一处绑定
        SPBlocks.BLOCK.register(modEventBus);
        SPItems.ITEMS.register(modEventBus);
        SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);

        // GL 模块自有注册器
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModCreativeTabs.CREATIVE.register(modEventBus);
    }
}
