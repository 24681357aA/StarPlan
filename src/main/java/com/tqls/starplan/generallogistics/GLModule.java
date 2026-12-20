package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.api.GLCapabilities;
import com.tqls.starplan.generallogistics.datagen.GLDataGen;
import com.tqls.starplan.generallogistics.events.BlockEvents;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import com.tqls.starplan.generallogistics.logic.WirelessLedger;
import com.tqls.starplan.generallogistics.registry.ModBlockEntities;
import com.tqls.starplan.generallogistics.registry.ModBlocks;
import com.tqls.starplan.generallogistics.registry.ModCreativeTabs;
import com.tqls.starplan.generallogistics.registry.ModItems;
import com.tqls.starplan.generallogistics.registry.ModMenuTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * General Logistics 唯一入口。
 *
 * <h2>注册时序（根治"进游戏就崩"，Q3）</h2>
 * 所有注册（{@code ModBlocks/ModItems/ModBlockEntities/ModMenuTypes/ModCreativeTabs.register}，
 * 原 {@code GLRegistries.registerAll} 门面已删）在<b>构造器</b>内完成 —— 构造器在 mod 加载早期执行，
 * 早于 NeoForge 的 {@code RegisterEvent}，方块 / 物品 / 方块实体 / 菜单 / 标签页才真正注册成功。
 * 旧版把 {@code register(bus)} 塞进 {@code commonSetup.enqueueWork}（CommonSetup 阶段，
 * {@code RegisterEvent} 已跑完），导致注册不上 → 冻结崩溃 → 拖垮全模组。本版彻底纠正。
 *
 * <h2>开关（GL 常开，无配置门控）</h2>
 * GL 模块<b>始终启用</b>，不经配置开关控制（用户决定，GL 常开）。
 * 构造器无条件完成全部 registry 注册 + 挂全部副作用回调；唯一的运行时守卫是
 * {@link com.tqls.starplan.generallogistics.utils.MekanismUtils}（无 Mekanism 时气类自动禁用，纯 vanilla 安全）。
 * 与 ecoextra / ae2ltaddon / ae2ltoverlimit 共享 mod 体，按需共存。
 */
public class GLModule {
    public static final String MODULE_ID = "general_logistics";
    private static final Logger log = LoggerFactory.getLogger(GLModule.class);

    public GLModule(IEventBus modEventBus, ModContainer modContainer) {
        // 独立配置文件 starplan-gl-common.toml（GL 常开，无条件注册）
        modContainer.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, GLConfig.SPEC, "starplan-gl-common.toml");
        ModBlocks.init();
        ModItems.init();
        ModBlockEntities.init();
        ModMenuTypes.init();
        ModCreativeTabs.init();
        // 总览页（MAIN_TAB）贡献：图标取 GL 自己的，物品清单与 GL 标签页共用同一份
        StarPlan.addMainTabItems(() -> new ItemStack(ModItems.WRENCH.get()),
                ModCreativeTabs::acceptItems);
        GLDataGen.init(modEventBus);

        // 纯 setup（不做 registry 注册）
        modEventBus.addListener(this::onCommonSetup);

        // S3/S5: 气体（Mekanism IChemicalHandler）方块能力注册（RegisterCapabilitiesEvent，mod 总线）
        // 回调内部按 Mekanism 是否安装守卫（无 Mekanism 不挂化学能力，0 跨界副作用）
        modEventBus.addListener(GLCapabilities::registerGasHandlers);
        // 问题1（P-1/RC-1）：官方物流能力注册（item/fluid → ROUTER_BE，energy → ENERGY_ROUTER_BE）。
        // 无 Mekanism 依赖，无条件注册——路由器从"只有气管能连"变为 item/fluid/energy 管道可连。
        modEventBus.addListener(GLCapabilities::registerLogisticsHandlers);

        // 问题4（P-4/决策 B）：COMMON 配置运行中 reload → 引擎快照热重载。
        // 构造器纪律不破坏：这里只挂监听，读配置发生在事件回调（配置此时必然已加载）。
        modEventBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading evt) -> {
            if (evt.getConfig().getSpec() == GLConfig.SPEC) {
                PipeTransferHandler.applyEngineConfig();
                log.info("GLModule: pipe engine config reloaded (bidirectional/sources/budget)");
            }
        });

        // 问题3（P-3/决策 A）：区块加载 → 消费断边重试登记簿 → 触发网络缓存重建自愈。
        // （NeoForge 1.21.1 为 ChunkEvent.Load——方案草案的 ChunkEvent.Loaded 不存在，
        // 按编译为准条款采用实际类名；javap 已核 getChunk()/isNewChunk() 签名。）
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load evt) -> {
            if (evt.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk lc
                    && !lc.getLevel().isClientSide) {
                var roots = PipeTransferHandler.consumePendingForChunk(
                        lc.getLevel().dimension(), lc.getPos().toLong());
                if (roots != null) {
                    for (long root : roots) {
                        PipeTransferHandler.bumpStructure(lc.getLevel(), net.minecraft.core.BlockPos.of(root));
                    }
                    log.debug("GLModule: chunk load self-heal bumped {} pending network(s) at chunk {}",
                            roots.size(), lc.getPos());
                }
            }
        });
        // P5: 网络包（ModNetwork 自身 @EventBusSubscriber 自动注册 RegisterPayloadHandlersEvent，无需手动挂）

        // P5: 玩家交互（右键/扳手/幽灵同步）—— 游戏运行事件，挂 NeoForge 事件总线
        NeoForge.EVENT_BUS.register(new BlockEvents());

        // P6: 客户端接入（渲染器 / 屏幕 / 模型加载器 / 扳手高亮），仅客户端 + GL 开启时。
        // 放构造器（非 enqueueWork）以保证 mod-bus 的 ModelEvent.RegisterGeometryLoaders 不晚于触发。
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.tqls.starplan.generallogistics.client.ClientSetup.init(modEventBus);
        }
        // 维度卸载 → 清该维度的管道网络缓存 + 能力缓存（用已有方法，不引入旧跨维 unloadDimension）
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload evt) -> {
            if (evt.getLevel() instanceof ServerLevel serverLevel) {
                PipeTransferHandler.unloadLevel(serverLevel);
                // 步骤 4.6（X25）：路由组缓存同样按维度清理——旧版漏掉 RouterNetwork，
                // 维度卸载后 CachedGroup 里持有失效 Level 引用（泄漏 + 过期组残留）。
                RouterNetwork.unloadDimension(serverLevel.dimension());
                // P0-1：无线挂账台账同策略（非持久化，卸载即弃并告警）。
                WirelessLedger.unloadDimension(serverLevel.dimension());
            }
        });
        // 步骤 3.4（X10）：服务器启动即加载 overworld 单一无线 SavedData（懒加载兜底存在，
        // 这里显式预热并留启动日志，频道断线问题排查有锚点）
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartingEvent evt) -> {
            try {
                RouterWirelessStorage storage = RouterWirelessStorage.get(evt.getServer().overworld());
                log.info("GLModule: wireless channels loaded at startup: {}", storage.allChannels().size());
            } catch (Throwable t) {
                log.warn("GLModule: failed to preload wireless storage", t);
            }
        });
        // 登录 / 换维 → 推送幽灵隐藏 + 无线频道同步到该玩家
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent evt) -> {
            if (evt.getEntity() instanceof ServerPlayer player) {
                BlockEvents.sendGhostsTo(player);
                BlockEvents.sendWirelessTo(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent evt) -> {
            if (evt.getEntity() instanceof ServerPlayer player) {
                BlockEvents.sendGhostsTo(player);
                BlockEvents.sendWirelessTo(player);
            }
        });

        // 数据生成挂点（GLDataGen）与创造标签页内容在 P7/P8 补；绝不在 commonSetup.enqueueWork 里再 .register 任何 registry。

        StarPlan.moduleLoaded(MODULE_ID);
        log.info("GLModule: constructor completed, module ready.");
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        // 问题4（P-4/决策 B）：COMMON 配置此时已加载完成，把管道引擎三项
        // （pipeBidirectional/pipePassSources/pipePassBudget）快照进引擎 volatile 字段。
        // 运行中改 toml 的热重载由 GLModule 构造器的 ModConfigEvent.Reloading 监听覆盖。
        event.enqueueWork(PipeTransferHandler::applyEngineConfig);
    }
}
