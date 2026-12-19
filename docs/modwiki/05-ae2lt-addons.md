# 05 · AE2LT 附属模块：`ae2ltaddon` 与 `ae2ltoverlimit`

> Star Plan 中面向 **AE2 Lightning Tech（ae2lt）** 的两个联动子模块。`ae2ltaddon` 已在提交 `d410451`（「依赖整体升级 + ae2addon 三档特殊过载控制器模块 + ecoextra NEOECO 21.3.0 适配」）中**整体重建**，现有 15 个类，实现 T1/T2/T3 三档「特殊过载 ME 控制器」及其频道倍率机制，并随 `StarPlan.java:48` 的 `isLoaded("ae2lt")` 守卫活跃加载；`ae2ltoverlimit` 的 3 个类仍在源码树中，但其入口在 `StarPlan.java:51` 仍被注释，属**未实例化的死代码**。

**本文覆盖**：

- 模块总览与两个模块的活跃状态判定（[模块总览](#模块总览)）
- `ae2ltaddon` 15 个类的完整清单（[ae2ltaddon 类清单](#ae2ltaddon-类清单)）
- 入口 `AE2LTAddon` 的注册与生命周期（[`AE2LTAddon`](#ae2ltaddon)）
- T1/T2/T3 三档倍率数值与「同网络只有最高一台生效」的语义（[倍率数值与增益语义](#倍率数值与增益语义)）
- 频道容量的真实计算路径：`ChannelBoostLogic` + 两个 Mixin（[频道增益实现](#频道增益实现)）
- 方块 / 方块实体 / 注册器（[方块与方块实体](#方块与方块实体)）、资源与语言（[资源与语言资产](#资源与语言资产)）
- Mixin 配置与软依赖守卫（[Mixin 配置与软依赖](#mixin-配置与软依赖)）
- `ae2ltoverlimit` 的三个类与死代码结论（[ae2ltoverlimit 模块](#ae2ltoverlimit-模块)）
- 依赖的外部 mod（[依赖的外部 mod](#依赖的外部-mod)）

---

## 模块总览

| 模块 | 包 | 类数 | 入口实例化 | 一句话定位 |
| --- | --- | --- | --- | --- |
| `ae2ltaddon` | `com.tqls.starplan.ae2ltaddon` | 15 | ✅ `StarPlan.java:48-50`，`isLoaded("ae2lt")` 守卫内 `new AE2LTAddon(...)` | AE2LT 附属：T1/T2/T3 特殊过载 ME 控制器 + 频道倍率 Mixin + 能量/网格节点能力注册 |
| `ae2ltoverlimit` | `com.tqls.starplan.ae2ltoverlimit` | 3 | ❌ `StarPlan.java:51` 被注释 | AE2LT 扩展物品（`overlimit_crystal`）；**因入口未实例化而整体不生效，属死代码** |

两个模块都是 Star Plan 单一 mod（`mod_id = starplan`）内的功能子模块。`StarPlan` 构造器中的实际调用（`src/main/java/com/tqls/starplan/StarPlan.java:45-52`）：

```java
if (ModList.get().isLoaded("neoecoae")) {
    new ECOExtra(modEventBus, modContainer);          // :46
}
if (ModList.get().isLoaded("ae2lt")) {                // :48
    new AE2LTAddon(modEventBus, modContainer);        // :49
}
//new AE2LTOverlimit(modEventBus, modContainer);             // :51 被注释——ae2ltoverlimit 不加载
new GLModule(modEventBus, modContainer);              // :52
```

> **两个名字极易混淆，务必区分**：`AE2LTAddon`（`ae2ltaddon` 包，**活跃**，15 类）vs `AE2LTOverlimit`（`ae2ltoverlimit` 包，**未实例化**，3 类）。旧版本文档曾把二者混为一谈，本版已分开陈述。

**变更背景**（`git log --stat` 核实）：

| 提交 | 对 `ae2ltaddon` 的影响 |
| --- | --- |
| `1939000`（v1.0.3「更新部分前置」） | 删除上一代 SEOC 体系全部 11 个类，`AE2LTAddon.java` 裁剪为约 48 行空壳 |
| `d410451`（依赖整体升级） | **重建**：新增 block/blockentity/registry/mixin/util 共 14 个类，`AE2LTAddon.java` 增至 125 行；`StarPlanConfig` 新增 6 个倍率配置项 |
| `e54c992`（T1/T2/T3 补资源与 lang） | 补 blockstate ×3、item model ×3、`LTALangProvider`；lang 接入 Registrate LANG provider |
| `181bd84`（语言出口与注册桥接提升到公共层） | `NERegister.addLang(Consumer<LangSink>)` 成为语言唯一桥接点；`ECOExtra.REGISTRATE` 改为引用 `NERegister.REGISTRATE` |

---

## ae2ltaddon 类清单

15 个 `.java` 文件，全部位于 `src/main/java/com/tqls/starplan/ae2ltaddon/`。行数为 `wc -l` 实测。

| # | 类 | 源码（相对该包） | 行 | 一句话职责 |
| --- | --- | --- | --- | --- |
| 1 | `AE2LTAddon` | `AE2LTAddon.java` | 125 | 模块入口：方块/方块实体注册、能力注册、ticker 装配、创造标签页 |
| 2 | `SEOControllerBlock` | `block/SEOControllerBlock.java` | 9 | 特殊过载控制器方块基类（空壳，继承 ae2lt `OverloadedControllerBlock`） |
| 3 | `T1SEOControllerBlock` | `block/SEOCBlock/T1SEOControllerBlock.java` | 7 | T1 方块（空壳，仅为独立注册 id） |
| 4 | `T2SEOControllerBlock` | `block/SEOCBlock/T2SEOControllerBlock.java` | 7 | T2 方块（空壳） |
| 5 | `T3SEOControllerBlock` | `block/SEOCBlock/T3SEOControllerBlock.java` | 7 | T3 方块（空壳） |
| 6 | `SEOControllerBlockEntity` | `blockentity/SEOControllerBlockEntity.java` | 71 | 方块实体基类：持倍率字段、提供 `serverTick` 被动充能、配置读取辅助 |
| 7 | `T1SEOControllerBlockEntity` | `blockentity/SEOCBlockEntity/T1SEOControllerBlockEntity.java` | 26 | T1 方块实体：频道 2x / 充能 2x |
| 8 | `T2SEOControllerBlockEntity` | `blockentity/SEOCBlockEntity/T2SEOControllerBlockEntity.java` | 26 | T2 方块实体：频道 4x / 充能 4x |
| 9 | `T3SEOControllerBlockEntity` | `blockentity/SEOCBlockEntity/T3SEOControllerBlockEntity.java` | 26 | T3 方块实体：频道 8x / 充能 7x（刻意不对称） |
| 10 | `ChannelBoostMixin` | `mixin/ChannelBoostMixin.java` | 120 | 注入 Thunderbolt 最大流建源边：削减特殊控制器源 + 倍率放大单边容量 |
| 11 | `WirelessOverloadedControllerGridMixin` | `mixin/WirelessOverloadedControllerGridMixin.java` | 67 | 显示层：让 `getGridMaxChannels()` 与真实容量同源同公式 |
| 12 | `ModABlocks` | `registry/ModABlocks.java` | 37 | 三个方块的 `DeferredBlock` 定义（复用 `SPBlocks.BLOCKS` + `SPItems.ITEMS`） |
| 13 | `ModABlockEntities` | `registry/ModABlockEntities.java` | 38 | 三个 `BlockEntityType` 定义（复用 `SPBlockEntities.BLOCK_ENTITY_TYPES`） |
| 14 | `ChannelBoostLogic` | `util/ChannelBoostLogic.java` | 72 | 频道增益判别内核：统计普通台数、取最高倍率、算最终容量 |
| 15 | `LTALangProvider` | `datagen/LTALangProvider.java` | 11 | 英文语言条目提供者，签名 `accept(LangSink)` |

---

## `AE2LTAddon`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.AE2LTAddon` |
| 类型 | 模块入口 / 注册调度 |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/AE2LTAddon.java`（125 行） |

**职责**：注册三档特殊过载 ME 控制器（T1/T2/T3）的方块与方块实体，为三者注册能量存储与 AE 网格节点能力，把服务端 ticker 装配到方块上，并建一个创造模式标签页。类注释明确定位：特殊控制器是网络内的「频道增益源」——**自身不额外贡献频道台数**，只让网络中普通过载控制器的频道产出乘以自身倍率。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `ModuleID` | `public static final String` | `"ae2ltaddon"`，传给 `StarPlan.moduleLoaded` |
| `LOGGER` | `public static final Logger` | 直接引用 `StarPlan.LOGGER` |
| `AE2LTA_TAB` | `public static final DeferredHolder<CreativeModeTab, CreativeModeTab>` | 静态块注册的创造标签页，注册名 `starplan:ae2ltaddon`，图标为 T3 控制器 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public AE2LTAddon(IEventBus modEventBus, ModContainer modContainer)` | 构造（:45-55）：`ModABlocks.register()` → `ModABlockEntities.register()` → `isLoaded("neoecoae")` 守卫内 `NERegister.addLang(LTALangProvider::accept)` → 挂 `registerCapabilities` / `commonSetup` 两个监听 → `StarPlan.moduleLoaded(ModuleID)` |
| `private void registerCapabilities(RegisterCapabilitiesEvent event)` | 为 T1/T2/T3 各注册两条能力：`Capabilities.EnergyStorage.BLOCK`（`(be, side) -> be.getEnergyStorageCapability(side)`）与 `AECapabilities.IN_WORLD_GRID_NODE_HOST`（`(be, ctx) -> (IInWorldGridNodeHost) be`） |
| `private void commonSetup(FMLCommonSetupEvent event)` | `enqueueWork` 内对三档各调一次 `setupSEOControllerBlock(...)`，ticker 统一指向 `SEOControllerBlockEntity.serverTick` |
| `@SuppressWarnings({"rawtypes", "unchecked"}) private static void setupSEOControllerBlock(AEBaseEntityBlock block, BlockEntityType beType, Class beClass, BlockEntityTicker serverTicker)` | `block.setBlockEntity(beClass, beType, null, serverTicker)` + `AEBaseBlockEntity.registerBlockEntityItem(beType, block.asItem())` |

**协作关系**：被 `StarPlan` 构造器在 `isLoaded("ae2lt")` 守卫内实例化；调用 `ModABlocks` / `ModABlockEntities` 的静态初始化与 `NERegister.addLang`；标签页向 `StarPlan.CREATIVE_MODE_TABS`（`DeferredRegister<CreativeModeTab>`）注册。

**三点实现细节**：

1. **ticker 装配放在 `commonSetup` 而非构造期**：`block.setBlockEntity(...)` 需要方块实例与 `BlockEntityType` 均已解析，因此延到 `FMLCommonSetupEvent.enqueueWork`。ticker lambda 里做了向下转型 `(SEOControllerBlockEntity) be`——T1/T2/T3 三个 BE 类都是该基类的子类，转型安全。
2. **能力注册是显式的两条**：AE2 的 `IN_WORLD_GRID_NODE_HOST` 不是 NeoForge 自动挂的，必须手动注册，否则控制器不接入 ME 网络。
3. **语言写入有 `neoecoae` 守卫**：`NERegister` 类持有 `NERegistrate`（neoecoae 类型），类一旦初始化就要求 neoecoae 存在，故调用点必须在 `ModList.get().isLoaded("neoecoae")` 内（见 `src/main/java/com/tqls/starplan/register/NERegister.java` 的类注释）。这意味着**装了 ae2lt 但没装 neoecoae 时，三个方块没有英文 lang 条目**（中文条目在 `src/main/resources/assets/starplan/lang/zh_cn.json` 里，不受影响）。

---

## 倍率数值与增益语义

### 三档倍率（配置默认值）

数值来源为 `StarPlanConfig`（`src/main/java/com/tqls/starplan/StarPlanConfig.java:143-171`）的 `defineInRange` 默认值，运行时可由配置文件覆盖。

| 等级 | 频道倍率 | 配置键 | 自充能 AE 倍率 | 配置键 | 备注 |
| --- | --- | --- | --- | --- | --- |
| T1 | **2.0** | `channelMultiplierT1`（范围 1.0–1024.0） | **2.0** | `aeMultiplierT1`（范围 1.0–1024.0） | — |
| T2 | **4.0** | `channelMultiplierT2` | **4.0** | `aeMultiplierT2` | — |
| T3 | **8.0** | `channelMultiplierT3` | **7.0** | `aeMultiplierT3` | **刻意不对称**：配置注释原文为「Default 7x, intentionally below the 8x channel multiplier」 |

两个倍率**互相独立**：频道倍率作用于网络容量，AE 倍率只放大被动充能速率、不放大容量上限（`SEOControllerBlockEntity` 类注释明确「只读 `aeMultiplier`，绝不复用频道倍率」）。旧实现曾在多台共存时误把频道倍率当充能倍率用，类注释特别标注该缺陷不得复刻。

### 增益语义（用户定稿，源码注释三处一致）

- 特殊控制器**自身不额外贡献频道台数**，只让网络中普通过载控制器的频道产出乘以自身倍率。
- **同一网络只有等级最高的一台生效**，其余特殊控制器等同于不存在（会被 Mixin 从建源列表里移除）。
- 生效那台**顶替 1 台普通过载控制器**后整体乘倍率，因此「只有特殊控制器、没有普通过载控制器」的网络仍有 `1 × base × 倍率` 容量。

### 最终公式

设 `base = supplyPerController(factor) = channelsPerController × max(1, factor)`：

```text
有特殊控制器：capacity = (regularCount + 1) × base × maxMult
无特殊控制器：capacity = regularCount × base
```

其中 `regularCount` 为普通过载控制器台数（含 AE2LT 的无线/高级无线进阶版），`maxMult` 为网络内特殊控制器的最高频道倍率。

**举例**：网络有 2 台普通过载控制器 + 1 台 T2（4.0x），`channelsPerController = 32`、`factor = 1` → `base = 32` → `capacity = (2 + 1) × 32 × 4.0 = 384`。若不装特殊控制器则为 `2 × 32 = 64`。

---

## 频道增益实现

### 分层结构

```mermaid
flowchart TD
    A["ChannelBoostMixin<br/>注入 BorrowedCapacityCalculator"] -->|"assignChannels 入口<br/>削减特殊源到 1 台 + 记 maxMult"| B["ThreadLocal starplan$maxMult"]
    A -->|"ModifyExpressionValue<br/>supplyPerController 返回值 × maxMult"| C["solve 建源边"]
    B --> C
    C --> D["真实网络频道容量"]

    E["WirelessOverloadedControllerGridMixin<br/>注入 WirelessOverloadedControllerBlockEntity"] -->|"HEAD cancellable<br/>整体替换 getGridMaxChannels"| F["ChannelBoostLogic.analyze + computeCapacity"]
    F --> G["GUI 显示的上限 Y"]

    H["ChannelBoostLogic<br/>（util 包，非 mixin 包）"] --> F
    D -.->|"同源同公式"| G
```

### `ChannelBoostLogic`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.util.ChannelBoostLogic` |
| 类型 | 工具类（判别内核） |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/util/ChannelBoostLogic.java`（72 行） |

**职责**：容量侧（`ChannelBoostMixin`）与显示侧（`WirelessOverloadedControllerGridMixin`）共用的判别内核，避免两份判别逻辑漂移。**故意不放在 `mixin` 包**——类注释说明：Mixin 框架把 mixin 包声明为专有包，包内非 Mixin 的普通类不能被直接 import 引用（会抛 `IllegalClassLoadError`），故放在 `util` 包。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static Analysis analyze(List<? extends IGridNode> nodes)` | 遍历节点，**先判 `SEOControllerBlockEntity`（最具体）取最高倍率，再判 `OverloadedControllerBlockEntity` 计普通台数**；`nodes == null` 返回 `new Analysis(0, 0.0, false)` |
| `public static long computeCapacity(Analysis a, int channelsPerController, int factor)` | `base = channelsPerController × max(1, factor)`；有特殊时 `sourceCount = regularCount + 1`，否则 `regularCount`；结果 `ceil` 取整，超 `Integer.MAX_VALUE` 时钳到 `Integer.MAX_VALUE` |

**内部 record**：`public record Analysis(int regularCount, double maxMult, boolean hasSpecial)`，`hasSpecial` 即 `maxMult > 0.0`。

**继承陷阱（类注释标注的铁律）**：`SEOControllerBlockEntity` 继承自 ae2lt 的 `OverloadedControllerBlockEntity`，判别**必须先判 `SEOControllerBlockEntity`**，否则特殊控制器会被普通分支吞掉（表现为特殊控制器被当普通过载控制器，倍率完全不生效）。

### `ChannelBoostMixin`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.mixin.ChannelBoostMixin` |
| 类型 | Mixin（`@Mixin(value = BorrowedCapacityCalculator.class, priority = 1000)`） |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/mixin/ChannelBoostMixin.java`（120 行） |

**职责**：注入 Thunderbolt 最大流频道分配引擎，只做**两处定点注入**，不重写 Thunderbolt 求解本体。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `starplan$maxMult` | `@Unique private static final ThreadLocal<Double>` | 初始值 `1.0`；保存本次求解的倍率，避免跨网络污染 |

**关键方法（注入点）**：

| 方法签名 | 注入点 | 说明 |
| --- | --- | --- |
| `private static void starplan$reduceSpecialSources(IGrid grid, List<IGridNode> capacitySources, CallbackInfoReturnable<?> cir)` | `@Inject(method = "assignChannels", at = @At("HEAD"))` | ① INFINITE 频道模式直接 `maxMult=1.0` 返回（由 AE2 原生无限容量接管，不介入、不污染列表）；② `capacitySources` 空则置 1.0 返回；③ 统计特殊控制器，`specialCount == 0` 置 1.0 返回；④ `specialCount == 1` 直接记倍率、不动列表；⑤ `specialCount > 1` 只保留最高倍率代表，其余从 `capacitySources` 中 `removeAll` |
| `private static int starplan$boostSupply(int original)` | `@ModifyExpressionValue(method = "solve", at = @At(value = "INVOKE", target = "Lcom/moakiee/thunderbolt/core/channel/HighCapacityChannelSupport;supplyPerController(I)I"))` | 把 `solve` 内唯一一处 `supplyPerController(factor)` 返回值乘以 `maxMult`（`mult <= 1.0` 时原样返回）；`boosted` 超 `Integer.MAX_VALUE / 2` 时钳制 |

**为什么两处注入就够**：`solve` 的建源循环遍历 `capacitySources`，把特殊控制器削到只剩 1 台后，循环自然遍历到 `regularCount + 1` 个源；`supplyPerController` 在 `solve` 里只被调用一次（建源边前），乘上 `maxMult` 即让每条源边容量为 `base × maxMult`。两者合起来精确复现公式。

**稳健性说明（类注释）**：Thunderbolt 为外部依赖，注入点随版本可能变化；本 Mixin 以 `required=false` 注册（见 [Mixin 配置与软依赖](#mixin-配置与软依赖)），升级 Thunderbolt 时须重新核对。

### `WirelessOverloadedControllerGridMixin`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.mixin.WirelessOverloadedControllerGridMixin` |
| 类型 | Mixin（`@Mixin(value = WirelessOverloadedControllerBlockEntity.class, priority = 1000)`） |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/mixin/WirelessOverloadedControllerGridMixin.java`（67 行） |

**职责**：显示层修复。ae2lt 原生 `getGridMaxChannels()` 公式为 `overloadedCount × channelsPerController × factor + vanillaCount × 32 × factor`，它把所有 `OverloadedControllerBlockEntity` 子类（含本模块 T1/T2/T3）一律按 `1 × base` 累加，**不认识特殊控制器倍率**，导致 GUI 显示的「网络频道 X / Y」上限停在旧值（如 T2 场景显示 256，而真实容量 1024）。本 Mixin 用与容量侧**完全相同的公式**重算上限。

**关键方法**：

| 方法签名 | 注入点 | 说明 |
| --- | --- | --- |
| `private void starplan$overrideGridMaxChannels(CallbackInfoReturnable<Integer> cir)` | `@Inject(method = "getGridMaxChannels", at = @At("HEAD"), cancellable = true)` | ① `grid == null` → 返回 `0`；② `ChannelMode.INFINITE` → 返回 `-1`；③ `HighCapacityChannelSupport.getAllControllerNodes(grid)` 取全部控制器节点，`ChannelBoostLogic.analyze(...)` 统计；④ 另计 `vanillaCount`（既非 `SEOControllerBlockEntity` 也非 `OverloadedControllerBlockEntity` 的节点）；⑤ `cap = computeCapacity(analysis, channelsPerController, factor) + vanillaCount × 32L × factor`，`min(Integer.MAX_VALUE, cap)` 后返回 |

其中 `channelsPerController = HighCapacityChannelSupport.channelsPerController()`、`factor = Math.max(1, channelMode.getCableCapacityFactor())`。

> **注意**：`getGridMaxChannels()` 本身只是**纯 UI 显示方法**，改它不影响真实容量——真实容量由 `ChannelBoostMixin` 注入的 Thunderbolt 求解决定。本 Mixin 存在的唯一目的是让显示与真实值一致，否则玩家会看到「上限 256 但实际能跑 1024」的矛盾。

---

## 方块与方块实体

### 方块类（4 个，全部空壳）

| 类 | 全限定名 | 父类 | 源码 |
| --- | --- | --- | --- |
| `SEOControllerBlock` | `com.tqls.starplan.ae2ltaddon.block.SEOControllerBlock` | `com.moakiee.ae2lt.block.OverloadedControllerBlock` | `src/main/java/com/tqls/starplan/ae2ltaddon/block/SEOControllerBlock.java`（9 行） |
| `T1SEOControllerBlock` | `...block.SEOCBlock.T1SEOControllerBlock` | `SEOControllerBlock` | `.../block/SEOCBlock/T1SEOControllerBlock.java`（7 行） |
| `T2SEOControllerBlock` | `...block.SEOCBlock.T2SEOControllerBlock` | `SEOControllerBlock` | `.../block/SEOCBlock/T2SEOControllerBlock.java`（7 行） |
| `T3SEOControllerBlock` | `...block.SEOCBlock.T3SEOControllerBlock` | `SEOControllerBlock` | `.../block/SEOCBlock/T3SEOControllerBlock.java`（7 行） |

**职责**：三个 T 档类都是**完全空壳**（类体仅 `{}`），存在意义只是为每档获得独立的方块注册 id 与独立的 `BlockEntityType` 绑定；全部方块行为（多方块成型、状态属性、模型选择）继承自 ae2lt 的 `OverloadedControllerBlock`。

### 方块实体类（4 个）

#### `SEOControllerBlockEntity`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.blockentity.SEOControllerBlockEntity` |
| 类型 | 方块实体（继承 ae2lt `OverloadedControllerBlockEntity`） |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/blockentity/SEOControllerBlockEntity.java`（71 行） |

**职责**：三档的共同基类。承担两件事：① 提供 `getChannelMultiplier()` 供 Mixin 读取倍率（Mixin 用 `instanceof SEOControllerBlockEntity` 判别并取值）；② 服务端每 tick 自产 AE（充能倍率，独立于频道倍率）。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `channelMultiplier` | `private final double` | 频道倍率（作用范围 = 网络内普通过载控制器的频道产出） |
| `aeMultiplier` | `private final double` | 自产 AE 充能倍率（放大充速，不放大容量上限） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `protected SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, double channelMultiplier, double aeMultiplier)` | 构造：`super(type, pos, state)` 后存两个倍率 |
| `public double getChannelMultiplier()` | 供 `ChannelBoostLogic` / `ChannelBoostMixin` 读取 |
| `public double getAeMultiplier()` | 供外部查询充能倍率 |
| `protected IManagedGridNode createMainNode()` | `super.createMainNode().setTagName("special_overloaded_controller")` |
| `public static void serverTick(Level level, BlockPos pos, BlockState state, SEOControllerBlockEntity be)` | 客户端直接返回；服务端 `PassiveAeCharger.charge(be, AE2LTCommonConfig.overloadedControllerPassiveAePerTick() * be.aeMultiplier)` |
| `protected static double cfgChannelT1()` / `cfgChannelT2()` / `cfgChannelT3()` | 分别返回 `StarPlanConfig.SEO_CHANNEL_MULT_T1/T2/T3.get()` |
| `protected static double cfgAeT1()` / `cfgAeT2()` / `cfgAeT3()` | 分别返回 `StarPlanConfig.SEO_AE_MULT_T1/T2/T3.get()` |

#### T1/T2/T3 方块实体

| 类 | 全限定名 | 源码 | 倍率来源 | `getItemFromBlockEntity()` |
| --- | --- | --- | --- | --- |
| `T1SEOControllerBlockEntity` | `...blockentity.SEOCBlockEntity.T1SEOControllerBlockEntity` | `.../SEOCBlockEntity/T1SEOControllerBlockEntity.java`（26 行） | `cfgChannelT1()` / `cfgAeT1()` | `ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get().asItem()` |
| `T2SEOControllerBlockEntity` | `...blockentity.SEOCBlockEntity.T2SEOControllerBlockEntity` | 同上（26 行） | `cfgChannelT2()` / `cfgAeT2()` | `..._T2.get().asItem()` |
| `T3SEOControllerBlockEntity` | `...blockentity.SEOCBlockEntity.T3SEOControllerBlockEntity` | 同上（26 行） | `cfgChannelT3()` / `cfgAeT3()` | `..._T3.get().asItem()` |

**关键方法**（三档结构完全一致，仅常量不同）：

| 方法签名 | 说明 |
| --- | --- |
| `public T1SEOControllerBlockEntity(BlockPos pos, BlockState blockState)` | 无类型形参的公开构造，转发到受保护构造并传入本档 `BlockEntityType` |
| `protected T1SEOControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState)` | `super(type, pos, blockState, cfgChannelT1(), cfgAeT1())` |
| `protected Item getItemFromBlockEntity()` | 返回对应方块物品（用于掉落/拆卸时给出正确物品） |

> **倍率在构造期读取配置**：三个子类的倍率在 `super(...)` 调用时通过 `cfgXxx()` 一次性取值并存入 `final` 字段，**运行中改配置不会热更新到已放置的方块实体**（需重新放置或重载世界）。这是源码可验证的行为，不是缺陷判定。

### 注册器

#### `ModABlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.registry.ModABlocks` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/registry/ModABlocks.java`（37 行） |

**职责**：三个方块的 `DeferredBlock` 定义。**复用 Star Plan 的共享注册器** `SPBlocks.BLOCKS` 与 `SPItems.ITEMS`（静态导入），避免重复注册崩溃；BlockItem 注册进 Star Plan 自己的物品注册器，因此保持 `starplan:` 命名空间（不是旧文档所述的 `ae2lt:`）。

**关键字段（实际注册名）**：

| 字段 | 类型 | 注册名 |
| --- | --- | --- |
| `SPECIAL_OVERLOADED_CONTROLLER_T1` | `public static final DeferredBlock<T1SEOControllerBlock>` | `starplan:special_overloaded_controller_t1` |
| `SPECIAL_OVERLOADED_CONTROLLER_T2` | `public static final DeferredBlock<T2SEOControllerBlock>` | `starplan:special_overloaded_controller_t2` |
| `SPECIAL_OVERLOADED_CONTROLLER_T3` | `public static final DeferredBlock<T3SEOControllerBlock>` | `starplan:special_overloaded_controller_t3` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static <T extends Block> DeferredBlock<T> registerBlock(String name, Supplier<T> sup)` | `BLOCKS.register(name, sup)` 拿到方块后立刻 `ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()))`，返回方块 |
| `public static void register()` | **空方法**，仅用于触发静态初始化；真正的 `register(modEventBus)` 由 `StarPlan` 构造器统一发起（`SPBlocks.BLOCKS.register(modEventBus)` 等 5 行） |

#### `ModABlockEntities`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.registry.ModABlockEntities` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/registry/ModABlockEntities.java`（38 行） |

**职责**：三个 `BlockEntityType` 定义，复用共享注册器 `SPBlockEntities.BLOCK_ENTITY_TYPES`。

**关键字段**：

| 字段 | 类型 | 注册名 | 绑定方块 |
| --- | --- | --- | --- |
| `SPECIAL_OVERLOADED_CONTROLLER_T1` | `DeferredHolder<BlockEntityType<?>, BlockEntityType<T1SEOControllerBlockEntity>>` | `starplan:special_overloaded_controller_t1` | `ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1` |
| `SPECIAL_OVERLOADED_CONTROLLER_T2` | 同上 | `starplan:special_overloaded_controller_t2` | `..._T2` |
| `SPECIAL_OVERLOADED_CONTROLLER_T3` | 同上 | `starplan:special_overloaded_controller_t3` | `..._T3` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void register()` | 空方法，触发静态初始化 |

每个 BE 类型用 `BlockEntityType.Builder.of(T1SEOControllerBlockEntity::new, ModABlocks.SPECIAL_OVERLOADED_CONTROLLER_T1.get()).build(null)` 构建——注意工厂引用的是**带 `(BlockPos, BlockState)` 的公开构造**。

> **注册名三者同名**：方块、BlockItem、BlockEntityType 都注册为 `special_overloaded_controller_t1/t2/t3`。方块与物品共用同一 id 是 NeoForge 常规做法；BE 类型注册在独立的 `BLOCK_ENTITY_TYPE` 注册表里，同名不冲突。

---

## 资源与语言资产

### 模型资源（`src/main/resources/assets/starplan/`）

| 文件 | 内容 |
| --- | --- |
| `blockstates/special_overloaded_controller_t1.json` / `_t2` / `_t3` | `multipart` 结构，按 `state`（offline / online / conflicted）与 `type`（block / column_x / column_y / column_z / inside_a / inside_b）选择模型 |
| `models/item/special_overloaded_controller_t1.json` / `_t2` / `_t3` | 单行 `{"parent": "ae2lt:block/controller/controller_block_offline"}` |

模型全部**复用 ae2lt 的控制器模型**（`ae2lt:block/controller/controller_block_offline` / `_online` / `_conflicted`、`controller_column_*`、`controller_column_h_*`、`controller_inside_*`），本模块不提供任何自有贴图。这是与「子类方块不继承父类资源」规则相配套的必需补齐（提交 `e54c992` 补入）。

> ⚠️ 待确认：blockstate 的 `multipart` 条件字段名（`state` / `type`）与 ae2lt `OverloadedControllerBlock` 的 `BlockStateProperties` 是否逐字匹配，本仓库无法验证（属 ae2lt 上游定义）。若 ae2lt 升级后属性改名，方块会退化为默认模型而非报错。

### 语言条目

| 来源 | 文件 / 位置 | 内容 |
| --- | --- | --- |
| 英文（datagen） | `src/generated/resources/assets/starplan/lang/en_us.json` | `block.starplan.special_overloaded_controller_t1` = `Special Overloaded ME Controller - T1`（T2/T3 同构） |
| 英文（倒置，datagen 自动生成） | `src/generated/resources/assets/starplan/lang/en_ud.json` | 上述三条的倒置字符版本 |
| 中文（手写） | `src/main/resources/assets/starplan/lang/zh_cn.json` | `block.starplan.special_overloaded_controller_t1` = `特殊过载 ME 控制器 - T1`（T2/T3 同构） |
| 创造标签页标题键 | `AE2LTAddon` 静态块 | `itemGroup.starplan.ae2ltaddon`（`Component.translatable(...)`） |

> ⚠️ 待确认：`itemGroup.starplan.ae2ltaddon` 在 `en_us.json` / `zh_cn.json` 中均未检索到对应条目，标签页标题可能显示为原始键名。`LTALangProvider` 只写了 3 个 block 键，未写标签页键。

### `LTALangProvider`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ae2ltaddon.datagen.LTALangProvider` |
| 类型 | 数据生成（语言） |
| 所在模块 | `ae2ltaddon` |
| 源码 | `src/main/java/com/tqls/starplan/ae2ltaddon/datagen/LTALangProvider.java`（11 行） |

**职责**：只提供英文语言条目，签名 `public static void accept(LangSink provider)`，方法体内三次 `provider.add(key, value)`。

**协作关系**：由 `AE2LTAddon` 构造器在 `isLoaded("neoecoae")` 守卫内通过 `NERegister.addLang(LTALangProvider::accept)` 注册。`LangSink`（`src/main/java/com/tqls/starplan/datagen/LangSink.java`）是 `@FunctionalInterface`，唯一方法 `void add(String key, String value)`——这是「出口抽象化」：本模块源码**零** `cn.dancingsnow.neoecoae` / `com.tterrag.registrate` import，前置库升级只改 `NERegister` 一处。

> **时序约束**：`NERegister.addLang` 内部调 `REGISTRATE.addDataGenerator(ProviderType.LANG, ...)`，必须在 Registrate 根 provider 构造前调用，否则抛 `IllegalStateException("Cannot add data generator after construction of root generator")`。`AE2LTAddon` 在 `StarPlan` 构造器内被 `new`，满足该约束。

---

## Mixin 配置与软依赖

### 配置文件

`src/main/resources/starplan.ae2ltaddon.mixins.json`（现内容，`mixins` 数组非空）：

```json
{
  "required": false,
  "package": "com.tqls.starplan.ae2ltaddon.mixin",
  "compatibilityLevel": "JAVA_21",
  "minVersion": "0.8",
  "client": [],
  "server": [],
  "mixins": [
    "ChannelBoostMixin",
    "WirelessOverloadedControllerGridMixin"
  ],
  "injectors": {
    "defaultRequire": 1
  },
  "overwrites": {
    "requireAnnotations": true
  }
}
```

由 `src/main/templates/META-INF/neoforge.mods.toml:59-60` 的 `[[mixins]] config="${mod_id}.ae2ltaddon.mixins.json"` 声明给 FML 加载。

### 软依赖守卫的真实机制

**关键事实：本仓库不存在 `IMixinConfigPlugin` 实现。** 全 `src/main/java` 检索 `IMixinConfigPlugin` 无任何匹配，`starplan.ae2ltaddon.mixins.json` 也没有 `plugin` 字段。

因此软依赖完全依赖**两层非插件机制**：

| 层 | 机制 | 效果 |
| --- | --- | --- |
| Mixin 层 | `"required": false` | 目标类（`BorrowedCapacityCalculator` / `WirelessOverloadedControllerBlockEntity`）不存在时**不崩游戏**，配置整体静默跳过 |
| Java 层 | `StarPlan.java:48` 的 `ModList.get().isLoaded("ae2lt")` 守卫住 `new AE2LTAddon(...)` | 未装 ae2lt 时 `AE2LTAddon` 类不被初始化，其 import 的 ae2lt/AE2 类型不触发类加载，无 `NoClassDefFoundError` |

两个 Mixin 类虽然静态引用 `SEOControllerBlockEntity`（后者继承 ae2lt 的 `OverloadedControllerBlockEntity`），但因为 `required=false` 时 Mixin 根本不会去加载/应用这两个注入器，所以不构成额外风险。

> ⚠️ 待确认：`"required": false` 在目标类缺失时跳过整个配置，但若**目标类存在而方法签名变了**（如 ae2lt 升级后 `getGridMaxChannels` 改名），`"defaultRequire": 1` 会让注入失败并**抛 Mixin 错误**，而非静默降级。这是「升级前置 mod 需重新核对注入点」的直接原因（两个 Mixin 的类注释均写明此点）。

### `required=false` 与 `thunderbolt` 声明的关系

`mods.toml` 对 thunderbolt 的声明（`src/main/templates/META-INF/neoforge.mods.toml`）：

```toml
[[dependencies.${mod_id}]]
    modId = "thunderbolt"
    type = "optional"
    versionRange = "[2.0.3,3.0.0)"
    ordering = "AFTER"
    side = "BOTH"
```

`ordering = "AFTER"` 保证 thunderbolt 先于本模组加载（Mixin 注入目标类必须先存在）；`versionRange` 上界 `3.0.0` 是显式封顶——因为 `ChannelBoostMixin` 的注入点强依赖 thunderbolt 2.x 的 `BorrowedCapacityCalculator` / `HighCapacityChannelSupport` 结构。

---

## ae2ltoverlimit 模块

### 状态判定：死代码

| 判定项 | 事实 |
| --- | --- |
| 入口实例化 | `StarPlan.java:51` `//new AE2LTOverlimit(modEventBus, modContainer);` **被注释** |
| 注册触发 | `ModItems.register()` 是空方法；物品注册器 `SPItems.ITEMS` 由 `StarPlan` 构造器统一 `register(modEventBus)`，但 `OVERLIMIT_CRYSTAL` 字段只在 `ModItems` 类初始化时才执行 `registerItem(...)` |
| 类初始化条件 | `ModItems` 的唯一引用点是 `AE2LTOverlimit` 构造器；`AE2LTOverlimit` 从未被 `new` → **`ModItems` 类永不初始化 → `overlimit_crystal` 永不注册** |
| 资源资产 | `assets/` 与 `src/generated/` 下检索 `*excessive*` **零匹配**（无 blockstate / 模型 / 贴图 / lang） |

结论：**`ae2ltoverlimit` 是死代码**——3 个类可编译、但不产生任何游戏内内容。这与旧文档结论一致，但需注意与 `ae2ltaddon`（活跃）严格区分。

### 三个类

| 类 | 全限定名 | 类型 | 源码 | 行 |
| --- | --- | --- | --- | --- |
| `AE2LTOverlimit` | `com.tqls.starplan.ae2ltoverlimit.AE2LTOverlimit` | 模块入口 | `src/main/java/com/tqls/starplan/ae2ltoverlimit/AE2LTOverlimit.java` | 21 |
| `OverlimitCrystalItem` | `...ae2ltoverlimit.item.OverlimitCrystalItem` | 物品 | `.../item/OverlimitCrystalItem.java` | 9 |
| `ModItems` | `...ae2ltoverlimit.registry.ModItems` | 注册表 | `.../registry/ModItems.java` | 16 |

**`AE2LTOverlimit` 关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public AE2LTOverlimit(IEventBus modEventBus, ModContainer modContainer)` | `ModItems.register()` 后 `StarPlan.moduleLoaded(ModuleID)`；`modEventBus` 形参未被使用 |
| `public static ResourceLocation id(String path)` | 转发 `StarPlan.id(path)`，即 `starplan:<path>` |

**`OverlimitCrystalItem`**：唯一成员 `public OverlimitCrystalItem(Properties properties)`，透传父类 `com.moakiee.ae2lt.item.OverloadCrystalItem`，零重写零新增——本质是 ae2lt 过载水晶的换皮。类名小写驼峰为源码原样。

**`ModItems`**：

| 成员 | 类型 | 说明 |
| --- | --- | --- |
| `OVERLIMIT_CRYSTAL` | `public static final DeferredItem<Item>` | `ITEMS.registerItem("overlimit_crystal", OverlimitCrystalItem::new, new Item.Properties())`，其中 `ITEMS` 为静态导入的 `com.tqls.starplan.register.SPItems.ITEMS` |
| `register()` | `public static void` | **空方法体** |

> **与旧文档的差异**：旧版 `ModItems` 曾自建 `DeferredRegister.createItems(StarPlan.MODID)`；提交 `3162028`（「`ae2ltoverlimit` 注册器改为引用共享 `SPItems.ITEMS`，消除自建注册器」）已改为复用共享注册器。当前命名空间仍为 `starplan`，注册名 `starplan:overlimit_crystal`。

> ⚠️ 待确认：若将来恢复 `StarPlan.java:51` 的实例化，`overlimit_crystal` 在游戏内会因缺模型/贴图/lang 显示为紫黑方格——资产需先补齐。

---

## 依赖的外部 mod

### 从 Java import 判断（`ae2ltaddon`）

| 外部类 | 所属 mod | 出现位置 |
| --- | --- | --- |
| `com.moakiee.ae2lt.block.OverloadedControllerBlock` | **AE2 Lightning Tech**（`ae2lt`） | `block/SEOControllerBlock.java` |
| `com.moakiee.ae2lt.blockentity.OverloadedControllerBlockEntity` | `ae2lt` | `blockentity/SEOControllerBlockEntity.java` |
| `com.moakiee.ae2lt.blockentity.WirelessOverloadedControllerBlockEntity` | `ae2lt` | `mixin/WirelessOverloadedControllerGridMixin.java`（Mixin 目标） |
| `com.moakiee.ae2lt.logic.energy.PassiveAeCharger` | `ae2lt` | `blockentity/SEOControllerBlockEntity.java`（被动充能） |
| `com.moakiee.ae2lt.config.AE2LTCommonConfig` | `ae2lt` | `blockentity/SEOControllerBlockEntity.java`（`overloadedControllerPassiveAePerTick()`） |
| `com.moakiee.thunderbolt.core.channel.BorrowedCapacityCalculator` | **Thunderbolt Core**（`thunderbolt`） | `mixin/ChannelBoostMixin.java`（Mixin 目标） |
| `com.moakiee.thunderbolt.core.channel.HighCapacityChannelSupport` | `thunderbolt` | 两个 Mixin（`supplyPerController` / `channelsPerController` / `getAllControllerNodes`） |
| `appeng.api.AECapabilities`、`appeng.api.networking.IInWorldGridNodeHost`、`appeng.block.AEBaseEntityBlock`、`appeng.blockentity.AEBaseBlockEntity` | **Applied Energistics 2**（`ae2`） | `AE2LTAddon.java`、`util/ChannelBoostLogic.java`、两个 Mixin |
| `com.llamalad7.mixinextras.injector.ModifyExpressionValue` | MixinExtras（Mixin 生态） | `mixin/ChannelBoostMixin.java` |
| `cn.dancingsnow.neoecoae.registration.NERegistrate` | **NeoECO AE**（`neoecoae`） | `register/NERegister.java`（**间接**：本模块只 import `NERegister` 与 `LangSink`） |

### 从 build.gradle 判断（`src/../build.gradle` 实测行号）

| 依赖 | 坐标 | 行 |
| --- | --- | --- |
| AE2 Lightning Tech | `curse.maven:ae2-lightning-tech-1527395:9480008` | :214 |
| Thunderbolt Core | `curse.maven:thunderbolt-core-1631756:9363797` | :212 |
| Applied Energistics 2 | `curse.maven:applied-energistics-2-223794:9676922` | :186 |
| NeoECO AE | `curse.maven:neo-eco-ae-extension-1460639:9813970` | :190 |

全部为 `implementation` 作用域：编译与开发运行环境可见，但**不会**打进 `starplan` 的 jar，玩家环境需自行安装。

### 从 `neoforge.mods.toml` 判断

| modId | type | versionRange | 与本模块的关系 |
| --- | --- | --- | --- |
| `ae2lt` | `optional` | `[2.1.4-beta3,)` | `ae2ltaddon` 的**硬前置**（方块/方块实体父类、Mixin 目标、被动充能 API 全在 ae2lt）；声明为 optional 是整体策略（未装 ae2lt 时 `StarPlan.java:48` 守卫跳过整个模块） |
| `thunderbolt` | `optional` | `[2.0.3,3.0.0)`，`ordering = AFTER` | `ChannelBoostMixin` 的注入目标库 |
| `neoecoae` | `optional` | `[21.3.0,)` | 仅 `NERegister`（语言桥接）需要；未装时三个方块无英文 lang |

> **注意**：`ae2lt` 在 `mods.toml` 中为 `optional` 而非 `required`——这不是遗漏，而是「Star Plan 主体（GL 模块）不依赖 ae2lt，只有 `ae2ltaddon` 子模块依赖」的正确表达；子模块级的硬依赖由 `StarPlan.java:48` 的 `isLoaded` 守卫 + `ae2ltaddon` 类只在该守卫内被触碰来保证。

---

## 模块结构图

```mermaid
flowchart TD
    SP["StarPlan 主类<br/>StarPlan.java:48-50"] -->|"isLoaded(\"ae2lt\") 守卫"| ADDON["new AE2LTAddon(modBus, container)"]
    SP -->|"StarPlan.java:51 被注释"| EXDEAD["AE2LTOverlimit<br/>永不实例化（死代码）"]

    ADDON --> REG["ModABlocks.register()<br/>ModABlockEntities.register()"]
    ADDON --> LANG["isLoaded(\"neoecoae\") 守卫内<br/>NERegister.addLang(LTALangProvider::accept)"]
    ADDON --> CAP["registerCapabilities<br/>EnergyStorage + IN_WORLD_GRID_NODE_HOST"]
    ADDON --> SETUP["commonSetup → setupSEOControllerBlock<br/>装配 ticker + registerBlockEntityItem"]
    ADDON --> TAB["静态块：创造页 starplan:ae2ltaddon<br/>图标 = T3 控制器"]

    REG --> BLOCKS["SPBlocks.BLOCKS<br/>3 个 DeferredBlock"]
    REG --> ITEMS["SPItems.ITEMS<br/>3 个 BlockItem"]
    REG --> BES["SPBlockEntities.BLOCK_ENTITY_TYPES<br/>3 个 BlockEntityType"]

    SETUP --> BE["SEOControllerBlockEntity 家族<br/>T1 2x/2x · T2 4x/4x · T3 8x/7x"]
    BE -->|"serverTick"| CHARGE["PassiveAeCharger.charge<br/>aeMultiplier 放大充速"]

    MIX1["ChannelBoostMixin<br/>priority 1000"] -->|"assignChannels HEAD<br/>削源到 1 台 + 记 maxMult"| LOGIC["ChannelBoostLogic<br/>（util 包）"]
    MIX1 -->|"ModifyExpressionValue<br/>supplyPerController × maxMult"| CAPACITY["真实频道容量"]
    MIX2["WirelessOverloadedControllerGridMixin"] -->|"getGridMaxChannels HEAD"| LOGIC
    LOGIC --> DISPLAY["GUI 显示上限"]

    LOGIC -.->|"instanceof 判别：<br/>先 SEO 后普通"| BE

    EXDEAD -.->|"永不初始化"| EXITEMS["ModItems.OVERLIMIT_CRYSTAL<br/>starplan:overlimit_crystal<br/>无模型/无 lang"]
```

---

## 相关文档

- [02-core-and-registry.md](./02-core-and-registry.md)——共享注册器（`SPBlocks` / `SPItems` / `SPBlockEntities`）、Mixin 配置加载机制、`NERegister` 语言出口
- [03-ecoextra.md](./03-ecoextra.md)——同 mod 的 NeoECO AE 扩展模块（34 类）
- [06-build-and-run.md](./06-build-and-run.md)——依赖清单与 cursemaven 坐标、运行配置
- [01-overview.md](./01-overview.md)——模块划分总览
