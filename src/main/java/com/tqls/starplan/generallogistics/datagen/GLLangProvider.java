package com.tqls.starplan.generallogistics.datagen;

import com.tqls.starplan.datagen.LangSink;

/**
 * GL 模块英文翻译，经 {@link LangSink} 出口写入 datagen 的 en_us.json，
 * 与 ecoextra 的 {@code .lang()} 条目合写同一份文件。条目迁移自 main 手工
 * en_us.json 中 GL 独有的 138 条（2026-11-07 自构建 jar 抢救），此后英文按
 * 项目惯例以 datagen 输出为准。
 *
 * <p><b>为什么不直接依赖 Registrate（2026-12-10 路线 1 改造）</b>：本类原先签名是
 * {@code accept(RegistrateLangProvider)}，把 GL 绑死在 registrate + neoecoae 的类上。
 * 改为 {@link LangSink} 后，GL 源码零 {@code com.tterrag.registrate} 依赖，
 * 具体实现由 {@code StarPlan.addGLLang} 桥接——为 neoecoae 变软依赖铺路。</p>
 *
 * <p><b>单一 writer 不变</b>：桥接方法每次都从当前唯一活跃的 Registrate 实例现取
 * provider，输出仍是同一份 {@code en_us.json}，不会产生第二个 writer
 * （同路径双 provider 会 last-writer-wins 静默覆盖，必须避免）。</p>
 */
public final class GLLangProvider {

    private GLLangProvider() {
    }

    public static void accept(LangSink provider) {
        provider.add("block.starplan.energy_router", "Energy Router");
        provider.add("block.starplan.fluid_pipe", "Fluid Pipe");
        provider.add("block.starplan.gas_pipe", "Gas Pipe");
        provider.add("block.starplan.item_pipe", "Item Pipe");
        provider.add("block.starplan.router", "Router");
        provider.add("block.starplan.universal_pipe", "Universal Pipe");
        provider.add("block.starplan.wireless_connector", "Wireless Connector");
        provider.add("block.starplan.wireless_manager", "Wireless Logistics Manager");
        provider.add("gui.general_logistics.available", "Available");
        provider.add("gui.general_logistics.blacklist", "Blacklist");
        provider.add("gui.general_logistics.bound_faces", "Bound Faces");
        provider.add("gui.general_logistics.channel_can_create", "Create a new channel");
        provider.add("gui.general_logistics.channel_create", "Create");
        provider.add("gui.general_logistics.channel_current", "Current channel");
        provider.add("gui.general_logistics.channel_hint", "Channel %s");
        provider.add("gui.general_logistics.channel_join", "Join");
        provider.add("gui.general_logistics.channel_list_hint", "Type any number or string to create a channel, click a channel in the list to join it; clear the input and press Enter to detach");
        provider.add("gui.general_logistics.channel_none", "Not connected");
        provider.add("gui.general_logistics.channel_search", "Search channel...");
        provider.add("gui.general_logistics.channel_subtitle", "Channel %s");
        provider.add("gui.general_logistics.channel_title", "Channel Config");
        provider.add("gui.general_logistics.channel_unused", "(unused)");
        provider.add("gui.general_logistics.channels", "Channels");
        provider.add("gui.general_logistics.channels_count", "%s channels");
        provider.add("gui.general_logistics.close", "Close");
        provider.add("gui.general_logistics.connected", "Connected");
        provider.add("gui.general_logistics.connection", "Connection");
        provider.add("gui.general_logistics.coords", "Position");
        provider.add("gui.general_logistics.direction.input", "Input");
        provider.add("gui.general_logistics.direction.output", "Output");
        provider.add("gui.general_logistics.drag_hint", "Click inventory slots or drag from JEI to add filters");
        provider.add("gui.general_logistics.enable_durability", "Match Durability");
        provider.add("gui.general_logistics.enable_nbt", "Match NBT");
        provider.add("gui.general_logistics.energy_handler", "Energy");
        provider.add("gui.general_logistics.energy_value", "%s / %s FE");
        provider.add("gui.general_logistics.extract", "Extract · %s");
        provider.add("gui.general_logistics.face_extract", "Extract");
        provider.add("gui.general_logistics.face_output", "Output");
        provider.add("gui.general_logistics.faces_empty", "No faces bound");
        provider.add("gui.general_logistics.filter", "Filter");
        provider.add("gui.general_logistics.filter_mode.list", "List Filter");
        provider.add("gui.general_logistics.filter_mode.tag", "Tag Filter");
        provider.add("gui.general_logistics.fluid_handler", "Fluids");
        provider.add("gui.general_logistics.gas_handler", "Gases");
        provider.add("gui.general_logistics.ignore_durability", "Ignore Durability");
        provider.add("gui.general_logistics.ignore_nbt", "Ignore NBT");
        provider.add("gui.general_logistics.inventory", "Inventory");
        provider.add("gui.general_logistics.item_handler", "Items");
        provider.add("gui.general_logistics.machine_count", "Machines: %s");
        provider.add("gui.general_logistics.machines", "Machine List");
        provider.add("gui.general_logistics.mode.balanced_fill", "Balanced Fill");
        provider.add("gui.general_logistics.mode.farthest", "Farthest");
        provider.add("gui.general_logistics.mode.nearest", "Nearest");
        provider.add("gui.general_logistics.mode.round_robin", "Round Robin");
        provider.add("gui.general_logistics.mode.slot_cache", "Round Robin + Slot Cache");
        provider.add("gui.general_logistics.none", "None");
        provider.add("gui.general_logistics.preview", "Logistics transfer enabled");
        provider.add("gui.general_logistics.info.direction", "Direction");
        provider.add("gui.general_logistics.info.machines", "Machines");
        provider.add("gui.general_logistics.info.routers", "Routers");
        provider.add("gui.general_logistics.router_group", "Router Group");
        provider.add("gui.general_logistics.router_sub", "%s · %s filter");
        provider.add("gui.general_logistics.router_title", "Router Configuration");
        provider.add("gui.general_logistics.scroll_hint", "Scroll to see all");
        provider.add("gui.general_logistics.setting.cycle_hint", "Left-click to cycle · Right-click to reverse");
        provider.add("gui.general_logistics.setting.direction", "Direction");
        provider.add("gui.general_logistics.setting.durability", "Durability Matching");
        provider.add("gui.general_logistics.setting.filter_mode", "Filter Mode");
        provider.add("gui.general_logistics.setting.list_type", "List Type");
        provider.add("gui.general_logistics.setting.nbt", "NBT Matching");
        provider.add("gui.general_logistics.side.down", "Down");
        provider.add("gui.general_logistics.side.east", "East");
        provider.add("gui.general_logistics.side.north", "North");
        provider.add("gui.general_logistics.side.south", "South");
        provider.add("gui.general_logistics.side.up", "Up");
        provider.add("gui.general_logistics.side.west", "West");
        provider.add("gui.general_logistics.slot", "Filter slot %s");
        provider.add("gui.general_logistics.slots_count", "%s slots");
        provider.add("gui.general_logistics.tab.overview", "Overview");
        provider.add("gui.general_logistics.tag_add", "Add Tag");
        provider.add("gui.general_logistics.tag_edit", "Edit");
        provider.add("gui.general_logistics.tag_input_hint", "Type a tag…");
        provider.add("gui.general_logistics.tags_count", "Tags %s / %s");
        provider.add("gui.general_logistics.tanks_count", "%s tanks");
        provider.add("gui.general_logistics.target", "Connected Block");
        provider.add("gui.general_logistics.tip.direction.input", "Input filter: applies when content is inserted into the router / group");
        provider.add("gui.general_logistics.tip.direction.output", "Output filter: applies when content is extracted from the router / group");
        provider.add("gui.general_logistics.tip.face_row", "%s face · %s · click to remove");
        provider.add("gui.general_logistics.tip.farthest", "Farthest first: prefer the most distant block");
        provider.add("gui.general_logistics.tip.filter_mode.list", "List filter: click inventory slots or drag items / fluids from JEI as filter conditions");
        provider.add("gui.general_logistics.tip.filter_mode.tag", "Tag filter: filter by item tags, type or paste them manually");
        provider.add("gui.general_logistics.tip.ignore_durability", "Ignore durability: do not compare durability when matching. Click to toggle to Match Durability");
        provider.add("gui.general_logistics.tip.ignore_nbt", "Ignore NBT: do not compare NBT data when matching. Click to toggle to Match NBT");
        provider.add("gui.general_logistics.tip.list", "Whitelist: only matching content; Blacklist: exclude matching content. Click the label or switch to toggle");
        provider.add("gui.general_logistics.tip.nearest", "Nearest first: prefer the closest block");
        provider.add("gui.general_logistics.tip.round_robin", "Round Robin: distribute evenly across all connected blocks");
        provider.add("gui.general_logistics.tip.tag_add", "Add / edit tags: click the button or press Enter; click an existing tag to edit; paste supported");
        provider.add("gui.general_logistics.tip.tag_row", "%s\nClick to edit · Right-click to remove");
        provider.add("gui.general_logistics.tip.type.fluid", "Fluid filter settings");
        provider.add("gui.general_logistics.tip.type.gas", "Gas filter settings");
        provider.add("gui.general_logistics.tip.type.item", "Item filter settings");
        provider.add("gui.general_logistics.title", "Pipe Configuration");
        provider.add("gui.general_logistics.transfer_mode", "Transfer Mode");
        provider.add("gui.general_logistics.type.fluid", "Fluids");
        provider.add("gui.general_logistics.type.gas", "Gases");
        provider.add("gui.general_logistics.type.item", "Items");
        provider.add("gui.general_logistics.universal_subtitle", "Items · Fluids · Gases in one");
        provider.add("gui.general_logistics.universal_title", "Universal Pipe Configuration");
        provider.add("gui.general_logistics.version", "GL GUI v1.1 · transfer enabled");
        provider.add("gui.general_logistics.whitelist", "Whitelist");
        provider.add("gui.general_logistics.wireless_sub", "Channel · %s");
        provider.add("gui.general_logistics.wireless_title", "Wireless Connector");
        provider.add("gui.general_logistics.wrench_unbound", "Not bound · right-click a manager to bind");
        provider.add("item.starplan.factory_wrench", "Factory Wrench");
        provider.add("item.starplan.ghost_wrench", "Ghost Wrench");
        provider.add("item.starplan.logistics_core", "Logistics Core");
        provider.add("item.starplan.wrench", "Configuration Wrench");
        provider.add("itemGroup.starplan", "Star Plan");
        provider.add("itemGroup.starplan.general_logistics", "General Logistics");
        provider.add("jade.starplan.channel", "Channel: %s");
        provider.add("jade.starplan.chem_title", "Chemical: %s");
        provider.add("jade.starplan.fluid_entry", "Fluid: %s mB %s");
        provider.add("jade.starplan.fluid_title", "Fluid: %s");
        provider.add("jade.starplan.gas_entry", "Gas: %s mB %s");
        provider.add("jade.starplan.items_empty", "No items in network");
        provider.add("jade.starplan.items_more", "…and %s more kinds");
        provider.add("jade.starplan.no_channel", "No channel");
        provider.add("msg.general_logistics.batch_done", "Batch toggled %s faces");
        provider.add("msg.general_logistics.channel_deny", "Channel %s is unused, cannot switch");
        provider.add("msg.general_logistics.channel_max", "Reached the maximum channel count");
        provider.add("msg.general_logistics.channel_now", "Channel %s");
        provider.add("msg.general_logistics.face_limit_extract", "Channel %s already has the maximum extract faces");
        provider.add("msg.general_logistics.face_limit_output", "Channel %s already has the maximum output faces");
        provider.add("msg.general_logistics.hide_denied", "Cannot hide: at least one physical router must remain in the group.");
        provider.add("msg.general_logistics.manager_missing", "The bound wireless logistics manager is gone");
        provider.add("msg.general_logistics.manager_other_dim", "The bound wireless logistics manager is in another dimension");
        provider.add("msg.general_logistics.pipe.cannot_connect", "Pipe: face not connectable (no matching capability)");
        provider.add("msg.general_logistics.pipe.connected", "Pipe: connected");
        provider.add("msg.general_logistics.pipe.disconnected", "Pipe: disconnected");
        provider.add("msg.general_logistics.pipe.extract_off", "Extracting: off (connection kept)");
        provider.add("msg.general_logistics.pipe.extract_on", "Extracting: on (connection kept)");
        provider.add("msg.general_logistics.reveal_blocked", "Cannot restore here: the position is occupied by a non-GL block.");
        provider.add("msg.general_logistics.wrench_bound", "Factory wrench bound: %s");
        provider.add("msg.general_logistics.wrench_not_bound", "The factory wrench is not bound to a wireless logistics manager");
        provider.add("tooltip.general_logistics.factory_wrench", "Right-click a Wireless Logistics Manager to bind; Shift + Scroll switches channels");
        provider.add("tooltip.general_logistics.factory_wrench_bound", "Bound: %s");
        provider.add("tooltip.general_logistics.factory_wrench_channel", "Channel %s");
        provider.add("tooltip.general_logistics.ghost_wrench", "Right-click a router to hide it as a projection. The position becomes air and accepts any block except General Logistics blocks (those are destroyed and dropped). At least one physical router must remain per group. Right-click the projection again to restore.");
        provider.add("tooltip.general_logistics.logistics_core", "Universal core component for pipes and routers");
        provider.add("tooltip.general_logistics.wrench", "Shift-click a pipe side to toggle extract mode");
        // 2026-11-23：配置界面（ConfigurationScreen）本地化——显示名 + tooltip
        // （NeoForge 取值规则：名称用 valueSpec 的 translation 键，说明优先 <键>.tooltip，
        //  缺失才回退 comment；这里与 zh_cn.json 保持同键）。
        provider.add("starplan.configuration.title", "StarPlan Configuration");
        provider.add("starplan.configuration.section.starplan.common.toml", "StarPlan Global Settings");
        provider.add("starplan.configuration.section.starplan.common.toml.title", "StarPlan Global Settings");
        provider.add("starplan.configuration.section.starplan.gl.common.toml", "StarPlan General Logistics Settings");
        provider.add("starplan.configuration.section.starplan.gl.common.toml.title", "StarPlan General Logistics Settings");
        provider.add("starplan.configuration.section.starplan.ae2ltaddon.common.toml", "StarPlan AE2LT Addon Settings");
        provider.add("starplan.configuration.section.starplan.ae2ltaddon.common.toml.title", "StarPlan AE2LT Addon Settings");
        provider.add("starplan.configuration.ae2ltaddon", "AE2LT Addon");
        provider.add("starplan.config.pipeBidirectional", "Bidirectional Extract Faces(beta)");
        provider.add("starplan.config.pipeBidirectional.tooltip", "Whether extract faces may push into other extract faces. ON = legacy bidirectional (tug-of-war allowed); OFF = strict one-way (extract faces only output).");
        provider.add("starplan.config.pipePassSources", "Extraction Sources per Pass");
        provider.add("starplan.config.pipePassSources.tooltip", "Max extraction sources processed per pipe engine pass; unfinished sources resume next pass.");
        provider.add("starplan.config.pipeDiagLog", "Pipe Diagnostic Logs");
        provider.add("starplan.config.pipeDiagLog.tooltip", "Verbose pipe-engine diagnostic logs ([GL diag]). Only effective when Debug Mode is also enabled.");
        provider.add("starplan.config.pipeProbeCap", "Probe Amount Cap (Throughput Limit)");
        provider.add("starplan.config.pipeProbeCap.tooltip", "Max items probed and moved per pass. Throughput = min(probeCap, sourceSupply, targetSpace) / interval. 1024=conservative, 4096=recommended, 16384=aggressive.");
        provider.add("starplan.config.pipeActiveInterval", "Engine Interval (ticks)");
        provider.add("starplan.config.pipeActiveInterval.tooltip", "Pipe engine pass interval; throughput is inversely proportional. 4=conservative (200ms), 2=recommended (100ms), 1=aggressive (50ms).");
        provider.add("starplan.config.pipeRoleTableBatchN", "Role-Table Machines per Tick");
        provider.add("starplan.config.pipeRoleTableBatchN.tooltip", "Max machines processed per tick while building role tables. Larger = faster build but heavier per tick; smaller = smoother but slower. Non-professionals should NOT modify.");
        provider.add("starplan.config.debug", "Debug Mode");
        provider.add("starplan.config.debug.tooltip", "Forces the self-rendered energy bar (side-by-side with Mekanism's) and unlocks experimental transfer modes and diagnostic logs.");
        // 2026-12-19：补 zh_cn 有而 en_us 缺的 GL 侧 15 个键（gui 10 / configuration 3 / jade 2）
        provider.add("gui.general_logistics.setting.media", "Media");
        provider.add("gui.general_logistics.connector.disconnect", "Disconnect");
        provider.add("gui.general_logistics.badge.current", "Current");
        provider.add("gui.general_logistics.channel_status_summary", "Channel %s · Extract %s · Output %s");
        provider.add("gui.general_logistics.channel_prev", "Previous Channel");
        provider.add("gui.general_logistics.channel_next", "Next Channel");
        provider.add("gui.general_logistics.faces.collapsed", "Click to expand bound faces");
        provider.add("gui.general_logistics.faces.expanded", "Click to collapse bound faces");
        provider.add("gui.general_logistics.faces.more", "…%s more bound faces");
        provider.add("gui.general_logistics.faces.scroll_pos", "%s-%s / %s");
        provider.add("starplan.configuration.basic", "Basic");
        provider.add("starplan.configuration.performance", "Performance");
        provider.add("starplan.configuration.debug", "Debug");
        provider.add("config.jade.plugin_starplan.wireless_connector_tooltip", "Wireless Connector Tooltip");
        provider.add("config.jade.plugin_starplan.router_network_tooltip", "Router Network Tooltip");
    }
}
