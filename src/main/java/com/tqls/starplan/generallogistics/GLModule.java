package com.tqls.starplan.generallogistics;

import com.tqls.starplan.StarPlan;
import com.tqls.starplan.generallogistics.blocks.ModBlocks;
import com.tqls.starplan.generallogistics.blocks.tileentity.ModTileEntities;
import com.tqls.starplan.generallogistics.client.ClientSetup;
import com.tqls.starplan.generallogistics.client.gui.ModMenus;
import com.tqls.starplan.generallogistics.events.BlockEvents;
import com.tqls.starplan.generallogistics.items.ModItems;
import com.tqls.starplan.generallogistics.logic.PipeTransferHandler;
import com.tqls.starplan.generallogistics.logic.RouterNetwork;
import com.tqls.starplan.generallogistics.network.ModNetwork;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class GLModule {
    public static final String MODULE_ID = "general_logistics";
    private static final Logger log = LoggerFactory.getLogger(GLModule.class);

    private final IEventBus modEventBus;
    private final ModContainer modContainer;

    public GLModule(IEventBus modEventBus, ModContainer modContainer) {
        this.modEventBus = modEventBus;
        this.modContainer = modContainer;

        log.info("GLModule: registering common setup listener");

        modEventBus.addListener(this::commonSetup);

        log.info("GLModule constructor completed.");
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        log.info("GLModule: commonSetup starting...");

        event.enqueueWork(() -> {
            log.info("GLModule: enqueueWork starting...");

            ModCreativeTabs.TAB_REGISTER.register(modEventBus);

            log.info("GLModule: Registering ModBlocks...");
            ModBlocks.BLOCK_REGISTER.register(modEventBus);
            log.info("GLModule: ModBlocks registered.");

            log.info("GLModule: Registering ModTileEntities...");
            ModTileEntities.BLOCK_ENTITIES.register(modEventBus);
            log.info("GLModule: ModTileEntities registered.");

            log.info("GLModule: Registering ModItems...");
            ModItems.ITEMS.register(modEventBus);
            log.info("GLModule: ModItems registered.");

            log.info("GLModule: Registering ModMenus...");
            ModMenus.MENUS.register(modEventBus);
            log.info("GLModule: ModMenus registered.");

            if (FMLEnvironment.dist.isClient()) {
                log.info("GLModule: initializing client setup...");
                ClientSetup.init(modEventBus);
                log.info("GLModule: client setup completed.");
            }

            log.info("GLModule: enqueueWork completed.");
        });

        NeoForge.EVENT_BUS.register(new BlockEvents());

        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload evt) -> {
            if (evt.getLevel() instanceof ServerLevel serverLevel) {
                PipeTransferHandler.unloadLevel(serverLevel);
                RouterNetwork.unloadDimension(serverLevel.dimension());
            }
        });

        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent evt) -> {
            if (evt.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                BlockEvents.sendGhostsTo(player);
                BlockEvents.sendWirelessTo(player);
            }
        });

        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent evt) -> {
            // 断开时清理或保存状态
        });

        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent evt) -> {
            if (evt.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                BlockEvents.sendGhostsTo(player);
                BlockEvents.sendWirelessTo(player);
            }
        });

        NeoForge.EVENT_BUS.addListener((LevelEvent.Load evt) -> {
            // 级别加载时初始化
        });

        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent evt) -> {
            // 服务器停止时清理所有缓存
        });



        log.info("GLModule: commonSetup completed.");

        StarPlan.moduleLoaded(MODULE_ID);
    }
}
