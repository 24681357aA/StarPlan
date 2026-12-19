# generallogistics（GL）· 通用物流模块

> `com.tqls.starplan.generallogistics` —— Star Plan 中体量最大的模块（127 个 Java 文件 / 22,792 行），
> 提供一套**不依赖 AE2 频道体系**的通用物流网络：四类管道、四类路由器方块、无线频道，
> 支持 item / fluid / chemical（Mekanism 气体）/ energy（long 口径）四种介质，
> 自带 GUI、网络包、Jade/JEI 集成与数据生成。
>
> **本文时效**：基线 `d37e003`（2026-11-28）→ 本次对齐 `d8a537d`（当前 HEAD）。
> 本轮 GL 漂移 9 个提交，集中在三处：①**注册体系重构**（`1fc36a5` / `16f1c77` / `300c875`）——
> GL 的 5 个 registry 类改为 `import static` 引用共享 `register/` 包的注册器实例，
> `.register(modEventBus)` 统一上移到 `StarPlan` 构造器；②**四屏 GUI 统一贴图**（`491aab6` / `6585567` / `dbd701c`）——
> `router.png` / `universal_pipe.png` / `wireless_channel.png` 三张底图**已删除**，四屏共用
> `gl_general_gui.png`（480×272），滚动条改「同屏双滑块 + 子贴图 sprite」；
> ③**配置三段分组**（`94fbd13`）——`StarPlanConfig` 按「基础 / 性能调参 / 调试」`push`。
> 另有 `2868bbb`（逻辑修复 W-1/M-1/M-3）、`53db946`（清理指向已删 `ModuleRegistry` 的 Javadoc）。

## 本文覆盖

| 项 | 内容 |
| --- | --- |
| 文件数 | 127 个 `.java` / 22,792 行（`src/main/java/com/tqls/starplan/generallogistics/**`，实测） |
| 子包 | `client`(35, 6484 行) / `compat`(14, 1014) / `network`(13, 887) / `logic`(11, 5110) / `blocks`(10, 1385) / `menu`(9, 1998) / `blockentity`(9, 3761) / `datagen`(6, 636) / `registry`(5, 180) / `utils`(5, 232) / `items`(4, 130) / `api`(3, 218) / `tags`(1, 26) / `events`(1, 583) / 顶层(1, 148) |
| 章节 | [模块定位](#1-模块定位) · [入口与初始化](#2-入口与初始化) · [网络架构](#3-网络架构) · [核心类深入](#4-核心类深入) · [注册清单](#5-注册清单) · [多介质支持](#6-多介质支持) · [数据生成](#7-数据生成) · [依赖关系](#8-依赖关系) · [已知缺口](#9-已知实现缺口与待确认) · [附录](#附录全模块类清单127) |

相关文档：[01-overview.md](./01-overview.md)（整体架构）、[02-core-and-registry.md](./02-core-and-registry.md)（注册体系）、[03-ecoextra.md](./03-ecoextra.md)（同 mod 的另一个功能模块）。

---

## 1. 模块定位

### 1.1 它是什么

GL 是一套**方块级物流网络**，与 AE2 的 ME 网络是两套并存但不耦合的系统：

| 维度 | AE2 ME 网络 | GL 通用物流网络 |
| --- | --- | --- |
| 拓扑 | 设备 + 线缆，由 AE2 的 grid 统一管理 | 管道方块（4 类）+ 路由器方块（4 类），由 GL 自己的 BFS 图管理 |
| 频道 | 有（`AECableType` / channel 数） | **无频道概念**，也不消耗频道 |
| 传输单位 | `AEKey`（item/fluid/chemical 统一抽象） | NeoForge `IItemHandler` / `IFluidHandler` / `IEnergyStorage` + Mekanism `IChemicalHandler` / `IStrictEnergyHandler` + GL 自定义 `GLLongEnergyHandler`（long） |
| 传输模型 | 由 ME 网络无延迟搬运 | "抽取面（extract）→ 目标容器"的**定时搬运 Pass**，4ms 时间预算 + 退避 + 守恒挂账 |
| 代码依赖 | 无 | **不 import 任何 `appeng.*` API**（GL 全包 0 处 `appeng` 引用） |

### 1.2 为什么独立成模块

1. **注册与生命周期自管，但注册器已共享**：`GLModule` 构造器只调 5 个 `registry/` 类的
   `init()`（触发静态初始化，把 entry 登记进共享 `DeferredRegister`），
   `register(modEventBus)` 统一由 `StarPlan` 构造器执行（见 §2）。
   GL 不依赖 `StarPlan` 的 `NERegistrate`，不受 `StarPlanConfig` 开关控制（GL 常开）。
2. **介质模型独立**：GL 直接对接 NeoForge capability + Mekanism 化学能力 + 自研 long 能力，
   与"AE 生态方块"是完全不同的问题域。
3. **体积因素**：127 文件 / 22,792 行 ≈ 全项目最大模块，独立成包便于分层（`logic` 引擎与 `blockentity` 表现分离，`client.gui.components` GUI 组件库与五屏分离）。

### 1.3 模块 ID 与命名空间

| 项 | 值 | 来源 |
| --- | --- | --- |
| 模块常量 | `general_logistics` | `GLModule.MODULE_ID` |
| 注册命名空间 | `starplan`（`StarPlan.MODID`） | 共享 `register/` 包的 `DeferredRegister.create*` |
| 日志 logger 名 | `general_logistics` | `utils/ModLog.java` |
| 网络通道 | `starplan:main` | `network/ModNetwork.java` |
| 自定义能力 | `starplan:gas_handler`、`starplan:long_energy` | `api/GLCapabilities` |

---

## 2. 入口与初始化

### 2.1 调用链

`StarPlan` 构造器按顺序实例化各模块，GL 排在最后，**随后由主类统一绑定注册器**
（`src/main/java/com/tqls/starplan/StarPlan.java:42-60`）：

```text
StarPlan(modEventBus, modContainer)
  ├─ if (isLoaded("neoecoae")) new ECOExtra(...)      // ecoextra
  ├─ if (isLoaded("ae2lt"))    new AE2LTAddon(...)    // ae2ltaddon
  ├─ new GLModule(modEventBus, modContainer)          // ← GL（内部只做 registry 静态初始化 + 挂监听）
  ├─ CREATIVE_MODE_TABS.register(modEventBus)         // ★ 统一注册入口
  ├─ SPBlocks.BLOCKS.register(modEventBus)
  ├─ SPItems.ITEMS.register(modEventBus)
  ├─ SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus)
  └─ SPModMenuTypes.MENUS.register(modEventBus)
```

> **注册体系重构（`1fc36a5` → `16f1c77`）**：旧的中间层 `ModuleRegistry`（`registerAll` 门面）
> **已删除**，`GLModule` 也不再持有任何 `DeferredRegister`。
> 现在全项目只有 `com.tqls.starplan.register` 包下 5 个注册器实例，各模块用 `import static` 引用：
>
> | 共享注册器 | 字段 | 类型 | GL 引用者 |
> | --- | --- | --- | --- |
> | `register/SPBlocks` | `BLOCKS` | `DeferredRegister.Blocks` | `ModBlocks` |
> | `register/SPItems` | `ITEMS` | `DeferredRegister.Items` | `ModItems` |
> | `register/SPBlockEntities` | `BLOCK_ENTITY_TYPES` | `DeferredRegister<BlockEntityType<?>>` | `ModBlockEntities` |
> | `register/SPModMenuTypes` | `MENUS` | `DeferredRegister<MenuType<?>>` | `ModMenuTypes` |
> | `StarPlan`（主类自身） | `CREATIVE_MODE_TABS` | `DeferredRegister<CreativeModeTab>` | `ModCreativeTabs` |
>
> 铁律：**同一 `DeferredRegister` 每个命名空间只能 `new` 一次、`register(bus)` 只能调一次**
> ——所以 `register(modEventBus)` 全部收敛到 `StarPlan` 构造器，模块侧只 `register(name, supplier)`。

### 2.2 `GLModule` 构造流程

`src/main/java/com/tqls/starplan/generallogistics/GLModule.java`（148 行）

| 步骤 | 行 | 动作 | 事件总线 |
| --- | --- | --- | --- |
| 1 | 48-52 | `ModBlocks.init()` / `ModItems.init()` / `ModBlockEntities.init()` / `ModMenuTypes.init()` / `ModCreativeTabs.init()`——**只触发静态初始化**（entry 登记进共享注册器），不绑定总线 | — |
| 2 | 53 | `GLDataGen.init(modEventBus)` —— 挂 `GatherDataEvent` + 桥接 Registrate LANG（见 §2.5） | mod bus |
| 3 | 56 | `addListener(this::onCommonSetup)` —— 见 §2.3 | mod bus |
| 4 | 60 | `addListener(GLCapabilities::registerGasHandlers)` —— `starplan:gas_handler` + Mek 官方 `CHEMICAL` | mod bus |
| 5 | 63 | `addListener(GLCapabilities::registerLogisticsHandlers)` —— 官方 item/fluid 能力 + GL long 能力（问题1 P-1/RC-1） | mod bus |
| 6 | 67-72 | `ModConfigEvent.Reloading`（spec == `StarPlanConfig.SPEC`）→ `PipeTransferHandler.applyEngineConfig()` 热重载 | mod bus |
| 7 | 77-90 | `ChunkEvent.Load`（服务端 `LevelChunk`）→ `PipeTransferHandler.consumePendingForChunk` → `bumpStructure` 断边自愈（问题3 P-3） | game bus |
| 8 | 94 | `NeoForge.EVENT_BUS.register(new BlockEvents())` —— 扳手/幽灵/管道交互 | game bus |
| 9 | 98-100 | 仅客户端（`FMLEnvironment.dist.isClient()`）：`ClientSetup.init(modEventBus)` | mod + game bus |
| 10 | 102-111 | `LevelEvent.Unload` → `PipeTransferHandler.unloadLevel` + `RouterNetwork.unloadDimension` + `WirelessLedger.unloadDimension` | game bus |
| 11 | 114-121 | `ServerStartingEvent` → 预热 `RouterWirelessStorage`（overworld 单表）并打日志 | game bus |
| 12 | 123-134 | `PlayerLoggedInEvent` / `PlayerChangedDimensionEvent` → `BlockEvents.sendGhostsTo` + `sendWirelessTo` | game bus |
| 13 | 138-139 | `StarPlan.moduleLoaded(MODULE_ID)` + 日志 `constructor completed` | — |

> **时序要点（源码注释明确记录）**：`init()` 系列必须在构造器内调用，因为构造器早于 NeoForge 的
> `RegisterEvent`；旧版把 `register(bus)` 塞进 `FMLCommonSetupEvent.enqueueWork`，此时 `RegisterEvent` 已跑完，
> 导致注册失败并冻结（`GLModule.java:30-35`）。

### 2.3 `onCommonSetup`：配置快照（不再注册任何东西）

`GLModule.java:142-147` 的 `onCommonSetup(FMLCommonSetupEvent)` 只做一件事：
`event.enqueueWork(PipeTransferHandler::applyEngineConfig)` —— 把 `StarPlanConfig`
的管道引擎配置（`pipeBidirectional` / `pipePassSources` / `pipeActiveInterval` / `pipeProbeCap` /
`pipeRoleTableBatchN`）快照进引擎 volatile 字段。运行中改 toml 的热重载由
`ModConfigEvent.Reloading` 监听覆盖。旧版空壳 `GLCommonSetup` 类已删除。

#### 2.3.1 `StarPlanConfig` 三段分组（`94fbd13`）

`src/main/java/com/tqls/starplan/StarPlanConfig.java` 现用 `BUILDER.push(...)` 分成三段，
配置文件 `config/starplan-common.toml`，配置界面（Mods → Configuration）按段显示标题：

| 段（TOML 表） | 配置键 | Java 字段 | 类型 / 默认 | 范围 | 读取方 |
| --- | --- | --- | --- | --- | --- |
| **`basic`（基础）** | `pipeBidirectional` | `PIPE_BIDIRECTIONAL` | `boolean` / `true` | — | `PipeTransferHandler.applyEngineConfig` → `bidirectionalFlag` |
| `basic` | `pipePassSources` | `PIPE_PASS_SOURCES` | `int` / `8` | 1..256 | 同上 → `passSources` |
| **`performance`（性能调参）** | `pipeProbeCap` | `PIPE_PROBE_CAP` | `int` / `1024` | 64..67,108,864 | 同上 → `probeCap`（管道与无线共用） |
| `performance` | `pipeActiveInterval` | `PIPE_ACTIVE_INTERVAL` | `int` / `4` | 1..20 | 同上 → `activeInterval` |
| `performance` | `pipeRoleTableBatchN` | `PIPE_ROLE_TABLE_BATCH_N` | `int` / `64` | 8..256 | 角色分表分帧构建的每 tick 台数基准 N（实际按资源系数：物品 N / 流体 1.5N / 化学 1.5N / 能量 3N） |
| **`debug`（调试）** | `pipeDiagLog` | `PIPE_DIAG_LOG` | `boolean` / `true` | — | `PipeTransferHandler.applyEngineConfig`：`diagLogOn = debug && pipeDiagLog` |
| `debug` | `debug` | **`DEBUG_FORCE_SELF_BAR`** | `boolean` / `false` | — | 全局调试开关：自研能量条强制显示、`CapabilityCache.setVerbose`、GUI 传输模式 5 态与标签过滤模式门禁、`RouterNetworkTooltip` 诊断行 |

> **命名陷阱**：`debug` 这个 TOML 键的 Java 字段名是 `DEBUG_FORCE_SELF_BAR`（注释只写了"自研能量条强制显示"，
> 但它实际是全项目共用调试总开关）。判断"debug 是否开启"要用 `StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()`，
> 不存在名为 `DEBUG` 的字段。
>
> 每项都带 `.translation("starplan.config.<key>")`（配置界面显示名）与英文 `.comment(...)`（tooltip 兜底）；
> 中文说明走 lang 的 `<translationKey>.tooltip`。已删除的键：`generallogistics.enabled`（死配置）、
> `pipePassBudget`（数量预算，改硬编码 4ms 时间预算）——老 TOML 残留键被 NeoForge 静默忽略或报"未知配置项"警告，不影响运行。

### 2.4 无配置门控

`GLModule` 构造器**不读取任何配置**。GL 始终启用；唯一的运行时守卫是
`utils/MekanismUtils.isMekanismInstalled()`——无 Mekanism 时气体相关能力不注册、
气类管道不建方块实体，纯 vanilla 环境不崩。`StarPlanConfig` 开头注明
`generallogistics.enabled` 死配置已删除，旧 TOML 键由 NeoForge 静默忽略。

### 2.5 `GLDataGen.init` 挂点

`GLModule` 构造器第 53 行调用：

```java
GLDataGen.init(modEventBus);
```

`GLDataGen.init(IEventBus)`（`datagen/GLDataGen.java:40-49`）做两件事：

1. `modEventBus.addListener(GLDataGen::onGatherData)` —— 挂 `GatherDataEvent`；
2. **软依赖守卫下**桥接英文翻译：`if (ModList.get().isLoaded("neoecoae")) NERegister.addLang(GLLangProvider::accept)`。

> **语言出口抽象化（`181bd84` / `456cbfe`）**：GL 侧对 `registrate` 与 `neoecoae` **零 import**。
> `NERegister.addLang(Consumer<LangSink>)` 把 Registrate 的 LANG provider 适配成 GL 自己的
> `GLLangSink` 出口接口（`void add(String key, String value)`），类型适配收敛在主类一处。
> 时序约束不变：`addDataGenerator` 必须在 Registrate 根 provider 构造前调用（所以在 `init` 内）。

详见 [§7 数据生成](#7-数据生成)。

### 2.6 初始化时序图

```mermaid
sequenceDiagram
    participant SP as "StarPlan（@Mod 构造器）"
    participant GL as "GLModule"
    participant REG as "register/ 共享注册器"
    participant CAP as "GLCapabilities"
    participant DG as "GLDataGen"
    participant MB as "mod 事件总线"
    participant GB as "NeoForge game 总线"

    SP->>GL: new GLModule(modEventBus, modContainer)
    GL->>REG: ModBlocks/ModItems/ModBlockEntities/ModMenuTypes/ModCreativeTabs.init()（仅静态初始化）
    GL->>DG: GLDataGen.init(modEventBus)
    GL->>MB: addListener(onCommonSetup)
    GL->>MB: addListener(GLCapabilities::registerGasHandlers)
    GL->>MB: addListener(GLCapabilities::registerLogisticsHandlers)
    GL->>MB: addListener(ModConfigEvent.Reloading → applyEngineConfig)
    GL->>GB: ChunkEvent.Load / register(BlockEvents) / LevelEvent.Unload / ServerStarting / Player 登录换维
    GL->>MB: (客户端) ClientSetup.init()
    GL-->>SP: 构造器返回（module ready）
    SP->>REG: CREATIVE_MODE_TABS/SPBlocks/SPItems/SPBlockEntities/SPModMenuTypes.register(modEventBus)
    Note over REG,MB: 每个 DeferredRegister 只绑定一次总线（全项目唯一入口）
    DG->>MB: addListener(GLDataGen::onGatherData) + NERegister.addLang
    Note over MB: 仅 ./gradlew runData 触发 GatherDataEvent
```

---

## 3. 网络架构

### 3.1 子系统分层

| 子包 | 文件数 | 职责 | 代表类 |
| --- | --- | --- | --- |
| `logic` | 11（5110 行） | **网络引擎**：管道图 BFS、路由器组 BFS、能力缓存（含失效监听）、挂账台账、过滤、配置 schema、无线频道存储、传输 Pass | `PipeTransferHandler`、`RouterNetwork`、`CapabilityCache`、`WirelessLedger`、`PipeFilter`、`RouterWirelessStorage`、`RouterGhostStorage` |
| `blockentity` | 9（3761 行） | 方块实体：tick 驱动、NBT、handler 聚合 | `PipeTileEntity`（基类）、四个管道 TE、`RouterTileEntity`、`RouterEnergyTileEntity`、`WirelessConnectorTileEntity`、`WirelessManagerTileEntity` |
| `blocks` | 10（1385 行） | 方块表现：形状/连接位/扳手交互/GUI 入口 | `PipeBlock`（抽象）、四类管道 Block、`RouterBaseBlock`、`RouterBlock`、`RouterEnergyBlock`、`WirelessConnectorBlock`、`WirelessManagerBlock` |
| `registry` | 5（180 行） | 注册拆分（原 `GLRegistries` 门面）：**只 `register(name, supplier)`，不绑总线** | `ModBlocks`、`ModItems`、`ModBlockEntities`、`ModMenuTypes`、`ModCreativeTabs` |
| `api` | 3（218 行） | 对外能力层 | `GLCapabilities`、`GLLongEnergyHandler`、`AggregatedItemHandler` |
| `network` | 13（887 行） | 自定义网络包（`CustomPacketPayload`）+ 注册 | `ModNetwork`、`GuiPayloads`、11 个包 |
| `events` | 1（583 行） | 游戏总线事件：扳手分派 / 幽灵 / 广播同步 | `BlockEvents` |
| `utils` | 5（232 行） | 环境守卫、化学能力解析、日志、形状元组 | `MekanismUtils`、`GasUtils`、`ModLog`、`Pair`、`Triple` |
| `items` | 4（130 行） | 三把扳手 + 合成核心 | `WrenchItem`、`GhostWrenchItem`、`FactoryWrenchItem`、`LogisticsCoreItem` |
| `client` | 35（6484 行） | 客户端接入：渲染器（5 个 BER）、高亮、滚轮、客户端缓存、五屏 + 组件库 + 模型 | `ClientSetup`、`PipeRenderer`(+4 子类)、`WirelessConnectorRenderer`、`ClientWirelessRegistry`、`ClientRouterGroupCache`、`RouterGroupOutlineRenderer`、`WrenchHighlightRenderer`、`ClientBlockEvents`、`WrenchClientEvents`、`ModModelRegistry`、`client.model.*`(2)、`client.gui.*`(8)、`client.gui.components.*`(11) |
| `menu` | 9（1998 行） | Menu（服务端双端构造）+ 过滤槽/标签共享基建 | `PipeMenu`、`UniversalPipeMenu`、`RouterMenu`、`WirelessConnectorMenu`、`WirelessChannelMenu`、`MenuTypeBuilder`、`GLGhostSlot`、`TagHost`、`TagList` |
| `client.gui` | 8 | Screen（客户端）+ 编辑/解析工具 | 五个 Screen、`FitContainerScreen`、`GLTagEditor`、`GhostContainerResolver` |
| `client.gui.components` | 11 | **AE2 风格 GUI 组件库**（2026-11 重建） | `GLFlatButton`、`GLGuiColors`、`GLIconStrip`、`GLIconTabs`、`GLInfoRows`、`GLScrollbar`、`GLSettingButton`、`GLStatusLine`、`GLTabBar`、`GLGhostRenderer`、`GLChemicalIconRenderer` |
| `compat` | 14（1014 行） | Jade(8) / JEI(5) / Mek(1) 三组软依赖适配 | `GLWailaPlugin`、`EnergyBarElement`、`JeiCompatPlugin`、`GLMekSlotAdapter` |
| `datagen` | 6（636 行） | 数据生成 provider（已无 GUI 贴图生成器） | `GLDataGen`、`GLLootProvider`、`GLRecipeProvider`、`GLBlockTagsProvider`、`GLItemTagsProvider`、`GLLangProvider` |
| `tags` | 1（26 行） | 物品 tag 键 | `ModItemTags` |
| 顶层 | 1（148 行） | 模块入口 | `GLModule` |

### 3.2 网络图构建 → 路由计算 → 传输 → 客户端同步

```mermaid
flowchart TD
    subgraph SERVER["服务端（每 tick）"]
        A["PipeBlock.getTicker<br/>→ PipeTileEntity.serverTick"] --> B{"isExtracting()?"}
        B -- 否 --> Z1["跳过"]
        B -- 是 --> C["PipeTransferHandler.tickNetwork"]
        C --> D{"time >= net.nextRun?"}
        D -- 否 --> Z2["跳过（指数退避 1..40t）"]
        D -- 是 --> E["cachedNetwork<br/>未命中 → discover() BFS"]
        E --> F["NetworkGraph<br/>nodes / conns / sources / memberKeys"]
        F --> G["buildSources()<br/>每源 BFS 距离 → rr / nearest / farthest 目标序"]
        G --> H["runNetworkPass<br/>4ms 时间预算 + 源数上限"]
        H --> I["Pass.transferSource<br/>按 mediaMask 分支"]
        I --> I1["transferItems"]
        I --> I2["transferFluids"]
        I --> I3["transferChemical"]
        I1 --> J["先抽后发 · 失败回源 · 余量挂账 PENDING_*_RETURNS"]
        I2 --> J
        I3 --> J
        J --> K["idleWait = moved ? activeInterval : min(40, +8)"]
    end

    subgraph ROUTER["路由器（被动聚合 handler）"]
        R1["官方能力查询<br/>ItemHandler/FluidHandler/CHEMICAL.BLOCK"] --> R2["RouterTileEntity.refreshIfNeeded"]
        R2 --> R3["RouterNetwork.cachedGroup<br/>BFS(TTL 20t + wirelessVersion)"]
        R3 --> R4["recomputeBridged<br/>组内机器 + 同频道无线桥接机器"]
        R4 --> R5["RouterItemHandler / RouterFluidHandler / RouterChemicalHandler<br/>插入均分/顺序灌满 · 提取跨槽聚合"]
    end

    subgraph ENERGY["能量路由器"]
        E1["GL long_energy / Mek STRICT_ENERGY 能力查询"] --> E2["RouterEnergyTileEntity.distributeEnergy<br/>FE 口径迭代均分"]
        E2 --> E3["resolveSink 三级回退<br/>GL long → Mek strict → Forge int"]
    end

    subgraph WIRELESS["无线管理器"]
        W1["WirelessManagerBlock.getTicker"] --> W2["WirelessManagerTileEntity.serverTick"]
        W2 --> W3["逐频道 runChannel（4..40t 退避）"]
        W3 --> W4["WirelessManagerTransferHandler<br/>items / fluids"]
        W3 --> W5["WirelessGasSupport（化学）"]
        W4 --> W6["WirelessLedger 挂账 + 补投"]
        W5 --> W6
    end

    subgraph CLIENT["客户端同步"]
        C1["PipeTileEntity.applyConfig → syncData()"] --> C2["getUpdateTag / ClientboundBlockEntityDataPacket"]
        C2 --> C3["客户端 PipeTileEntity.extractingSides()"]
        C3 --> C4["PipeRenderer 画抽取面 overlay"]
        G1["BlockEvents.broadcastGhosts"] --> G2["SyncGhostPacket（S→C）"]
        G2 --> G3["RouterGhostStorage.clientApply"]
        W7["BlockEvents.broadcastWireless"] --> W8["SyncWirelessPacket（S→C）"]
        W8 --> W9["ClientWirelessRegistry.clientApply"]
        W9 --> W10["WirelessConnectorRenderer 频道连线 BER"]
        U1["关闭 GUI：Screen.onClose"] --> U2["SyncFilterPacket / SyncRouterPacket（C→S）"]
        U2 --> U3["applyConfig / applyChannelConfig"]
    end
```

### 3.3 三类独立的网络拓扑

GL 内有**三条互不复用的运输管线**——这是理解本模块的关键：

| 管线 | 拓扑单位 | 缓存 | TTL / 失效 | 引擎位置 |
| --- | --- | --- | --- | --- |
| **管道网** | 同类 `PipeBlock` 的连通块（`block.getClass()` 严格相等） | `PipeTransferHandler.NETWORK_CACHE`（`Map<Level, Map<Long, CachedNetwork>>`） | 结构变更 `bumpStructure` 主动失效 + 跨 chunk 断边登记簿（`ChunkEvent.Load` 自愈）+ 退避 | `PipeTransferHandler` |
| **路由器组** | `RouterBaseBlock` / ghost 位组成的 6 连通块（可经无线连接器跨频道/跨维传播） | `RouterNetwork.GROUP_CACHES` | TTL `20t` + `wirelessVersion` 变化 + `invalidateGroupCaches` | `RouterNetwork` |
| **无线频道** | 管理器 TE 内 `ChannelConfig.extracts/outputs` 的显式面清单 | 无（存在 TE 里） | 手工维护（工厂扳手）+ 每 20t `validateFaces` 清空气面 | `WirelessManagerTransferHandler` |

> 路由器组与管道网**不共享**缓存与 BFS 实现，但都用 `CapabilityCache` 取 handler。
> 无线频道（`WirelessManagerTransferHandler`）的探测/插入已**委托**管道侧 `PipeTransferHandler.Pass`
> （`probeItem` / `probeFluid` / `insertInto`），但主干抽取-分发-挂账调度仍是独立实现，见 §4.7。

---

## 4. 核心类深入

### 4.1 传输引擎：`PipeTransferHandler`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.logic.PipeTransferHandler` |
| 类型 | 静态工具类（管道传输引擎） |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/logic/PipeTransferHandler.java`（2069 行） |

**职责**：BFS 网络发现 + 分层网络缓存 + 忙勤闲懒退避 + 容量探测 + 多目标公平分配 +
先抽后发、失败回源、余量挂账的三介质守恒传输引擎。介质无关：靠 `PipeTileEntity.mediaMask()` 分支。

**关键常量**：

| 常量 | 值 | 说明 |
| --- | --- | --- |
| `TRANSFER_ROUND_ROBIN` / `TRANSFER_NEAREST` / `TRANSFER_FARTHEST` | 0 / 1 / 2 | 三种目标排序 |
| `passSources` | `volatile int = 8` | 每 pass 源数上限（`StarPlanConfig.PIPE_PASS_SOURCES`，热重载；范围 1..256） |
| `activeInterval` | `volatile int = 1` | 有动作时 pass 间隔（`PIPE_ACTIVE_INTERVAL`，默认 4t；旧版硬编码 4t） |
| `PASS_TIME_BUDGET_NS` | `4_000_000L` | 每 pass 4ms 时间预算（替代已删除的数量预算 `pipePassBudget`） |
| `bidirectionalFlag` | `volatile boolean = true` | 抽取面双向对抽开关（`PIPE_BIDIRECTIONAL`；false=strict 只出不进） |
| `PROBE_CAP` | 64 | 物品探针**下限**常量（探针量直接决定 Mek 目标探测成本：探针 1024 时单 pass 累计 17~35ms） |
| `probeCap` | `volatile long` | 引擎实际探针量（`StarPlanConfig.PIPE_PROBE_CAP`，默认 1024、范围 64..67108864；`Pass.probeItem/probeFluid` 内部再做 `min(probeCap, amount)`；无线侧亦复用此值） |
| `PARKED_CIRCUIT_BREAKER` | `1_000_000L` | 单源容器挂账熔断阈值 |
| `CONN_COOLDOWN_TICKS` | 60 | 单连接熔断窗口（第三方容器抛异常时隔离 60t） |
| `CAP_BLOCKED` | `-1L` | 容量探测失败的哨兵值 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `static void tickNetwork(PipeTileEntity pipe, Level level, BlockPos pos)` | TE 每 tick 调用；`!isExtracting()` 直接返回；`time < net.nextRun` 跳过 |
| `static void bumpStructure(LevelAccessor world, BlockPos pos)` | 结构变更失效（本位置 + 6 邻居 + `purgeAround` + 清熔断/登记簿） |
| `static void unloadLevel(Level level)` | 维度卸载清缓存；三介质挂账表 `remove` 并 warn |
| `public static void forceNetworkRun(@Nullable Level level, @Nullable BlockPos pos)` | 配置变更后立即跑一轮（`nextRun=0`，审计 P1#8） |
| `public static Set<Long> consumePendingForChunk(ResourceKey<Level> dim, long chunkKey)` | 区块加载事件消费断边重试登记簿（P-3 自愈） |
| `public static void applyEngineConfig()` | COMMON 配置快照进 volatile（含 `CapabilityCache.setVerbose(DEBUG_FORCE_SELF_BAR)`） |
| `private static NetworkGraph discover(Level level, BlockPos rootPos)` | 同类 `PipeBlock` 连通块 BFS；**未加载邻居不入图**（`noteUnloadedBoundary` 登记重试簿） |
| `private static SourcePlan[] buildSources(...)` | 每个 `extract=true` 连接生成 `rr`/`nearest`/`farthest` 三种目标序；`bidirectional()` 决定目标是否含其它抽取面 |
| `private static boolean runNetworkPass(Level level, BlockPos rootPos, CachedNetwork net)` | 4ms 时间预算 + 源数上限 + 单源 `try/catch` 熔断 + 槽级续跑游标 |
| `Pass.transferSource(PipeTileEntity srcTe, SourcePlan plan)` | 按 `mediaMask()` 分支到三种传播函数 |
| `Pass.probeItem/probeFluid/probeCapacity/insertInto(...)` | 探测/插入的共享叶节点（管道与无线两套调度共用；Mek 大数分支走 `GLMekSlotAdapter`） |

**核心算法（三介质一致）**：
1. 挂账熔断：该源容器挂账总量 > 1M 时本轮只补投不抽取；
2. **按需拉取时序**：pass 开头先补投历史挂账、再清探测缓存，使 SIMULATE 探测反映"清账后的真实容量"；
3. 对每个目标 `probe*` 求"可接收量"（物品探针 `min(probeCap, amount)`、流体 `Integer.MAX_VALUE`、化学 `Long.MAX_VALUE/4`），`<=0` 记 `CAP_BLOCKED` 跳过；
4. 按剩余量在 `n-k` 个目标间均分 `share`，取 `min(share, remaining, cap)` 作为 `accept`；
5. `extract/drain` 实际抽出；逐目标 `insert/fill`；插入成功后 `caps[ci]=0` 缓存失效（T-F2）；
6. 插不进去的余量：先补投未竟目标 → 再回源（消费返回值）→ 仍塞不下按源容器挂账
   `PENDING_ITEM/FLUID/CHEMICAL_RETURNS`，下个 pass 优先补投（t3 守恒修复，**绝不静默消失**）；
7. 只有**净插入**（`netMoved`）才推进退避：`net.idleWait = timedOut ? 4 : (moved ? Math.max(1, activeInterval) : Math.min(40, net.idleWait + 8))`。

**聚合 handler 修复（性能 2.x）**：`insertInto(IItemHandler, ItemStack, boolean, int slots)` 中
`handler instanceof AggregatedItemHandler` 时只调 `insertItem(0, s, simulate)` **一次**
（聚合 handler 的 `insertItem` 忽略 slot、每次对全部下游机器做完整探测，按惯例遍历 slot 会
重复执行 N 次导致探测失真——见 [4.8 `AggregatedItemHandler`](#48-其余-logic-类清单)）。
配套：`cachedSlots(ci, handler)` pass 内槽数缓存（Mek `getSlots()` 每次调用都 `new ArrayList`，缓存降约 98%）、
`slotCursor` 槽级续跑游标（聚合 handler 槽位饥饿修复）、`nextSlot` 写回 `CachedNetwork`。

### 4.2 能力缓存：`CapabilityCache`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.logic.CapabilityCache` |
| 类型 | 静态工具类（能力缓存 + 失效监听 + 分级日志） |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/logic/CapabilityCache.java`（358 行） |

**职责**：`Level → chunkKey → posKey → CapEntry[7 组 × 5 类型]` 三级缓存的唯一 handler 获取入口。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `TYPE_ITEM/TYPE_FLUID/TYPE_CHEMICAL/TYPE_ENERGY/TYPE_LONG_ENERGY` | `int` = 0..4 | 五种类型常量 |
| `CACHE` | `Map<Level, Map<Long, Map<Long, CapEntry[]>>>` | 全 `ConcurrentHashMap`（根治旧版 HashMap 跨线程问题） |
| `NO_CAP_RETRY_TICKS` | `long = 200L` | R5：`NO_CAP` 条目重探间隔（防"首次查询失败永久固化"） |
| `INVALIDATION_HOLDERS` | `Map<Long, InvalidationHolder>` | R2：失效监听器强引用表（NeoForge 内部是 `WeakReference`，GL 必须自己强引用住） |
| `verbose` | `volatile boolean` | R1：分级日志开关（`StarPlanConfig.DEBUG_FORCE_SELF_BAR` 驱动，热重载生效） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static IItemHandler item(Level level, BlockPos pos, Direction facing)` | item handler（其余 `fluid`/`chemical`（返回 `Object`）/`energy`/`longEnergy` 同型） |
| `public static Object get(Level level, BlockPos pos, Direction facing, int type)` | 缓存主入口：未加载区块直接返回 null（不同步加载，X16）；null 面独占第 7 组（P0-2）；BE 换实例自动重解析 |
| `private static void ensureInvalidationListener(Level level, BlockPos pos)` | R2：首次解析时 `ServerLevel.registerCapabilityListener`；失效回调 `invalidatePos` 只清该位置，返回 `true` 保持监听 |
| `private static Object resolve(Level level, BlockEntity be, Direction facing, int type)` | 五参 `level.getCapability(...)`；化学走 `GasUtils.resolveChemicalHandler`；异常打 WARN 不静默 |
| `public static void purgeAround(Level level, BlockPos pos)` | 清本 chunk + 6 邻 chunk（含 `LAST_STATE` 与监听器强引用） |
| `public static void unloadLevel(Level level)` | 维度卸载全清 |
| `public static void setVerbose(boolean enabled)` | 关闭时顺带清空状态表 |

**分级日志（R1）**：`verbose` 开启后输出解析与缓存的三级状态——`TRACE`（缓存命中/未命中，状态变化限频）、
`DEBUG`（解析结果变化）、`WARN`（解析抛异常，带 pos/face/type/BE 类名上下文）。

### 4.3 无线挂账：`WirelessLedger`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.logic.WirelessLedger` |
| 类型 | 静态工具类（无线传输挂账台账） |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/logic/WirelessLedger.java`（336 行） |

**职责**：无线管理器传输的挂账台账（P0-1，与主管道 `PENDING_*_RETURNS` 同语义）：
抽取已扣、目标未吃下、回源再被拒时余量记入台账，下一 pass 优先补投回源容器——三介质守恒闭环。
此前无线侧此场景直接 warn 后丢弃（货物凭空消失）。

**关键结构**：

| 成员 | 说明 |
| --- | --- |
| `CIRCUIT_BREAKER = 1_000_000L` | 单源位置挂账熔断阈值 |
| `record ItemKey(ResourceKey<Level> dim, BlockPos pos, int slot, Item item)` | 物品挂账键 |
| `record FluidKey(dim, pos, Fluid)` / `record ChemKey(dim, pos, Object chemicalHolder)` | 流体/化学挂账键 |
| `ITEMS` / `FLUIDS` / `CHEMICALS` | 三张 `ConcurrentHashMap`；`CHEMICALS` 的 value 用 `Object` 承载 `mekanism.api.chemical.ChemicalStack`（软依赖隔离，`MekStackShim` 窄接口桥） |

**关键方法**（包可见，供 `WirelessManagerTransferHandler` / `WirelessGasSupport` 调用）：

| 方法签名 | 说明 |
| --- | --- |
| `static boolean itemOverLimit(ResourceKey<Level> dim, BlockPos pos)` | 熔断判定（fluid/chemical 同型） |
| `static void parkItem(ResourceKey<Level> dim, BlockPos pos, int slot, ItemStack left)` | 余量入账（merge grow）+ warn `"parked {} for retry ({} in ledger)"` |
| `static void retryItems(Level lvl, ResourceKey<Level> dim, BlockPos pos, int slot)` | 按 slot 升序回灌 `CapabilityCache.item(lvl, pos, null)`；fluid/chemical 同型（`retryFluids`/`retryChemicals`） |
| `public static void unloadDimension(ResourceKey<Level> dim)` | 维度卸载丢弃并 warn（台账非持久化数据） |

### 4.4 路由核心：`RouterNetwork`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.logic.RouterNetwork` |
| 类型 | 静态工具类（网络图/路由组引擎） |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/logic/RouterNetwork.java`（631 行） |

**职责**：计算路由器组的连通成员（BFS，可跨维度、可经无线连接器跨频道传播）、组到相邻机器的映射、
能量/化学设备的**方向角色判定**。结果按 `GROUP_CACHES` 缓存，TTL 20 tick。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `MAX_GROUP_SIZE` | `int` = 1024 | BFS 组大小上限 |
| `CAP_ITEM` / `CAP_FLUID` / `CAP_CHEMICAL` / `CAP_ENERGY` | `int` = 1/2/4/8 | 机器能力位掩码 |
| `GROUP_CACHE_TTL` | `long` = 20 | 缓存有效期（tick） |
| `GROUP_CACHES` | `Map<ResourceKey<Level>, Map<Long, CachedGroup>>` | 按维度的组缓存（`ConcurrentHashMap`） |
| `wirelessVersion` | `volatile int` | 无线频道变更版本号，变化即整体失效 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `static List<DimPos> findGroup(Level, BlockPos)` | 取（或建）组，返回成员表 |
| `static CachedGroup cachedGroup(Level, BlockPos)` | 带 TTL + wirelessVersion 校验的缓存入口 |
| `static List<Machine> findMachines(Level, Collection<DimPos>, @Nullable BlockPos origin)` | 组内每个未封锁面探测非空气、非 ghost、非路由/管道的邻居，`capsOf` 算能力位 |
| `static List<Machine> findEnergyMachines(Level, Collection<DimPos>, @Nullable BlockPos)` | 专供能量路由器：官方 `EnergyStorage.BLOCK` + 角色分类 |
| `@Nullable public static Machine.EnergyRole classifyEnergy(Level world, BlockPos mpos, Direction dir, @Nullable BlockEntity be, IEnergyStorage handler)` | 增强版角色判定：Mek `TileEntityConfigurableMachine` 读连接面 `DataType` 配置（NONE→不连）；非配置型 Mek 方块下探 strict 层 SIMULATE 按真实行为分类；满罐不再被误判成源 |
| `public static Machine.EnergyRole classifyEnergy(IEnergyStorage handler)` | T-R1 两级判定（canReceive/canExtract 粗筛，双向→BIDIRECTIONAL 双名单） |
| `public static Machine.EnergyRole classifyChemical(Object handlerObj)` | P2-10：化学面 SIMULATE 探测（空罐用 `mekanism:oxygen` `wrapAsHolder` 探）——防创造气体罐混进送货名单导致挂账熔断全链停摆 |
| `public static List<Machine> extractOrder(List<Machine> list)` | 真源（SOURCE_ONLY）优先、双向容器（BIDIRECTIONAL）最后的提取顺序 |
| `static int capsOf(BlockEntity be, Direction facing)` | 探测 item/fluid/chemical 能力位（3 段独立 try/catch） |
| `static void unloadDimension(ResourceKey<Level>)` | 维度卸载清缓存（GLModule 的 `LevelEvent.Unload` 调用） |
| `static void invalidateGroupCaches(Level, BlockPos)` | 清本位置 + 6 邻居的组缓存，并 `CapabilityCache.purgeAround` |
| `static int wirelessVersion()` / `static void bumpWirelessVersion()` | 版本号读写 |

**组发现规则（`findGroupUncached` / `connectsTo`）**：
- 组成员 = `BlockState.getBlock() instanceof RouterBaseBlock` **或** ghost 存储中存在该位（步骤 3.0a X8）；
- 边 = 两侧都不是"封锁面"（`RouterBaseBlock.isBlocked(state, dir)` / `GhostData.isBlocked(dir)`）；
- **未加载区块跳过扩展**（`world.isLoaded(dp.pos)`），位置仍留在组内等 TTL 重建；跳过可观测（200t 节流 debug）；
- 邻居必须也是路由器/ghost，否则不成边；
- **无线桥接（审计 P1#5）**：组成员是 `WirelessConnectorBlock` 时，同频道其它连接器
  （`RouterWirelessStorage.connectorsOn(channel)`）也入队——组 BFS 经无线跨频道/跨维传播。

**内部类型**：

| 类型 | 字段 | 说明 |
| --- | --- | --- |
| `CachedGroup` | `stamp`、`wireless`、`group`、`memberKeys` | 一个组对全部成员共享同一实例 |
| `DimPos` | `dim`、`pos`、`hash` | 跨维坐标键（`equals`/`hashCode` 基于 `dim + pos`） |
| `Machine` | `dim`、`routerPos`、`side`、`pos`、`distance`、`caps`、`energyRole` | 机器引用 + `hasItems/hasFluids/hasChemicals/hasEnergy()` |
| `Machine.EnergyRole` | `SOURCE_ONLY` / `SINK_ONLY` / `BIDIRECTIONAL` / `AMBIGUOUS` | 能量/资源设备方向角色（路由分配依据） |

> **面方向语义（2026-11-28 踩坑，2026-12 已修复）**：`Machine.side` 存的是「路由器 → 机器」方向（dir），
> 真实访问面是 `dir.getOpposite()`。`GLMekSlotAdapter` 的三处 Mek 调用必须与 `CapabilityCache` 一致地传
> `getOpposite()`，否则 Mek `ConfigHolder.getSlots(side)` 用到错误面 → 该面非 INPUT → 返空 → 探测恒 0
> （症状：全目标静默返 0）。
>
> **当前核实结果**：`RouterTileEntity` 三处已全部改为 `m.side.getOpposite()`（`:965`、`:1262`，以及
> `:1034`/`:1353` 的插入/槽枚举路径）。但**无线侧仍是 `d.side`**（`WirelessManagerTransferHandler:479`
> `Pass.probeItem(pass.level, d.pos, handler, d.side, ...)`、`:493` `Pass.insertInto(..., d.side, ...)`），
> 而管道侧正确传 `itemSide(ci)`（= `graph.conns.get(ci).side().getOpposite()`，见 `PipeTransferHandler:974`）。
> 这是**同一共享叶节点的两套调用方方向语义不一致**，见 §9.2 N11。

### 4.5 路由器方块实体：`RouterTileEntity`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.blockentity.RouterTileEntity` |
| 类型 | 方块实体 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/blockentity/RouterTileEntity.java`（2005 行） |

**职责**：路由器方块的核心状态与对外 handler 聚合。持有「输入/输出 × 三介质」共 6 个
`PipeFilter`、5 种传输模式；通过 `RouterNetwork` 解析所在路由组与相邻机器（含同频道无线桥接组），
把收到的 item/fluid/chemical 分发到组内机器，并支持**提取侧聚合**。**注意：它 `extends BlockEntity`，
不是 `PipeTileEntity` 的子类**，因此**没有 ticker**（`RouterBaseBlock.getTicker` 恒返回 `null`），
分发只发生在外部经官方能力主动调用 handler 时。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `TYPE_ITEM/TYPE_FLUID/TYPE_GAS` | `int` = 0/1/2 | 三介质下标常量 |
| `inputFilters` / `outputFilters` | `PipeFilter[3]` | 输入/输出各三套过滤器 |
| `inputTransferMode` / `outputTransferMode` | `int` | 传输模式（0 均分 / 1 最近 / 2 最远 / 3 均分+逐台灌满 / 4 分批限台；`applyConfig` 钳位 **0..4**） |
| `bridgedItem/bridgedFluid/bridgedChemical/bridgedEnergy` | `List<RouterNetwork.Machine>` | 无线桥接结果缓存（BRIDGE_TTL_TICKS=20；旧版每次热方法调用重做 BFS 拖死服务端线程） |
| `PROBE_MACHINE_LIMIT` | `int` = 16 | 模式 0 均分的"探测台数上限"（56 台工厂单次 `insertItem` 约 3.9ms，探满 64 台击穿 4ms 预算）；未探机器由第二遍补漏兜住 |
| `chemicalAgg` | `List<ChemicalStack>` | 化学聚合缓存（按 `registeredName` 去重求和，供 Jade/Mek 自带面板按化学种类单条显示） |
| `itemHandler` / `fluidHandler` / `chemicalHandler` | `@Getter IItemHandler` / `@Getter IFluidHandler` / 懒创建 | 内部类实例，**经 `GLCapabilities.registerLogisticsHandlers` 注册为官方能力** |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public RouterTileEntity(@Nullable BlockEntityType<?> type, BlockPos pos, BlockState state)` | 唯一构造器（注册工厂用三参 lambda 调用） |
| `@Nullable public CompoundTag getConfigNbt()` | 返回 `{InputMode, OutputMode, Input{0..2}, Output{0..2}}`（P-7a 扩展：旧版只含两模式键是 GUI 全幽灵值根因） |
| `public void applyConfig(CompoundTag cfg)` | GUI 回传统一入口：新协议 `Config.Input/.Output.<type>` 六视图全量优先，旧协议 `Filters.<i>`+`Dir` 回落；模式钳位 0..4（`:270-276` 含 `[临时诊断]` debug 日志，见 §9.2 N2） |
| `public void loadAdditional/saveAdditional(CompoundTag, HolderLookup.Provider)` | 主档读档/落盘（`InputMode/OutputMode` + `Input`/`Output` 子表） |
| `private void refreshIfNeeded()` | 组引用变化时重跑 `findMachines`；组变化或每 20t 重算 `recomputeBridged()` |
| `private void recomputeBridged()` | 重算四份桥接机器列表 + `buildChemicalAggregate()` |
| `private List<RouterNetwork.Machine> collectBridgedMachines()` | 无线桥接：本组邻接连接器频道 → `RouterWirelessStorage.connectorsOn(channel)` → 各连接器 6 邻路由器组 → `findMachines`（DimPos 去重，仅服务端） |
| `public List<FluidStack> snapshotNetworkFluids(int limit)` / `snapshotNetworkChemicals(int limit)` | Jade 兼容：聚合网络流体/化学品类总量降序前 limit 种 |

**handler 实现要点（三介质插入+提取均已实装）**：

| 内部类 | insert/fill 行为 | extract/drain 行为 |
| --- | --- | --- |
| `RouterItemHandler`（implements `AggregatedItemHandler`） | `insertItem(slot, stack, simulate)`：**`isItemValid` 契约收敛到 slot 0**（1.3：`slot>0` 视为无效写入口，防第三方逐槽平方放大）；过滤（`inputFilters[0]`）→ mode0 按"目标真实容量比例"分配（第一遍探前 `min(n,16)` 台，`probeTotalCap` 冻结防补漏稀释）；mode3 均分+逐台灌满；mode4 分批限台；mode1/2 按距离顺序灌满 | `extractItem(slot, amount, simulate)`：从第 slot 台机器提取，受 `outputFilters[0]` 约束，两遍跨槽聚合同类（`isSameItemSameComponents`）凑满 amount |
| `RouterFluidHandler` | `fill(FluidStack, FluidAction)`：过滤（`inputFilters[1]`）→ mode0 **方向过滤**（`classifyFluid` SIMULATE 判定，只送 SINK_ONLY，双向容器第二段）+ 单轮均分（旧 while 轮转 O(N²) 卡死） | `drain(FluidStack)/(int)`：`extractOrder` 顺序遍历组内机器，`outputFilters[1]` 约束后 drain |
| `RouterChemicalHandler` | `insertChemical(ChemicalStack, Action)`：过滤（`inputFilters[2]`）后**真转发**（t3/G3 修复）——方向过滤（`RouterNetwork.classifyChemical`）+ 单轮均分 + 第二段双向容器 | `extractChemical(int tank, long, Action)` / `(long, Action)` / `(ChemicalStack, Action)`：按化学种类/`extractOrder` 实装提取，`outputFilters[2]` 约束 |

**协作关系**：
- 被 `ModBlockEntities.ROUTER_BE` 注册（lambda 内限定名自引用）；
- 被 `GLCapabilities.registerGasHandlers`（Mek 官方 `CHEMICAL` + 自定义 `starplan:gas_handler`）和
  `registerLogisticsHandlers`（官方 `ItemHandler.BLOCK`/`FluidHandler.BLOCK`）注册能力；
- 依赖 `RouterNetwork.cachedGroup/findMachines/classifyChemical`、`CapabilityCache`、`RouterWirelessStorage`；
- 被 `RouterBlock.openRouterGui`（读 `getConfigNbt`）、`SyncRouterPacket.handle`（调 `applyConfig`）、
  `BlockEvents.hideRouter/revealRouter`（`saveWithFullMetadata` / `loadAdditional`）调用。

### 4.6 能量路由器与 long 能力：`RouterEnergyTileEntity` / `GLLongEnergyHandler`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.blockentity.RouterEnergyTileEntity` / `com.tqls.starplan.generallogistics.api.GLLongEnergyHandler` |
| 类型 | 方块实体 / 自定义能力接口 |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/blockentity/RouterEnergyTileEntity.java`、`.../api/GLLongEnergyHandler.java` |

**`GLLongEnergyHandler`（long 口径能量）**：纯 GL 定义、无外部依赖的接口，
突破 Forge `IEnergyStorage` 的 int 上限（2.14G）到 `Long.MAX_VALUE`（≈9.22E）。
签名（全部真实）：

```java
public interface GLLongEnergyHandler {
    long getEnergyStored();
    long getMaxEnergyStored();
    long insertEnergy(long maxInsert, boolean simulate);   // 返回实际插入量
    long extractEnergy(long maxExtract, boolean simulate); // 返回实际抽取量
    boolean canExtract();
    boolean canReceive();
}
```

**`RouterEnergyTileEntity`**：`extends PipeTileEntity`（重载基类字段：抽取面/断开面/过滤器——
P3 修复旧版漏调 `super.loadAdditional` 导致重启后配置全丢）。**注意：它本身没有 ticker**，
能量分发发生在第三方/管道经能力调用 `insertEnergy/receiveEnergy` 时。

**关键结构**：

| 成员 | 说明 |
| --- | --- |
| `MAX_RECEIVE_PER_CALL = Integer.MAX_VALUE` | T-F5：单次接收上限（原 10M 钳制把 G 级创造电源钉死在 10M FE/call） |
| `@Getter longEnergyStorage = new RouterLongEnergyStorage()` | GL long 能力视图（通道不储能只转发；`insertEnergy` = `distributeEnergy`） |
| `Object strictEnergyHandler`（懒创建） | Mekanism `IStrictEnergyHandler` 接收视图（J 口径，双向换算） |
| `energyStorage = new RouterEnergyStorage()` | Forge int 视图：**保留但不再注册为对外 Forge 能力**——否则 Jade 内置 int 能量条会与自研 long 条并存误导 |
| `diagHandlers/diagAlive/diagBudget/diagInserted/diagShare/diagSinks/diagSources/diagBidir` | T-D1 诊断快照（volatile，供 Jade 悬浮显示） |
| `downstreamEnergyCache long[4]` | J-ENERGY：下游 SINK 储备/容量聚合缓存（40t 失效），`[0/1]`=FE 口径、`[2/3]`=J 口径，FE↔J 经 Mekanism `FORGE_ENERGY` 换算（不硬编码 2.5），饱和加法钳 `Long.MAX` |

**能量分发（`distributeEnergy(long budget, boolean simulate) → long`）**：契约上 budget/返回值一律 FE。
SOURCE_ONLY/AMBIGUOUS 的机器跳过；BIDIRECTIONAL 进第二段（真负载吃饱后的剩余才轮到，单轮均分、不无限追灌）；
主体为迭代均分循环（`share = remaining / open`，插不进者 `dead`，`!progressed` 收敛），单轮 O(N) 不卡线程。

**下游解析（`resolveSink(RouterNetwork.Machine) → EnergySink`）三级回退**：
GL long 能力（`CapabilityCache.longEnergy`）→ Mekanism strict（`GasUtils.insertStrictEnergy`，
FE→J 注入按换算率切安全小批循环防 `convertFrom` 饱和蒸发，64 批上限）→ Forge int（`CapabilityCache.energy`）。

**能力注册（`GLCapabilities.registerLogisticsHandlers`）**：

```java
event.registerBlockEntity(longEnergy(), ModBlockEntities.ENERGY_ROUTER_BE.get(), (te, side) -> { ... getLongEnergyStorage(); });
// 有 Mekanism 时：
event.registerBlockEntity(mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), ModBlockEntities.ENERGY_ROUTER_BE.get(), (te, side) -> { ... getStrictEnergyHandler(); });
```

两者都带面封锁检查（`RouterBaseBlock.isBlocked(state, side)` 时返回 null）。**旧版缺口
"能量路由器存储未注册能力"已修复**。

### 4.7 无线传输：`WirelessManagerTransferHandler` / `WirelessGasSupport`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.logic.WirelessManagerTransferHandler` / `com.tqls.starplan.generallogistics.logic.WirelessGasSupport` |
| 源码 | `.../logic/WirelessManagerTransferHandler.java`（724 行）、`.../logic/WirelessGasSupport.java`（177 行） |

**职责**：无线管理器每频道的传输 Pass。由 `WirelessManagerTileEntity.serverTick` 按频道退避
（`idleWait` 4↔40t，moved 才加速）调度到 `runChannel`。

| 方法签名 | 说明 |
| --- | --- |
| `public static boolean runChannel(Level level, BlockPos managerPos, WirelessManagerTileEntity te, int channel, WirelessManagerTileEntity.ChannelConfig cfg)` | extracts/outputs 均非空才跑；依次 `transferItems`（`filters[0]`）→ `transferFluids`（`filters[1]`）→ Mek 已装时 `WirelessGasSupport.transferFromChannel`（`filters[2]`） |
| `private static long probeAndAcceptItems(ChannelPass pass, ItemStack stack, long[] caps, int n, int[] order, int offset, ChannelConfig cfg)` | 与主管道同算法，但探测/插入**委托** `PipeTransferHandler.Pass`（1.2/A1）：探针量恒用 `probeCap`（不再被源槽单叠视图钳 64）；Mek 大数分支经 `GLMekSlotAdapter`（1.2 补上目标 level/pos/side 上下文，此前传 null 致 Mek 分支短路）；回源按 `AggregatedItemHandler` 特判 insertItem(0) |
| `static boolean transferFromChannel(Level level, List extracts, ChannelConfig cfg, WirelessManagerTransferHandler.ChannelPass pass)` | 化学通道同构：罐数用 `srcHandler.getChemicalTanks()` **动态**（旧硬编码 `tank<4` 已改）；余量回源 + `WirelessLedger.parkChemical` 挂账——**旧版"extract 后丢弃"已修复（G1）** |

> 对比 §9.2：旧版 N4（无线探针放大式 `max(源量×8,…)` 未对齐 `PROBE_CAP`）与 N5（无线 `insertInto` 无
> `AggregatedItemHandler` 特判）**均已随 1.2 修复**——现无线侧 `probeItem/probeFluid/probeCapacity/insertInto`
> 全部委托管道侧共享叶节点，探针量走 `probeCap`，回源有聚合特判。

**内部类 `ChannelPass`**：`KIND_ITEM=0/KIND_FLUID=1/KIND_CHEM=2`；
`activateDestHandlers(int kind)`、`itemHandler/fluidHandler/chemHandler(int di)`（`CapabilityCache` + `NO_HANDLER` 缓存）、
`order(int n, BlockPos srcPos, int mode)`（mode0 原序、mode1/2 按 `distSq` 插入排序近/远）、
`cachedSlots(di, handler)`（B2：pass 内缓存 `getSlots`）。

### 4.8 其余 `logic` 类清单

| 类 | 一句话职责 |
| --- | --- |
| `PipeFilter` | 过滤规则：`MODE_LIST`（`MAX_SLOTS=128` ghost 槽）/ `MODE_TAG`（`MAX_TAGS=5` tag）+ 黑白名单 + NBT/耐久忽略；Tag 匹配 OR 语义（旧 AND 反转修复）；`loadPartial` 专供 GUI 回传（缺键保留现值，RC-15 止血）；`readGhost/writeGhost/copyChemicalGhost` 序列化三种介质 ghost |
| `PipeConfigSchema` | 管道 GUI 配置统一 NBT schema：`{GLConfigVersion:1, TransferMode, Filters:{0,1,2}}`；`clampTransferMode` 双端共用 |
| `RouterGhostStorage` | `SavedData`（`general_logistics_ghosts`）：被幽灵扳手隐藏的路由器位及其 `blocked` 位与 TE NBT；客户端走静态 `CLIENT` 单例（`clientApply`） |
| `RouterWirelessStorage` | `SavedData`（`general_logistics_wireless`，存 overworld，根键 `WirelessV1`）：`频道 → 连接器 DimPos` 全服单表；`setChannel/remove` 均 `bumpWirelessVersion` |
| `ChemicalFilterSupport` | 化学过滤（Tag 模式按 `getRegisteredName()` 或 tag 全匹配，OR 语义） |
| `AggregatedItemHandler`（在 `api/`） | 聚合型物品 handler **标记接口**：实现者的 `insertItem/extractItem` 的 slot 参数无实际意义，调用方只应调用一次（推荐 slot=0）。背景：`RouterItemHandler` 的 `getSlots()` 返回下游机器数但 `insertItem` 每次探测全部下游，遍历 slot 会重复执行 N 次（SIMULATE 不改状态→探测失真，81% 白搬，CPU 打满根因） |
| `CapabilityCache`（见 §4.2） | 能力三级缓存 + 失效监听 + 分级日志 |
| `WirelessLedger`（见 §4.3） | 无线挂账台账 |
| `WirelessGasSupport`（见 §4.7） | 无线频道化学通道 |
| `WirelessManagerTransferHandler`（见 §4.7） | 无线频道传输引擎 |
| `PipeTransferHandler`（见 §4.1） | 管道传输引擎 |

### 4.9 网络包（`network`）

统一通道：`ResourceLocation.fromNamespaceAndPath("starplan", "main")`（`network/ModNetwork.java:11-12`），
`ModNetwork` 通过 `@EventBusSubscriber(modid = StarPlan.MODID)` 自动订阅 mod 总线，
在 `RegisterPayloadHandlersEvent` 中 `event.registrar(CHANNEL_ID.toString())` 后逐个
`playToServer` / `playToClient`（**无需在 `GLModule` 手工挂**）。

**注册清单（源码 `ModNetwork.java`）**：

| # | 包类型 | 方向 | payload id | handler 行为 |
| --- | --- | --- | --- | --- |
| 1 | `SyncFilterPacket(pos, config)` | C→S | `starplan:sync_filter` | 四重守卫（schema 可写内容 / 距离 ≤8 格 / GUI 归属 `PipeMenu`\|`UniversalPipeMenu` / 目标 `PipeTileEntity`）→ `pipe.applyConfig(cfg)` |
| 2 | `SyncRouterPacket(pos, config)` | C→S | `starplan:sync_router` | 双分支：`WirelessChannelMenu` 归属且位置匹配 → `manager.applyChannelConfig(channel, cfg)`；否则 `RouterMenu` 匹配 → `router.applyConfig(cfg)` |
| 3 | `SyncUniversalPipePacket(pos, Map<Direction,Integer>)` | C→S | `starplan:sync_universal_pipe` | 三重校验后**恒拒收**并 debug 日志（旧方向散键 schema 已弃用） |
| 4 | `SyncWrenchChannelPacket(pos, channel)` | C→S | `starplan:sync_wrench_channel` | 主手是工厂扳手**且已绑定**（遗留项 A9 补守卫）则 `setChannel`（钳位 1..64）；发送方为 `WrenchClientEvents` 滚轮换频道 |
| 5 | `SyncWrenchFacePacket(pos, face, blocked)` | C→S | `starplan:sync_wrench_face` | **恒拒收** + warn（H1 收口：死注册包，防远程改写面） |
| 6 | `SyncManagerChannelPacket(pos, channel, config)` | C→S | `starplan:sync_manager_channel` | **恒拒收** + warn（H2 收口：死注册包） |
| 7 | `SyncWrenchBatchFacePacket(List<BlockPos>, face, blocked)` | C→S | `starplan:sync_wrench_batch_face` | **已实装**（遗留项 A7）：绑定管理器 `interactFace` 批量绑面（≤64 面），ADDED 播粒子，actionbar `batch_done` 汇总 |
| 8 | `SyncConnectorChannelPacket(pos, channel)` | C→S | `starplan:sync_connector_channel` | 连接器频道关窗回传；空串=断开（防空键条目登记）；`te.syncData()` 推 BE 数据 + `broadcastWireless` |
| 9 | `SwitchManagerChannelPacket(pos, channel)` | C→S | `starplan:switch_manager_channel` | 无线频道 GUI prev/next 切换；五道守卫 + 钳位 1..64 → `WirelessManagerBlock.openChannelGui` 重开目标频道 |
| 10 | `SyncGhostPacket(CompoundTag)` | S→C | `starplan:sync_ghost` | `RouterGhostStorage.clientApply(msg.data())` |
| 11 | `SyncWirelessPacket(CompoundTag)` | S→C | `starplan:sync_wireless` | `ClientWirelessRegistry.clientApply(msg.data())`（此前空 TODO = 呈现层数据源断供） |

> 旧版 `SyncWirelessChannelPacket`（空 TODO、零发送方）已在 P3 清理中**删除封印**
> （`ModNetwork.java:36` 注释）；滚轮换频道改走 `SyncWrenchChannelPacket`。

**发送点核对**：`SyncFilterPacket` ← `PipeScreen`/`UniversalPipeScreen` 关窗；
`SyncRouterPacket` ← `RouterScreen`/`WirelessChannelScreen` 关窗；
`SyncConnectorChannelPacket` ← `WirelessConnectorScreen.connectTo`（点击列表/创建即时发）；
`SwitchManagerChannelPacket` ← `WirelessChannelScreen` prev/next 按钮；
`SyncWrenchChannelPacket` ← `WrenchClientEvents` Shift+滚轮；
`SyncWrenchBatchFacePacket` ← `ClientBlockEvents` Ctrl+工厂扳手右键；
`SyncGhostPacket`/`SyncWirelessPacket` ← `BlockEvents.broadcastGhosts/broadcastWireless/sendGhostsTo/sendWirelessTo`。

### 4.10 GUI：组件库 + 五屏（`client.gui.components` + `client.gui` + `menu`）

> 2026-11 提交 1.9~1.19 对 GUI 做了 AE2 风格大重构：新增独立的 `client/gui/components/` 组件库（11 类），
> 五个 Screen 由「堆裸 widget + 半透明盖板」重构为「组件库拼装 + 手绘 PNG 背景」，过滤槽由普通 `Slot`
> 改为 AE2 RepoSlot 模式（`GLGhostSlot`），过滤/标记体系随之重构（`TagHost`/`TagList`、toggle 交互、
> 128 格滚动过滤槽、介质门禁）。
>
> **2026-12 四屏统一贴图（`491aab6` / `6585567` / `dbd701c`）**：`router.png`、`universal_pipe.png`、
> `wireless_channel.png` **三张底图已删除**，四屏（`PipeScreen`/`UniversalPipeScreen`/`RouterScreen`/
> `WirelessChannelScreen`）改为共用 `textures/gui/gl_general_gui.png`（480×272，`TEX_W=480`/`TEX_H=272`）。
> 该图结构：左上 176 宽为面板本体；右侧 x=180 起是「素材物料区」——过滤槽整块（`180,83`，163×54）、
> 标签/概览框（`180,141`，163×54）、单行横条（`180,41` 常态 / `180,62` 选中，152×17）、
> 滚动条小滑块（`180,22` 常态 / `189,23` 选中，7×15）、大滑块（`224,22` 常态 / `238,23` 选中，12×15）、
> 页签格（y=0 起）、状态带（y=94..104）。四屏都用 `blit(TEX, x, y, 0, srcY, GUI_WIDTH, GUI_HEIGHT, TEX_W, TEX_H)`
> 从同一张图的不同 `srcY` 取面板（`PipeScreen` 取 `srcY=19`，其余取 `0`）。
> `wireless.png`（176×231）仍为 `WirelessConnectorScreen` 独立使用。

#### 4.10.1 组件库职责（`client/gui/components/`，11 类）

| 组件 | 职责（一句话） |
| --- | --- |
| `GLGuiColors` | AE2 风格色板常量（`PANEL=#ADB0C4`、`CONTENT=#CBCCD4`、`TOOL_BG=#9A9FB4`、`BUTTON_BG=#413F54`、5 个 accent 界面识别色、状态点色）；`mix(c1,c2,t)` 24 位 RGB 插值 |
| `GLSettingButton` | AE2 `SettingToggleButton` 蓝本的循环设置按钮：icon 即状态、hover 显当前值、左键正向/右键反向循环；每「按钮」一张 `btn/<name>.png` 贴图（值×2 格常态/hover，图宽由 `BTN_TEX_WIDTHS` 决定）。常量 `SIZE=18`/`ICON_SIZE=16`/`BTN_W=16`/`BTN_H=17`/`BTN_STATES=4`；`register(String setting, int value, int spriteIndex, Component... tooltipLines)` 建 (模式,值)→(图标,tooltip) 注册表；`buttonTextureByName`/`buttonTextureWidth`/`buttonTexturePresent` 供宿主自绘 |
| `GLFlatButton` | 宽形平面按钮（`#413F54` 暗底浅字，hover 提亮）；用于「断开连接 / 创建新频率」等通栏动作，贴图同样走 `btn/<name>.png` |
| `GLIconStrip` | 背包正上方横排图标条容器（`Renderable`，非控件）：`addButton` 按 18×18/步进 20 自动排位；默认不画深带底（贴图已手绘），可 `setBackground(true)` 恢复；`setButtonOffsetY(int)` 微调 |
| `GLIconTabs` | 页签（`Renderable`）：`TAB_W=16`/`TAB_H=17`/`STEP=20`；`record Tab(String id, int spriteIndex, Component tooltip)`；`record Style(Supplier<ResourceLocation> tex, texW, texH, ...)` 支持从大图取子格（四屏统一用 `gl_general_gui.png` 的 y=0 格）；`tabAt` 命中、`setSelected` 切换、`renderTooltip` 独立绘制 |
| `GLTabBar` | 顶部浅灰 tab 条（选中项 accent 下划线）；组件库随一期交付，`tabAt` 命中，供多页屏复用（**当前 GL 五屏均未使用**，四屏统一走 `GLIconTabs`） |
| `GLInfoRows` | 概览页式「左标签 \| 右值」信息行列表：每行独立浅灰底 + 细描边，右值支持 Component 自带色，带 5×5 状态点；`setRowTexture(tex,texW,texH,srcX,srcYNorm,w,h)` 支持从大图取行底、`setBgOffsetX`/`setRowHeight`/`setVisibleRows`/`setScroll`/`maxScroll` 由宿主驱动 |
| `GLScrollbar` | 垂直滚动条（对齐 AE2 `Scrollbar`）：只持滚动状态不持列表数据；`setRange/getCurrentScroll` 由宿主驱动，支持拖拽/点轨道翻页（长按 250ms 首延迟 + 150ms 重复）/滚轮；滑块尺寸与贴图**按实例参数化**（见 4.10.2） |
| `GLStatusLine` | 底部状态行（`#9A9FB4` 深带 + 白字）：显示"介质 · 已连接 · 传输模式"；默认不画底色（贴图已手绘），`setBackground(true)` 恢复；`setTextOffsetY`/`setIconIndex` 微调 |
| `GLGhostRenderer` | 过滤 ghost 自绘层：物品 ghost 交 vanilla 槽位渲染，流体/化学 ghost 必须自绘（`ItemStack` 装不下）——流体走 AE2 `FluidBlitter` 同款（still texture + tint），化学委派 `GLChemicalIconRenderer`；含 `drawGridScrolled`（带滚动偏移）与 `drawTooltip` |
| `GLChemicalIconRenderer` | **Mekanism 软依赖隔离类**：`MekanismRenderer.getChemicalTexture` + `getTint()` 绘化学 ghost 图标；仅在 `isMekanismInstalled()` 守卫后加载 |

GUI 组件库与五屏/工具的依赖关系：

```mermaid
flowchart LR
    subgraph COMP["client.gui.components（组件库）"]
        C1["GLSettingButton"]
        C2["GLFlatButton"]
        C3["GLIconStrip"]
        C4["GLIconTabs"]
        C5["GLTabBar"]
        C6["GLInfoRows"]
        C7["GLScrollbar"]
        C8["GLStatusLine"]
        C9["GLGhostRenderer"]
        C10["GLChemicalIconRenderer"]
        C11["GLGuiColors"]
    end
    subgraph SCREENS["client.gui（五屏 + 工具）"]
        S1["PipeScreen"]
        S2["UniversalPipeScreen"]
        S3["RouterScreen"]
        S4["WirelessConnectorScreen"]
        S5["WirelessChannelScreen"]
        T1["GLTagEditor"]
        T2["GhostContainerResolver"]
        T3["FitContainerScreen"]
    end
    subgraph MENU["menu（数据层）"]
        M1["PipeMenu / UniversalPipeMenu / RouterMenu / WirelessChannelMenu"]
    end
    S1 --> C1 & C3 & C6 & C7 & C8 & C9
    S2 --> C4 & C1 & C3 & C6 & C7 & C8 & C9
    S3 --> C4 & C1 & C3 & C6 & C7 & C9
    S4 --> C2 & C7 & C1
    S5 --> C4 & C1 & C3 & C6 & C7 & C8 & C9
    C1 & C2 & C3 & C4 & C5 & C6 & C7 & C8 & C9 --> C11
    C9 --> C10
    S1 & S2 & S3 & S4 & S5 --> T1 & T2
    S1 & S2 & S3 & S4 & S5 --> T3
    S1 & S2 & S3 & S5 --> M1
```

> **色值双源一致约束**：手绘 PNG 与 `GLGuiColors` 色板是同一套色值的两处来源，改色需同时调整两处（源码注释明确约定）。

#### 4.10.2 滚动条：实例化尺寸 + 子贴图 sprite（`491aab6` / `dbd701c`）

`GLScrollbar` 在 2026-12 做过一次「类常量 → 实例字段」的重构，原因是四屏统一贴图后
滑块外观分成了两种：**概览/标签页用贴图内置的 7×15 小滑块**、**过滤列表用 12×15 大滑块**，
同一屏需要**同时持有两个滚动条实例**。

| 能力 | 签名 | 说明 |
| --- | --- | --- |
| 实例宽高 | （`handleW`/`handleH` 实例字段） | 默认取 `HANDLE_W=12`/`HANDLE_H=15`（vanilla `container/creative_inventory/scroller` sprite 原始尺寸）；`setHandleSprite*` 会同时覆盖 |
| 整图滑块 | `setHandleTexture(ResourceLocation normal, ResourceLocation drag)` | 两态整图 blit（如 `btn/big_scroller.png` / `btn/big_scroller_disabled.png`） |
| **子贴图滑块** | `setHandleSprite(ResourceLocation tex, int texW, int texH, int srcX, int srcYNorm, int srcYSel, int w, int h)` | 从大图取 `w×h` 子矩形；常态用 `srcYNorm`、拖动态用 `srcYSel`（-1 = 同图）。**同时覆盖实例宽高** |
| **双态左右排列** | `setHandleSpriteDual(ResourceLocation tex, int texW, int texH, int srcXNorm, int srcYNorm, int w, int hNorm, int srcXSel, int srcYSel, int hSel)` | 常态与选中态靠 **X 区分**（且高度可不同）——四屏实际用这个版本 |
| 轨道自绘开关 | `setDrawTrack(boolean draw)` | 默认 `true`（色板自绘凹槽）；宿主 PNG 已烘焙轨道时传 `false`（四屏过滤列表/概览均 `false`） |

四屏实际配置（源码一致）：

| 用途 | 落点 | sprite 源矩形 | 尺寸 | 说明 |
| --- | --- | --- | --- | --- |
| 过滤列表（128 格滚动） | `leftPos+156` | `gl_general_gui.png` `(224,22)`→`(238,23)` | 12×15 / 12×14 | 轨道烘焙在过滤槽整块素材内（源 `180,83` 的 163×54 块，含槽位格 + 轨道）；滑块 12px 居中盖在 4px 轨道上 → `x = 160 - (12-4)/2 = 156` |
| 概览/标签页 | `leftPos+164` | `gl_general_gui.png` `(180,22)`→`(189,23)` | 7×15 / 7×14 | 小滑块；概览/标签 3 行不滚动 → `setRange(0,0,1)` 恒禁用态置顶 |

> **轨道来源的注释陷阱**：`PipeScreen:470` 与 `GLScrollbar:83` 的注释写「轨道已在 **pipe.png** 里预烘焙」，
> 但实际 `PipeScreen.renderBg` blit 的是 `gl_general_gui.png`（`TEX`），`pipe.png` 已无任何代码引用——
> 注释是 2026-12-04 统一贴图时未同步的残留（见 §9.2 N10）。以代码里的 `TEX` 常量为准。

> **坐标系踩坑（源码注释记录）**：`GLScrollbar` 全部使用 **GUI 绝对坐标**（构造时传 `leftPos + 偏移`），
> 调用方从 `onGuiClick`/`mouseDragged` 拿到坐标后必须先经 `toGuiX/toGuiY` 换算，**不要再减 `leftPos/topPos`**
> ——否则「组件存绝对坐标、命中判定收相对坐标」错配，表现为滑块完全点不中。
>
> **贴图拆分铁律（踩坑总结）**：`gl_general_gui.png` 把「8 列×3 行槽位格」与「滚动条轨道」画在同一块
> 163×54 素材里，导致「列表模式整块 blit 有轨道、概览/标签模式只要文字行条就丢轨道」。任何「装饰/轨道/边框」
> 类小元素都应独立成图，与内容块解耦。

#### 4.10.3 过滤槽 / 标记体系重构

**`menu/GLGhostSlot`（AE2 RepoSlot 模式，提交 1.13）**：过滤槽是「标记」不是真实存储，真相源是
`PipeMenu.ghosts[]`，`GLGhostSlot` 只负责显示。
- 用空容器占位（`EMPTY_INVENTORY = new SimpleContainer(0)`），原版写路径全封死（`mayPlace=false`、
  `mayPickup=false`、`set/remove/getMaxStackSize` 空实现）；
- `getItem()` 直接从真相源按 `realIndex() = scrollSupplier.getAsInt() * cols + offset` 取——
  **滚动只改偏移，槽位对象与坐标永远不动**（对比普通 `Slot` 换映射会导致「拖了滑块但槽里物品不变」）；
- **必须两端都建（不能 `@OnlyIn(CLIENT)`）**：只在客户端建会让两端 `slots` 数量不一致，导致
  `ServerboundContainerClickPacket` 的 slotId 指向不同槽位（物品误入背包 / 背包错位断连）。故 `GLGhostSlot`
  在 `PipeMenu` 构造器里创建（提交 1.14）。

**`menu/TagHost` / `menu/TagList`（标签体系共享化，P-10）**：
- `TagHost`（接口）：`boolean addTag(String raw)` / `boolean editTag(int index, String raw)`——四个过滤菜单
  （`PipeMenu`/`UniversalPipeMenu`/`RouterMenu`/`WirelessChannelMenu`）零新增方法即实现，供 `GLTagEditor.handleTagEnter` 回调；
- `TagList`（final 类）：原三份逐行等价的 tag add/remove/edit/load/save 逻辑 + RouterMenu 的 per-view 变体收拢到一处。
  校验规则：去首尾空白、拒绝空串与含空格、大小写不敏感去重、上限 `PipeFilter.MAX_TAGS`（=5）；
  `loadFrom/saveTo` 读写 filter 子表 `"Tags"` 字符串列表（键完备性契约：空也写空列表）。

**128 格过滤槽布局（提交 1.12 + 1.15 + 1.19）**：
- **四个过滤 Menu 现已全部 128 格**：`PipeMenu.SLOT_COUNT = 128`、`UniversalPipeMenu`、`RouterMenu`、
  `WirelessChannelMenu` 均为 `SLOT_COUNT=128` / `COLS=8` / `ROWS=16` / `VISIBLE_ROWS=3`；
  **全部固定挂载、靠滚动查看**（不做「填满自动加行」，动态改 `slots` 长度会让两端索引不一致）；旧档只有 16 条目，后 112 个读为空；
- `PipeFilter.MAX_SLOTS = 128` 同步扩至 128（旧且仅 27）；读取侧一律 `i < size && i < MAX_SLOTS` 兼容旧档；
- 各 Menu 提供 `public static int maxFilterScroll()`（`PipeMenu`/`UniversalPipeMenu`/`WirelessChannelMenu` 各一份），
  `setFilterScroll(int)` 内部 clamp 到 `[0, maxFilterScroll()]`；
- 第 3 排可录入标记：`PipeScreen` 单独传 `GHOST_ROWS=3`（另三屏共用 `GLTagEditor.GHOST_ROWS=2` 的 8×2）；
- 滚动：`PipeMenu.filterScroll`（首行索引）+ `GLScrollbar`；`GLTagEditor.handleGhostSlotClickScrolled` /
  `GLGhostRenderer.drawGridScrolled` / `GhostContainerResolver.handleGhostSlotClickScrolled` 都把「可视局部索引」
  + `scrollOffset * cols` 换算成真实数据索引（提交 1.15 修复「除前 24 格外其余标记不显示在对应格子」）。
- 概览页：`UniversalPipeMenu`/`WirelessChannelMenu` 各有 `isOverviewPage()`/`setOverviewPage(boolean)`，
  概览页时过滤槽失活（`RouterScreen` 走 `PAGE_OVERVIEW` 页签 + `GLInfoRows`）。

**toggle 标记交互（提交 1.17）**：`GLTagEditor.handleGhostSlotClickScrolled` 不分左右键——格子**已有**标记→清除、
**无**标记→写入手持物（原为左键写/右键清，操作繁琐）。流体/化学侧由 `GhostContainerResolver.ToggleSink`
（`hasGhost`/`clearGhost`）提供同样的 toggle 语义。

**`client/gui/GhostContainerResolver`（介质解析 + 分流）**：玩家手持装流体/气体的容器点 ghost 槽时，把容器
`ItemStack` 解析成其承载介质（`resolve`：先 `IFluidHandlerItem` 取 FluidStack、再 Mek `CHEMICAL.item()` 取
ChemicalStack，化学统一 `copyWithAmount(1000L)`），分发到 `setGhostFluid/setGhostChem`。化学读取收在包私有
`GhostChemResolver`（方法体才 import mekanism），仅在 `isMekanismInstalled()` 守卫后调用，本类与两管道屏均不 import mekanism 类型。

**介质页分流与介质门禁（提交 1.16 / 1.18 / 1.19）**：
- **按介质加过滤标记门禁**（1.16）：`PipeMenu` 从 `PipeTileEntity.mediaMask()` 解析本管道支持的介质位掩码
  （`getMediaMask`/`supportsMedia`），`setGhostItem/setGhostFluid/setGhostChem` 对**不支持该介质**的写入直接拒收
  （空栈/清除恒允许）——修复「物品管道能标流体」这类跨介质死数据（写进 `ghosts[]` 但服务端匹配用不上）。
  这是最后一道防线，GUI 点击、JEI/EMI 拖放都经此；
- **屏侧路径分流**（1.19）：`PipeScreen`/`UniversalPipeScreen`/`RouterScreen`/`WirelessChannelScreen` 按当前页判定——
  只有流体/气体页才走 `GhostContainerResolver` 介质路径，物品页只走物品路径；否则物品管道手持「装流体的桶」会被
  `resolve` 成 FluidStack 并吞掉事件（`setGhostFluid` 被门禁拒），导致桶标不进去（用户实测「物品页标不了桶」）；
- **路由器/无线频道补介质页 + ghost 自绘层**（1.18/1.19）：`RouterScreen` 四页签（概览/物品/流体/气体）、
  `WirelessChannelScreen` 介质 0..2 页，均补「介质页门禁」+ `GLGhostRenderer` 自绘层。

**标签过滤模式的 debug 门禁（四屏已同步）**：`SETTING_FILTER_MODE` 的点击回调在**四个屏**
（`PipeScreen:159`、`UniversalPipeScreen:165`、`RouterScreen:214`、`WirelessChannelScreen:195`）都有同一道判断——
`if (!StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()) { b.setCurrentValue(<原值>); return; }`，
即 `debug=false` 时按钮照常显示但点击无效并回滚显示值（防「切了但没生效」的视觉错位）。

#### 4.10.4 Menu 侧（双端构造 + 服务端消费）

| Menu | 注册名 | 打开入口 | 回传包 | 服务端消费 |
| --- | --- | --- | --- | --- |
| `PipeMenu` | `starplan:pipe` | `BlockEvents.openFilterGui`（管道抽取面右键） | `SyncFilterPacket` | `PipeTileEntity.applyConfig`（`Filters.0`） |
| `UniversalPipeMenu` | `starplan:universal_pipe` | 同上（方块是 `UniversalPipeBlock` 时） | `SyncFilterPacket` | `UniversalPipeTileEntity.applyConfig`（`Filters.0/1/2`） |
| `RouterMenu` | `starplan:router` | `RouterBlock.useWithoutItem`（空手右键） | `SyncRouterPacket` | `RouterTileEntity.applyConfig` |
| `WirelessConnectorMenu` | `starplan:wireless_connector` | `WirelessConnectorBlock.useWithoutItem` | `SyncConnectorChannelPacket` | `WirelessConnectorTileEntity.setChannel` + `RouterWirelessStorage.setChannel/remove` |
| `WirelessChannelMenu` | `starplan:wireless_channel` | `WirelessManagerBlock.openChannelGui` / 工厂扳手 | `SyncRouterPacket` | `WirelessManagerTileEntity.applyChannelConfig` |

五个 Menu 全部以 `IMenuTypeExtension.create(XxxMenu::new)` 构造 `MenuType`，并在
`registry/ModMenuTypes` 中注册；`menu/MenuTypeBuilder.java` 的
`public static <M extends AbstractContainerMenu> MenuType<M> create(MenuSupplier<M> factory)`
是包内通用包装（无 GL 调用点，供未来复用）。四个过滤 Menu（除 `WirelessConnectorMenu`）均 `implements TagHost` 并各持一个 `TagList`。

共同特征：
- 过滤槽为 `GLGhostSlot`：四个过滤 Menu **均 128 格**（8×16、可视 3 行、滚动）；
- 玩家背包/快捷栏 y 与各屏贴图槽位严格对齐（`PipeMenu` `PLAYER_INV_Y=123`/`HOTBAR_Y=181`；
  `UniversalPipeMenu`/`RouterMenu`/`WirelessChannelMenu` 均 `PLAYER_INV_Y=142`/`HOTBAR_Y=200`）；
- `stillValid` 统一"区块已加载 + 距离 ≤8 格（`distanceToSqr > 64` 拒绝）+ 目标 BE 类型正确"；
- Menu 持有 ghost **真相源** `Object[] ghosts`（流体/化学 ghost 无法放进物品槽），`hasGhost` 统一判三种介质。

`RouterMenu` 特有（P-7b/RC-10 重写）：六视图编辑模型 `{输入|输出}×{物品|流体|气体}`，`TagList` per-view 变体；
`buildConfig()` 键完备性契约 `{Dir, Type, InputMode, OutputMode, Filters.{0/1/2}, Config.Input/.Output.<type>}`。

#### 4.10.5 Screen 侧（五屏）

| Screen | 贴图 / 面板尺寸 | 特有控件 | 关闭时回传 |
| --- | --- | --- | --- |
| `PipeScreen` | `gl_general_gui.png`（取 `srcY=19`）/ **176×216** | `GLIconStrip` 5 枚 `GLSettingButton`（过滤模式/黑白名单/忽略 NBT/忽略耐久/传输模式）、`GLStatusLine`(162×11)、双 `GLScrollbar`（过滤槽 12×15 + 标签页 7×15）、tag 列表（`GLTagEditor.RowSkin` 行底贴图）、透明 tag 输入框；传输模式 validValues `{0,1,2}` | `SyncFilterPacket` |
| `UniversalPipeScreen` | `gl_general_gui.png` / **176×235** | `GLIconTabs` 四页签（概览/物品/流体/气体，`TABS_Y=0` 面板内顶部）+ `GLIconStrip` 5 枚设置按钮 + `GLInfoRows` 概览行 + 双 `GLScrollbar`；三介质页共享过滤槽，按手持物自动分流 | `SyncFilterPacket` |
| `RouterScreen` | `gl_general_gui.png` / **176×235** | `GLIconTabs` 四页签（概览/物品/流体/气体）+ `GLIconStrip` 6 枚（方向/传输模式/过滤模式/黑白名单/忽略 NBT/忽略耐久）+ `GLInfoRows` 概览 + 双 `GLScrollbar`；传输模式默认 `{0,1,2}`，debug 时 `{0,1,2,3,4}` | `SyncRouterPacket` |
| `WirelessConnectorScreen` | `wireless.png` / **176×231** | 搜索框实时过滤（`EditBox` + `setBordered(false)` 透明版）+ `GLScrollbar` 频道列表滚动（点击即连接）+ `GLFlatButton` 断开/创建按钮（创建按钮走 `GLSettingButton.buttonTextureByName("channel_create")` 自绘） | 点击时即发 `SyncConnectorChannelPacket`（关窗不再回传） |
| `WirelessChannelScreen` | `gl_general_gui.png` / **176×235** | `GLIconTabs` 四页签 + `GLIconStrip` 7 枚设置按钮（介质 0..2/传输模式/过滤模式/黑白名单/Faces）+ prev/next 频道切换 + Faces 只读清单（第三个 `GLScrollbar`）+ 三档滚动条 + ghost 自绘层 | `SyncRouterPacket` |

> **回传时机**：配置类回传都在 `onClose()` 中、**于 `super.onClose()` 之前**发送——因为
> `super.onClose()` 会先发 `ServerboundContainerClosePacket`，服务端 GUI 归属校验要求
> `player.containerMenu` 仍是本菜单。`removed()` 一律不回传（旁路关闭场景会被拒收）。

> **透明输入框（`6585567` / `dbd701c`）**：标签输入框从「独立 widget + 黑底九宫格」改为**塞进贴图自绘凹槽**并用
> vanilla `EditBox.setBordered(false)` 去背景去边框，只留文字与光标。两个连带副作用已在源码注释记录：
> ① `bordered=false` 时文字从 `box.x` 起画（不再 `+4`），左内缩要靠落点 x 自己留（`GLTagEditor.createTransparent` 的 `relX`）；
> ② 高度不变（建时 16），垂直位置只能调 `box.y`——`RouterScreen` 取 `TAG_INPUT_Y=95` 让文字压在贴图深带 94..104 的下半部。

#### 4.10.6 编辑/坐标工具类

| 类 | 说明 |
| --- | --- |
| `client/gui/GLTagEditor` | tag 编辑共用基建（P-10/RC-13）：`create(...)`（带边框 tag 输入框）、**`createTransparent(...)`（无边框透明版，`setBordered(false)`）**、`handleTagEnter(boolean tagMode, @Nullable EditBox box, int keyCode, int editingIndex, TagHost menu)`、`renderList(...)`、`renderList(..., RowSkin)`（行底贴图版，源矩形由 `RowSkin` 指定）、`ghostSlotAt(...)`、`handleGhostSlotClick(...)`/`handleGhostSlotClickScrolled(...)`（toggle，局部索引加滚动偏移）；常量 `LIST_X=7`/`LIST_Y=18`/`LIST_W=152`/`ROW_H=17`/`VISIBLE_ROWS=3`/`GHOST_COLS=8`/`GHOST_ROWS=2`/`INPUT_Y=57` 等 |
| `client/gui/GhostContainerResolver` | 手持容器 → ghost 介质解析 + 分流（见 4.10.3）；`resolve`/`handleGhostSlotClickScrolled(..., ToggleSink, ...)` |
| `client/gui/FitContainerScreen` | 缩放外壳（`fitScale` 恒 1=恒等变换，缩放交给 MC 界面尺寸）；`toGuiX/toGuiY/toScreenX/toScreenY` 坐标换算。五屏均 `extends FitContainerScreen<...>` |

> **`GLTagEditor.TEX_TAG` 现为未使用常量**：`TEX_TAG` 指向 `textures/gui/pipe_tag.png`（480×208），
> 但四屏统一贴图后行底改从 `gl_general_gui.png` 取（`RowSkin(TEX, 480, 272, 180, 41/62, 152, 17)`），
> 全仓库已无 `TEX_TAG` 的读取点——`pipe_tag.png` 成为孤儿资源（见 §9.2 N10）。

> 旧版未被使用的 `GLButton` / `GuiAnim` 已删除（组件库由 AE2 蓝本重建）；旧 `icons.png` 合图体系已废弃
> （图标改由 `btn/<name>.png` 每按钮一图，`GLSettingButton.ICONS` 引用已移除）。

### 4.11 客户端模型渲染与交互

| 类 | 作用 |
| --- | --- |
| `PipeRenderer`（抽象） | 4 个管道渲染器的共同基类：把 `extractingSides()` 为真的面画成"抽取面 overlay"面片（几何对齐 `pipe_extract.json` 的 `from[4,4,0] to[12,12,2]`；z-fighting 外推 `Z_FIGHT_EPS=0.004`） |
| `ItemPipeRenderer` / `FluidPipeRenderer` / `GasPipeRenderer` / `UniversalPipeRenderer` | 各只覆写 `modelPath()` 返回 `item_pipe` / `fluid_pipe` / `gas_pipe` / `universal_pipe` |
| `WirelessConnectorRenderer` | **新增**（P-11b）：无线连接器频道连线 BER——同频道连接器间画频道色连线（`RenderType.debugLineStrip`，颜色=频道名 hashCode 色相）；频道来源双保险（`ClientWirelessRegistry` 快照优先、BE 字段兜底） |
| `RouterGroupOutlineRenderer` | **已实装**（P-11c②，旧版空桩）：视线命中 `RouterBaseBlock` 画全组轮廓——每方块 12 条棱各画成"十字细管"quad（几何粗线，规避 `glLineWidth` 1px 限制），孤立成员加粗保证可见 |
| `WrenchHighlightRenderer` | **已实装**（旧版空桩）：工厂扳手绑定面高亮——管理器橙色呼吸边框、抽出面橙色/输出面青色半透明填充+线框、注视面白色预览、Ctrl 整组预览；渲染阶段 `AFTER_TRANSLUCENT_BLOCKS`，每次绘制独立 `getBuffer→draw→endBatch`（防 `Not building!` 崩溃） |
| `ClientRouterGroupCache` | **新增**（P-11c）：纯客户端组缓存（TTL 20t + 起点变化重算）——**禁用 `RouterNetwork.cachedGroup`**（单机集成服共享 JVM 会污染服务端传输缓存）；BFS 含无线桥接（`ClientWirelessRegistry` 快照） |
| `ClientWirelessRegistry` | **新增**（P-11a）：无线频道客户端快照（volatile `Snapshot` 整体替换），`SyncWirelessPacket.handle → clientApply` 全量替换；`channelAt/connectorsOn/allChannels` |
| `ClientBlockEvents` | 客户端：工厂扳手右键音效；Ctrl+右键发 `SyncWrenchBatchFacePacket` |
| `WrenchClientEvents` | Shift+滚轮换频道（**已实装**，发 `SyncWrenchChannelPacket`）+ 工厂扳手 HUD 提示（绑定状态/频道号） |
| `ModModelRegistry` / `client/model/RouterCoreLoader` / `client/model/RouterCoreGeometry` | 已废弃空壳（X22 递归修复残留，仅保留根因 javadoc） |

`ClientSetup.init(IEventBus)`（`client/ClientSetup.java:13-25`）的客户端挂点：

| 事件 | 目标 | 总线 |
| --- | --- | --- |
| `EntityRenderersEvent.RegisterRenderers` | 5 个 BER（4 管道 + `WirelessConnectorRenderer`，`isBound()` 守卫） | **mod bus** |
| `RegisterMenuScreensEvent` | 5 个 Screen | **mod bus** |
| `RouterGroupOutlineRenderer` / `ClientBlockEvents` / `WrenchClientEvents` / `WrenchHighlightRenderer` | 高亮 / 音效 / 滚轮 / HUD（静态 `@SubscribeEvent`） | **game bus** |

> **1.21.1 渲染硬约束（源码注释与 crash 记录一致）**：`PipeRenderer`/`WirelessConnectorRenderer`/
> `RouterGroupOutlineRenderer` 中所有顶点 setters（`setColor`/`setUv`/`setNormal`…）必须紧跟本顶点的
> `addVertex` 链式调用，否则 `BufferBuilder` 在下一次 `addVertex` 校验时抛
> `Missing elements in vertex: Color`（crash-2026-10-24 同源）。

### 4.12 Jade 集成（`compat/jade/`，全新）

| 类 | 类型 | 说明 |
| --- | --- | --- |
| `GLWailaPlugin` | `@WailaPlugin(StarPlan.MODID)` 入口 | 服务端注册 3 个 `IServerDataProvider`（`WirelessConnectorServerData`→连接器 BE、`RouterNetworkServerData`→路由器 BE、`EnergyRouterServerData`→能量路由器 BE）；客户端注册 2 个 `IBlockComponentProvider` |
| `WirelessConnectorServerData` | 服务端数据 | 仅写 `Channel` 字段（2026-11-05 起不再展示网络资源，避免无谓服务端开销） |
| `WirelessConnectorTooltip` | 客户端渲染 | 仅显示频道；未设置时红色警示（`jade.starplan.no_channel`） |
| `RouterNetworkServerData` | 服务端数据 | 聚合网络流体前 2 种（`MAX_EACH=2`，数据源 `RouterTileEntity.snapshotNetworkFluids`）；气体不再写 Gases（统一交给 Mekanism 自带 Jade 读 `RouterChemicalHandler` 聚合视图，避免双份） |
| `RouterNetworkTooltip` | 客户端渲染 | 流体条目按 id 去重（T-R5，保留数量最大）；自研能量条 + `[GL诊断]` 行均由 `StarPlanConfig.DEBUG_FORCE_SELF_BAR` 开关控制；流体经 `GLMekElement` 包装 Mekanism `FluidElement` 渲染 |
| `EnergyRouterServerData` | 服务端数据 | T-D1b：转发 `diagHandlers/Alive/Budget/Inserted/Share/Sinks/Sources/Bidir` + `longEnergyStorage` 的 stored/capacity |
| `EnergyBarElement` | 客户端自绘元素 | 自研能量条（仿 Mek 观感但**不依赖任何 Mekanism 类**）：矩形边框 + 比例填充 + 1.0 标准字号文字居中叠加 |
| `GLMekElement` | 客户端包装元素 | 复刻 Mekanism 包私有 `MekElement`：把 `LookingAtElement`（FluidElement/ChemicalElement）包装成 Jade `Element`，可选标题行 |

> 软依赖说明：`compat/jade` 只在 Jade 在场时由 `@WailaPlugin` 扫描实例化；未装 Jade 的环境
> 不会加载该包（无 Jade 类型引用被解析）。`GLMekElement` 仅在 `isMekanismInstalled()` 守卫内实例化。

### 4.13 事件处理器：`BlockEvents`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.events.BlockEvents` |
| 类型 | 事件处理器（`NeoForge.EVENT_BUS.register(new BlockEvents())`，实例方法带 `@SubscribeEvent`） |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/events/BlockEvents.java` |

**订阅与分派**：

| 事件 | 分派顺序 |
| --- | --- |
| `PlayerInteractEvent.RightClickBlock` | `onFactoryWrenchClick` → `onGhostWrenchClick` → `onPipeClick`（前一个返回 true 即短路） |
| `PlayerInteractEvent.RightClickItem` | `onFactoryWrenchAirClick` → `onGhostWrenchAirClick` |
| `BlockEvent.EntityPlaceEvent` | `onGhostPlacement`（ghost 位上放 starplan 方块则破坏现方块） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static boolean tryBatch(BlockPos facePos, Direction side, boolean extract, long gameTime)` | 10 tick 内的同面批量节流窗口 |
| `private static void setFactoryWrenchFace(ServerPlayer, ItemStack, BlockPos, Direction, boolean)` | 工厂扳手绑面：绑定管理器 `interactFace` + `sendBlockUpdated` 同步客户端 BE（否则 `WrenchHighlightRenderer` 读不到新面） |
| `public static void spawnFaceParticles(ServerLevel, BlockPos, Direction, boolean extract)` | 绑面/扳手粒子反馈（抽取面橙 / 输出面青） |
| `private static void hideRouter(ServerLevel, BlockPos, Player)` | 组内物理路由器 ≤1 时拒绝（`hide_denied`），否则快照 TE → `RouterGhostStorage.put` → 设为空气 → 广播 |
| `private static void revealRouter(ServerLevel, BlockPos, @Nullable Player)` | 清障收紧：仅 starplan 方块或空气可清；按 ghost 的 `blocked` 位重建 + `loadAdditional(ghost.getTeTag(), level.registryAccess())`（X2 防 NPE）+ 刷新 6 邻连接位 |
| `private static BlockPos findGhostOnRay(ServerLevel, Vec3, Vec3, double, double)` | 幽灵扳手视线找回隐藏路由器（空手右键/空中右键均可） |
| `public static void broadcastGhosts/broadcastWireless(ServerLevel)` | 全服玩家广播 `SyncGhostPacket`/`SyncWirelessPacket` |
| `public static void sendGhostsTo/sendWirelessTo(ServerPlayer[, ServerLevel])` | 登录/换维单玩家推送 |
| `private void onPipeClick(...)` | **服务端限定**（X3 双端守卫）；扳手分支整体 try/catch 隔离（异常不外溢污染 tick）；空手点抽取面 → `openFilterGui` |

---

## 5. 注册清单

全部注册名来自 `registry/` 五个类的源码常量，命名空间均为 `starplan`（由共享 `register/` 包的
`DeferredRegister.create*(StarPlan.MODID)` 决定）。**注册条目在此登记，`register(modEventBus)` 由
`StarPlan` 构造器统一执行**（见 §2.1）——`registry/` 类里不再有任何总线绑定调用。

方块 / 物品 / 方块实体三组**同 ns 同 path**（`ModBlocks` 类注释约定），否则 BlockItem 关联与 loot table 会错位。

实测条目数：方块 8 / 方块实体 8 / 物品 12 / Menu 5 / 创造标签页 1（`grep 'XXX.register('` 计数）。

### 5.1 方块（8，`registry/ModBlocks`）

| 注册名 | 类 |
| --- | --- |
| `starplan:item_pipe` | `ItemPipeBlock` |
| `starplan:fluid_pipe` | `FluidPipeBlock` |
| `starplan:gas_pipe` | `GasPipeBlock` |
| `starplan:universal_pipe` | `UniversalPipeBlock` |
| `starplan:router` | `RouterBlock` |
| `starplan:energy_router` | `RouterEnergyBlock` |
| `starplan:wireless_connector` | `WirelessConnectorBlock` |
| `starplan:wireless_manager` | `WirelessManagerBlock` |

### 5.2 方块实体（8，`registry/ModBlockEntities`）

| 注册名 | 类 | 注册工厂 |
| --- | --- | --- |
| `starplan:item_pipe` | `ItemPipeTileEntity` | `ItemPipeTileEntity::new`（三参构造器） |
| `starplan:fluid_pipe` | `FluidPipeTileEntity` | 同上 |
| `starplan:gas_pipe` | `GasPipeTileEntity` | 同上 |
| `starplan:universal_pipe` | `UniversalPipeTileEntity` | 同上 |
| `starplan:router` | `RouterTileEntity` | `(pos, state) -> new RouterTileEntity(ModBlockEntities.ROUTER_BE.get(), pos, state)` |
| `starplan:energy_router` | `RouterEnergyTileEntity` | 同 router 模式 |
| `starplan:wireless_connector` | `WirelessConnectorTileEntity` | 同 router 模式 |
| `starplan:wireless_manager` | `WirelessManagerTileEntity` | 同 router 模式 |

### 5.3 物品（12，`registry/ModItems`）

| 注册名 | 类 | 说明 |
| --- | --- | --- |
| `starplan:item_pipe` 等 8 个 | `BlockItem` | 跟随对应方块 |
| `starplan:wrench` | `WrenchItem` | `stacksTo(1)`；管道扳手（三扳手类互不继承） |
| `starplan:ghost_wrench` | `GhostWrenchItem` | 隐藏/还原路由器（ghost） |
| `starplan:factory_wrench` | `FactoryWrenchItem` | 绑定无线管理器 + 频道号（存 `DataComponents.CUSTOM_DATA` 的 `Bound{XYZ}` / `Channel`） |
| `starplan:logistics_core` | `LogisticsCoreItem` | 合成树根物品 |

### 5.4 Menu（5，`registry/ModMenuTypes`）

| 注册名 | MenuType 常量 |
| --- | --- |
| `starplan:pipe` | `PipeMenu.TYPE` |
| `starplan:router` | `RouterMenu.TYPE` |
| `starplan:universal_pipe` | `UniversalPipeMenu.TYPE` |
| `starplan:wireless_connector` | `WirelessConnectorMenu.TYPE` |
| `starplan:wireless_channel` | `WirelessChannelMenu.TYPE` |

### 5.5 创造模式标签页（1，`registry/ModCreativeTabs`）

| 注册名 | 标题键 | 图标 | 内容 |
| --- | --- | --- | --- |
| `starplan:general_logistics`（`GL_CREATIVE_TAB`） | `itemGroup.starplan.general_logistics` | `starplan:wrench` | 硬编码 12 项：4 管道 + 4 路由/无线方块 + 3 扳手 + `logistics_core` |

### 5.6 自定义能力（2，`api/GLCapabilities`）

| 能力 id | 类型 | 注册目标 | 守卫 |
| --- | --- | --- | --- |
| `starplan:gas_handler` | `BlockCapability<IChemicalHandler, Direction>`（sided，内部转发桥） | `GAS_PIPE_BE`、`ROUTER_BE` | 仅 Mekanism 已安装 |
| `starplan:long_energy` | `BlockCapability<GLLongEnergyHandler, Direction>`（sided） | `ENERGY_ROUTER_BE` | 无条件（无 Mekanism 依赖） |

同时注册到**官方能力**（"被查"侧，审计 P1#4 / 问题1 P-1）：

| 官方能力 | BE | 内容 |
| --- | --- | --- |
| `mekanism.common.capabilities.Capabilities.CHEMICAL.block()` | `GAS_PIPE_BE`、`ROUTER_BE` | `getChemicalHandler()`（仅 Mek 已装） |
| `Capabilities.ItemHandler.BLOCK` / `Capabilities.FluidHandler.BLOCK` | `ROUTER_BE` | `getItemHandler()` / `getFluidHandler()` |
| `Capabilities.EnergyStorage.BLOCK`（Forge int） | — | **有意不注册**（防 Jade int 能量条误导；`RouterEnergyStorage` 类保留仅内部用） |
| `mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block()` | `ENERGY_ROUTER_BE` | `getStrictEnergyHandler()`（仅 Mek 已装；带面封锁检查） |
| `longEnergy()` | `ENERGY_ROUTER_BE` | `getLongEnergyStorage()`（带面封锁检查） |

`WIRELESS_CONNECTOR_BE` / `WIRELESS_MANAGER_BE` **不注册任何物流能力**——频道终端与登记簿语义，
货物不物理经过（`GLCapabilities.java:111-112` 注释）。

> **G5 现状**：四类管道 BE 中只有 `GAS_PIPE_BE` 注册了化学能力（自定义 + 官方各一处）；
> `ITEM_PIPE_BE`/`FLUID_PIPE_BE`/`UNIVERSAL_PIPE_BE` 的 item/fluid handler **仍未注册官方能力**（有意设计，见 §9.1 G5）。
> 上表 8 处 `registerBlockEntity` 的实际分布：`GAS_PIPE_BE`×2、`ROUTER_BE`×3、`ENERGY_ROUTER_BE`×2（另一处为 `longEnergy()`）。

### 5.7 网络包（11）与通道

通道 `starplan:main`；payload id 见 [§4.9](#49-网络包network)。

### 5.8 标签（tag）

| 位置 | tag | 内容 | 来源 |
| --- | --- | --- | --- |
| 方块 | `minecraft:mineable/pickaxe` | 8 个 GL 方块 + 32 个 `ecoextra` 方块（合并写入，防覆盖） | `GLBlockTagsProvider` |
| 物品 | `c:tools/wrench` | `starplan:wrench` | `GLItemTagsProvider` |
| 物品 | `c:wrenches` | `starplan:wrench` | `GLItemTagsProvider` |

`ghost_wrench` / `factory_wrench` **不入**通用 tag（三扳手语义分派）。
`tags/ModItemTags.java` 定义 `WRENCH_TAG`（`c:tools/wrench`）与 `WRENCHES_TAG`（`c:wrenches`）；
`WrenchItem.isWrench` 为"类判定 + 双 tag 并存"（`stack.getItem() instanceof WrenchItem || is(...)）`。

### 5.9 自定义 `SavedData`（2）

| 数据名 | 落盘文件 | 存储位置 | 结构 |
| --- | --- | --- | --- |
| `general_logistics_ghosts`（`RouterGhostStorage.DATA_NAME`） | `data/general_logistics_ghosts.dat` | 每个 `ServerLevel` 各一份 | `Ghosts:[{P:posLong, D:{B:blockedBits, T:teTag}}]` |
| `general_logistics_wireless`（`RouterWirelessStorage.DATA_NAME`） | `data/general_logistics_wireless.dat` | **仅 overworld**（任意 ServerLevel 透传，根键 `WirelessV1`） | `WirelessV1.Channels:[{Name, Connectors:[{Dim, P}]}]` |

### 5.10 NBT / 配置键汇总

| 宿主 | 键 | 类型 | 说明 |
| --- | --- | --- | --- |
| `PipeTileEntity` | `ExtractingSides` / `DisconnectedSides` | `ListTag<Byte>`（6 项） | 面级布尔 |
| `PipeTileEntity` | `FilterConfig` / `TransferMode` | `CompoundTag` / `int` | 单过滤器与模式 |
| `UniversalPipeTileEntity` | `Filters` | `CompoundTag{0,1,2}` | 三套过滤器 |
| `PipeFilter` | `FilterMode` / `Blacklist` / `IgnoreNbt` / `IgnoreDurability` / `Tags` / `Ghosts` | — | `Ghosts` 条目三分支 `{T:"i"\|"f"\|"c", S:…}`（物品/流体/化学，容量上限 `MAX_SLOTS=128`） |
| `PipeConfigSchema` | `GLConfigVersion`(=1) / `TransferMode` / `Filters` | — | GUI 整包 schema |
| `RouterTileEntity` | `InputMode` / `OutputMode` / `Input{0..2}` / `Output{0..2}` | — | 双侧六视图 |
| `RouterEnergyTileEntity` | `Unchecked` | `ListTag<String>` | `dim\|posLong` 黑名单 |
| `WirelessConnectorTileEntity` | `Channel` | `String` | 连接器频道 |
| `WirelessManagerTileEntity` | `Channels[{Channel, Extracts[{P,S}], Outputs[{P,S}], Filter0..2, TransferMode, Rr}]` | — | 频道配置 |
| `FactoryWrenchItem` | `Bound{X,Y,Z}` / `Channel` | `CompoundTag`（`CUSTOM_DATA`） | 绑定信息 |
| `StarPlanConfig`（COMMON，`config/starplan-common.toml`） | 三段分组：`basic.{pipeBidirectional}(true) / basic.{pipePassSources}(8, 1..256)`；`performance.{pipeProbeCap}(1024, 64..67108864) / performance.{pipeActiveInterval}(4, 1..20) / performance.{pipeRoleTableBatchN}(64, 8..256)`；`debug.{pipeDiagLog}(true) / debug.{debug}(false)` | — | 管道引擎热重载五项 + 全局调试开关（字段名 `DEBUG_FORCE_SELF_BAR`）；`generallogistics.enabled` 与 `pipePassBudget` 两键已删（老存档报"未知配置项"警告，不影响运行）。详见 §2.3.1 |

---

## 6. 多介质支持

### 6.1 四类介质的通路

```mermaid
flowchart LR
    subgraph SRC["源容器"]
        S1["IItemHandler"]
        S2["IFluidHandler"]
        S3["IChemicalHandler<br/>(Mekanism)"]
        S4["GLLongEnergyHandler /<br/>IEnergyStorage"]
    end
    subgraph PIPE["管道通道"]
        P1["ItemPipeTileEntity<br/>MEDIA_ITEM"]
        P2["FluidPipeTileEntity<br/>MEDIA_FLUID"]
        P3["GasPipeTileEntity<br/>MEDIA_CHEMICAL"]
        P4["UniversalPipeTileEntity<br/>MEDIA_ITEM|FLUID|CHEMICAL"]
    end
    subgraph DST["目标容器"]
        D1["IItemHandler"]
        D2["IFluidHandler"]
        D3["IChemicalHandler"]
        D4["能量容器"]
    end
    S1 --> P1
    S2 --> P2
    S3 --> P3
    S1 --> P4
    S2 --> P4
    S3 --> P4
    P1 --> D1
    P2 --> D2
    P3 --> D3
    P4 --> D1
    P4 --> D2
    P4 --> D3
    S4 -- "能量路由器<br/>(无管道介质)" --> D4
```

### 6.2 四介质的实际实现状态

| 介质 | 管道网（`PipeTransferHandler`） | 路由器（`RouterTileEntity`） | 无线（`WirelessManagerTransferHandler`） | 能量（`RouterEnergyTileEntity`） |
| --- | --- | --- | --- | --- |
| **item** | ✅ 完整（探测/份额/回源/挂账/预算） | ✅ 插入+提取均实装（模式 0-4） | ✅ 完整（`WirelessLedger` 守恒） | — |
| **fluid** | ✅ 完整 | ✅ 插入+提取均实装（方向过滤） | ✅ 完整 | — |
| **chemical** | ✅ 完整 | ✅ 插入+提取均实装（真转发，G3 修复） | ✅ 完整（G1 修复） | — |
| **energy** | — | — | — | ✅ GL long 能力 + Mek STRICT_ENERGY 已注册（G6 修复）；Forge int 有意不注册 |

### 6.3 能力与守卫链

- **化学**：`GasUtils.resolveChemicalHandler(BlockEntity, Direction)` 主查 Mekanism 官方
  `Capabilities.CHEMICAL.block()`（覆盖第三方机器，X15），异常时 30s 节流 warn（P-13 三态显式化）后
  回退 GL 自有 `starplan:gas_handler` 桥（GL 管道/路由器自连兜底）。
- **能量**：下游三级回退 GL long → Mek strict → Forge int（`RouterEnergyTileEntity.resolveSink`）；
  官方层 `canReceive()` 对 Mekanism 恒 true，故角色判定下探面配置/strict SIMULATE（`RouterNetwork.classifyEnergy`）。
- **管道连接**：`ItemPipeBlock.canConnectTo` 查官方 `ItemHandler.BLOCK`、`FluidPipeBlock` 查
  `FluidHandler.BLOCK`、`GasPipeBlock` 查 `GasUtils.hasChemicalCapability`、`UniversalPipeBlock` 三者任一；
  管道彼此连接走 `isPipe`（`block == this`）判定，不依赖能力。

---

## 7. 数据生成

### 7.1 挂接方式

```text
StarPlan 构造器 → GLDataGen.init(modEventBus)
        ├─ modEventBus.addListener(GLDataGen::onGatherData)
        │      └─ GatherDataEvent（仅 ./gradlew runData 触发）
        └─ StarPlan.REGISTRATE.addDataGenerator(LANG, GLLangProvider::accept)
```

`onGatherData` 中 provider 的**构造顺序**（`GLDataGen.java:51-54`）：
先 `GLLootProvider`、`GLRecipeProvider`、`GLBlockTagsProvider`（互不依赖），
再 `GLItemTagsProvider`（构造需要 `blockTags.contentsGetter()`）；
最后 `addProvider` 顺序与构造顺序一致（`:56-59`）。

### 7.2 Provider 清单

| Provider | 基类 | 产出 | 目标目录 |
| --- | --- | --- | --- |
| `GLLootProvider` | `LootTableProvider` | 8 个方块的 `dropSelf` loot table | `src/generated/resources/data/starplan/loot_table/blocks/<path>.json` |
| `GLRecipeProvider` | `RecipeProvider` | 12 条配方（见 §7.3） | `src/generated/resources/data/starplan/recipe/<name>.json` + advancement |
| `GLBlockTagsProvider` | NeoForge `BlockTagsProvider` | `minecraft:mineable/pickaxe`（8 GL + 32 ecoextra） | `src/generated/resources/data/minecraft/tags/block/mineable/pickaxe.json` |
| `GLItemTagsProvider` | NeoForge `ItemTagsProvider` | `c:tools/wrench`、`c:wrenches` | `src/generated/resources/data/c/tags/item/tools/wrench.json`、`.../wrenches.json` |
| `GLLangProvider` | Registrate LANG provider | GL 英文翻译（与 ecoextra 合写 `en_us.json`） | `src/generated/resources/assets/starplan/lang/en_us.json` |

> **`GLGuiTextureProvider` 已移除（提交 1.8，2026-11-28）**：不再程序化生成 GUI png，
> 改由作者手绘 PNG 提供（`src/main/resources/assets/starplan/textures/gui/`，连同 `btn/` 图标页等）。
> `GLDataGen` 现只注册 5 个 provider（原 6 个），datagen 包随之从 7 文件降到 6 文件。
> 源码 `GLDataGen.java:25-28` 注释明确："GUI 贴图不在 datagen 范围"——原生成器"文件已存在则跳过"的规则
> 会让手绘图与生成逻辑形成两套真相源。

> **产物现状（旧版"datagen 从未产出数据"已修复）**：`src/generated/resources` 已含 GL 的
> loot / recipe / advancement / tag JSON（`item_pipe`、`fluid_pipe`、`gas_pipe`、`universal_pipe`、
> `router` 等均已生成，glob 验证）。

### 7.3 12 条配方

| # | recipe id | 产出 | 数量 |
| --- | --- | --- | --- |
| 1 | `starplan:logistics_core` | `logistics_core` | 1 |
| 2 | `starplan:item_pipe` | `item_pipe` | 4 |
| 3 | `starplan:fluid_pipe` | `fluid_pipe` | 4 |
| 4 | `starplan:gas_pipe` | `gas_pipe` | 4 |
| 5 | `starplan:universal_pipe` | `universal_pipe` | 2 |
| 6 | `starplan:router` | `router` | 1 |
| 7 | `starplan:energy_router` | `energy_router` | 1 |
| 8 | `starplan:wireless_connector` | `wireless_connector` | 1 |
| 9 | `starplan:wireless_manager` | `wireless_manager` | 1 |
| 10 | `starplan:wrench` | `wrench` | 1 |
| 11 | `starplan:ghost_wrench` | `ghost_wrench` | 1 |
| 12 | `starplan:factory_wrench` | `factory_wrench` | 1 |

> **GUI 贴图现状（2026-12 四屏统一后，逐文件实测）**：手绘资源目录 `assets/starplan/textures/gui/`：

| 文件 | 尺寸 | 代码引用状态 |
| --- | --- | --- |
| `gl_general_gui.png` | 480×272 | ✅ **四屏共用**（`PipeScreen` 取 `srcY=19`，`UniversalPipeScreen`/`RouterScreen`/`WirelessChannelScreen` 取 `srcY=0`），并作为所有素材区（过滤槽/标签框/行条/双滑块/页签格）的来源 |
| `wireless.png` | 176×231 | ✅ `WirelessConnectorScreen` 专用 |
| `pipe.png` | 176×208 | ⚠️ **无代码引用（孤儿）**——`PipeScreen` 已改用 `gl_general_gui.png`；源码里「轨道已在 pipe.png 里预烘焙」的注释（`PipeScreen:470`、`GLScrollbar:83`）是过时注释 |
| `pipe_tag.png` | 480×208 | ⚠️ **无读取点（孤儿）**——仅 `GLTagEditor.TEX_TAG` 常量声明，该常量全仓库无使用（见 §9.2 N10） |
| `btn/*.png`（12 张） | 16×17 单格 | ✅ `GLSettingButton.buttonTextureByName` 动态拼路径 |

> `router.png` / `universal_pipe.png` / `wireless_channel.png` 三张旧底图**已删除**。
> 强调色见 `GLGuiColors` 的 5 个 accent（蓝/青/金/珊瑚红/紫）。

---

## 8. 依赖关系

### 8.1 构建期依赖（`build.gradle`）

| 依赖 | 坐标 | GL 是否实际使用 |
| --- | --- | --- |
| NeoForge 21.1.x | `neoForge.version` | ✅ 全部（`DeferredRegister`、`RegisterCapabilitiesEvent`、`CustomPacketPayload`…） |
| Jade | curse.maven | ✅ `compat/jade`（`@WailaPlugin`、`IServerDataProvider`、`Element`） |
| Mekanism | `curse.maven:mekanism-268560:7904058` | ✅ `IChemicalHandler`、`ChemicalStack`、`Action`、`Capabilities.CHEMICAL`、`STRICT_ENERGY`、`IInventorySlot`（`compat/mek/GLMekSlotAdapter`） |
| JEI（unofficial） | `curse.maven:jei-unofficial-1642978:8940589` | ✅ `compat/jei`（`@JeiPlugin`、`IGhostIngredientHandler`） |
| Lombok | `io.freefair.lombok` 插件 | ✅ `@Getter`（`RouterGhostStorage.GhostData.teTag`、`RouterTileEntity` 等） |
| AE2 / 其它 AE 生态 | 多个 curse.maven | ❌ GL 全包 **0 处** `appeng` 引用 |
| Registrate | `com.tterrag.registrate:...` | ⚠️ **GL 全包 0 处 `registrate` / `neoecoae` import**（`181bd84` / `456cbfe` 之后）：LANG 走 `NERegister.addLang(Consumer<LangSink>)` 出口接口桥接，类型适配收敛在 `register/NERegister` 一处；GL 自身注册全用共享 `DeferredRegister` |

### 8.2 运行期软依赖（`src/main/templates/META-INF/neoforge.mods.toml`）

| modId | 类型 | 与 GL 的关系 |
| --- | --- | --- |
| `neoforge` / `minecraft` | required | 平台 |
| `neoecoae` / `ae2lt` | required | 全局硬依赖（非 GL 需要） |
| **`mekanism`** | **optional** | **GL 唯一真正相关的软依赖**：缺失时气类管道不连接、不建 BE、不注册化学能力；Jade/Mek 面板元素降级；`GLMekSlotAdapter`/`GLChemicalIconRenderer`/`GhostChemResolver` 等 Mek 隔离类不加载 |
| `jade` | optional | `compat/jade` 整包按需加载 |
| `jei` | optional | `compat/jei` ghost 拖拽 |

### 8.3 被谁依赖

| 调用方 | 位置 | 用途 |
| --- | --- | --- |
| `StarPlan`（模组入口） | 构造器 | `new GLModule(...)`；随后统一执行 `SPBlocks/SPItems/SPBlockEntities/SPModMenuTypes.register(modEventBus)`（GL 的 registry 条目在此绑定总线） |
| `StarPlanConfig` | `StarPlanConfig.java` | 三段共 7 项：`basic.{pipeBidirectional, pipePassSources}`、`performance.{pipeProbeCap, pipeActiveInterval, pipeRoleTableBatchN}`、`debug.{pipeDiagLog, debug}`（GLModule Reloading 热重载；`debug` 亦是 GUI 传输模式 5 态、标签过滤模式的门禁开关）。详见 §2.3.1 |
| `GLBlockTagsProvider` | datagen | **反向依赖** `ecoextra` 的 `NEEBlocks`（合并 32 条 pickaxe tag） |
| `ecoextra` 其它类 | — | 无交叉调用 |

---

## 9. 已知实现缺口与待确认

### 9.1 旧缺口核对结果（旧版文档 G1~G15 → 现状）

> 本轮（基线 `d37e003` → `d8a537d`）对全部 15 条按当前源码逐条复核。**结论：G1~G15 全部维持"已修复"，
> 无回退**；G5 仍为有意设计。

| 旧编号 | 现状 | 说明 |
| --- | --- | --- |
| G1 无线化学 extract 后丢弃 | **已修复** | `WirelessGasSupport.transferFromChannel` 现为完整守恒闭环：回源 `insertChemical` + `WirelessLedger.parkChemical` 挂账（`WirelessGasSupport.java`，177 行） |
| G2 `SyncWirelessChannelPacket` 空 TODO 无发送方 | **已修复（包删除）** | P3 清理删除封印（`ModNetwork.java` 注释）；滚轮换频道改走 `SyncWrenchChannelPacket`；`network/` 现 13 文件（11 包 + `ModNetwork` + `GuiPayloads`），无该包 |
| G3 路由器化学 insert 返回 EMPTY 吞料 | **已修复** | 真转发 + 方向过滤（`RouterNetwork.classifyChemical`）+ 比例轮转（t3 守恒修复） |
| G4 `GasPipeSupport` 死代码桩 | **已修复（类删除）** | 管道网化学通道由 `PipeTransferHandler.Pass.transferChemical` 自身实现；`logic/` 11 文件无该类 |
| G5 管道 BE 三介质能力全未注册 | **仍存在（有意设计）** | 当前 `GLCapabilities` 的 8 处 `registerBlockEntity` 目标是 `GAS_PIPE_BE`(2)、`ROUTER_BE`(3)、`ENERGY_ROUTER_BE`(2)——**四类管道 BE 的 item/fluid handler 仍未注册官方能力**（`GAS_PIPE_BE` 只注册化学两项）。管道彼此连接走 `isPipe` 判定，不受影响；但管道自身对第三方"作为容器"不可连接。**按当前源码核实仍无变化** |
| G6 能量路由器存储未注册能力 | **已修复** | `GLCapabilities.registerLogisticsHandlers` 注册 GL `starplan:long_energy`（`:128`）+ Mek `STRICT_ENERGY`（`:140`）（Forge int 有意不注册防 Jade 误导） |
| G7 路由器 item/fluid handler 未注册无调用 | **已修复** | 官方 `ItemHandler.BLOCK`（`:119`）/`FluidHandler.BLOCK`（`:121`）注册；提取侧（`extractItem`/`drain`/`extractChemical`）亦已实装 |
| G8 五个 GUI 背包槽超出贴图 | **已修复（GUI 重排 + 四屏统一贴图）** | Menu 槽位与手绘贴图槽位严格对齐（`PipeMenu` 背包 123/热键 181；其余三过滤 Menu 142/200）；四屏共用 `gl_general_gui.png`。见 §4.10 |
| G9 `SyncWrenchBatchFacePacket` 空 TODO | **已修复** | 遗留项 A7：`handle` 完整实装（绑定管理器 `interactFace` 批量绑面 + 粒子 + actionbar） |
| G10 `SyncWirelessPacket` 空 TODO | **已修复** | 问题11 P-11a：`ClientWirelessRegistry.clientApply` 全量替换客户端快照 |
| G11 连接器频道输入无回传路径 | **已修复** | 新包 `SyncConnectorChannelPacket` + `WirelessConnectorScreen` 重写（点击列表/创建即时发包） |
| G12 工厂扳手滚轮不发包 | **已修复** | `WrenchClientEvents.onMouseScrolled` 发 `SyncWrenchChannelPacket`（遗留项 A9） |
| G13 两个世界空间高亮器空桩 | **已修复** | `RouterGroupOutlineRenderer`（十字细管组轮廓）与 `WrenchHighlightRenderer`（扳手绑定面高亮）均已完整实装 |
| G14 JEI 路由器 ghost 拖拽 TODO | **已修复** | `RouterGhostIngredientHandler.accept` → `menu.setGhostItem/setGhostFluid`（P-7d） |
| G15 GL datagen 从未产出数据 | **已修复** | `src/generated/resources` 已含 GL loot/recipe/advancement/tag JSON；GUI png 改手绘资源 |

### 9.2 现存/新增缺口与观察

| 编号 | 现象 | 位置 | 状态 |
| --- | --- | --- | --- |
| **N1** | 旧版：GUI 贴图仍为 256×360 旧布局、与 176 宽 Screen 采样区错位；`GLGuiTextureProvider` 保护规则使其不自重写 | `datagen/GLGuiTextureProvider` | **已闭环**（提交 1.8 移除生成器，改手绘 PNG；2026-12 四屏进一步统一为 `gl_general_gui.png`；datagen 包 6 文件） |
| **N2** | `RouterTileEntity` 内残留 `[临时诊断]` 注释 + `[GL diag]` debug 日志：`applyConfig` 的模式下发确认、`insertItem` 的 sim 模式、mode0 的逐台探测失败归类/caps 打印/return remaining | `blockentity/RouterTileEntity.java:270-275`（applyConfig）、`:878-884`（insertItem sim）、`:939-980`（probe-fail 归类）、`:997-1008`（mode0 caps）、`:1073-1079`（return remaining） | **仍存在（5 处，本轮无变化）**：`StarPlanConfig.debug` 关闭时 `LOGGER.debug` 不输出，但代码未清理；源码注释自标"定位后移除"（`:939`）至今未执行 |
| **N3** | `WirelessGasSupport` 化学罐循环硬编码 `tank < 4` | `logic/WirelessGasSupport.java` | **已修复**（改用 `srcHandler.getChemicalTanks()` 动态罐数 + `chemResumeTank` 续跑游标） |
| **N4** | 无线探测探针放大式 `max(源量×8, 1024/16000)`，未对齐主管道 `PROBE_CAP` | `logic/WirelessManagerTransferHandler.java` | **已修复**（1.2：`probeItem/probeFluid` 委托 `PipeTransferHandler.Pass`，探针量走 `probeCap`） |
| **N5** | 无线 `insertInto` 无 `AggregatedItemHandler` 特判，目标为聚合 handler 时逐槽重复执行 N 次 | `logic/WirelessManagerTransferHandler.java` | **已修复**（1.2：`insertInto` 委托管道 `Pass.insertInto`；回源处 `srcHandler instanceof AggregatedItemHandler` 特判 insertItem(0)） |
| **N6** | 管道 BE 惰性创建：`PipeBlock.newBlockEntity` 仅在 `HAS_DATA=true` 时建实体——无抽取/断开/过滤内容的管道不保留 BE，属设计而非缺陷 | `blocks/PipeBlock.java` | **仍存在（有意设计）**（排查时"管道没 TE"不是 bug） |
| **N7** | `RouterTileEntity.applyConfig` 钳 0..4（5 态），非 debug 时 GUI 只露 `{0,1,2}`；存档残留实验档 3/4 时按钮初始值会落在循环外 | `blockentity/RouterTileEntity.java:265,268`、`client/gui/RouterScreen.java:194-202` | **已闭环（有意门控 + 越狱校正）**：`RouterScreen` 现在 `transferModes` 之后额外做 `if (!containsMode(transferModes, initialMode)) { initialMode = 0; menu.setTransferMode(0); }`——debug 关闭时把残留档位规整回 0，避免"存档里的 3/4 越狱"。三处过滤屏的 `SETTING_FILTER_MODE` 也已同步 debug 门禁（见 §4.10.3） |
| **N8** | 探测/插入已由无线侧委托管道侧共享叶节点，但主干「抽取-分发-挂账调度」仍是两套独立实现（管道 `runNetworkPass` vs 无线 `runChannel`），日后机制变更需两处同步 | `logic/PipeTransferHandler.java`（2069 行）、`logic/WirelessManagerTransferHandler.java`（724 行） | **仍存在（结构性）**：共享叶节点已收敛，调度主干未抽共享内核 |
| **N9** | `compat/mek/GLMekSlotAdapter` 的 `probeCapacity/insert/extract` 面参数由调用方传入，面方向正确性完全依赖调用侧 | `compat/mek/GLMekSlotAdapter.java:104/113/117/147` | **路由器侧已修复**：`RouterTileEntity:965`、`:1262` 均改为 `m.side.getOpposite()`。**但无线侧仍传 `d.side`**——见 N11 |
| **N10**（新增） | **两张 GUI 贴图成孤儿**：①`GLTagEditor.TEX_TAG` 指向 `textures/gui/pipe_tag.png`（480×208），但四屏统一贴图后行底改从 `gl_general_gui.png` 取（`RowSkin(TEX, 480, 272, 180, 41/62, 152, 17)`），**全仓库已无 `TEX_TAG` 读取点**；②`pipe.png`（176×208）同样无任何 `ResourceLocation` 引用——`PipeScreen` 已改用 `gl_general_gui.png`。另 `GLTagEditor` 内还留着 `LEGACY_GHOST_COLS=9`/`LEGACY_GHOST_ROWS=3` 旧版兼容路径，且多处注释仍写"轨道已在 pipe.png 里预烘焙"（过时） | `client/gui/GLTagEditor.java:58-59`（`TEX_TAG`）、`:84-85`（LEGACY 常量）、`:257/:305`（legacy 调用点）；`client/gui/PipeScreen.java:470`、`client/gui/components/GLScrollbar.java:83`（过时注释） | **新增·观察**：不影响运行（常量未使用 + 贴图仅占包体），属重构残留；清理时需同步删两张 png 与 `TEX_TAG`/LEGACY 常量 |
| **N11**（新增） | **同一共享叶节点两套调用方面方向不一致**：`PipeTransferHandler` 管道侧正确传 `itemSide(ci)`（=`conns.get(ci).side().getOpposite()`，`:974`），而 `WirelessManagerTransferHandler` 无线侧传 `d.side`（原方向）。两处都进 `Pass.probeItem/insertInto` → 同一 `GLMekSlotAdapter` 拿到相反的面参数 | `logic/WirelessManagerTransferHandler.java:479`（probeItem）、`:493`（insertInto）vs `logic/PipeTransferHandler.java:974`（`itemSide` 定义） | **新增·观察（疑为真缺陷）**：按 §4.4 面方向铁律（`Machine.side` = 路由器→机器方向，真实访问面是 `getOpposite()`），无线侧 Mek 大数分支会因面错位返空 → 探测恒 0。**当前无运行期验证**，见 §9.3 待确认 2 |
| **N12**（新增） | `GLIconStrip`/`GLStatusLine`/`GLScrollbar` 的 `setBackground`/`setDrawTrack` 保留了两条绘制路径（自绘 vs 贴图烘焙），四屏现全部走 `setDrawTrack(false)` + 贴图烘焙；自绘分支成为未使用代码（仅 `WirelessConnectorScreen` 的 `wireless.png` 无预留轨道时仍可能需要） | `client/gui/components/GLScrollbar.java:83-86, 325-336`、`GLIconStrip.java:49`、`GLStatusLine.java:37, 77` | **新增·观察（有意保留）**：自绘分支是「贴图没画轨道」场景的兜底，非缺陷 |

### 9.3 ⚠️ 待确认

1. **⚠️ 待确认**：`RouterTileEntity` 的 5 处 `[临时诊断]` / `[GL diag]` debug 日志（N2）是否应在正式发布前清理——当前受 `debug` 开关控制不输出到正常日志，但代码仍在（`:939` 注释自标"定位后移除"），需作者确认是否视为可接受。
2. **⚠️ 待确认（建议优先核查）**：N11——`WirelessManagerTransferHandler:479/:493` 传 `d.side` 而管道侧传 `getOpposite()`。若无线管理器配置面与 Mek 机器面配置不同向，无线侧 Mek 大数探测/插入会恒返 0（症状：无线链路「抽得出、塞不进」或挂账暴涨）。本次为静态代码比对结论，**未在运行期验证**。
3. **⚠️ 待确认**：Mekanism 1.21.1 的 `Capabilities.CHEMICAL.block()` 对第三方机器按 side 的暴露面（静态签名已按 javap 核实，行为需 runClient 冒烟）。
4. **⚠️ 待确认**：`RouterNetwork` 的跨维度组发现在目标维度未加载时只保留位置不扩展；极端情况下是否存在"跨维组长期不完整"，需实机验证。
5. **⚠️ 待确认**：`ModItemTags` 的 `c:wrenches` 与 `c:tools/wrench` 为并列关系（互不引用），是否有其它 mod 期望 `c:tools/wrench` 为父 tag，未在本仓库内可验证。
6. **⚠️ 待确认**：`gl_general_gui.png` 的素材区坐标（过滤槽 `180,83`、标签框 `180,141`、行条 `180,41/62`、小滑块 `180,22`/`189,23`、大滑块 `224,22`/`238,23`）是从各 Screen 的 `srcX/srcY` 常量反推的，**未逐像素量图确认**；改图前需与作者核对。

---

## 附录：全模块类清单（127 文件 / 22,792 行）

> 统计口径：`Get-ChildItem src/main/java/com/tqls/starplan/generallogistics -Recurse -Filter *.java`
> （127 文件）+ 逐文件 `ReadAllLines().Count` 求和（22,792 行），实测于 `d8a537d`。

| 子包 | 类 | 一句话职责 |
| --- | --- | --- |
| 顶层（1） | `GLModule` | 模块入口：调 5 个 registry 的 `init()`（静态初始化）、挂能力注册/配置热重载/事件、`GLDataGen.init` |
| `registry`（5） | `ModBlocks` / `ModItems` / `ModBlockEntities` / `ModMenuTypes` / `ModCreativeTabs` | `import static` 引用共享 `register/` 包注册器实例；只 `register(name, supplier)`，**不绑总线**（`init()` 仅触发静态初始化） |
| `api`（3） | `GLCapabilities` | `starplan:gas_handler`/`long_energy` 能力定义 + 官方物流能力注册 |
| `api` | `GLLongEnergyHandler` | long 口径能量能力接口（到 `Long.MAX_VALUE`） |
| `api` | `AggregatedItemHandler` | 聚合 handler 标记接口（调用方只调一次 insertItem） |
| `logic`（11） | `PipeTransferHandler` | 管道传输引擎（BFS + 缓存 + 时间预算 + 守恒挂账，2069 行） |
| `logic` | `RouterNetwork` | 路由器组 BFS、机器发现、能量/化学方向角色判定（631 行） |
| `logic` | `CapabilityCache` | 能力三级缓存 + 失效监听 + 分级日志（358 行） |
| `logic` | `WirelessLedger` | 无线挂账台账（三介质守恒，336 行） |
| `logic` | `WirelessManagerTransferHandler` | 无线频道传输引擎（item/fluid，探测/插入委托管道侧，724 行） |
| `logic` | `WirelessGasSupport` | 无线频道化学通道（动态罐数，177 行） |
| `logic` | `PipeFilter` | 过滤规则（`MAX_SLOTS=128` ghost / `MAX_TAGS=5` tag + 黑白名单 + loadPartial） |
| `logic` | `PipeConfigSchema` | GUI 配置统一 NBT schema |
| `logic` | `RouterGhostStorage` | ghost 位 `SavedData`（服务端 per-Level + 客户端单例） |
| `logic` | `RouterWirelessStorage` | 无线频道 `SavedData`（overworld 单表） |
| `logic` | `ChemicalFilterSupport` | 化学过滤器（OR 语义） |
| `blockentity`（9） | `PipeTileEntity` | 管道 BE 基类（抽取面/断开面/过滤/模式/rr） |
| `blockentity` | `ItemPipeTileEntity` / `FluidPipeTileEntity` / `GasPipeTileEntity` / `UniversalPipeTileEntity` | 四类管道 BE（0 直通 handler + 介质掩码） |
| `blockentity` | `RouterTileEntity` | 路由器 BE（三介质 handler 聚合 + 无线桥接缓存 + slot 0 写入口收敛，2005 行） |
| `blockentity` | `RouterEnergyTileEntity` | 能量路由器 BE（long 能力分发 + 诊断快照） |
| `blockentity` | `WirelessConnectorTileEntity` | 连接器 BE（频道字符串持久化） |
| `blockentity` | `WirelessManagerTileEntity` | 无线管理器 BE（频道配置表 + 退避调度） |
| `blocks`（10） | `PipeBlock` | 管道抽象基类（6 向连接位 + HAS_DATA 惰性 BE + 扳手交互矩阵） |
| `blocks` | `ItemPipeBlock` / `FluidPipeBlock` / `GasPipeBlock` / `UniversalPipeBlock` | 四类管道的连接目标判定 |
| `blocks` | `RouterBaseBlock` | 路由器抽象基类（12 个 blocked/machine 状态位 + X19 tick 末合并重算） |
| `blocks` | `RouterBlock` / `RouterEnergyBlock` / `WirelessConnectorBlock` / `WirelessManagerBlock` | 四类路由/无线方块 |
| `menu`（9） | `PipeMenu` / `UniversalPipeMenu` / `RouterMenu` / `WirelessChannelMenu` | 四个过滤 Menu（implements `TagHost` + `TagList`；**均 128 格**过滤槽、`VISIBLE_ROWS=3`、`maxFilterScroll()`） |
| `menu` | `WirelessConnectorMenu` | 连接器频道 Menu |
| `menu` | `MenuTypeBuilder` | `MenuType` 包装工具（无 GL 调用点） |
| `menu` | `GLGhostSlot` | AE2 RepoSlot 模式过滤槽（滚动只改偏移、两端都建） |
| `menu` | `TagHost` | 标签编辑宿主接口（addTag/editTag，四菜单零新增方法实现） |
| `menu` | `TagList` | 标签串共享编辑状态（load/save/add/remove/edit，上限 MAX_TAGS=5） |
| `network`（13） | `ModNetwork` | 通道 `starplan:main` 注册（11 个 payload） |
| `network` | `GuiPayloads` | `writeNbt`/`readNbt` 工具 |
| `network` | `SyncFilterPacket` / `SyncRouterPacket` | C→S GUI 配置包 |
| `network` | `SyncConnectorChannelPacket` / `SwitchManagerChannelPacket` | C→S 连接器频道回传 / 管理器频道切换 |
| `network` | `SyncWrenchChannelPacket` / `SyncWrenchBatchFacePacket` | C→S 扳手频道 / 批量绑面 |
| `network` | `SyncWrenchFacePacket` / `SyncManagerChannelPacket` / `SyncUniversalPipePacket` | C→S 死注册包（恒拒收，仅保通道兼容） |
| `network` | `SyncGhostPacket` / `SyncWirelessPacket` | S→C 幽灵 / 无线快照同步 |
| `events`（1） | `BlockEvents` | 扳手分派 / 幽灵隐藏还原 / 广播同步 / GUI 打开（583 行） |
| `utils`（5） | `MekanismUtils` / `GasUtils` / `ModLog` / `Pair` / `Triple` | 环境守卫、化学能力解析（X15 主查+兜底）、日志、形状元组 |
| `items`（4） | `WrenchItem` / `GhostWrenchItem` / `FactoryWrenchItem` / `LogisticsCoreItem` | 三把扳手 + 核心物品 |
| `client`（顶层 14） | `ClientSetup` | 客户端挂点（mod bus BER/Screen + game bus 4 类） |
| `client` | `PipeRenderer` + `ItemPipeRenderer`/`FluidPipeRenderer`/`GasPipeRenderer`/`UniversalPipeRenderer` | 抽取面 overlay 渲染 |
| `client` | `WirelessConnectorRenderer` | 频道连线 BER |
| `client` | `RouterGroupOutlineRenderer` / `WrenchHighlightRenderer` | 组轮廓 / 扳手绑定面高亮 |
| `client` | `ClientWirelessRegistry` / `ClientRouterGroupCache` | 客户端无线快照 / 组缓存 |
| `client` | `ClientBlockEvents` / `WrenchClientEvents` | 扳手音效/批量发包 / 滚轮换频道 + HUD |
| `client` | `ModModelRegistry` / `client.model.RouterCoreLoader` / `client.model.RouterCoreGeometry` | 已废弃空壳（X22 残留） |
| `client.gui`（8） | `PipeScreen`(176×216) / `UniversalPipeScreen`(176×235) / `RouterScreen`(176×235) / `WirelessConnectorScreen`(176×231) / `WirelessChannelScreen`(176×235) | 五个 Screen（组件库拼装 + `gl_general_gui.png` 共用背景） |
| `client.gui` | `FitContainerScreen` / `GLTagEditor` / `GhostContainerResolver` | 缩放外壳 / tag 编辑共用基建（含 `createTransparent`）/ 手持容器介质解析 |
| `client.gui.components`（11） | `GLGuiColors` / `GLSettingButton` / `GLFlatButton` / `GLIconStrip` / `GLIconTabs` / `GLTabBar` / `GLInfoRows` / `GLScrollbar` / `GLStatusLine` / `GLGhostRenderer` / `GLChemicalIconRenderer` | AE2 风格 GUI 组件库（11 类；`GLScrollbar` 支持 `setHandleSprite`/`setHandleSpriteDual` 实例宽高） |
| `compat.jade`（8） | `GLWailaPlugin` / `WirelessConnectorServerData` / `WirelessConnectorTooltip` / `RouterNetworkServerData` / `RouterNetworkTooltip` / `EnergyRouterServerData` / `EnergyBarElement` / `GLMekElement` | Jade 悬浮信息集成 |
| `compat.jei`（5） | `JeiCompatPlugin` + `PipeGhostIngredientHandler` / `UniversalPipeGhostIngredientHandler` / `RouterGhostIngredientHandler` / `WirelessChannelGhostIngredientHandler` | JEI ghost 拖拽 |
| `compat.mek`（1） | `GLMekSlotAdapter` | Mekanism 槽位适配（SIMULATE 判槽 + 大数探测/插入/抽取，软依赖隔离；面参数由调用方传入，见 §9.2 N9/N11） |
| `datagen`（6） | `GLDataGen` / `GLLootProvider` / `GLRecipeProvider` / `GLBlockTagsProvider` / `GLItemTagsProvider` / `GLLangProvider` | 数据生成 5 provider + 入口（GUI 贴图已改手绘，无 `GLGuiTextureProvider`） |
| `tags`（1） | `ModItemTags` | `c:tools/wrench` / `c:wrenches` 键定义 |
