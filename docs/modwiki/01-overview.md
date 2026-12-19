# 01 · 项目整体架构

Star Plan（`starplan`）是一个 NeoForge 1.21.1 的 AE2 生态扩展模组，采用「单 mod 外壳 + 多模块聚合 + 共享注册器」的组织方式：`ecoextra` 通过 NeoECO 的 `NERegistrate` 向 AE2 生态补充 L13/L18/L24/L31 三子系统的全套机器与元件，`generallogistics` 提供一套独立于 AE2 网络的四介质物流网络，`ae2ltaddon` 提供三档「特殊过载 ME 控制器」（频道倍率增益源），`ae2ltoverlimit` 保留但未实例化；四个模块共享 `register/` 包的唯一注册器实例，且**全部上游依赖在 `neoforge.mods.toml` 中声明为 `optional`**，由入口的 `ModList.get().isLoaded(...)` 守卫决定是否实例化。

本文覆盖：项目定位与元信息、模块职责与实测规模、整体架构图、启动时序、依赖分层与软依赖守卫、横切机制（注册/配置/Mixin/网络/数据生成/客户端分离）、模块耦合点、代码组织约定与技术债。
各模块逐类细节见 [03-ecoextra.md](./03-ecoextra.md)、[04-generallogistics.md](./04-generallogistics.md)、[05-ae2lt-addons.md](./05-ae2lt-addons.md)，构建与运行见 [06-build-and-run.md](./06-build-and-run.md)，核心类与注册器逐条见 [02-core-and-registry.md](./02-core-and-registry.md)。

## 1. 项目定位

### 1.1 这是什么

Star Plan 把多个彼此独立、共享同一 JAR 与同一 `starplan` 命名空间的功能模块打包在一起：

- **`ecoextra`** —— 面向 **NeoECO AE** 的等级扩展：补齐 NeoECO 原本没有的 L13/L18/L24/L31 三个更高等级的存储/计算/合成三子系统（8 类方块 × 4 等级）、能量单元、CPU 核心、存储元件，另有五个 `@Integration` 第三方集成（`ae2lt` / `appflux` / `appmek` / `ae2omnicells` / `data_energistics`）；
- **`generallogistics`**（下文简称 GL）—— 一套**独立于 AE2 网络**的通用物流系统：路由器、四类管道、无线频道、扳手与 GUI，物品/流体/化学品/long 能量四介质，含 Jade 展示集成与 JEI 幽灵拖拽集成；
- **`ae2ltaddon`** —— 面向 AE2LT 的三档「特殊过载 ME 控制器」（T1/T2/T3）：自身不贡献频道台数，只把网络中普通过载控制器的频道产出乘以自身倍率（2×/4×/8×，可配）；实现依赖两个 Mixin 注入 Thunderbolt 的频道求解引擎；
- **`ae2ltoverlimit`** —— AE2LT 过载水晶的派生物品，**模块入口在 `StarPlan` 构造器中的实例化语句仍被注释**（`StarPlan.java:51`），`overlimit_crystal` 当前不注册。

与旧版架构的差别（详见 § 8）：入口已改为**软依赖守卫 + 统一注册入口**，全项目唯一的 `NERegistrate` 从 `StarPlan` 迁到 `register/NERegister`，共享注册器由各模块 `import static` 引用同一实例，`compat` 包与 `ModuleRegistry` 类均已不存在。

### 1.2 目标用户

- 使用 NeoECO AE 并希望继续向上升级的玩家：`ecoextra` 提供 L13–L31 的存储/计算/合成子系统控制器、能量单元、CPU 核心与存储元件，数值延续 NeoECO 自身的增长曲线（见 `ECOETier` 枚举，`src/main/java/com/tqls/starplan/ecoextra/api/ECOETier.java`）。
- 需要跨模组搬运物品/流体/气体/能量的玩家：GL 的物品管道、流体管道、气体管道（Mekanism）、通用管道与路由器/能量路由器，配合官方物流能力注册（`GLCapabilities.registerLogisticsHandlers`）与 GL 自研 long 能量通道（`starplan:long_energy`）。
- 使用 AE2LT/Thunderbolt 并希望提升单网络频道容量的玩家：`ae2ltaddon` 的 T1/T2/T3 特殊过载控制器。

### 1.3 mod 元信息

| 项 | 值 | 来源 |
| --- | --- | --- |
| `mod_id` | `starplan` | `gradle.properties`、`StarPlan.MODID` |
| 显示名 | `Star Plan` | `gradle.properties` → `mod_name` |
| 版本 | `1.1.3` | `gradle.properties` → `mod_version` |
| group / 包根 | `com.tqls.starplan` | `gradle.properties` → `mod_group_id` |
| 作者 | `tqls` | `src/main/templates/META-INF/neoforge.mods.toml` |
| 描述 | `1. 扩展NeoECO` | 同上（`description`） |
| 许可证 | `All Rights Reserved` | `gradle.properties` → `mod_license` |
| Minecraft | `1.21.1`（`minecraft_version_range=[1.21.1]`） | `gradle.properties` |
| NeoForge | `21.1.250` | `gradle.properties` → `neo_version` |
| 构建插件 | `net.neoforged.moddev` 2.0.142 | `settings.gradle` |
| Gradle wrapper | 9.2.1（`-bin`） | `gradle/wrapper/gradle-wrapper.properties` |
| Java | toolchain 21 | `build.gradle` → `java.toolchain.languageVersion` |
| 源码规模 | `src/main/java` 下 **188** 个 `.java`，**26,935** 行 | 按 `Get-ChildItem -Recurse -Filter *.java` 文件数与逐文件 `Get-Content .Count` 累加（含空行，同 `wc -l` 口径） |
| 文档基线 | git `d8a537d` | 本次核对的 HEAD |

元数据全文解读见 [02-core-and-registry.md § 8](./02-core-and-registry.md#8-neoforegemodstoml-元数据与依赖声明)。

## 2. 整体架构图

```mermaid
graph TD
    subgraph Shell["模组外壳（@Mod starplan）"]
        SP["StarPlan 主类<br/>MODID / LOGGER / MOD_BUS<br/>CREATIVE_MODE_TABS<br/>构造器内统一注册入口"]
        SPC["StarPlanClient<br/>@Mod(dist=CLIENT)<br/>两处 isLoaded 守卫"]
        SPCFG["StarPlanConfig<br/>COMMON<br/>basic / performance / debug / ae2ltaddon 四段"]
    end

    subgraph Reg["register 包（共享注册器，5 类）"]
        NER["NERegister<br/>唯一 NERegistrate + addLang"]
        SPB["SPBlocks.BLOCKS<br/>SPItems.ITEMS<br/>SPBlockEntities.BLOCK_ENTITY_TYPES<br/>SPModMenuTypes.MENUS"]
    end

    subgraph EcoExtra["ecoextra（34 类）"]
        EE["ECOExtra<br/>模块入口"]
        EEALL["all/：NEEBlocks / NEEItems / NEEBlockEntities<br/>NEECreativeTabs / NEEECOTiers / NEEMultiBlocks / NEERegistries"]
        EEINT["integration/：IntegrationManager + 5 个 @Integration"]
        EEGUI["client/：ECOEClient → NEEExtraModels"]
    end

    subgraph AE2LT["ae2ltaddon（15 类）"]
        AA["AE2LTAddon<br/>T1/T2/T3 特殊过载控制器"]
        AAMIX["mixin/：ChannelBoostMixin<br/>WirelessOverloadedControllerGridMixin"]
    end

    subgraph GL["generallogistics（127 类）"]
        GLM["GLModule<br/>唯一入口（无条件实例化）"]
        GLR["registry/ 五件套<br/>ModBlocks / ModItems / ModBlockEntities<br/>ModMenuTypes / ModCreativeTabs"]
        GLC["api/GLCapabilities + logic/PipeTransferHandler"]
        GLN["network/ModNetwork（11 个 payload）"]
        GLD["datagen/GLDataGen（4 provider + LangSink 语言桥）"]
    end

    subgraph Ex["ae2ltoverlimit（3 类，未实例化）"]
        AX["AE2LTOverlimit（new 语句已注释）<br/>ModItems 引用共享 SPItems.ITEMS"]
    end

    DS["datagen/LangSink<br/>@FunctionalInterface 出口"]

    SP -->|"isLoaded(neoecoae)"| EE
    SP -->|"isLoaded(ae2lt)"| AA
    SP -->|"无条件"| GLM
    SP -.->|"new 已注释"| AX
    SP --> SPCFG
    SP -->|"统一 register(bus) ×5"| SPB
    SPC --> EEGUI

    EE -->|"REGISTRATE = NERegister.REGISTRATE"| NER
    EE --> EEALL
    EE --> EEINT
    GLM --> GLR
    GLM --> GLC
    GLM --> GLD
    AA --> AAMIX
    AA -->|"addLang"| NER
    GLD -->|"addLang"| NER
    GLR -->|"import static"| SPB
    AA -->|"import static"| SPB
    AX -->|"import static"| SPB
    NER --> DS
```

要点：

- **注册分两个阶段**：①`new Xxx` 时各模块的静态初始化把 entry **登记**进共享 `DeferredRegister`；②回到 `StarPlan` 构造器后，`CREATIVE_MODE_TABS` / `SPBlocks.BLOCKS` / `SPItems.ITEMS` / `SPBlockEntities.BLOCK_ENTITY_TYPES` / `SPModMenuTypes.MENUS` 各 `.register(modEventBus)` **一次**，把注册器绑定到 mod 总线。两个阶段都在 `StarPlan` 构造器栈内，早于 NeoForge 的 `RegisterEvent`。
- `NERegister.REGISTRATE` 是**全项目唯一**的 `NERegistrate` 实例，`ECOExtra.REGISTRATE` 直接指向它；`NERegister` 类本身是 NEOECO 类型，因此**只能在 `isLoaded("neoecoae")` 守卫之内被触达**（`ECOExtra` 与 `GLDataGen`/`AE2LTAddon` 的 `addLang` 调用点都受此约束）。
- 事件订阅分散在多处：构造器内 `addListener`、`@EventBusSubscriber` 注解类（`ModNetwork`、`StarPlanClient`）、`NeoForge.EVENT_BUS.register(...)`（`BlockEvents`、`StarPlan` 自身）、`NeoForge.EVENT_BUS.addListener(...)`（`GLModule` 内 6 个 lambda）、Registrate 数据生成器。

## 3. 模块职责表

文件数与行数口径：`src/main/java/com/tqls/starplan` 下该包递归的 `.java` 文件数与逐文件 `Get-Content .Count` 之和（HEAD `d8a537d` 实测）。

| 模块 | 包 | 文件数 | 行数 | 职责 | 对外暴露的注册名前缀 |
| --- | --- | --- | --- | --- | --- |
| 核心 | `com.tqls.starplan` | 3 | 326 | 模组外壳：`@Mod` 入口、客户端入口、COMMON 配置（四段 13 项）、共享创造页注册器、`id()` 工具 | 创造页 `starplan:main`（ecoextra 经 `REGISTRATE.defaultCreativeTab`）、`starplan:general_logistics`（GL）、`starplan:ae2ltaddon`（AE2LT 附属） |
| `register` | `com.tqls.starplan.register` | 5 | 147 | 共享注册器与语言桥：`NERegister`（唯一 `NERegistrate` + `addLang`）、`SPBlocks` / `SPItems` / `SPBlockEntities` / `SPModMenuTypes`（各持一个命名空间级 `DeferredRegister`） | 命名空间 `starplan`（本身不注册对象，是各模块的登记入口） |
| `datagen` | `com.tqls.starplan.datagen` | 1 | 36 | `LangSink`：单方法 `@FunctionalInterface` 语言写入出口，让软依赖模块零 `neoecoae`/`registrate` import 也能写语言 | 无 |
| `ecoextra` | `com.tqls.starplan.ecoextra` | 34 | 2,883 | 主体模块：NeoECO 的三子系统 × 四等级（L13/L18/L24/L31）控制器与核心、能量单元、存储元件、ECO 等级注册表、多方块定义 Mixin、五个 `@Integration` 第三方集成 | 方块 `storage_system_l13` … `crafting_system_l31`（8 类 × 4 等级）；物品 `eco_item_storage_cell_1g`、`eco_computation_cell_l13`、`eco_cell_component_1g` 等；创造页 `starplan:main`；自定义注册表 `starplan:eco_tier` |
| `generallogistics` | `com.tqls.starplan.generallogistics` | 127 | 22,792 | 独立物流网络：8 个方块（4 管道 + 4 路由/无线设备）、12 个物品（8 BlockItem + 4 独立物品）、5 个菜单与屏幕、11 个网络包、管道引擎与路由网络、能力缓存、无线挂账台账、无线频道 SavedData、AE2 风格 GUI 组件库、Mek 槽位适配器、Jade/JEI 集成、数据生成 | 方块/物品/菜单 `item_pipe`、`fluid_pipe`、`gas_pipe`、`universal_pipe`、`router`、`energy_router`、`wireless_connector`、`wireless_manager`、`wrench`、`ghost_wrench`、`factory_wrench`、`logistics_core`；创造页 `starplan:general_logistics`；能力 `starplan:gas_handler`、`starplan:long_energy`；网络通道 `starplan:main` |
| `ae2ltaddon` | `com.tqls.starplan.ae2ltaddon` | 15 | 705 | AE2LT 附属：三档特殊过载 ME 控制器（`special_overloaded_controller_t1/t2/t3`）方块、方块实体、能力注册、创造页与两个 Mixin（频道倍率注入 + 显示上限对齐） | 方块/方块实体 `special_overloaded_controller_t1` … `_t3`；创造页 `starplan:ae2ltaddon`；配置键 `channelMultiplierT1..T3`、`aeMultiplierT1..T3` |
| `ae2ltoverlimit` | `com.tqls.starplan.ae2ltoverlimit` | 3 | 46 | AE2LT 过载水晶的派生——**模块入口未被实例化**（`StarPlan.java:51` 的 `new AE2LTOverlimit(...)` 已注释），`overlimit_crystal` 当前不注册 | 无（entry 虽已写进共享 `SPItems.ITEMS`，但无 `new AE2LTOverlimit` 触发其静态初始化） |
| （空包） | `com.tqls.starplan.mixin` | 0 | 0 | 目录存在但无 `.java`，见 § 8.2 | 无 |

### 3.1 `generallogistics` 内部规模分解

| 子包 | 文件数 | 行数 | 内容 |
| --- | --- | --- | --- |
| `blockentity` | 9 | 3,761 | 管道/路由器/无线设备的方块实体（`RouterTileEntity` 等） |
| `client` | 35 | 6,484 | `gui/`（8 类：5 个 Screen + `FitContainerScreen` / `GhostContainerResolver` / `GLTagEditor`）、`gui/components/`（11 类 AE2 风格自绘组件库）、`model/`（2 类几何加载器）、顶层 14 类渲染器与客户端缓存 |
| `logic` | 11 | 5,110 | 管道引擎、能力缓存、路由网络、无线台账/频道存储/传输、过滤与配置模式 |
| `compat` | 14 | 1,014 | `jade/`（8 类）、`jei/`（5 类）、`mek/`（1 类 Mek 槽位适配器） |
| `menu` | 9 | 1,998 | 5 个 Menu + `GLGhostSlot` / `TagHost` / `TagList` / `MenuTypeBuilder` |
| `network` | 13 | 887 | `ModNetwork` + `GuiPayloads` + 11 个 payload |
| `blocks` | 10 | 1,385 | 管道基类与 8 个方块实现 |
| `datagen` | 6 | 636 | `GLDataGen` + 4 provider + `GLLangProvider` |
| `registry` | 5 | 180 | 共享注册器的静态引用与 entry 登记 |
| `api` | 3 | 218 | `GLCapabilities` / `GLLongEnergyHandler` / `AggregatedItemHandler` |
| `events` | 1 | 583 | `BlockEvents`（右键/扳手/幽灵同步） |
| `items` | 4 | 130 | 三把扳手 + `logistics_core` |
| `utils` | 5 | 232 | `MekanismUtils` / `GasUtils` / `ModLog` / `Pair` / `Triple` |
| `tags` | 1 | 26 | `ModItemTags`（`c:` 扳手 tag） |
| （根） | 1 | 148 | `GLModule` |

## 4. 启动时序

```mermaid
sequenceDiagram
    autonumber
    participant FML as NeoForge / FML
    participant SP as StarPlan
    participant EE as ECOExtra
    participant AA as AE2LTAddon
    participant GL as GLModule
    participant NR as register 包
    participant Bus as mod 事件总线

    FML->>SP: new StarPlan(IEventBus, ModContainer)
    SP->>SP: MOD_BUS = modEventBus
    alt isLoaded(neoecoae)
        SP->>EE: new ECOExtra(bus, container)
        EE->>EE: NEECreativeTabs/NEEItems/NEEBlocks/NEEBlockEntities.register()（触发静态块）
        EE->>EE: NEEDataGen.configureDataGen()（挂 RECIPE provider）
        EE->>EE: NEEECOTiers.register() + IntegrationManager.compileContent/loadAllIntegrations
        EE->>Bus: addListener(initUpgrades / newRegistrate)
        EE->>Bus: NeoForge.EVENT_BUS.addListener(NEETooltips::register)
    end
    alt isLoaded(ae2lt)
        SP->>AA: new AE2LTAddon(bus, container)
        AA->>NR: ModABlocks.register() / ModABlockEntities.register()（登记进共享注册器）
        AA->>NR: if isLoaded(neoecoae) → NERegister.addLang(LTALangProvider::accept)
        AA->>Bus: addListener(registerCapabilities / commonSetup)
        Note over AA: 静态块向 CREATIVE_MODE_TABS 登记 ae2ltaddon 创造页
    end
    Note over SP: new AE2LTOverlimit(...) 语句已被注释（StarPlan.java:51）
    SP->>GL: new GLModule(bus, container)（无条件）
    GL->>NR: ModBlocks/ModItems/ModBlockEntities/ModMenuTypes/ModCreativeTabs.init()（登记 entry）
    GL->>GL: GLDataGen.init(modEventBus)
    GL->>NR: if isLoaded(neoecoae) → NERegister.addLang(GLLangProvider::accept)
    GL->>Bus: addListener(onCommonSetup / registerGasHandlers / registerLogisticsHandlers / ModConfigEvent.Reloading)
    GL->>Bus: NeoForge.EVENT_BUS：ChunkEvent.Load / LevelEvent.Unload / ServerStarting / 登录 / 换维
    GL->>Bus: NeoForge.EVENT_BUS.register(new BlockEvents())
    GL->>GL: if 客户端 → ClientSetup.init(modEventBus)

    SP->>Bus: ★统一注册入口：CREATIVE_MODE_TABS / SPBlocks.BLOCKS / SPItems.ITEMS / SPBlockEntities.BLOCK_ENTITY_TYPES / SPModMenuTypes.MENUS 各 register(bus) 一次
    SP->>Bus: addListener(commonSetup)
    SP->>Bus: NeoForge.EVENT_BUS.register(this)
    SP->>Bus: addListener(addCreative)
    SP->>SP: modContainer.registerConfig(COMMON, StarPlanConfig.SPEC)
    SP->>SP: outInfo()（打印横幅）

    Note over FML,Bus: 构造阶段结束：entry 已登记且注册器已挂总线

    FML->>Bus: NewRegistryEvent
    Bus->>EE: ECOExtra.newRegistrate → event.register(NEERegistries.ECO_TIER)

    FML->>Bus: RegisterEvent
    Bus->>NR: 逐个 bind DeferredHolder（三个模块的方块/物品/BE/菜单/创造页）

    FML->>Bus: RegisterCapabilitiesEvent
    Bus->>AA: AE2LTAddon.registerCapabilities（EnergyStorage + IN_WORLD_GRID_NODE_HOST ×3）
    Bus->>GL: GLCapabilities.registerGasHandlers（无 Mekanism 直接 return）
    Bus->>GL: GLCapabilities.registerLogisticsHandlers（item/fluid → ROUTER_BE，long 能量 → ENERGY_ROUTER_BE）

    FML->>Bus: RegisterPayloadHandlersEvent
    Bus->>GL: ModNetwork.onRegisterPayloads（9 个 C→S + 2 个 S→C）

    FML->>Bus: FMLCommonSetupEvent
    Bus->>SP: StarPlan.commonSetup（空实现）
    Bus->>EE: ECOExtra.initUpgrades（AE 升级卡绑定）
    Bus->>AA: AE2LTAddon.commonSetup（enqueueWork → setupSEOControllerBlock ×3）
    Bus->>GL: GLModule.onCommonSetup（enqueueWork → applyEngineConfig）

    FML->>Bus: FMLClientSetupEvent（仅客户端）
    Bus->>SP: StarPlanClient.onClientSetup → ECOEClient.onClientSetup

    opt 仅 ./gradlew runData
        FML->>Bus: GatherDataEvent
        Bus->>GL: GLDataGen.onGatherData（4 provider）
    end

    FML->>Bus: ServerStartingEvent（NeoForge 游戏总线）
    Bus->>SP: onServerStarting（日志）
    Bus->>GL: RouterWirelessStorage.get(overworld) 预热 + 频道数日志

    FML->>Bus: ModConfigEvent.Reloading（运行中改 toml）
    Bus->>GL: spec 判等后 PipeTransferHandler.applyEngineConfig()
```

各阶段的可验证事实：

| 阶段 | 触发者 | 具体动作 |
| --- | --- | --- |
| `@Mod` 构造 | FML | `MOD_BUS` 赋值；`isLoaded("neoecoae")` → `new ECOExtra`；`isLoaded("ae2lt")` → `new AE2LTAddon`；`new AE2LTOverlimit` 已注释；`new GLModule`（无条件）；**统一注册入口五连 `register(bus)`**；挂 `commonSetup` / `addCreative`；`NeoForge.EVENT_BUS.register(this)`；`registerConfig`；`outInfo()` |
| `NewRegistryEvent` | NeoForge 注册系统 | `ECOExtra.newRegistrate` 注册 `NEERegistries.ECO_TIER`（`starplan:eco_tier`，`sync(true).maxId(256)`） |
| `RegisterEvent` | NeoForge 注册系统 | 共享 `DeferredRegister` 内的全部 entry 绑定 `DeferredHolder` |
| `RegisterCapabilitiesEvent` | NeoForge 能力系统 | `AE2LTAddon`：三档控制器的 `Capabilities.EnergyStorage.BLOCK` 与 `AECapabilities.IN_WORLD_GRID_NODE_HOST`；`GLCapabilities.registerGasHandlers`：`starplan:gas_handler`（懒创建）挂 `GAS_PIPE_BE` / `ROUTER_BE`；`registerLogisticsHandlers`：官方 `ItemHandler.BLOCK` / `FluidHandler.BLOCK` 挂 `ROUTER_BE`，`starplan:long_energy` 与 Mekanism `STRICT_ENERGY` 挂 `ENERGY_ROUTER_BE` |
| `RegisterPayloadHandlersEvent` | NeoForge 网络系统 | `ModNetwork`（`@EventBusSubscriber(modid = starplan)`）注册 11 个 payload |
| `FMLCommonSetupEvent` | FML 生命周期 | 四处监听：`StarPlan.commonSetup`（空）、`ECOExtra.initUpgrades`、`AE2LTAddon.commonSetup`（`enqueueWork` 内为三个方块补 `setBlockEntity` 与 `registerBlockEntityItem`）、`GLModule.onCommonSetup`（`enqueueWork(PipeTransferHandler::applyEngineConfig)`） |
| `FMLClientSetupEvent` | FML 生命周期（客户端） | `StarPlanClient.onClientSetup` → `ECOEClient.onClientSetup` → `ECOECellModels.runDeferredRegistration()`（受 `isLoaded("neoecoae")` 守卫） |
| `GatherDataEvent` | 仅 datagen 运行 | `GLDataGen.onGatherData` 添加 4 个 provider（语言条目另经 `NERegister.addLang` 写入 Registrate LANG provider） |
| `ServerStartingEvent` | NeoForge 游戏总线 | `StarPlan.onServerStarting`（日志）+ `GLModule` 的 lambda（无线频道预热） |
| `ModConfigEvent.Reloading` | NeoForge 配置系统 | `GLModule` 构造器内 lambda：`evt.getConfig().getSpec() == StarPlanConfig.SPEC` 时调 `PipeTransferHandler.applyEngineConfig()` |
| `ChunkEvent.Load` | NeoForge 游戏总线 | `GLModule` 构造器内 lambda：服务端新区块加载时 `PipeTransferHandler.consumePendingForChunk` 消费断边重试登记、`bumpStructure` 触发网络缓存重建自愈 |

客户端专属挂点有三条独立路径：`StarPlanClient` 的 `@Mod(value = MODID, dist = CLIENT)`；`StarPlanClient` 构造器与 `onClientSetup` 内的两处 `isLoaded("neoecoae")` 守卫（→ `ECOEClient.register(container)` / `ECOEClient.onClientSetup()`）；`GLModule` 用 `FMLEnvironment.dist.isClient()` 显式守卫创建 `ClientSetup.init(modEventBus)`。

## 5. 依赖关系全景

### 5.1 分层

| 层 | 含义 | 判定依据 |
| --- | --- | --- |
| ① 必须 | 缺了直接无法加载 | `neoforge.mods.toml` 中 `type="required"`：仅 `neoforge` 与 `minecraft`；另加随 JAR 内嵌的 Registrate（`api` + `jarJar`）与 Lombok |
| ② 深度集成（软） | 编译期依赖，运行时缺失自动禁用 | `mods.toml` 中 `type="optional"` + 源码中的 `ModList.get().isLoaded(...)` 守卫、`@Integration` + `LoadingModList` 扫描 |
| ③ 仅编译/未使用 | 编译期依赖存在，但源码中无任何 `import` | 全仓 `grep` 零命中 |

**关键变化**：`neoecoae`、`ae2lt`、`thunderbolt` 三者现在**全部声明为 `optional`**（旧版 `neoecoae` 与 `ae2lt` 为 `required`）。这与入口的软依赖守卫一一对应：未装 NEOECO 时不 `new ECOExtra`、不触达 `NERegister`；未装 AE2LT 时不 `new AE2LTAddon`、其两个 Mixin 因 `required=false` 静默跳过。

### 5.2 build.gradle 坐标总表（按源码引用情况归类）

来源：`build.gradle` 的 `dependencies { }` 块（`api` / `jarJar` / `implementation` / `files`）。仓库为 Aliyun Central 镜像、NeoForged CDN、NeoForged Mojang Meta、BMCLAPI、Cursemaven、Modrinth、Registrate maven（`maven.gegy.dev`）。

| 层级 | 依赖 | 坐标 | 源码引用情况 |
| --- | --- | --- | --- |
| ① 必须 | Registrate | `com.tterrag.registrate:Registrate:MC1.21.1-1.4.8`（`api` + `jarJar`，随 JAR 内嵌） | `register/NERegister`（`ProviderType` / `RegistrateLangProvider`）、`ecoextra` 的 `registry` / `providers` 系列 |
| ① 必须 | AE2 | `curse.maven:applied-energistics-2-223794:9676922` | `ECOExtra.initUpgrades`（`appeng.api.upgrades.Upgrades`）、`AE2LTAddon`（`AECapabilities` / `IInWorldGridNodeHost`）、GL 菜单等多处 |
| ② 深度集成 | NeoECO AE | `curse.maven:neo-eco-ae-extension-1460639:9813970` | `ECOExtra`/`NEEBlocks`/`NEEItems`/`NEERegistries`/`NEMultiBlocksMixin`/`NERegister` 等大量引用 `cn.dancingsnow.neoecoae.*`；**全部位于 `isLoaded("neoecoae")` 守卫之内** |
| ② 深度集成 | AE2LT | `curse.maven:ae2-lightning-tech-1527395:9480008` | `ae2ltaddon`（`SEOControllerBlockEntity` 继承 `OverloadedControllerBlockEntity`）、`ae2ltoverlimit/item/OverlimitCrystalItem`（`OverloadCrystalItem`）、`ecoextra/integration/ae2lt/NEELightningItems` |
| ② 深度集成 | Thunderbolt Core | `curse.maven:thunderbolt-core-1631756:9363797` | 两个 ae2ltaddon Mixin：`BorrowedCapacityCalculator`、`HighCapacityChannelSupport` |
| ② 深度集成 | Mekanism | `curse.maven:mekanism-268560:7904058` | GL 多个文件引用 `mekanism.api.chemical.*` 与 `mekanism.common.capabilities.*`；运行时用 `MekanismUtils.isMekanismInstalled()` 守卫 |
| ② 深度集成 | Data Energistics | `curse.maven:data-energistics-1565514:9449535` | `DataEnergisticsIntegration`（`@Integration("data_energistics")`）引用 `NEEDataItems` / `ECOEDataStorageCellItem` |
| ② 深度集成 | Omni Cells | `curse.maven:omni-cells-1359517:8050965` | `NEEOmniItems` 引用 `com.wintercogs.ae2omnicells.common.init.OCItems` |
| ② 深度集成 | AppFlux | `curse.maven:applied-flux-965012:8970797` | `AppFluxIntegration` / `NEEAppFluxItems`（`@Integration("appflux")`） |
| ② 深度集成 | Applied Mekanistics | `curse.maven:applied-mekanistics-574300:7096962` | `AppMekIntegration` / `NEEAppMekItems`（`@Integration("appmek")`） |
| ② 深度集成 | Jade | `curse.maven:jade-324717:8591319` | GL `compat/jade/` 8 个文件引用 `snownee.jade.api.*`（`GLWailaPlugin` 标 `@WailaPlugin`） |
| ② 深度集成 | LDLib2 | `curse.maven:ldlib-626676:9304898` | `ECOETier`、`NEETextures`、`ILDLibPlugin` 引用 `com.lowdragmc.lowdraglib2.*`；`ILDLibPlugin` 标注 `@LDLibPlugin` |
| ② 深度集成（展示层） | JEI（非官方移植） | `curse.maven:jei-unofficial-1642978:9943941` | GL `compat/jei/` 5 个文件引用 `mezz.jei.api.*`（`JeiCompatPlugin` 标 `@JeiPlugin`） |
| ③ 仅编译/未使用 | MEGA Cells / AdvancedAE / EAE / EAEP / EMI / GuideME / GeckoLib / Placebo / Glodium / FerriteCore / Kotlin For Forge / MEZZConfig / Simple Updates Checker / Pipez 系列 / Sophisticated 系列 / UltraCell 等 | 见 `build.gradle` 的 `dependencies` 块 | 全部**零 import**（被 NeoECO 或其它上游间接需要的 classpath 成员） |
| ① 必须 | NeoForge | `neo_version=21.1.250`（moddev 提供） | — |
| ① 必须 | Lombok | `io.freefair.lombok` 8.7.1（`settings.gradle`） | `@Getter`、`lombok.Generated`、`Lombok.sneakyThrow` |

`build.gradle` 中被注释掉的依赖：`AQE`（`advanced-quantum-engineering`）与 `AE2VM`（`files("libs/ae2vm-...jar")`）。

### 5.3 软依赖守卫（源码实证，全仓仅 7 处 `isLoaded` 调用）

| 守卫 | 位置 | 行为 |
| --- | --- | --- |
| `ModList.get().isLoaded("neoecoae")` | `src/main/java/com/tqls/starplan/StarPlan.java:45` | 决定是否 `new ECOExtra(...)`——**最关键的一处**：未装 NEOECO 时整个 ecoextra 模块不实例化 |
| `ModList.get().isLoaded("ae2lt")` | `StarPlan.java:48` | 决定是否 `new AE2LTAddon(...)`——避免其方块实体继承 AE2LT 类导致的 `NoClassDefFoundError` |
| `ModList.get().isLoaded("neoecoae")` | `StarPlanClient.java:21` | 客户端构造器是否 `ECOEClient.register(container)` |
| `ModList.get().isLoaded("neoecoae")` | `StarPlanClient.java:30` | `onClientSetup` 是否 `ECOEClient.onClientSetup()` |
| `ModList.get().isLoaded("neoecoae")` | `ae2ltaddon/AE2LTAddon.java:48` | 是否 `NERegister.addLang(LTALangProvider::accept)` |
| `ModList.get().isLoaded("neoecoae")` | `generallogistics/datagen/GLDataGen.java:46` | 是否 `NERegister.addLang(GLLangProvider::accept)` |
| `ModList.get().isLoaded("mekanism")` | `generallogistics/utils/MekanismUtils.java:17` | 结果缓存进 `private static Boolean isLoaded`；`GLCapabilities.gasHandler()` 与 `registerGasHandlers` 按此守卫 |

另有两类非 `isLoaded` 的运行时判定：

- **`@Integration(...)` + `LoadingModList` 扫描**：`ecoextra/api/integration/IntegrationManager.java` 的 `compileContent()` 读所有 mod 文件的 `ModFileScanData` 收集 `@Integration` 注解类，`loadAllIntegrations()` 只对已存在的 modId 调用。
- **Mixin 的 `required: false`**：三份 Mixin 配置全部 `required=false`，目标类/注入点不可用时仅 warn 跳过（`ae2ltaddon` 的两个 Mixin 依赖 AE2LT/Thunderbolt，未装时静默失效）。

GL 模块本身**无配置门控**：`GLModule` 类注释明确「GL 常开（用户决定），不经 `StarPlanConfig` 配置开关控制；构造器无条件完成全部 registry 登记 + 挂全部副作用回调；唯一的运行时守卫是 `MekanismUtils`」。

### 5.4 五个 `@Integration` 的实际注册内容

| 类 | 标注值 | `apply()` 里做什么 |
| --- | --- | --- |
| `AE2LightningTechIntegration` | `@Integration("ae2lt")` | `NEELightningItems.register()`（静态块注册 4 个闪电存储元件）+ `ECOECellModels.register(...)` ×4 + 追加一个 `FMLCommonSetupEvent` 监听器绑定 FUZZY/INVERTER/VOID 升级卡 |
| `AppFluxIntegration` | `@Integration("appflux")` | `NEEAppFluxItems.register()` + `ECOECellModels.register(...)` ×4 + 升级卡监听器 |
| `AppMekIntegration` | `@Integration("appmek")` | 化学存储元件（`eco_chemical_storage_cell_*`）注册 |
| `AE2OmniCellsIntegration` | `@Integration("ae2omnicells")` | `eco_omni_cell_*` / `eco_complex_omni_cell_*` / `eco_quantum_omni_cell_*` 三组存储元件 |
| `DataEnergisticsIntegration` | `@Integration("data_energistics")` | `NEEDataItems.register()`（4 个数据存储元件 `ECO_DATA_CELL_1G/4G/16G/64G`）+ `ECOECellModels.register(...)` ×4 + `ECOExtra.MOD_BUS.addListener(this::initUpgrades)` |

`mods.toml` 为 `data_energistics`、`ae2omnicells`、`appmek`、`appflux`、`mekanism` 全部声明了 `optional`，与上述五处集成守卫一致。

## 6. 横切机制

### 6.1 注册体系（三套并存，按模块分工）

| 体系 | 使用者 | 实例位置 | 说明 |
| --- | --- | --- | --- |
| `NERegistrate` | `ecoextra` | `register/NERegister.REGISTRATE`（**全项目唯一**）；`ECOExtra.REGISTRATE` 指向它 | 提供 `block(...)` / `item(...)` / `ecoTier(...)` / `tierBlockEntityBlockLinked(...)` / `blockEntityBlockLinked(...)` / `defaultCreativeTab(...)` / `addLang(...)` / `addDataGenerator(...)` |
| `DeferredRegister`（共享四件套） | `generallogistics`、`ae2ltaddon`、`ae2ltoverlimit` | `SPBlocks.BLOCKS` / `SPItems.ITEMS` / `SPBlockEntities.BLOCK_ENTITY_TYPES` / `SPModMenuTypes.MENUS`；创造页用 `StarPlan.CREATIVE_MODE_TABS` | 各模块 `import static` 引用**同一实例**，各自 `.register(name, supplier)` 登记 entry；绑定总线由 `StarPlan` 构造器统一发起 |
| 自定义 `Registry` | `ecoextra` | `NEERegistries.ECO_TIER`（`RegistryBuilder`，`sync(true).maxId(256)`） | 通过 `NewRegistryEvent` 注册，注册表键 `starplan:eco_tier` |

**使用范围（按模块是否硬依赖 NEOECO 分类，见 `NERegister` 类 Javadoc）**：

- **硬依赖 NEOECO 的模块（`ecoextra`）**：`NERegister.REGISTRATE` 就是它的主力注册器，可正常用 `.item(...)` / `.blockEntityBlockLinked(...)` / `.defaultCreativeTab(...)` 注册——这是正常且主要的用法。
- **不硬依赖 NEOECO 的模块（GL、`ae2ltaddon`、`ae2ltoverlimit`）**：不得触碰 `REGISTRATE` 做任何注册（`NERegistrate` 是 NEOECO 类型，未装 NEOECO 时本类无法安全初始化）；只允许调用 `NERegister.addLang(Consumer<LangSink>)` 写语言，注册走共享 `DeferredRegister`。

逐类条目见 [02-core-and-registry.md § 4](./02-core-and-registry.md#4-register-包共享注册器与语言桥)。

### 6.2 Mixin 三份配置概览

三份配置均由 `neoforge.mods.toml` 的 `[[mixins]]` 块声明，全部 `required=false`、`compatibilityLevel=JAVA_21`、`minVersion=0.8`、`defaultRequire=1`、`overwrites.requireAnnotations=true`，**均无 `plugin` 键**（无自定义 `IMixinConfigPlugin`）。

| 配置文件 | `package` | 已声明的 Mixin | 目标类 |
| --- | --- | --- | --- |
| `starplan.mixins.json` | `com.tqls.starplan.mixin` | **空数组** | 无（该包下 0 个 `.java`） |
| `starplan.ae2ltaddon.mixins.json` | `com.tqls.starplan.ae2ltaddon.mixin` | `ChannelBoostMixin`、`WirelessOverloadedControllerGridMixin` | `BorrowedCapacityCalculator`（Thunderbolt）、`WirelessOverloadedControllerBlockEntity`（AE2LT） |
| `starplan.neoecoaeaddon.mixin.json` | `com.tqls.starplan.ecoextra.mixin` | `NEMultiBlocksMixin` | `NEMultiBlocks`（NeoECO） |

当前**实际生效的 Mixin 共 3 个**（旧版为 1 个）。对比细节与注入点说明见 [02-core-and-registry.md § 7](./02-core-and-registry.md#7-mixin-配置三份对比)。

### 6.3 网络包

全部集中在 `generallogistics.network`，注册通道为 `starplan:main`（`ModNetwork.CHANNEL_ID`），共 11 个 payload：

| 方向 | payload |
| --- | --- |
| C→S（9） | `SyncFilterPacket`、`SyncRouterPacket`、`SyncUniversalPipePacket`、`SyncWrenchChannelPacket`、`SyncWrenchFacePacket`、`SyncManagerChannelPacket`、`SyncWrenchBatchFacePacket`、`SyncConnectorChannelPacket`、`SwitchManagerChannelPacket` |
| S→C（2） | `SyncGhostPacket`、`SyncWirelessPacket` |

注册方式是通过类注解 `@EventBusSubscriber(modid = StarPlan.MODID)` 自动订阅 `RegisterPayloadHandlersEvent`，未在构造器里手动挂载。`GuiPayloads` 是共享的 payload/编解码辅助类。`ecoextra` 与 `ae2ltaddon` 不注册任何自有网络包。逐包语义见 [04-generallogistics.md](./04-generallogistics.md)。

### 6.4 配置

只有一个 `ModConfig.Type.COMMON` 配置，`StarPlanConfig.SPEC`（**public static final**，供 `GLModule` 的 `ModConfigEvent.Reloading` 监听按 spec 判等过滤），在构造器内通过 `modContainer.registerConfig(ModConfig.Type.COMMON, StarPlanConfig.SPEC)` 注册。客户端配置界面由 `StarPlanClient` 通过 `container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new)` 提供。

配置项共 **13 个**，按 `BUILDER.push(...)` 分成**四段**（提交 `94fbd13` 引入「基础 / 性能调参 / 调试」三段分组，`ae2ltaddon` 段为后续新增）：

| 段（`push` 键） | 字段 | 配置键 | 类型/默认值 | 说明 |
| --- | --- | --- | --- | --- |
| `basic` | `PIPE_BIDIRECTIONAL` | `pipeBidirectional` | boolean，默认 `true` | 对抽语义：`true`=旧玩法双向对抽（抽取面可互推、允许拔河）；`false`=strict 单向（抽取面只出不进） |
| `basic` | `PIPE_PASS_SOURCES` | `pipePassSources` | int，默认 `8`，范围 `[1,256]` | 每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass） |
| `performance` | `PIPE_PROBE_CAP` | `pipeProbeCap` | int，默认 `1024`，范围 `[64,67108864]` | 探针量上限 = 单 pass 最大搬运量（吞吐 = `min(探针量, 源供给, 目标空位) / 间隔`） |
| `performance` | `PIPE_ACTIVE_INTERVAL` | `pipeActiveInterval` | int，默认 `4`，范围 `[1,20]` | 有动作时两次 pass 之间的 tick 间隔（`1`=每 50ms，`4`=每 200ms） |
| `performance` | `PIPE_ROLE_TABLE_BATCH_N` | `pipeRoleTableBatchN` | int，默认 `64`，范围 `[8,256]` | 角色分表分帧构建的单 tick 处理量基准 N（实际上限按资源系数：物品 N / 流体 1.5N / 化学 1.5N / 能量 3N） |
| `debug` | `PIPE_DIAG_LOG` | `pipeDiagLog` | boolean，默认 `true` | 管道引擎诊断日志（`[GL diag] ...`）独立开关；**需与全局 `debug` 同时为 `true` 才输出** |
| `debug` | `DEBUG_FORCE_SELF_BAR` | `debug` | boolean，默认 `false` | 全局调试开关（Java 字段名与 TOML 键不一致，**以键 `debug` 为准**）：`true`=自研能量条恒显示且允许诊断日志 |
| `ae2ltaddon` | `SEO_CHANNEL_MULT_T1` | `channelMultiplierT1` | double，默认 `2.0`，范围 `[1.0,1024.0]` | T1 特殊过载控制器对网络内普通过载控制器的频道倍率 |
| `ae2ltaddon` | `SEO_CHANNEL_MULT_T2` | `channelMultiplierT2` | double，默认 `4.0`，范围 `[1.0,1024.0]` | T2 频道倍率 |
| `ae2ltaddon` | `SEO_CHANNEL_MULT_T3` | `channelMultiplierT3` | double，默认 `8.0`，范围 `[1.0,1024.0]` | T3 频道倍率 |
| `ae2ltaddon` | `SEO_AE_MULT_T1` | `aeMultiplierT1` | double，默认 `2.0`，范围 `[1.0,1024.0]` | T1 被动 AE 充能速率倍率（速率非容量） |
| `ae2ltaddon` | `SEO_AE_MULT_T2` | `aeMultiplierT2` | double，默认 `4.0`，范围 `[1.0,1024.0]` | T2 充能速率倍率 |
| `ae2ltaddon` | `SEO_AE_MULT_T3` | `aeMultiplierT3` | double，默认 `7.0`，范围 `[1.0,1024.0]` | T3 充能速率倍率（默认 7×，刻意低于其 8× 频道倍率） |

读取方：`PipeTransferHandler.applyEngineConfig()` 读取 `PIPE_PASS_SOURCES` / `PIPE_PROBE_CAP` / `PIPE_ACTIVE_INTERVAL` / `PIPE_BIDIRECTIONAL`，并计算 `diagLogOn = DEBUG_FORCE_SELF_BAR && PIPE_DIAG_LOG`、`CapabilityCache.setVerbose(DEBUG_FORCE_SELF_BAR)`；`PIPE_ROLE_TABLE_BATCH_N` 由 `RouterTileEntity.java:616` 与 `RouterEnergyTileEntity.java:332` 读取（两处均 `Math.max(8, ...)` 兜底）；`DEBUG_FORCE_SELF_BAR` 另被 `PipeScreen` / `RouterScreen` / `UniversalPipeScreen` / `WirelessChannelScreen` / `RouterNetworkTooltip` 读取；六个 SEO 倍率由 `SEOControllerBlockEntity.java:69-74` 的 `cfgChannelT1..T3` / `cfgAeT1..T3` 读取。逐项明细见 [02-core-and-registry.md § 3](./02-core-and-registry.md#3-starplanconfig)。

### 6.5 数据生成

两条互不相干的 datagen 路径：

| 路径 | 入口 | 产物 |
| --- | --- | --- |
| Registrate 内建 provider | `ECOExtra` 构造器 → `NEEDataGen.configureDataGen()` → `REGISTRATE.addDataGenerator(ProviderType.RECIPE, NEERecipeGenerator::accept)`；各 `BlockEntry`/`ItemEntry` 的 `.recipe(...)`、`.blockstate(...)`、`.lang(...)`、`.model(...)` 在注册时挂载 | `src/generated/resources/` 下的 `assets/starplan/*` 与 `data/starplan/*`、`data/neoecoae/*`（配方） |
| 独立 `GatherDataEvent` 挂点 | `GLModule` 构造器 → `GLDataGen.init(modEventBus)`（**已不在 `StarPlan` 构造器**） | `GatherDataEvent` 上挂 4 个 provider：`GLLootProvider`、`GLRecipeProvider`、`GLBlockTagsProvider`、`GLItemTagsProvider`；语言条目经 `NERegister.addLang(GLLangProvider::accept)` 写入 Registrate LANG provider |

`NEEDataGen` 中原本的 `ProviderType.LANG` 追加语句**已被注释**（`//REGISTRATE.addDataGenerator(ProviderType.LANG, NELangGenerator::accept);`），即 ecoextra 不再单独注册一个 LANG provider；全项目 `en_us.json` 由唯一的 Registrate LANG provider 持有，GL 与 `ae2ltaddon` 的语言条目通过 `LangSink` 出口追加进同一份文件（避免双 writer 静默覆盖）。

`GLGuiTextureProvider`（程序化生成 GUI 贴图写主树）已删除，GUI 贴图改由手绘 PNG 提供（`assets/starplan/textures/gui/`）。

### 6.6 客户端 / 服务端分离

| 机制 | 位置 |
| --- | --- |
| 独立客户端 `@Mod` | `StarPlanClient`（`@Mod(value = MODID, dist = Dist.CLIENT)` + `@EventBusSubscriber(modid = MODID, value = Dist.CLIENT)`） |
| 客户端事件订阅类 | `NEEExtraModels`（由 `ECOEClient.register` 用 `container.getEventBus().addListener(NEEExtraModels::onRegisterExtraModels)` 挂载） |
| 显式 dist 守卫 | `GLModule` 构造器 `if (FMLEnvironment.dist.isClient()) ClientSetup.init(modEventBus)` |
| 客户端包划分 | `ecoextra.client`、`ecoextra.client.all`、`generallogistics.client`（`gui/` 子包 8 类：5 个 `Screen` + `FitContainerScreen`/`GhostContainerResolver`/`GLTagEditor`；`gui/components/` 子包 11 类 AE2 风格组件库；`model/` 子包 2 类几何加载器） |
| 仅客户端注解类 | GL `compat/jade/` 下的 Tooltip/Element 类多处 `@OnlyIn(Dist.CLIENT)` |

`GLModule` 注释记录了一条硬约束：`EntityRenderersEvent.RegisterRenderers` 与 `RegisterMenuScreensEvent` 都实现 `IModBusEvent`，**必须**挂 mod 总线，挂 `NeoForge.EVENT_BUS` 会被 NeoForge 拒绝（"IModBusEvent events are not allowed on the common bus"）。

### 6.7 GL 运行时横切组件

GL 模块的独立于方块/物品注册的运行时组件（逐类细节见 [04-generallogistics.md](./04-generallogistics.md)）：

| 组件 | 源码 | 职责 |
| --- | --- | --- |
| 管道引擎 | `logic/PipeTransferHandler.java` | 管道搬运主循环：每 pass 时间预算 `PASS_TIME_BUDGET_NS`（4ms，超时回退）、`applyEngineConfig()` 快照配置、断边重试登记 `consumePendingForChunk` / `bumpStructure` / `unloadLevel` |
| 能力缓存 | `logic/CapabilityCache.java` | `Level → chunkKey → posKey → CapEntry[6 face × 5 type]` 缓存；区块粒度失效（`purgeAround` 清本 chunk + 6 邻）；绑定 `BlockEntity` 实例（BE 换了自动重解析）；分级日志由配置键 `debug` 热重载驱动 |
| 挂账台账 | `logic/WirelessLedger.java` | 无线管理器传输的挂账台账（抽取已扣、目标未吃下、回源再被拒时余量记账）；熔断阈值 `CIRCUIT_BREAKER = 1_000_000L`；按维度 `unloadDimension` 清理 |
| 无线传输 | `logic/WirelessManagerTransferHandler.java`、`logic/WirelessGasSupport.java` | 无线物流管理器的三介质传输与气体支持 |
| 路由网络 | `logic/RouterNetwork.java` | 路由器组网络缓存；维度卸载时 `unloadDimension(dimension)` 清理 |
| 无线频道存储 | `logic/RouterWirelessStorage.java` | 单一 SavedData（overworld），服务器启动时显式预热并留日志锚点 |
| 过滤体系 | `logic/PipeFilter.java`、`logic/PipeConfigSchema.java`、`logic/ChemicalFilterSupport.java`、`logic/RouterGhostStorage.java` | 过滤规则、配置模式编码、化学过滤支持、路由器幽灵存储 |
| GUI 组件库 | `client/gui/components/`（11 类） | AE2 风格自绘组件：`GLFlatButton`、`GLIconStrip`、`GLIconTabs`、`GLInfoRows`、`GLScrollbar`、`GLSettingButton`、`GLStatusLine`、`GLTabBar`、`GLGuiColors`、`GLGhostRenderer`、`GLChemicalIconRenderer` |
| GUI 屏幕 | `client/gui/`（顶层 8 类） | 5 个 `Screen`（`PipeScreen` / `RouterScreen` / `UniversalPipeScreen` / `WirelessChannelScreen` / `WirelessConnectorScreen`）+ `FitContainerScreen`（自适应缩放父类）+ `GhostContainerResolver`（幽灵介质解析）+ `GLTagEditor`（标签编辑器） |
| 过滤幽灵槽 | `menu/GLGhostSlot.java` | 对齐 AE2 `RepoSlot` 模式的过滤槽：空容器占位、写入封死、`getItem()` 从真相源按 `scrollOffset*cols+offset` 取；**必须两端都创建**（不能 `@OnlyIn(CLIENT)`） |
| 标签过滤共享 | `menu/TagHost.java`（接口）、`menu/TagList.java` | `TagHost` 为标签编辑宿主接口，四个过滤菜单实现；`TagList` 收拢三份逐行等价的 tag 增删改逻辑 |
| 幽灵容器解析 | `client/gui/GhostContainerResolver.java` | 手持容器（桶/罐）点击 ghost 槽时解析其承载介质 |
| 自适应缩放屏 | `client/gui/FitContainerScreen.java` | 抽象父类：GUI 超出窗口时按 `min(1, width/imageWidth, height/imageHeight)` 整体缩放居中 |
| Mek 槽位适配器 | `compat/mek/GLMekSlotAdapter.java` | Mekanism 软依赖隔离类：只对 Mek 机器的**输入槽**做探测/插入；面方向用容器侧接触面 |
| 分级日志 | `utils/ModLog.java` | GL 统一日志器 |
| 能力 API | `api/GLCapabilities.java`、`api/GLLongEnergyHandler.java`、`api/AggregatedItemHandler.java` | 自定义能力定义与注册；`GLLongEnergyHandler` 突破 `IEnergyStorage` 的 int 上限到 `Long.MAX_VALUE` |
| Jade 集成 | `compat/jade/`（8 类） | `GLWailaPlugin`（`@WailaPlugin`）注册路由器网络与无线连接器 Tooltip/ServerData、`EnergyBarElement` 自研 long 能量条 |
| JEI 集成 | `compat/jei/`（5 类） | `JeiCompatPlugin`（`@JeiPlugin`）+ 管道/路由器/通用管道/无线频道的幽灵拖拽 `IGhostIngredientHandler` |

## 7. 模块间的耦合点

### 7.1 依赖方向总览

```mermaid
graph LR
    SP["StarPlan"] -->|"isLoaded(neoecoae)"| EE["ecoextra"]
    SP -->|"isLoaded(ae2lt)"| AA["ae2ltaddon"]
    SP -->|"无条件"| GL["generallogistics"]
    SP -.->|"new 已注释"| AX["ae2ltoverlimit"]
    SP -->|"register(bus) ×5"| REG["register 共享注册器"]

    EE -->|"REGISTRATE = NERegister.REGISTRATE"| REG
    GL -->|"import static 四个共享注册器"| REG
    AA -->|"import static + addLang"| REG
    AX -->|"import static SPItems.ITEMS"| REG

    GL -->|"1 处：GLBlockTagsProvider"| EE
    AA -.->|"无"| GL
    EE -.->|"无"| GL
```

实测结果（`grep`/`Select-String` 全仓）：

| 查询 | 结果 |
| --- | --- |
| `ecoextra` 中 `import com.tqls.starplan.{generallogistics,ae2ltaddon,ae2ltoverlimit,register,datagen,compat}` | 仅 `register.NERegister` 1 处（`ECOExtra.java:13`，用于 `REGISTRATE` 取值） |
| `generallogistics` 中 `import com.tqls.starplan.{ae2ltaddon,ae2ltoverlimit}` | 0 命中 |
| `generallogistics` 中 `import com.tqls.starplan.ecoextra` | **1 命中**：`datagen/GLBlockTagsProvider.java:5`（`NEEBlocks`） |
| `import static com.tqls.starplan.register.{SPBlocks,SPItems,SPBlockEntities,SPModMenuTypes}` | **8 命中**：GL 的 `registry/` 四件套（`ModBlocks` / `ModItems` / `ModBlockEntities` / `ModMenuTypes`）、`ae2ltaddon/registry/ModABlocks`（2 处：`BLOCKS` + `ITEMS`）、`ModABlockEntities`（1 处）、`ae2ltoverlimit/registry/ModItems`（1 处）。另有两处 `import static com.tqls.starplan.StarPlan.CREATIVE_MODE_TABS`（`AE2LTAddon` 与 GL `ModCreativeTabs`） |
| `ae2ltaddon` 中 `import com.tqls.starplan.{generallogistics,ecoextra,ae2ltoverlimit}` | 0 命中（仅 `StarPlan` 与 `register.NERegister`） |

结论：活跃模块（`ecoextra` / `generallogistics` / `ae2ltaddon`）之间基本零耦合，唯一的功能性交叉是 GL 的数据生成读取 `ecoextra` 的方块（`GLBlockTagsProvider` 合并 ecoextra 已有方块 tag 避免覆盖）。三者共享的是**注册器实例**与**语言出口**，不是彼此的类。

### 7.2 `ecoextra.integration` 的调用方向

`ecoextra` 的集成**不调用**其他自有模块，而是直接面向第三方上游 API：

- `ecoextra.integration.ae2lt` → `com.moakiee.ae2lt.me.key.LightningKeyType`、`cn.dancingsnow.neoecoae.integration.ae2lt.*`；
- `ecoextra.integration.appflux` → `cn.dancingsnow.neoecoae.integration.appflux.*`；
- `ecoextra.integration.appmek` → `cn.dancingsnow.neoecoae.integration.appmek.*` + `ModLoadedCondition`；
- `ecoextra.integration.ae2omnicells` → `com.wintercogs.ae2omnicells.common.init.OCItems`；
- `ecoextra.integration.dataenergistics` → `cn.dancingsnow.neoecoae.integration.dataenergistics.*`；
- `ecoextra.integration.ldlib` → `ILDLibPlugin`（`@LDLibPlugin`，不属 `@Integration` 体系）。

即：**NeoECO 自身已经提供了到这些上游 mod 的集成适配层**，Star Plan 的集成类实质是「在 NeoECO 的适配层上再派生出更高等级的元件」。

### 7.3 共享的 `StarPlan` 静态入口

所有子模块都通过 `StarPlan` 的静态成员取共享资源：`StarPlan.MODID`（全部 `DeferredRegister.create...`）、`StarPlan.LOGGER`（`AE2LTAddon.LOGGER` 直接别名）、`StarPlan.MOD_BUS`（`ECOExtra.MOD_BUS`）、`StarPlan.CREATIVE_MODE_TABS`（`AE2LTAddon` 的 `import static` 与 GL `ModCreativeTabs`）、`StarPlan.id(path)`（各模块 `id()` 包装）、`StarPlan.moduleLoaded(String)`。

**`StarPlan.REGISTRATE` 字段已移除**（迁至 `register/NERegister.REGISTRATE`）；全项目唯一的 `NERegistrate` 现由 `register` 包持有，`ECOExtra.REGISTRATE = NERegister.REGISTRATE` 是唯一的别名。

## 8. 代码组织约定与已知技术债

### 8.1 约定

1. **模块入口统一构造器签名**：`ModXxx(IEventBus modEventBus, ModContainer modContainer)`，由 `StarPlan` 构造器 new，模块内不自行注册 `@Mod`。
2. **注册分两阶段、都在构造器栈内**：模块静态初始化只**登记 entry**；绑定总线统一由 `StarPlan` 构造器末尾的五个 `register(modEventBus)` 完成。禁止把 `register(bus)` 放进 `FMLCommonSetupEvent` 的 `enqueueWork`（`GLModule` 与 `GLDataGen` 注释都写明了这条历史教训）。
3. **同一 `DeferredRegister` 每命名空间只能 new 一次、`register(bus)` 只能调一次**：`register` 包持有唯一实例，各模块 `import static` 引用，绝不各自 `new`。
4. **软依赖守卫必须包住 `new`**：`ecoextra` / `ae2ltaddon` 的实例化分别在 `isLoaded("neoecoae")` / `isLoaded("ae2lt")` 之内；`NERegister` 的任何触达（含 `addLang`）也必须在 `isLoaded("neoecoae")` 之内。
5. **模块自报加载**：模块末尾调用 `StarPlan.moduleLoaded(ModuleID)`，打印 `{moduleID}已加载成功`。现存三处：`ECOExtra`（`ecoextra`）、`AE2LTAddon`（`ae2ltaddon`）、`GLModule`（`general_logistics`）；`AE2LTOverlimit` 的调用随实例化停用而失效。
6. **`id()` 收敛**：各模块的 `id(String)` 一律转发到 `StarPlan.id(path)`。
7. **GL 的 ns/path 三表对齐约定**：方块、BlockItem、BlockEntityType 必须同 ns 同 path（`ModBlocks` / `ModItems` / `ModBlockEntities` 类注释）。
8. **`c:` tag 命名空间**：`ModItemTags` 用 `c:tools/wrench` 与 `c:wrenches`。
9. **GL 不读配置注册**：构造器绝不读 `StarPlanConfig.get()`（构造阶段配置尚未加载）；配置读取全部发生在 `applyEngineConfig` / `ModConfigEvent.Reloading` 回调内。
10. **语言只许单 writer**：`en_us.json` 由唯一的 Registrate LANG provider 持有；软依赖模块只能经 `LangSink` 出口追加，禁止自建 `LanguageProvider`（`DataGenerator` 判重只看 provider 名、不看输出路径 → 后写静默覆盖）。

### 8.2 技术债与待确认项

| 项 | 事实 | 性质 |
| --- | --- | --- |
| `starplan.mixins.json` 指向空包 | `package` 为 `com.tqls.starplan.mixin`，`mixins` 数组为空，该包目录下 0 个 `.java` | 无害但冗余；`mods.toml` 仍声明它，删除需同步修改 |
| `AE2LTOverlimit` 未实例化 | `StarPlan.java:51` 的 `new AE2LTOverlimit(...)` 被注释，`ModItems.register()` 不执行，`overlimit_crystal` 不注册；3 个类仍在源码集中（46 行），`OverlimitCrystalItem` 仍引用上游 `com.moakiee.ae2lt.item.OverloadCrystalItem` | `⚠️ 待确认`：停用是过渡态还是永久 |
| `ae2ltaddon` 的 Mixin 无 `plugin` 层 | `starplan.ae2ltaddon.mixins.json` 无 `plugin` 键，全仓无 `IMixinConfigPlugin` 实现；两个 Mixin 以 `.class` 字面量硬引用 AE2LT/Thunderbolt 类型，仅靠 `required:false` 降级 | `⚠️ 待确认`：提交 `300c875` 曾引入 `AE2LTAddonMixinPlugin`（探针 `Class.forName` 判 ae2lt，缺失时整包不 apply），随后被 `16f1c77` 移除（理由：`required:false` 已是官方软依赖机制，且自定义插件曾导致 ldlib2 的 `BlockEntityMixin` 抛 `MixinTargetAlreadyLoadedException`）。当前 HEAD 为无插件状态；未装 AE2LT 时类字面量解析风险是否存在，需实测 |
| `StarPlanConfig.validateItemName` | 方法仍在（`instanceof String && BuiltInRegistries.ITEM.containsKey(...)`），但使用它的模板配置项 `ITEM_STRINGS` 已删除 | 死代码 |
| `StarPlan.commonSetup` / `addCreative` | 方法体为空 / 方法体全部注释 | 模板残留 |
| `StarPlan` 的 `import com.tqls.starplan.ecoextra.all.*;` | 构造器内未直接使用（`ECOExtra` 已在 `ecoextra` 包内自足） | 冗余 import |
| `GLModule.onCommonSetup` 的 javadoc | 注释仍写「管道引擎三项（pipeBidirectional/pipePassSources/pipePassBudget）」，而 `pipePassBudget` 已移除、实际 `applyEngineConfig` 快照四项 + `probeCap`/`diagLog` | 注释过时（源码侧未同步） |
| `GLDataGen` 的 javadoc | 注释称「挂点：`StarPlan` 构造器内 `GLDataGen.init(modEventBus)`」，实际调用点是 `GLModule` 构造器（`GLModule.java:53`） | 注释过时 |
| `NERegister.addLang` 的 javadoc | 注释称「本方法由 `GLDataGen.init` 在 `StarPlan` 构造器内调用」 | 同上（实际在 `GLModule` 构造器栈内） |
| 文件名不一致 | Mixin 配置 `starplan.neoecoaeaddon.mixin.json`（单数 `mixin`）与另外两份的 `.mixins.json`（复数）不同 | 命名不统一，功能正常 |
| `outInfo()` 文案 | 打印「内置MOD: NeoECO AE Addon已加载」与「兼容补丁于模组v1.0.2后移除, 暂无其他办法」，且**无条件打印**——即使未装 NEOECO、ecoextra 未实例化也照打 | 日志文本与实际模块构成不对应 |
| `mods.toml` 依赖全 optional | 8 个依赖全部 `type="optional"`，与入口软依赖守卫一致；`thunderbolt` 版本范围 `[2.0.3,3.0.0)` 上界排他 | 声明与源码一致；`⚠️ 待确认`：`thunderbolt` 上界排他是否随 3.x 发布需放宽 |
| `Java 21` toolchain 与 wrapper 9.2.1 | `build.gradle` 指定 `JavaLanguageVersion.of(21)`，`gradle-wrapper.properties` 为 `gradle-9.2.1-bin` | 构建配置细节见 [06-build-and-run.md](./06-build-and-run.md) |

### 8.3 本次重写涉及的架构级变化（相对上一版文档基线 `d37e003`）

| # | 变化 | 旧文档的说法 | 当前事实 |
| --- | --- | --- | --- |
| 1 | 入口模块实例化 | 三段 `new` 全部无条件 | `ECOExtra` / `AE2LTAddon` 分别由 `isLoaded("neoecoae")` / `isLoaded("ae2lt")` 守卫；`GLModule` 无条件；`AE2LTOverlimit` 仍注释 |
| 2 | 注册入口 | 各模块自行 `register(bus)` | `StarPlan` 构造器末尾**统一注册入口**五连 `register(modEventBus)`，且在全部 `new 模块` 之后 |
| 3 | `StarPlan.REGISTRATE` | 存在于主类 | **已移除**，迁至 `register/NERegister.REGISTRATE` |
| 4 | `GLDataGen.init` 调用点 | `StarPlan` 构造器 | `GLModule` 构造器（`GLModule.java:53`） |
| 5 | `register` 包 | 3 个「空壳、全仓零引用」 | **5 类**：`NERegister` + 4 个共享 `DeferredRegister`，**8 处 `import static` 真实引用**（GL 四件套、ae2ltaddon 两件套、ae2ltoverlimit 一件）+ 2 处 `StarPlan.CREATIVE_MODE_TABS` 静态引用 |
| 6 | `datagen/LangSink` | 不存在 | 新增 `@FunctionalInterface` 语言出口（36 行），被 `GLLangProvider`、`LTALangProvider`、`NERegister.addLang` 使用 |
| 7 | `ModuleRegistry` | （曾短暂存在） | **不存在**：提交 `1fc36a5` 引入、`16f1c77` 移除；职责由共享注册器 + 构造器内联注册取代 |
| 8 | `ae2ltaddon` | 「空壳，1 类，构造器全空，不注册任何内容」 | **15 类 / 705 行完整模块**：T1/T2/T3 特殊过载控制器方块+BE+能力注册+创造页+2 个 Mixin+语言提供者 |
| 9 | `compat` 包 / `CompatInitializer` | 存在（1 类，加载完成探测三 mod 并打日志） | **整包已删除**，全仓无 `CompatInitializer` |
| 10 | 配置 | 7 项、单一平铺 | **13 项、四段分组**（`basic` / `performance` / `debug` / `ae2ltaddon`），新增 6 个 SEO 倍率项 |
| 11 | Mixin | 1 个生效（`NEMultiBlocksMixin`） | **3 个生效**：`NEMultiBlocksMixin` + `ChannelBoostMixin` + `WirelessOverloadedControllerGridMixin` |
| 12 | `mods.toml` 依赖 | `neoecoae` / `ae2lt` 为 `required` | **全部 `optional`**（新增 `thunderbolt`、`appflux`） |
| 13 | 版本 | `1.0.3` | `1.1.3` |
| 14 | 源码规模 | 172 文件 / 21,989 行 | **188 文件 / 26,935 行**（`generallogistics` 127→127 但 22,792 行；`ae2ltaddon` 1→15） |
| 15 | 创造页数量 | 2 个 | **3 个**（新增 `starplan:ae2ltaddon`） |
| 16 | 网络包 | 11 个 | 11 个（未变） |

### 8.4 交叉索引

| 想看 | 去哪 |
| --- | --- |
| `StarPlan` / `StarPlanClient` / `StarPlanConfig` 逐个成员 | [02-core-and-registry.md](./02-core-and-registry.md) |
| `register` 五类、`LangSink`、创造页、Mixin 三份对比、mods.toml 全文 | [02-core-and-registry.md](./02-core-and-registry.md) |
| NeoECO 等级扩展的方块/物品/集成逐类分析 | [03-ecoextra.md](./03-ecoextra.md) |
| 物流网络的路由器、管道、频道、GUI、事件、管道引擎与缓存 | [04-generallogistics.md](./04-generallogistics.md) |
| AE2LT 附属（T1/T2/T3 特殊过载控制器与两个 Mixin） | [05-ae2lt-addons.md](./05-ae2lt-addons.md) |
| Gradle 配置、runData、依赖与仓库、常见问题 | [06-build-and-run.md](./06-build-and-run.md) |
