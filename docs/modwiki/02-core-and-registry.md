# 02 · 核心与注册体系

Star Plan 的模组外壳只有 3 个类（`StarPlan` / `StarPlanClient` / `StarPlanConfig`），`register` 包用 5 个类持有**全项目唯一的 `NERegistrate`** 与 4 个命名空间级 `DeferredRegister`，`datagen` 包用 1 个 `@FunctionalInterface`（`LangSink`）把语言写入能力开放给软依赖模块；这四个模块（`ecoextra` / `generallogistics` / `ae2ltaddon` / `ae2ltoverlimit`）通过 `import static` 引用同一批注册器实例，由 `StarPlan` 构造器末尾**统一注册入口**各 `register(modEventBus)` 一次。本文逐个给出完整条目，并解读 GL 的 `registry/` 五件套、三份 Mixin 配置与 `neoforge.mods.toml` 依赖声明。

本文覆盖：主类、客户端入口、COMMON 配置（四段 13 项）、`register` 包五类与 `LangSink`、注册体系（含 GL 注册五件套与 ae2ltaddon 注册两件套）、创造模式标签页、Mixin 配置三份对比、mods.toml 全文与一致性核对。
整体架构、模块职责与启动时序见 [01-overview.md](./01-overview.md)。

## 1. `StarPlan`（主类）

### `StarPlan`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.StarPlan` |
| 类型 | 模组入口（`@Mod` 主类） |
| 所在模块 | 核心 |
| 源码 | `src/main/java/com/tqls/starplan/StarPlan.java` |

**职责**：唯一的 `@Mod` 入口。在构造器内按软依赖守卫实例化功能模块、执行**统一注册入口**（把全部共享 `DeferredRegister` 绑定到 mod 总线一次）、注册 COMMON 配置、挂载生命周期与游戏事件监听器，并持有全工程共享的创造页注册器与日志器。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `MODID` | `public static final String` | 值 `"starplan"`，与 `gradle.properties` 的 `mod_id` 一致 |
| `LOGGER` | `public static final Logger` | `LogUtils.getLogger()`；被 `AE2LTAddon.LOGGER` 直接别名复用 |
| `MOD_BUS` | `public static IEventBus`（初始 `null`） | 构造器首行赋值为 `modEventBus`；`ECOExtra.MOD_BUS` 静态初始化时取值 |
| `CREATIVE_MODE_TABS` | `public static final DeferredRegister<CreativeModeTab>` | `DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID)`；被 `ae2ltaddon`（`import static`）与 GL 的 `ModCreativeTabs`（`import static`）引用为**同一实例**。当前有 2 个页登记进它：`starplan:ae2ltaddon`、`starplan:general_logistics` |

> **`REGISTRATE` 字段已从本类移除**。全项目唯一的 `NERegistrate` 现由 `register/NERegister.REGISTRATE` 持有，`ECOExtra.REGISTRATE = NERegister.REGISTRATE` 是唯一别名。旧版 `StarPlan.REGISTRATE` 及其字段注释（含末尾 `wd` 笔误）已不存在。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public StarPlan(IEventBus modEventBus, ModContainer modContainer)` | FML 按参数类型自动注入。执行顺序见下方时序表 |
| `public static ResourceLocation id(String path)` | `ResourceLocation.fromNamespaceAndPath(MODID, path)`；各模块 `id()` 的统一实现 |
| `private void commonSetup(FMLCommonSetupEvent event)` | 方法体为空（仅注释"一些通用设置代码"） |
| `private void addCreative(BuildCreativeModeTabContentsEvent event)` | 方法体全部注释掉，当前不向任何原版创造页添加物品 |
| `@SubscribeEvent public void onServerStarting(ServerStartingEvent event)` | 打印 `HELLO from server starting` |
| `public static void moduleLoaded(String moduleID)` | 打印 `{moduleID}已加载成功`；`ECOExtra`、`AE2LTAddon`、`GLModule` 构造器末尾调用（`AE2LTOverlimit` 的调用随实例化停用而失效） |
| `private void outInfo()` | 打印 6 行 ASCII 横幅日志（**无条件执行**，即使未装 NEOECO 也照打） |

**构造器内的确切执行顺序**（逐行对应源码 42–72 行）：

| 序号 | 语句 | 作用 |
| --- | --- | --- |
| 1 | `MOD_BUS = modEventBus` | 保存 mod 总线 |
| 2 | `if (ModList.get().isLoaded("neoecoae")) { new ECOExtra(...) }` | **软依赖守卫**：未装 NEOECO 时整个 ecoextra 模块不实例化 |
| 3 | `if (ModList.get().isLoaded("ae2lt")) { new AE2LTAddon(...) }` | **软依赖守卫**：未装 AE2LT 时其方块实体（继承 AE2LT 类）不会被加载 |
| 4 | `//new AE2LTOverlimit(modEventBus, modContainer);` | **已注释**（`StarPlan.java:51`）——`overlimit_crystal` 不注册 |
| 5 | `new GLModule(modEventBus, modContainer)` | **无条件**实例化（GL 常开） |
| 6 | `CREATIVE_MODE_TABS.register(modEventBus)` | ★统一注册入口第 1 项 |
| 7 | `SPBlocks.BLOCKS.register(modEventBus)` | ★统一注册入口第 2 项 |
| 8 | `SPItems.ITEMS.register(modEventBus)` | ★统一注册入口第 3 项 |
| 9 | `SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus)` | ★统一注册入口第 4 项 |
| 10 | `SPModMenuTypes.MENUS.register(modEventBus)` | ★统一注册入口第 5 项 |
| 11 | `modEventBus.addListener(this::commonSetup)` | 空实现 |
| 12 | `NeoForge.EVENT_BUS.register(this)` | 使 `@SubscribeEvent` 方法被发现 |
| 13 | `modEventBus.addListener(this::addCreative)` | 空实现 |
| 14 | `modContainer.registerConfig(ModConfig.Type.COMMON, StarPlanConfig.SPEC)` | 注册 COMMON 配置 |
| 15 | `outInfo()` | 打印横幅 |

> **统一注册入口的三条硬约束**（源码 54–55 行注释原文）：必须①集中在构造器内、②早于 `RegisterEvent`、③在全部 `new Xxx` 模块之后执行。因为各模块的静态初始化只是把 entry **登记**进共享注册器，绑定总线必须等所有模块都登记完再做一次。

**已从构造器移除的两项**：

| 项 | 旧位置 | 现位置 |
| --- | --- | --- |
| `com.tqls.starplan.compat.CompatInitializer::onLoadComplete` | `StarPlan` 构造器 | **不存在**——`compat` 整包已删除 |
| `com.tqls.starplan.generallogistics.datagen.GLDataGen.init(modEventBus)` | `StarPlan` 构造器 | `GLModule` 构造器（`GLModule.java:53`） |

**协作关系**：

- 被 FML 通过 `@Mod(StarPlan.MODID)` 实例化；
- 在软依赖守卫下实例化 `ECOExtra` / `AE2LTAddon`，无条件实例化 `GLModule`；
- 统一注册 `CREATIVE_MODE_TABS` 与 `register` 包四个共享注册器；
- 向全体子模块提供 `MODID` / `LOGGER` / `MOD_BUS` / `CREATIVE_MODE_TABS` / `id()` / `moduleLoaded()`；
- 使用 `net.neoforged.fml.ModList`、`net.neoforged.neoforge.common.NeoForge`、`net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent`、`net.neoforged.neoforge.event.server.ServerStartingEvent`。

**可观察到的冗余**：`import com.tqls.starplan.ecoextra.all.*;` 在当前构造器里未被直接使用（`ECOExtra` 已在 `ecoextra` 包内自足）。

## 2. `StarPlanClient`（客户端入口）

### `StarPlanClient`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.StarPlanClient` |
| 类型 | 模组入口（客户端专属 `@Mod`） |
| 所在模块 | 核心 |
| 源码 | `src/main/java/com/tqls/starplan/StarPlanClient.java` |

**职责**：仅在物理客户端加载的第二个 `@Mod` 入口。在 `isLoaded("neoecoae")` 守卫下触发 ecoextra 的客户端注册（附加模型）与客户端初始化（延迟元件模型注册），并把 NeoForge 的通用配置界面挂到本模组上。

**类注解**：

| 注解 | 参数 | 含义 |
| --- | --- | --- |
| `@Mod` | `value = StarPlan.MODID, dist = Dist.CLIENT` | 只在客户端实例化 |
| `@EventBusSubscriber` | `modid = StarPlan.MODID, value = Dist.CLIENT` | 类内 `@SubscribeEvent` 静态方法自动订阅 mod 总线，且仅客户端 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public StarPlanClient(ModContainer container)` | 构造器（FML 注入 `ModContainer`）：`isLoaded("neoecoae")` 时 `ECOEClient.register(container)`；随后无条件 `container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new)` |
| `static void onClientSetup(FMLClientSetupEvent event)` | `@SubscribeEvent`；`isLoaded("neoecoae")` 时调用 `ECOEClient.onClientSetup()` |

**两个 ECOEClient 调用的实际动作**（`src/main/java/com/tqls/starplan/ecoextra/client/ECOEClient.java`）：

| 调用点 | `ECOEClient` 方法 | 实际执行 |
| --- | --- | --- |
| 构造器 | `register(ModContainer container)` | `NEEExtraModels.register()` + `container.getEventBus().addListener(NEEExtraModels::onRegisterExtraModels)`（把 L13/L18/L24/L31 的计算线缆与计算元件模型登记到 NeoECO） |
| `FMLClientSetupEvent` | `onClientSetup()` | `ECOECellModels.runDeferredRegistration()` |

**配置界面**：`IConfigScreenFactory` → `ConfigurationScreen::new`，即 NeoForge 自带的通用配置界面。配置项显示名由 `StarPlanConfig` 的 `.translation("starplan.config.<键>")` 指定，说明文字由 lang 的 `<translationKey>.tooltip` 提供（缺失时回退 comment 英文）。

**协作关系**：依赖 `ecoextra.client.ECOEClient`；与 `StarPlan` 无构造期调用关系（两者由 FML 分别实例化）。客户端侧另有 `ecoextra.client.all.NEEExtraModels`，由 `ECOEClient.register` 通过 `container.getEventBus()` 显式挂载（不再用 `@EventBusSubscriber` 注解）。

## 3. `StarPlanConfig`

### `StarPlanConfig`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.StarPlanConfig` |
| 类型 | 配置定义类（`ModConfigSpec`） |
| 所在模块 | 核心 |
| 源码 | `src/main/java/com/tqls/starplan/StarPlanConfig.java` |

**职责**：定义模组唯一的 COMMON 配置规格（写入 `config/starplan-common.toml`）。类注释首行仍是模板原文（`// An example config class. ...`），但配置项已全部换成 GL 管道引擎、全局调试开关与 ae2ltaddon 频道倍率；原模板四项（`logDirtBlock` / `magicNumber` / `magicNumberIntroduction` / `items`）已删除。共 **13 个配置项，分四段**。

**四段分组结构**（`BUILDER.push(...)` / `BUILDER.pop()`，提交 `94fbd13` 引入前三段，`ae2ltaddon` 段为后续新增）：

| 段序号 | `push` 键 | 中文含义 | 含配置项 |
| --- | --- | --- | --- |
| 1 | `basic` | 基础（玩法相关） | `pipeBidirectional`、`pipePassSources` |
| 2 | `performance` | 性能调参（探针量 / 引擎间隔 / 角色分表批量） | `pipeProbeCap`、`pipeActiveInterval`、`pipeRoleTableBatchN` |
| 3 | `debug` | 调试（调试模式 + 管道诊断日志） | `pipeDiagLog`、`debug` |
| 4 | `ae2ltaddon` | 特殊过载 ME 控制器（T1/T2/T3）倍率 | `channelMultiplierT1..T3`、`aeMultiplierT1..T3` |

四段之间以 `static { BUILDER.pop(); BUILDER.push("..."); }` 块切换，末尾 `static { BUILDER.pop(); }` 收尾后再 `BUILDER.build()`。段标题在游戏内配置界面由 `getLevelTranslationKey(路径)` 取翻译。

**字段与方法**：

| 字段 / 方法 | 类型 | 定义方式（`define` 实参） | 说明 |
| --- | --- | --- | --- |
| `BUILDER` | `private static final ModConfigSpec.Builder` | `new ModConfigSpec.Builder()` | 构建器 |
| `PIPE_BIDIRECTIONAL` | `public static final ModConfigSpec.BooleanValue` | `.define("pipeBidirectional", true)` | 键 `pipeBidirectional`，默认 `true`。对抽语义：`true`=旧玩法双向对抽（抽取面可互推、允许拔河）；`false`=strict 单向（抽取面只出不进） |
| `PIPE_PASS_SOURCES` | `public static final ModConfigSpec.IntValue` | `.defineInRange("pipePassSources", 8, 1, 256)` | 键 `pipePassSources`，默认 `8`，范围 `[1,256]`。每 pass 最多处理的抽取源数量（round-robin 未跑完的源顺延下一 pass） |
| `PIPE_PROBE_CAP` | `public static final ModConfigSpec.IntValue` | `.defineInRange("pipeProbeCap", 1024, 64, 67108864)` | 键 `pipeProbeCap`，默认 `1024`，范围 `[64,67108864]`。探针量上限 = 单 pass 最大搬运量（吞吐 = `min(探针量, 源供给, 目标空位) / 间隔`）；javadoc 强调"它不是性能参数，是吞吐上限" |
| `PIPE_ACTIVE_INTERVAL` | `public static final ModConfigSpec.IntValue` | `.defineInRange("pipeActiveInterval", 4, 1, 20)` | 键 `pipeActiveInterval`，默认 `4`，范围 `[1,20]`。有动作时两次 pass 之间的 tick 间隔；吞吐与间隔成反比（4=保守 200ms，2=推荐 100ms，1=激进 50ms） |
| `PIPE_ROLE_TABLE_BATCH_N` | `public static final ModConfigSpec.IntValue` | `.defineInRange("pipeRoleTableBatchN", 64, 8, 256)` | 键 `pipeRoleTableBatchN`，默认 `64`，范围 `[8,256]`。P3-2 角色分表分帧构建的单 tick 处理量基准 N；实际上限按资源系数分配（物品 N / 流体 1.5N / 化学 1.5N / 能量 3N）。N 是"上限"而非固定批量——不足则提前结束，建完即停。comment 含 `WARNING: non-professionals should NOT modify this value.` |
| `PIPE_DIAG_LOG` | `public static final ModConfigSpec.BooleanValue` | `.define("pipeDiagLog", true)` | 键 `pipeDiagLog`，默认 `true`。管道引擎诊断日志（`[GL diag] ...`）独立开关，**需与全局 `debug` 同时为 `true` 才输出**（诊断日志曾占 debug.log 98%、每小时 113MB） |
| `DEBUG_FORCE_SELF_BAR` | `public static final ModConfigSpec.BooleanValue` | `.define("debug", false)` | **字段名与 TOML 键不一致**：Java 字段名是 `DEBUG_FORCE_SELF_BAR`，但它 define 的键是 `"debug"`，是**全项目共用的全局调试开关**。默认 `false`。`true`=自研能量条恒显示（与 Mekanism 条并存对比），并允许诊断日志；`false`=正常策略。判断"debug 是否开启"必须用 `StarPlanConfig.DEBUG_FORCE_SELF_BAR.get()` |
| `SEO_CHANNEL_MULT_T1` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("channelMultiplierT1", 2.0, 1.0, 1024.0)` | 键 `channelMultiplierT1`，默认 `2.0`。T1 特殊过载控制器对网络内普通过载控制器的频道倍率 |
| `SEO_CHANNEL_MULT_T2` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("channelMultiplierT2", 4.0, 1.0, 1024.0)` | 键 `channelMultiplierT2`，默认 `4.0`。T2 频道倍率 |
| `SEO_CHANNEL_MULT_T3` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("channelMultiplierT3", 8.0, 1.0, 1024.0)` | 键 `channelMultiplierT3`，默认 `8.0`。T3 频道倍率 |
| `SEO_AE_MULT_T1` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("aeMultiplierT1", 2.0, 1.0, 1024.0)` | 键 `aeMultiplierT1`，默认 `2.0`。T1 被动 AE 充能速率倍率（速率非容量） |
| `SEO_AE_MULT_T2` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("aeMultiplierT2", 4.0, 1.0, 1024.0)` | 键 `aeMultiplierT2`，默认 `4.0`。T2 充能速率倍率 |
| `SEO_AE_MULT_T3` | `public static final ModConfigSpec.DoubleValue` | `.defineInRange("aeMultiplierT3", 7.0, 1.0, 1024.0)` | 键 `aeMultiplierT3`，默认 `7.0`。T3 充能速率倍率（comment 明确"Default 7x, intentionally below the 8x channel multiplier"） |
| `SPEC` | `public static final ModConfigSpec` | `BUILDER.build()` | 由 `StarPlan` 构造器传给 `registerConfig`；**public 化**：`GLModule` 的 `ModConfigEvent.Reloading` 监听按 `evt.getConfig().getSpec() == StarPlanConfig.SPEC` 判等过滤 |
| `private static boolean validateItemName(final Object obj)` | — | — | `obj instanceof String itemName && BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(itemName))`。**死代码**：唯一调用方（模板配置项 `ITEM_STRINGS`）已删除 |

**注释中记录的配置沿革**（源码逐条可查）：

- 12–14 行：`GL_ENABLED` 死配置已删除（"步骤 4.8（X23）"）——"GLModule 构造器无条件注册（GL 常开是既成事实），配置项从未被读取。注意：Toml 文件里的 `generallogistics.enabled` 旧键由 NeoForge 静默忽略，无需迁移"。
- 47–51 行：原 `pipePassBudget`（每 pass 物品数量上限）已移除——"A+C 改造 + 聚合 handler 修复后，单次搬运量由「目标真实空位」决定，数量预算失去防失真作用，只剩防 TPS 尖峰——改用硬编码 4ms 时间预算（`PipeTransferHandler.PASS_TIME_BUDGET_NS`），无需玩家调参。老存档的 `pipePassBudget` 键会被 NeoForge 报「未知配置项」警告，不影响运行"。
- 53 行起："---- 吞吐调参（2026-11-15，借鉴 Pipez 的升级系统）----"，新增 `PIPE_PROBE_CAP` / `PIPE_ROLE_TABLE_BATCH_N`。
- 17–19 行：2026-11-23 起每项都用 `.translation("starplan.config.<键>")` 指定游戏内显示名，说明文字由 `<translationKey>.tooltip` 提供，`comment` 保留英文作兜底。

**配置读取点（全仓实测）**：

| 读取方 | 读取项 |
| --- | --- |
| `logic/PipeTransferHandler.java:229-238`（`applyEngineConfig()`） | `PIPE_PASS_SOURCES` / `PIPE_PROBE_CAP` / `PIPE_ACTIVE_INTERVAL` / `PIPE_BIDIRECTIONAL`；并计算 `diagLogOn = DEBUG_FORCE_SELF_BAR && PIPE_DIAG_LOG`、`CapabilityCache.setVerbose(DEBUG_FORCE_SELF_BAR)` |
| `blockentity/RouterTileEntity.java:616`、`blockentity/RouterEnergyTileEntity.java:332` | `PIPE_ROLE_TABLE_BATCH_N`（两处均 `Math.max(8, ...)` 兜底） |
| `client/gui/PipeScreen.java:159`、`RouterScreen.java:194/214`、`UniversalPipeScreen.java:165`、`WirelessChannelScreen.java:195` | `DEBUG_FORCE_SELF_BAR`（过滤模式按钮的 debug 门禁 + 传输模式数量） |
| `compat/jade/RouterNetworkTooltip.java:61/78` | `DEBUG_FORCE_SELF_BAR`（诊断行与能量条策略） |
| `ae2ltaddon/blockentity/SEOControllerBlockEntity.java:69-74` | `SEO_CHANNEL_MULT_T1..T3`（`cfgChannelT1..T3`）、`SEO_AE_MULT_T1..T3`（`cfgAeT1..T3`） |

客户端配置界面由 `StarPlanClient` 的 `IConfigScreenFactory` 提供。

## 4. `register` 包（共享注册器与语言桥）

`register` 包共 5 个类，合计 147 行。它的存在意义是：**让 `starplan` 命名空间下只有一份 `NERegistrate` 与四个 `DeferredRegister` 实例**，各模块 `import static` 引用同一实例并各自登记 entry，绑定总线由 `StarPlan` 构造器统一发起一次。

### 4.1 使用范围分类（按模块是否硬依赖 NEOECO）

`NERegister` 的类 Javadoc 明确按「硬依赖 NEOECO」与「不硬依赖」两类给出不同规则——**这是条件性规则，不是无条件禁令**：

| 模块类别 | 代表模块 | 能否用 `NERegister.REGISTRATE` 注册 | 能做什么 |
| --- | --- | --- | --- |
| **硬依赖 NEOECO** | `ecoextra` | ✅ **可以，且是主力注册器** | 正常 `.item(...)` / `.blockEntityBlockLinked(...)` / `.defaultCreativeTab(...)` 等；`ecoextra` 的方块、物品、BE、创造页全部经它注册，不受任何限制 |
| **不硬依赖 NEOECO** | `generallogistics`、`ae2ltaddon`、`ae2ltoverlimit` | ❌ **禁止触碰** | ✅ 只允许 `NERegister.addLang(Consumer<LangSink>)` 写语言；注册走共享 `DeferredRegister` |

禁止软依赖模块触碰 `REGISTRATE` 的两条原因（Javadoc 原文）：①`REGISTRATE` 是 NEOECO 类型，未装 NEOECO 时 `NERegister` 类根本无法安全初始化；②这类模块的注册应统一走 `register` 包的共享 `DeferredRegister`，绕过它改用 Registrate 会形成第二套注册机制，破坏既有体系。

**Javadoc 的原文一句话**：「软依赖模块只借本类『写语言』，别借它『注册』；硬依赖模块（ecoextra）本来就该用它注册。」

### `NERegister`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.register.NERegister` |
| 类型 | 注册器持有类 + 语言桥接 |
| 所在模块 | `register` |
| 源码 | `src/main/java/com/tqls/starplan/register/NERegister.java` |

**职责**：持有全项目唯一的 `NERegistrate` 实例，并把它包装成 `addLang(Consumer<LangSink>)` 一个入口，让不硬依赖 NEOECO 的模块也能往 `assets/starplan/lang/en_us.json` 追加语言条目，而模块源码零 `cn.dancingsnow.neoecoae` / `com.tterrag.registrate` import。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `REGISTRATE` | `public static final NERegistrate` | `NERegistrate.create(MODID)`，命名空间 `starplan`。**全项目唯一实例**；`ECOExtra.REGISTRATE` 直接指向它 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void addLang(Consumer<LangSink> consumer)` | `REGISTRATE.addDataGenerator(ProviderType.LANG, (RegistrateLangProvider provider) -> consumer.accept(provider::add))`。把 Registrate 的 LANG provider 适配成 `LangSink` 出口 |

**`addLang` 的实现要点**（Javadoc 记录的四条）：

1. **为什么需要桥接**：`en_us.json` 只有一份，由 Registrate 的 LANG provider 持有（ecoextra 的 `.lang()` 条目绑在注册链上，无法单独导出）。软依赖模块若自建 `LanguageProvider` 会写同一路径，而 `DataGenerator` 判重只看 provider 名、不看路径 → 两个 provider 都能注册成功、**后写静默覆盖先写**，GL 的 138 条会被吞掉。所以只能往已有的那一个追加。
2. **为什么不直接让模块调 Registrate**：那会让模块源码 import `com.tterrag.registrate` 与 `neoecoae` 的类型。本方法把依赖收敛到 `register` 包这一处，模块侧只用 `LangSink` 抽象出口。
3. **时序约束**：`addDataGenerator` 必须在 Registrate 根 provider 构造前调用，否则 `AbstractRegistrate.addDataGenerator` 抛 `IllegalStateException("Cannot add data generator after construction of root generator")`。
4. **泛型注意**：`addDataGenerator` 的形参是 `NonNullConsumer<? extends T>`，通配符下 lambda 无法推断参数类型，因此此处**显式标注** `RegistrateLangProvider`。

**软依赖模块的使用三步**（Javadoc）：

1. 模块内定义语言提供者，签名用 `LangSink`，方法体只用 `sink.add(key, value)`；
2. 在模块入口（构造器内）调用，且**必须**置于 `ModList.get().isLoaded("neoecoae")` 守卫内；
3. **不要**自建 `DeferredRegister` / `LanguageProvider` 去写 `en_us.json`（双 writer 静默覆盖）。

**实际调用方（全仓实测 2 处）**：

| 调用点 | 守卫 | 语言提供者 |
| --- | --- | --- |
| `generallogistics/datagen/GLDataGen.java:47` | `isLoaded("neoecoae")` | `GLLangProvider::accept`（GL 的方块/物品/GUI/消息/配置/Jade 条目） |
| `ae2ltaddon/AE2LTAddon.java:49` | `isLoaded("neoecoae")` | `LTALangProvider::accept`（3 条特殊过载控制器方块名） |

**协作关系**：被 `ECOExtra`（取 `REGISTRATE` 值）、`GLDataGen`、`AE2LTAddon` 引用；内部依赖 `datagen/LangSink`、`com.tterrag.registrate.providers.ProviderType`、`RegistrateLangProvider`、`cn.dancingsnow.neoecoae.registration.NERegistrate`。

### 4.2 四个共享 `DeferredRegister` 容器

四个类形态一致：只有一个 `public static final` 注册器字段，无方法。

### `SPBlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.register.SPBlocks` |
| 类型 | 注册器容器 |
| 所在模块 | `register` |
| 源码 | `src/main/java/com/tqls/starplan/register/SPBlocks.java` |

**职责**：全工程共享的方块注册器。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `BLOCKS` | `public static final DeferredRegister.Blocks` | `DeferredRegister.createBlocks(StarPlan.MODID)`（字段名为复数 `BLOCKS`，旧版的单数 `BLOCK` 已改名） |

**关键方法**：无。

**协作关系**：被 GL 的 `ModBlocks`（`import static com.tqls.starplan.register.SPBlocks.BLOCKS`）与 `ae2ltaddon` 的 `ModABlocks` 引用；绑定总线在 `StarPlan.java:57`。

### `SPItems`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.register.SPItems` |
| 类型 | 注册器容器 |
| 所在模块 | `register` |
| 源码 | `src/main/java/com/tqls/starplan/register/SPItems.java` |

**职责**：全工程共享的物品注册器。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `ITEMS` | `public static final DeferredRegister.Items` | `DeferredRegister.createItems(StarPlan.MODID)` |

**关键方法**：无。

**协作关系**：被 GL 的 `ModItems`、`ae2ltaddon` 的 `ModABlocks`（BlockItem）、`ae2ltoverlimit` 的 `ModItems`（`ITEMS.registerItem("overlimit_crystal", ...)`）引用；绑定总线在 `StarPlan.java:58`。

### `SPBlockEntities`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.register.SPBlockEntities` |
| 类型 | 注册器容器 |
| 所在模块 | `register` |
| 源码 | `src/main/java/com/tqls/starplan/register/SPBlockEntities.java` |

**职责**：全工程共享的方块实体注册器。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `BLOCK_ENTITY_TYPES` | `public static final DeferredRegister<BlockEntityType<?>>` | `DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, StarPlan.MODID)` |

**关键方法**：无。

**协作关系**：被 GL 的 `ModBlockEntities` 与 `ae2ltaddon` 的 `ModABlockEntities` 引用；绑定总线在 `StarPlan.java:59`。

### `SPModMenuTypes`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.register.SPModMenuTypes` |
| 类型 | 注册器容器 |
| 所在模块 | `register` |
| 源码 | `src/main/java/com/tqls/starplan/register/SPModMenuTypes.java` |

**职责**：全工程共享的菜单类型注册器（提交 `16f1c77` 新增，旧版无此类）。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `MENUS` | `public static final DeferredRegister<MenuType<?>>` | `DeferredRegister.create(Registries.MENU, StarPlan.MODID)` |

**关键方法**：无。

**协作关系**：被 GL 的 `ModMenuTypes` 引用；绑定总线在 `StarPlan.java:60`。

### 4.3 `datagen/LangSink`

### `LangSink`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.datagen.LangSink` |
| 类型 | 函数式接口（语言写入出口抽象） |
| 所在模块 | `datagen` |
| 源码 | `src/main/java/com/tqls/starplan/datagen/LangSink.java` |

**职责**：单方法 `@FunctionalInterface` 出口，把「往 en_us.json 追加一条翻译」这一个能力抽象出来，使软依赖模块在**零 `neoecoae` / `registrate` import** 的前提下也能写语言。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `void add(String key, String value)` | 追加一条翻译。语义与 `LanguageProvider.add(String, String)` 一致：同一 key 重复 add 会由底层 provider 抛 `IllegalStateException`（重复键属代码错误，应暴露而非静默覆盖） |

**为什么用接口而不是直接用 Registrate**（类注释原文要点）：Registrate 的 LANG provider 由 ecoextra 侧持有（`NERegister.REGISTRATE` 实为 neoecoae 的 `NERegistrate`）。若模块直接引用 `RegistrateLangProvider`，其源码就绑死了 registrate + neoecoae 的类。本接口把这层依赖收敛成「一个只有 add 方法的出口」。

**实现方与消费方**：

| 角色 | 类 | 说明 |
| --- | --- | --- |
| 适配方 | `register/NERegister.addLang(...)` | `(RegistrateLangProvider provider) -> consumer.accept(provider::add)`，把 `provider::add` 适配成 `LangSink` |
| 提供者 1 | `generallogistics/datagen/GLLangProvider.accept(LangSink provider)` | GL 的英文条目（方块/物品/GUI/消息/tooltip/配置/Jade） |
| 提供者 2 | `ae2ltaddon/datagen/LTALangProvider.accept(LangSink provider)` | 3 条特殊过载控制器方块名 |

**单一 writer 保证**：`NERegister.addLang` 每次调用都从「当前唯一活跃的 Registrate 实例」现取 provider，因此永远只有一个 sink、一份输出，不会出现双 writer。

## 5. 注册体系

### 5.1 注册机制的分工

| 机制 | 类 / 实例 | 命名空间 | 承载内容 |
| --- | --- | --- | --- |
| `NERegistrate` | `register/NERegister.REGISTRATE`（`ECOExtra.REGISTRATE` 同实例） | `starplan` | ecoextra 的方块、物品、方块实体、ECO 等级、创造页、语言与配方 |
| `DeferredRegister`（共享四件套） | `SPBlocks.BLOCKS` / `SPItems.ITEMS` / `SPBlockEntities.BLOCK_ENTITY_TYPES` / `SPModMenuTypes.MENUS` | `starplan` | GL 的 8 方块 + 12 物品 + 8 方块实体 + 5 菜单；`ae2ltaddon` 的 3 方块 + 3 BlockItem + 3 方块实体；`ae2ltoverlimit` 的 1 物品（未触发） |
| `DeferredRegister`（创造页） | `StarPlan.CREATIVE_MODE_TABS` | `starplan` | GL 的 `general_logistics` 页、`ae2ltaddon` 的 `ae2ltaddon` 页 |
| 自定义 `Registry` | `NEERegistries.ECO_TIER` | `starplan` | 注册表键 `starplan:eco_tier`，`IECOTier` 元素（`sync(true).maxId(256)`） |

> 旧版 `ae2ltaddon` 曾是空壳、`register` 三件套「全仓零引用」；现状是 `register` 包 **5 类、8 处 `import static ...register.*` 真实引用**（GL 四件套、ae2ltaddon 两件套、ae2ltoverlimit 一件），另有两处 `import static com.tqls.starplan.StarPlan.CREATIVE_MODE_TABS`（`AE2LTAddon` 与 GL `ModCreativeTabs`）。`ModuleRegistry` 类**不存在**（提交 `1fc36a5` 引入、`16f1c77` 移除，职责由共享注册器 + 构造器内联注册取代）。

### 5.2 注册事件的时序关系

```mermaid
sequenceDiagram
    autonumber
    participant Ctor as StarPlan 构造器
    participant Mod as 各模块构造器
    participant DR as register 包共享 DeferredRegister
    participant Bus as mod 事件总线
    participant Reg as Registries 注册表

    Ctor->>Mod: isLoaded(neoecoae) → new ECOExtra
    Mod->>Mod: NEEBlocks/NEEItems/NEEBlockEntities 静态块登记进 NERegistrate
    Ctor->>Mod: isLoaded(ae2lt) → new AE2LTAddon
    Mod->>DR: ModABlocks.register() / ModABlockEntities.register()（登记 entry）
    Mod->>Bus: 静态块向 CREATIVE_MODE_TABS 登记 ae2ltaddon 页
    Ctor->>Mod: new GLModule（无条件）
    Mod->>DR: ModBlocks/ModItems/ModBlockEntities/ModMenuTypes/ModCreativeTabs.init()（登记 entry）
    Mod->>DR: ModCreativeTabs 向 CREATIVE_MODE_TABS 登记 general_logistics 页

    Note over Ctor: 全部模块已实例化，entry 已登记完毕

    Ctor->>Bus: ★统一注册入口：CREATIVE_MODE_TABS / SPBlocks / SPItems / SPBlockEntities / SPModMenuTypes 各 register(bus) 一次

    Note over Ctor,Reg: 以上全部发生在 RegisterEvent 之前

    Reg->>DR: RegisterEvent 触发，逐个 bind DeferredHolder

    Note over Reg: NewRegistryEvent 另行注册 starplan:eco_tier（NEERegistries.ECO_TIER）
```

### 5.3 `ecoextra` 的注册实现（`NERegistrate`）

`ecoextra` 不使用 `DeferredRegister`，全部走 `ECOExtra.REGISTRATE`（即 `NERegister.REGISTRATE`）。注册类清单（逐个条目见 [03-ecoextra.md](./03-ecoextra.md)）：

| 类 | 内容 |
| --- | --- |
| `NEECreativeTabs` | 创造页 `starplan:main`，标题 lang 键 `itemGroup.starplan.main`（"Neo ECO AE Addon"），图标 `NEEBlocks.STORAGE_SYSTEM_L31.asStack()` |
| `NEEBlocks` | 8 类方块 × 4 等级 = 32 个 `BlockEntry`（`storage_system_*`、`energy_cell_*`、`computation_system_*`、`computation_threading_core_*`、`computation_parallel_core_*`、`computation_cooling_controller_*`、`crafting_system_*`、`crafting_parallel_core_*`） |
| `NEEItems` | 名称前缀 `eco_` 的物品：`eco_cell_component_{1g,4g,16g,64g}`、`eco_item_storage_cell_{1g..64g}`、`eco_bulk_item_cell_{1g..64g}`、`eco_fluid_storage_cell_{1g..64g}`、`eco_computation_cell_l{13,18,24,31}` |
| `NEEBlockEntities` | 通过 `REGISTRATE.blockEntityBlockLinked(...)` / `REGISTRATE.tierBlockEntityBlockLinked(...)` 注册，与 `NEEBlocks` 一对一绑定 |
| `NEEECOTiers` | `REGISTRATE.ecoTier("l13"/"l18"/"l24"/"l31", ...).register()`，继承 NeoECO 的 `NEEcoTiers` |
| `NEERegistries` | 自定义注册表 `starplan:eco_tier`（`new RegistryBuilder<>(Keys.ECO_TIER).sync(true).maxId(256).create()`），由 `ECOExtra.newRegistrate(NewRegistryEvent)` 注册 |
| `NEEMultiBlocks` | 12 个 `MultiBlockDefinition`（三子系统 × 四等级），经 `NEMultiBlocksMixin` 注入 |
| `NEETooltips` | `NeoForge.EVENT_BUS.addListener(NEETooltips::register)` 挂载的 tooltip 注册 |

`ECOExtra`、`NEECreativeTabs`、`NEEECOTiers`、`NEEItems.register()`、`NEEBlocks.register()`、`NEEBlockEntities.register()` 中的多数 `register()` 方法**方法体为空**——真正的注册发生在各类的静态块（`static { ... }`）里，`ECOExtra` 构造器调用这些方法只为触发类初始化。

### 5.4 `generallogistics` 的注册实现（`registry/` 五件套）

GL 的五个注册类由 `GLModule` 构造器依次调用 `init()` 触发静态初始化（`GLModule.java:48-52`），entry 在静态初始化时登记进共享注册器；**绑定总线由 `StarPlan` 构造器统一发起**。五个类全部为 `final` + 私有构造的工具类形态，每个类末尾都有一个**空的** `public static void init() {}`（仅用于触发类初始化，注释原文："仅触发本类静态初始化（entry 已登记进 DeferredRegister）；绑定总线由 StarPlan 构造器统一负责"）。

### `ModBlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.registry.ModBlocks` |
| 类型 | 注册器实现 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/registry/ModBlocks.java` |

**职责**：把 GL 的 8 个方块登记进 `SPBlocks.BLOCKS`（`starplan` 命名空间）。类注释记录约定："方块/物品/方块实体须同 ns、同 path"。

**关键字段**（`import static com.tqls.starplan.register.SPBlocks.BLOCKS`）：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `ITEM_PIPE` | `DeferredBlock<ItemPipeBlock>` | `item_pipe` |
| `FLUID_PIPE` | `DeferredBlock<FluidPipeBlock>` | `fluid_pipe` |
| `GAS_PIPE` | `DeferredBlock<GasPipeBlock>` | `gas_pipe` |
| `UNIVERSAL_PIPE` | `DeferredBlock<UniversalPipeBlock>` | `universal_pipe` |
| `ROUTER` | `DeferredBlock<RouterBlock>` | `router` |
| `ENERGY_ROUTER` | `DeferredBlock<RouterEnergyBlock>` | `energy_router` |
| `WIRELESS_CONNECTOR` | `DeferredBlock<WirelessConnectorBlock>` | `wireless_connector` |
| `WIRELESS_MANAGER` | `DeferredBlock<WirelessManagerBlock>` | `wireless_manager` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void init()` | 空方法，仅触发类初始化 |

### `ModItems`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.registry.ModItems` |
| 类型 | 注册器实现 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/registry/ModItems.java` |

**职责**：把 8 个 BlockItem（同 ns/path 对齐方块）与 4 个独立物品登记进 `SPItems.ITEMS`。

**关键字段**（`import static com.tqls.starplan.register.SPItems.ITEMS`）：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `ITEM_PIPE_ITEM` … `WIRELESS_MANAGER_ITEM` | `DeferredItem<BlockItem>` ×8 | `item_pipe`、`fluid_pipe`、`gas_pipe`、`universal_pipe`、`router`、`energy_router`、`wireless_connector`、`wireless_manager`（均为 `() -> new BlockItem(ModBlocks.XXX.get(), new Item.Properties())`） |
| `WRENCH` | `DeferredItem<WrenchItem>` | `wrench` |
| `GHOST_WRENCH` | `DeferredItem<GhostWrenchItem>` | `ghost_wrench` |
| `LOGISTICS_CORE` | `DeferredItem<LogisticsCoreItem>` | `logistics_core` |
| `FACTORY_WRENCH` | `DeferredItem<FactoryWrenchItem>` | `factory_wrench` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void init()` | 空方法，仅触发类初始化 |

### `ModBlockEntities`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.registry.ModBlockEntities` |
| 类型 | 注册器实现 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/registry/ModBlockEntities.java` |

**职责**：把 8 个 `BlockEntityType` 登记进 `SPBlockEntities.BLOCK_ENTITY_TYPES`，每个 builder 仅绑定自身方块。带真实类型构造器的 BE（Router 等）在 lambda 内用**限定名自引用**（类注释：JLS 禁止字段初始化器 lambda 里的简单名自引用）。

**关键字段**（`import static com.tqls.starplan.register.SPBlockEntities.BLOCK_ENTITY_TYPES`）：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `ITEM_PIPE_BE` … `UNIVERSAL_PIPE_BE` | `DeferredHolder<BlockEntityType<?>, BlockEntityType<XxxPipeTileEntity>>` ×4 | `item_pipe`、`fluid_pipe`、`gas_pipe`、`universal_pipe`（`BlockEntityType.Builder.of(XxxTileEntity::new, ModBlocks.XXX.get()).build(null)`） |
| `ROUTER_BE` | `DeferredHolder<BlockEntityType<?>, BlockEntityType<RouterTileEntity>>` | `router`（lambda 内 `(pos, state) -> new RouterTileEntity(ModBlockEntities.ROUTER_BE.get(), pos, state)`） |
| `ENERGY_ROUTER_BE` | 同上 | `energy_router`（同限定名自引用模式） |
| `WIRELESS_CONNECTOR_BE` | 同上 | `wireless_connector` |
| `WIRELESS_MANAGER_BE` | 同上 | `wireless_manager` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void init()` | 空方法，仅触发类初始化 |

### `ModMenuTypes`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.registry.ModMenuTypes` |
| 类型 | 注册器实现 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/registry/ModMenuTypes.java` |

**职责**：把 5 个菜单类型登记进 `SPModMenuTypes.MENUS`（复用各 Menu 类自带的 `TYPE` 常量）。

**关键字段**（`import static com.tqls.starplan.register.SPModMenuTypes.MENUS`）：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `MENU_PIPE` | `DeferredHolder<MenuType<?>, MenuType<?>>` | `pipe`（`() -> PipeMenu.TYPE`） |
| `MENU_ROUTER` | 同上 | `router`（`RouterMenu.TYPE`） |
| `MENU_UNIVERSAL_PIPE` | 同上 | `universal_pipe`（`UniversalPipeMenu.TYPE`） |
| `MENU_WIRELESS_CONNECTOR` | 同上 | `wireless_connector`（`WirelessConnectorMenu.TYPE`） |
| `MENU_WIRELESS_CHANNEL` | 同上 | `wireless_channel`（`WirelessChannelMenu.TYPE`） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void init()` | 空方法，仅触发类初始化 |

### `ModCreativeTabs`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.generallogistics.registry.ModCreativeTabs` |
| 类型 | 注册器实现 |
| 所在模块 | `generallogistics` |
| 源码 | `src/main/java/com/tqls/starplan/generallogistics/registry/ModCreativeTabs.java` |

**职责**：把 GL 创造页登记进 `StarPlan.CREATIVE_MODE_TABS`（`import static com.tqls.starplan.StarPlan.CREATIVE_MODE_TABS`，**不再自建注册器**）。字段初始化器 lambda 里自引用其它类的字段必须用限定名（`ModItems.XXX`）。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `GL_CREATIVE_TAB` | `DeferredHolder<CreativeModeTab, CreativeModeTab>` | 注册名 `general_logistics`，明细见 § 6 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void init()` | 空方法，仅触发类初始化 |

`GLModule` 类注释记录了一条硬约束：**注册必须在构造器内完成，不能放进 `commonSetup.enqueueWork`**，否则 `RegisterEvent` 已跑完导致注册失败（旧版由此冻结崩溃）。逐项细节见 [04-generallogistics.md](./04-generallogistics.md)。

### 5.5 `ae2ltaddon` 的注册实现（`registry/` 两件套）

### `ModABlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.registry.ModABlocks` |
| 类型 | 注册器实现 |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/registry/ModABlocks.java` |

**职责**：把三档特殊过载 ME 控制器方块与对应 BlockItem 登记进共享注册器。类注释明确"复用 StarPlan 的共享方块注册器 `SPBlocks.BLOCKS`（只由 ae2ltaddon 注册一次，避免重复注册崩溃）。BlockItem 注册进 StarPlan 自己的物品注册器，保持 `starplan:` 命名空间"。

**关键字段**（`import static` 引入 `SPBlocks.BLOCKS` 与 `SPItems.ITEMS`）：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `SPECIAL_OVERLOADED_CONTROLLER_T1` | `DeferredBlock<T1SEOControllerBlock>` | `special_overloaded_controller_t1` |
| `SPECIAL_OVERLOADED_CONTROLLER_T2` | `DeferredBlock<T2SEOControllerBlock>` | `special_overloaded_controller_t2` |
| `SPECIAL_OVERLOADED_CONTROLLER_T3` | `DeferredBlock<T3SEOControllerBlock>` | `special_overloaded_controller_t3` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> sup)` | 一次调用同时登记方块与 BlockItem（`ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()))`） |
| `public static void register()` | 空方法，仅触发静态初始化（注释："实际 `register(modEventBus)` 由 `AE2LTAddon` 统一发起"——准确说是由 `StarPlan` 构造器统一发起） |

### `ModABlockEntities`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities` |
| 类型 | 注册器实现 |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/registry/ModABlockEntities.java` |

**职责**：把三档控制器的 `BlockEntityType` 登记进 `SPBlockEntities.BLOCK_ENTITY_TYPES`（`import static`）。

**关键字段**：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `SPECIAL_OVERLOADED_CONTROLLER_T1` | `DeferredHolder<BlockEntityType<?>, BlockEntityType<T1SEOControllerBlockEntity>>` | `special_overloaded_controller_t1` |
| `SPECIAL_OVERLOADED_CONTROLLER_T2` | 同上 | `special_overloaded_controller_t2` |
| `SPECIAL_OVERLOADED_CONTROLLER_T3` | 同上 | `special_overloaded_controller_t3` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void register()` | 空方法，仅触发静态初始化 |

> 注意：方块字段与方块实体字段**同名**（`SPECIAL_OVERLOADED_CONTROLLER_T1` 在 `ModABlocks` 与 `ModABlockEntities` 中各有一个），因此 `AE2LTAddon` 里必须用类名限定（`ModABlockEntities.SPECIAL_OVERLOADED_CONTROLLER_T1.get()`）。

### 5.6 `ae2ltoverlimit` 的注册实现

`ae2ltoverlimit/registry/ModItems` 用 `import static com.tqls.starplan.register.SPItems.ITEMS` 与 `ITEMS.registerItem("overlimit_crystal", OverlimitCrystalItem::new, new Item.Properties())` 登记物品——即提交 `3162028` 的改造结果（改为引用共享注册器，消除自建注册器）。但 `StarPlan.java:51` 的 `new AE2LTOverlimit(...)` 被注释，该类不会被静态初始化，`overlimit_crystal` **实际不注册**。

## 6. 创造模式标签页

全工程现共注册 **3** 个创造页（旧版 2 个；新增 `starplan:ae2ltaddon`）：

| 注册名 | 标题 lang 键 | 图标 | 内容 | 注册器 |
| --- | --- | --- | --- | --- |
| `starplan:main` | `itemGroup.starplan.main`（"Neo ECO AE Addon"） | `NEEBlocks.STORAGE_SYSTEM_L31` | ecoextra 的全部方块与物品（`REGISTRATE.defaultCreativeTab` 默认归属） | `NERegister.REGISTRATE` |
| `starplan:general_logistics` | `itemGroup.starplan.general_logistics` | `ModItems.WRENCH` | 12 项：8 个 BlockItem + 3 把扳手（`wrench`/`ghost_wrench`/`factory_wrench`）+ `logistics_core` | `StarPlan.CREATIVE_MODE_TABS`（经 `ModCreativeTabs`） |
| `starplan:ae2ltaddon` | `itemGroup.starplan.ae2ltaddon` | `ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3` | 3 项：T1/T2/T3 特殊过载控制器方块物品 | `StarPlan.CREATIVE_MODE_TABS`（经 `AE2LTAddon` 静态块） |

**`starplan:general_logistics` 的细节**（`ModCreativeTabs.GL_CREATIVE_TAB` 字段初始化器）：`.title(Component.translatable("itemGroup.starplan.general_logistics"))`、`.icon(() -> new ItemStack(ModItems.WRENCH.get()))`，`displayItems` 里依次 `accept` `ITEM_PIPE_ITEM` / `FLUID_PIPE_ITEM` / `GAS_PIPE_ITEM` / `UNIVERSAL_PIPE_ITEM` / `ROUTER_ITEM` / `ENERGY_ROUTER_ITEM` / `WIRELESS_CONNECTOR_ITEM` / `WIRELESS_MANAGER_ITEM` / `WRENCH` / `GHOST_WRENCH` / `FACTORY_WRENCH` / `LOGISTICS_CORE`，全部用 `ModItems.` 限定名（注释说明 JLS 禁止字段初始化器 lambda 中的简单名自引用）。

**`starplan:ae2ltaddon` 的细节**（`AE2LTAddon` 的 `static { }` 块）：`AE2LTA_TAB = CREATIVE_MODE_TABS.register("ae2ltaddon", () -> CreativeModeTab.builder()...)`，`.title(Component.translatable("itemGroup.starplan.ae2ltaddon"))`、`.icon(() -> new ItemStack(ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T3.get()))`，`displayItems` 里 `accept` 三个控制器的 `.get()`。

**`starplan:main` 的细节**：`NEECreativeTabs.AECO = REGISTRATE.defaultCreativeTab("main", ...)`，`.icon(() -> NEEBlocks.STORAGE_SYSTEM_L31.asStack())`、`.title(REGISTRATE.addLang("itemGroup", StarPlan.id("main"), "Neo ECO AE Addon"))`。`NEEItems` / `NEEBlocks` 的静态块以 `REGISTRATE.defaultCreativeTab(NEECreativeTabs.AECO)` 设为默认归属。

**未使用的注册路径**：`StarPlan.addCreative(BuildCreativeModeTabContentsEvent)` 方法体全部注释，不向原版创造页追加内容。

## 7. Mixin 配置三份对比

三份配置位于 `src/main/resources/`，均在 `neoforge.mods.toml` 的 `[[mixins]]` 块中声明。**三份均无 `plugin` 键**——全仓不存在 `IMixinConfigPlugin` 实现（`Select-String` 对 `IMixinConfigPlugin|MixinConfigPlugin` 零命中）。

### 7.1 对比表

| 项 | `starplan.mixins.json` | `starplan.ae2ltaddon.mixins.json` | `starplan.neoecoaeaddon.mixin.json` |
| --- | --- | --- | --- |
| 文件路径 | `src/main/resources/starplan.mixins.json` | `src/main/resources/starplan.ae2ltaddon.mixins.json` | `src/main/resources/starplan.neoecoaeaddon.mixin.json` |
| `required` | `false` | `false` | `false` |
| `package` | `com.tqls.starplan.mixin` | `com.tqls.starplan.ae2ltaddon.mixin` | `com.tqls.starplan.ecoextra.mixin` |
| `compatibilityLevel` | `JAVA_21` | `JAVA_21` | `JAVA_21` |
| `minVersion` | `0.8` | `0.8` | `0.8` |
| `client` | `[]` | `[]` | `[]` |
| `server` | `[]` | `[]` | `[]` |
| `mixins` | `[]`（空） | `["ChannelBoostMixin", "WirelessOverloadedControllerGridMixin"]` | `["NEMultiBlocksMixin"]` |
| `injectors.defaultRequire` | `1` | `1` | `1` |
| `overwrites.requireAnnotations` | `true` | `true` | `true` |
| `plugin` | 无 | 无 | 无 |
| 对应源码包文件数 | 目录存在，**0 个 `.java`** | 2 个类 | 1 个类 |

### 7.2 配置项含义

| 键 | 含义 |
| --- | --- |
| `required` | `false` 表示该配置在目标环境缺失（如目标类不存在）时不导致游戏崩溃，Mixin 静默跳过 |
| `package` | Mixin 类所在包；`mixins` 数组里的名字均为该包下的**相对**类名 |
| `compatibilityLevel` | 字节码/语言级别，`JAVA_21` 与 `java.toolchain.languageVersion = 21` 一致 |
| `minVersion` | 要求的 Mixin 最低版本（`0.8`） |
| `client` / `server` | 分别只在客户端 / 服务端应用的 Mixin 列表，三份均为空（即所有声明的 Mixin 双向生效） |
| `mixins` | 通用 Mixin 列表（两端都加载） |
| `injectors.defaultRequire` | 未显式写 `require` 的注入器默认必须成功匹配 1 次；`1` 意味着目标方法签名变化会直接报错而非静默失效 |
| `overwrites.requireAnnotations` | 强制 `@Overwrite` 方法必须带 `@Overwrite` 注解 |

### 7.3 生效的三个 Mixin

#### `NEMultiBlocksMixin`

| 项 | 内容 |
| --- | --- |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/mixin/NEMultiBlocksMixin.java` |
| 目标 | `@Mixin(NEMultiBlocks.class)`（`cn.dancingsnow.neoecoae.all`） |
| 注入点 | 三个 `@Inject(at = @At("RETURN"), cancellable = true)`：`getStorageSystemDefinition`、`getComputationSystemDefinition`、`getCraftingSystemDefinition`，方法名分别为 `starplan$getStorageSystem` / `starplan$getComputationSystem` / `starplan$getCraftingSystem`，签名均为 `(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir)` |
| 作用 | `RETURN` 处无条件 `cir.setReturnValue(NEEMultiBlocks.getXxxDefinition(tier))`，即用本模组的定义整体覆盖返回值 |
| 关键约束 | 类注释说明依赖 `NEEMultiBlocks` 的懒加载 `ensureInitialized()`：多方块定义必须在方块注册后创建，否则静态块会因 `DeferredHolder` 未绑定而 NPE |

#### `ChannelBoostMixin`

| 项 | 内容 |
| --- | --- |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/mixin/ChannelBoostMixin.java` |
| 目标 | `@Mixin(value = BorrowedCapacityCalculator.class, priority = 1000)`（Thunderbolt） |
| 注入点 1 | `@Inject(method = "assignChannels", at = @At("HEAD"))` → `private static void starplan$reduceSpecialSources(IGrid grid, List<IGridNode> capacitySources, CallbackInfoReturnable<?> cir)` |
| 注入点 2 | `@ModifyExpressionValue(method = "solve", at = @At(value = "INVOKE", target = "Lcom/moakiee/thunderbolt/core/channel/HighCapacityChannelSupport;supplyPerController(I)I"))` → `private static int starplan$boostSupply(int original)` |
| 作用 | 把 `capacitySources` 中的特殊控制器「削到只剩 1 台最高倍率代表」并把 `maxMult` 记入 `ThreadLocal<Double>`（`starplan$maxMult`），再让 `supplyPerController(factor)` 的返回值乘以该倍率。最终容量：有特殊控制器 `(regularCount + 1) × base × maxMult`；无特殊控制器 `regularCount × base` |
| 边界处理 | `ChannelMode.INFINITE` 时直接 `maxMult = 1.0` 且不污染列表；`starplan$boostSupply` 用 `Math.ceil` 并钳到 `Integer.MAX_VALUE / 2` |
| 继承陷阱 | 类注释明确：`SEOControllerBlockEntity` 继承自 `OverloadedControllerBlockEntity`，判别必须**先判 `SEOControllerBlockEntity`**，否则特殊控制器会被当普通控制器 |

#### `WirelessOverloadedControllerGridMixin`

| 项 | 内容 |
| --- | --- |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/mixin/WirelessOverloadedControllerGridMixin.java` |
| 目标 | `@Mixin(value = WirelessOverloadedControllerBlockEntity.class, priority = 1000)`（AE2LT） |
| 注入点 | `@Inject(method = "getGridMaxChannels", at = @At("HEAD"), cancellable = true)` → `private void starplan$overrideGridMaxChannels(CallbackInfoReturnable<Integer> cir)` |
| 作用 | 显示层修复：AE2LT 原生 `getGridMaxChannels()` 把所有 `OverloadedControllerBlockEntity` 子类一律按 1× base 累加，不认识特殊控制器倍率，导致「网络频道 X / Y」的上限 Y 与真实容量不一致。本 Mixin 用与容量侧**完全相同的公式**（`ChannelBoostLogic.analyze` / `computeCapacity`）重算上限 |
| 边界处理 | `grid == null` → 返回 `0`；`ChannelMode.INFINITE` → 返回 `-1`；保留原版 AE2 控制器的 `vanillaCount × 32 × factor` 贡献；结果钳到 `Integer.MAX_VALUE` |

### 7.4 Mixin 软依赖的处理现状（含历史更正链）

`ae2ltaddon` 的两个 Mixin 以 `.class` 字面量硬引用 AE2LT / Thunderbolt 类型，其软依赖处理经历过一次往返：

| 提交 | 动作 |
| --- | --- |
| `300c875` | **新增** `ae2ltaddon/mixinplugin/AE2LTAddonMixinPlugin`（实现 `IMixinConfigPlugin`），并在 `starplan.ae2ltaddon.mixins.json` 加 `plugin` 键。理由：`required:false` 只降级注入失败、不豁免类字面量解析，无 AE2LT 时仍可能在 mixin 阶段 `NoClassDefFoundError`；插件用探针 `Class.forName` 判 AE2LT 存在，缺失时 `shouldApplyMixin` 返回 false 使整包不解析目标类 |
| `16f1c77` | **移除**插件与 `plugin` 键。理由（提交说明原文）：`mixin config` 的 `required:false` 本身就是官方软依赖机制——目标类/注入点不可用时仅 warn 跳过，不中断启动，无需自定义 `IMixinConfigPlugin`；且该插件曾导致 ldlib2 的 `BlockEntityMixin` 在 prepare 阶段抛 `MixinTargetAlreadyLoadedException` |

**当前 HEAD（`d8a537d`）的实际状态**：无 `plugin` 键、无 `IMixinConfigPlugin` 实现，仅靠 `required=false`。未装 AE2LT 时类字面量解析是否安全，`⚠️ 待确认`：需在无 AE2LT 环境实测 mixin 阶段是否报 `NoClassDefFoundError`；若报，则需重新引入插件（并解决与 ldlib2 的 `MixinTargetAlreadyLoadedException` 冲突）。

### 7.5 空配置的处理

`starplan.mixins.json` 的 `package` 指向 `com.tqls.starplan.mixin`，该目录下无任何 `.java` 文件，`mixins` 数组为空。因为 `required=false` 且列表为空，Mixin 框架不会尝试加载任何目标类，实际影响为零。保留该文件的直接原因是 `neoforge.mods.toml` 里的 `[[mixins]]` 声明引用了它（`config="${mod_id}.mixins.json"`），删除需同步修改 mods.toml。

## 8. `neoforge.mods.toml` 元数据与依赖声明

文件位置：`src/main/templates/META-INF/neoforge.mods.toml`。它 **不是**最终资源，而是 `build.gradle` 中 `generateModMetadata` 任务的输入模板：该任务用 `expand` 展开 `${...}` 占位符并输出到 `build/generated/sources/modMetadata`，再作为 `sourceSets.main.resources.srcDir` 参与打包；`neoForge.ideSyncTask generateModMetadata` 使其在每次项目重载时自动运行。

```mermaid
graph LR
    TPL["src/main/templates/META-INF/neoforge.mods.toml<br/>（含 ${...} 占位符）"]
    TPL -->|"generateModMetadata（ProcessResources + expand）"| OUT["build/generated/sources/modMetadata/META-INF/neoforge.mods.toml"]
    GP["gradle.properties<br/>mod_id / mod_version / neo_version …"] -->|"replaceProperties"| TPL
    OUT -->|"sourceSets.main.resources.srcDir"| JAR["最终 JAR 的 META-INF/neoforge.mods.toml"]
    IDE["neoForge.ideSyncTask generateModMetadata"] -.->|"每次项目重载自动执行"| OUT
```

### 8.1 顶层元数据

| 键 | 原文值 | 展开后 | 含义 |
| --- | --- | --- | --- |
| `modLoader` | `"javafml"` | `javafml` | 标准 FML `@Mod` 模组 |
| `loaderVersion` | `"${loader_version_range}"` | `[1,)` | FML 主版本范围 |
| `license` | `"${mod_license}"` | `All Rights Reserved` | 许可证 |
| `issueTrackerURL` / `updateJSONURL` / `displayURL` / `logoFile` / `credits` | 注释掉 | — | 未提供 |
| `[[mixins]]` ×3 | `starplan.mixins.json` / `starplan.neoecoaeaddon.mixin.json` / `starplan.ae2ltaddon.mixins.json` | 同 | 声明三份 Mixin 配置（见 § 7） |
| `[[accessTransformers]]` | 注释掉 | — | 无 AT；`build.gradle` 中的 `accessTransformers` 行同样被注释，回退路径为 `META-INF/accesstransformer.cfg`（该文件不存在） |
| `[features.${mod_id}]` | 注释掉（`openGLVersion="[3.2,)"`） | — | 未启用 |

### 8.2 `[[mods]]` 块

| 键 | 原文值 | 展开后 |
| --- | --- | --- |
| `modId` | `"${mod_id}"` | `starplan` |
| `version` | `"${mod_version}"` | `1.1.3` |
| `displayName` | `"${mod_name}"` | `Star Plan` |
| `authors` | `"tqls"` | `tqls` |
| `description` | `'''\n1. 扩展NeoECO\n'''` | 多行文本 `1. 扩展NeoECO` |

### 8.3 依赖声明块（逐条解读）

**全部 8 条依赖均为 `type="optional"`**（旧版 `neoecoae` 与 `ae2lt` 为 `required`，本次已全部软化）：

| # | `modId` | `type` | `versionRange` | `ordering` | `side` | 解读 |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `neoforge` | `required` | `[${neo_version},)` → `[21.1.250,)` | `NONE` | `BOTH` | 要求 NeoForge ≥ 21.1.250（与 `gradle.properties` 的 `neo_version` 同步）——**唯一真正 required 的两条之一** |
| 2 | `minecraft` | `required` | `${minecraft_version_range}` → `[1.21.1]` | `NONE` | `BOTH` | 精确锁定 1.21.1——**唯一真正 required 的两条之一** |
| 3 | `neoecoae` | **`optional`** | `[21.3.0,)` | 默认 | 默认 | 由 `isLoaded("neoecoae")` 守卫决定是否 `new ECOExtra`；未装时 ecoextra 整模块不加载，`NERegister` 不被触达 |
| 4 | `ae2lt` | **`optional`** | `[2.1.4-beta3,)` | 默认 | 默认 | 由 `isLoaded("ae2lt")` 守卫决定是否 `new AE2LTAddon` |
| 5 | `thunderbolt` | **`optional`** | `[2.0.3,3.0.0)` | `AFTER` | `BOTH` | 仅 `ae2ltaddon` 的两个 Mixin 引用（`BorrowedCapacityCalculator` / `HighCapacityChannelSupport`）；上界排他 |
| 6 | `mekanism` | `optional` | `[10.7.19,)` | 默认 | 默认 | 气体管道 / 化学能力的前提；缺省时 `MekanismUtils` 返回 false |
| 7 | `data_energistics` | `optional` | `[3.2.2,)` | 默认 | 默认 | 对应 `@Integration("data_energistics")` |
| 8 | `ae2omnicells` | `optional` | `[1.1.6,)` | 默认 | 默认 | 对应 `@Integration("ae2omnicells")` |
| 9 | `appmek` | `optional` | `[1.6.3,)` | 默认 | 默认 | 对应 `@Integration("appmek")` |
| 10 | `appflux` | `optional` | `[1.0.0,)` | 默认 | 默认 | 对应 `@Integration("appflux")` |

`type` 语义：`required` 缺则拒绝加载；`optional` 不要求存在；`incompatible` 存在即阻止加载；`discouraged` 仅告警。`ordering` 取 `BEFORE` / `AFTER` / `NONE`，`side` 取 `BOTH` / `CLIENT` / `SERVER`。

### 8.4 声明与源码的一致性核对

| 核对项 | 结论 |
| --- | --- |
| `neoecoae` 声明 `optional` | **与源码一致**：`StarPlan.java:45` 有 `isLoaded("neoecoae")` 守卫包住 `new ECOExtra`；`NERegister`（NEOECO 类型）只在守卫内被触达 |
| `ae2lt` 声明 `optional` | **与源码一致**：`StarPlan.java:48` 有 `isLoaded("ae2lt")` 守卫包住 `new AE2LTAddon`；其方块实体继承 AE2LT 类，未装时类不会被加载 |
| `thunderbolt` 声明 `optional` | **与源码一致**：引用仅存在于 `ae2ltaddon` 的两个 Mixin（`required=false`），未装时静默跳过。`⚠️ 待确认`：上界 `3.0.0)` 排他，Thunderbolt 3.x 发布后需放宽 |
| `mekanism` 声明 `optional` | 与 `MekanismUtils.isMekanismInstalled()` 守卫一致（全仓唯一缓存式探测） |
| `data_energistics` / `ae2omnicells` / `appmek` / `appflux` 声明 `optional` | 与五个 `@Integration` 一致（`IntegrationManager` 按 `LoadingModList` 跳过缺失者） |
| `Registrate` | `api` + `jarJar` 内嵌，无需在 mods.toml 声明 |
| AE2 | 未在 mods.toml 声明，但 `build.gradle` 为 `implementation`，且 `ECOExtra` / `AE2LTAddon` / GL 菜单等有真实源码引用——`⚠️ 待确认`：AE2 实际是硬依赖（`@Mod` 构造路径上 `AE2LTAddon` 无条件 import `appeng.*`），但 mods.toml 未声明 `required` |
| Jade / JEI | `build.gradle` 有 `implementation`，mods.toml 无声明，但 GL 的 `compat/jade/`（8 类）与 `compat/jei/`（5 类）有真实源码引用——运行时缺失时插件注解静默跳过 |
| MEGA Cells / AdvancedAE / EAE / EAEP / GeckoLib / Placebo / Glodium / GuideME / EMI 等 | `build.gradle` 有 `implementation`，mods.toml 无声明，源码零 import |

## 9. 本章自检

| 核对项 | 结论 |
| --- | --- |
| 类名 / 包名与源码一致 | 一致（`StarPlan`、`StarPlanClient`、`StarPlanConfig`、`NERegister`、`SPBlocks`、`SPItems`、`SPBlockEntities`、`SPModMenuTypes`、`LangSink`、`ModBlocks`、`ModItems`、`ModBlockEntities`、`ModMenuTypes`、`ModCreativeTabs`、`ModABlocks`、`ModABlockEntities`） |
| 已移除的类未再出现 | `ModuleRegistry`、`CompatInitializer`、`AE2LTAddonMixinPlugin` 均已在文中明确标注「不存在」 |
| 方法签名取自源码 | 是，均已含参数类型与返回值 |
| 注册名常量 | `starplan`、`main`、`general_logistics`、`ae2ltaddon`、`item_pipe`/`fluid_pipe`/`gas_pipe`/`universal_pipe`/`router`/`energy_router`/`wireless_connector`/`wireless_manager`、`wrench`/`ghost_wrench`/`factory_wrench`/`logistics_core`、`pipe`/`router`/`universal_pipe`/`wireless_connector`/`wireless_channel`、`special_overloaded_controller_t1..t3`、`eco_tier`、`gas_handler`、`long_energy` 均取自源码字符串字面量 |
| 配置键与默认值 | 13 项的 `define`/`defineInRange` 实参逐条取自 `StarPlanConfig.java` |
| 配置 / 资源路径存在 | `src/main/resources/starplan.mixins.json`、`starplan.ae2ltaddon.mixins.json`、`starplan.neoecoaeaddon.mixin.json`、`src/main/templates/META-INF/neoforge.mods.toml` 均存在 |
| 无法验证处已标注 | 见 § 7.4（无 mixin 插件时未装 AE2LT 的类字面量解析风险）、§ 8.4（`thunderbolt` 上界、AE2 未声明 required）的 `⚠️ 待确认` |

相关文档：[01-overview.md](./01-overview.md)、[03-ecoextra.md](./03-ecoextra.md)、[04-generallogistics.md](./04-generallogistics.md)、[05-ae2lt-addons.md](./05-ae2lt-addons.md)、[06-build-and-run.md](./06-build-and-run.md)。
