package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.events.BlockEvents;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.logic.RouterWirelessStorage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * General Logistics 唯一入口。
 *
 * <h2>注册时序（根治"进游戏就崩"，Q3）</h2>
 * 所有 {@link GLRegistries#registerAll} 在<b>构造器</b>内完成 —— 构造器在 mod 加载早期执行，
 * 早于 NeoForge 的 {@code RegisterEvent}，方块 / 物品 / 方块实体 / 菜单 / 标签页才真正注册成功。
 * 旧版把 {@code register(bus)} 塞进 {@code commonSetup.enqueueWork}（CommonSetup 阶段，
 * {@code RegisterEvent} 已跑完），导致注册不上 → 冻结崩溃 → 拖垮全模组。本版彻底纠正。
 *
 * <h2>开关（GL 常开，无配置门控）</h2>
 * GL 模块<b>始终启用</b>，不经 {@code StarPlanConfig} 配置开关控制（用户决定）。
 * 构造器无条件完成全部 registry 注册 + 挂全部副作用回调；唯一的运行时守卫是
 * {@link com.tqls.starplan.generallogistics.utils.MekanismUtils}（无 Mekanism 时气类自动禁用，纯 vanilla 安全）。
 * 与 ecoextra / ae2ltaddon / ae2lt_excessive 共享 mod 体，按需共存。
 */
public class GLModule {
    public static final String MODULE_ID = "general_logistics";
    private static final Logger log = LoggerFactory.getLogger(GLModule.class);

    public GLModule(IEventBus modEventBus, ModContainer modContainer) {
        // ★ 构造器内<b>无条件</b>完成全部注册（早于 RegisterEvent，且绝不读配置——
        // 构造阶段配置尚未加载，读 get() 必崩，见 crash-2026-10-24）。
        log.info("GLModule: registering GLRegistries on mod bus (GL always enabled, no config gating)...");
        GLRegistries.registerAll(modEventBus);

        // 纯 setup（不做 registry 注册）
        modEventBus.addListener(GLCommonSetup::onCommonSetup);

        // S3/S5: 气体（Mekanism IChemicalHandler）方块能力注册（RegisterCapabilitiesEvent，mod 总线）
        // 回调内部按 Mekanism 是否安装守卫（无 Mekanism 不挂化学能力，0 跨界副作用）
        modEventBus.addListener(GLCapabilities::registerGasHandlers);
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
}
