# 03 · `ecoextra` 模块

> Star Plan 的主体模块：以 **NeoECO AE** 的多方块子系统为蓝本，把 L13 / L18 / L24 / L31 四个扩展等级贯通到存储、计算、合成三条产品线，并附带六条 AE2 生态模组的存储元件集成。
> **34 个 Java 文件、2628 行**；包根 `com.tqls.starplan.ecoextra`。本文核对基准：源码 HEAD `d8a537d`（含 `d410451`「依赖整体升级 + ecoextra NEOECO 21.3.0 适配」与 `4d8c9ec`「修正矩阵 cell 物品模型贴图路径以适配 neoecoae 21.3.0」两个关键提交）。

**本文覆盖**：

- 模块定位与它在 Star Plan / NeoECO AE / AE2 三层关系中的位置（[§1](#1-模块定位)）
- 入口 `ECOExtra` 的构造流程与生命周期、客户端 `ECOEClient`（[§2](#2-入口与生命周期)）
- **全部 34 个类的清单表**（[§3](#3-类清单覆盖全部-34-类)），随后按子包逐类展开（[§4](#4-子包逐个说明)）
- 注册清单：真实注册名、方块、方块实体、物品、集成物品、等级注册表（[§5](#5-注册清单)）
- 关键机制：多方块 Mixin、配方数据流、集成软依赖三层闸门、tick 装配（[§6](#6-关键机制深入)）
- 依赖关系（[§7](#7-依赖关系)）
- **缺口状态：已修复 / 仍存在 / 新增**（[§8](#8-缺口状态已修复--仍存在--新增)）

---

## 1 模块定位

### 1.1 三层依赖关系

`ecoextra` 不是 AE2 的直接附属，而是 **NeoECO AE 的扩展包**：

```mermaid
graph TD
    AE2["Applied Energistics 2<br/>appeng.*"] --> NEO["NeoECO AE<br/>cn.dancingsnow.neoecoae.*"]
    NEO --> ECO["ecoextra<br/>com.tqls.starplan.ecoextra"]
    ECO --> LT["ae2lt / ae2omnicells / appflux<br/>appmek / data_energistics / ldlib2"]
    AE2 -.->|"AEKeyType / Upgrades /<br/>StorageCellDisassemblyRecipe"| ECO
```

依据：

- `ECOExtra.java:3-21` 与各注册类导入的是 `appeng.api.*`、`appeng.core.definitions.AEItems`、`appeng.recipes.game.StorageCellDisassemblyRecipe`（AE2 侧）与 `cn.dancingsnow.neoecoae.*`（NeoECO AE 侧）。源码中没有任何 `appeng.me.*` / `appeng.blockentity.*` 的网络内部实现引用。
- `src/main/templates/META-INF/neoforge.mods.toml` 把 `neoecoae` 声明为 **`optional`**（`versionRange="[21.3.0,)"`）——注意与旧文档的 `required [21.2.0,)` 不同：提交 `456cbfe`（「彻底让 NEOECO 成为软依赖」）后已改为软依赖，由 `StarPlan.java:45` 的 `isLoaded("neoecoae")` 守卫兜底。
- `build.gradle:190` 依赖 `curse.maven:neo-eco-ae-extension-1460639:9813970`。

### 1.2 承担的职责

| 职责 | 载体 | 说明 |
| --- | --- | --- |
| 新增四个等级 `L13`/`L18`/`L24`/`L31` | `api/ECOETier`、`all/NEEECOTiers` | 实现 NeoECO AE 的 `IECOTier`，数值按上游增长规律外推 |
| 复用 NeoECO AE 的方块/方块实体类并注册四个变体 | `all/NEEBlocks`、`all/NEEBlockEntities` | **32 个方块**（8 类 × 4 等级）+ 32 个方块实体，全部是 NeoECO AE 类型，不是新写的方块 |
| 为四个等级补齐多方块定义 | `all/NEEMultiBlocks` + `mixin/NEMultiBlocksMixin` | 上游 `NEMultiBlocks` 只认 L4/L6/L9，这里补 tier 4–7 |
| 存储元件/组件产品线 | `all/NEEItems` | 4 个组件 + 4 个物品元件 + 4 个 Bulk 元件 + 4 个流体元件 + 4 个闪存晶阵 |
| AE2 生态模组存储元件集成 | `integration/*` 六条 | 每条按模组是否存在动态加载 |
| 配方数据生成 | `data/*` | Registrate `ProviderType.RECIPE` 钩子 |
| 客户端模型注册 | `client/*`、`api/ECOECellModels` | 电缆/计算单元模型、存储元件外观模型 |

> **ecoextra 内部没有 `Menu`、`Screen` 或网络包（`CustomPacketPayload`）类。** `ecoextra` 的全部 GUI 行为继承自 NeoECO AE 的方块实体实现（LDlib2 原生 GUI）；本仓库内的 `Menu`/`Screen` 只存在于 `generallogistics` 模块。详见 [§6.2](#62-gui-三件套的实际情况)。

---

## 2 入口与生命周期

### 2.1 `ECOExtra`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.ECOExtra` |
| 类型 | 模块入口 / 注册调度 |
| 所在模块 | `ecoextra` |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/ECOExtra.java`（81 行） |

**职责**：由 `StarPlan` 构造函数**第一个** `new` 出来的模块入口（`StarPlan.java:46`，位于 `isLoaded("neoecoae")` 守卫内）。按固定顺序驱动 7 个注册类 + 集成分发器，并挂接 2 个模组总线监听器与 1 个游戏总线监听器。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `ModuleID` | `public static final String` | `"ecoextra"`，传给 `StarPlan.moduleLoaded` 打日志 |
| `integrationManager` | `private static final IntegrationManager` | 6 条集成共用的分发器，类初始化时立即实例化 |
| `MOD_BUS` | `public static IEventBus` | 构造时复制 `StarPlan.MOD_BUS` 的快照；集成类用它 `addListener` |
| `REGISTRATE` | `public static final NERegistrate` | **`NERegister.REGISTRATE`**（提交 `181bd84` 后改为引用公共层字段；旧文档写的是 `StarPlan.REGISTRATE`，该字段现已不存在于 `StarPlan`） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public ECOExtra(IEventBus modEventBus, ModContainer modContainer)` | 构造流程，见 [§2.2](#22-构造顺序严格按-ecoextrajava31-46) |
| `public static ResourceLocation id(String path)` | 委托 `StarPlan.id(path)`，即 `starplan:<path>` |
| `private void initUpgrades(FMLCommonSetupEvent event)` | `enqueueWork` 内注册 AE2 升级卡：`INTEGRATED_WORKING_STATION` 挂 4 张 `SPEED_CARD`；**12 个**存储元件（物品 4 + Bulk 4 + 流体 4）各挂 `FUZZY_CARD` / `INVERTER_CARD` / `VOID_CARD` 1 张 |
| `private void newRegistrate(NewRegistryEvent event)` | `event.register(NEERegistries.ECO_TIER)`，把自定义等级注册表并入注册表系统 |

**协作关系**：被 `StarPlan` 构造；调用 `NEECreativeTabs` / `NEEItems` / `NEEBlocks` / `NEEBlockEntities` / `NEEDataGen` / `NEEECOTiers` 的静态初始化、`IntegrationManager.compileContent()` / `loadAllIntegrations()`；监听 `FMLCommonSetupEvent`、`NewRegistryEvent`；在 `NeoForge.EVENT_BUS` 上注册 `NEETooltips::register`。

### 2.2 构造顺序（严格按 `ECOExtra.java:31-46`）

```mermaid
sequenceDiagram
    participant SP as "StarPlan(@Mod)"
    participant E as "ECOExtra 构造"
    participant R as "NERegister.REGISTRATE"
    participant IM as "IntegrationManager"
    participant MB as "modEventBus"
    participant GB as "NeoForge.EVENT_BUS"

    SP->>SP: isLoaded("neoecoae") 守卫 (StarPlan.java:45)
    SP->>E: new ECOExtra(modEventBus, modContainer) :46
    E->>R: NEECreativeTabs.register() → 建 "starplan:main" 标签页
    E->>R: NEEItems.register() → 静态块注册 20 个物品
    E->>R: NEEBlocks.register() → 静态块注册 32 个方块
    E->>R: NEEBlockEntities.register() → 静态块注册 32 个方块实体
    E->>R: NEEDataGen.configureDataGen() → 挂 ProviderType.RECIPE
    E->>R: NEEECOTiers.register() → 静态块注册 l13/l18/l24/l31
    E->>E: StartupNotificationManager "Loading Integrations"
    E->>IM: compileContent() → 扫描注解 @Integration
    E->>IM: loadAllIntegrations() → 按 modid 存在性实例化+apply()
    E->>E: StartupNotificationManager "Integrations Load Complete"
    E->>MB: addListener(initUpgrades)
    E->>MB: addListener(newRegistrate)
    E->>GB: addListener(NEETooltips::register)
    E->>SP: StarPlan.moduleLoaded("ecoextra") → 打日志
```

要点：

1. **顺序即依赖**。`NEECreativeTabs` 必须最先 —— `NEEBlocks` 与 `NEEItems` 的静态块都先调 `REGISTRATE.defaultCreativeTab(NEECreativeTabs.AECO)`（`NEEItems.java:58`、`NEEBlocks.java` 静态块首行）。
2. `NEEDataGen.configureDataGen()` 在 `NEEECOTiers.register()` **之前**调用，但它只往 Registrate 挂 provider，不依赖等级。
3. `MOD_BUS` 与 `REGISTRATE` 是外部字段的拷贝。由于 `ECOExtra` 由 `StarPlan` 构造器内 `new`，此时 `StarPlan.MOD_BUS` 已被赋值为传入的 `modEventBus`，两者同一实例。
4. 集成分发器在 `initUpgrades` 监听器**之前**执行；集成类自己再往 `MOD_BUS` 追加监听器（如 `AE2LightningTechIntegration.apply()` 末行 `ECOExtra.MOD_BUS.addListener(this::commonSetup)`）。

### 2.3 客户端 `ECOEClient`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.client.ECOEClient` |
| 类型 | 客户端入口 |
| 所在模块 | `ecoextra` |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/client/ECOEClient.java`（16 行） |

**职责**：把 ecoextra 的客户端初始化拆成两个阶段——「注册期」与「客户端 setup 期」。它自己没有逻辑，只做转发。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void register(ModContainer container)` | 调 `NEEExtraModels.register()`，然后 **`container.getEventBus().addListener(NEEExtraModels::onRegisterExtraModels)`** 显式挂接模型事件监听 |
| `public static void onClientSetup()` | 调 `ECOECellModels.runDeferredRegistration()`（空方法，见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 5） |

**协作关系**：唯一调用方是 `StarPlanClient`，且**两处调用都在 `isLoaded("neoecoae")` 守卫内**：

| 调用点 | 时机 |
| --- | --- |
| `StarPlanClient.java:21` `ECOEClient.register(container)` | `@Mod(value = MODID, dist = CLIENT)` 构造函数体内——**注册期**，此时 Registrate 条目尚未绑定物品实例 |
| `StarPlanClient.java:28` `ECOEClient.onClientSetup()` | `@EventBusSubscriber(modid = MODID, value = Dist.CLIENT)` 的 `static void onClientSetup(FMLClientSetupEvent)`——**客户端 setup 期** |

> **签名变化（相对旧文档）**：旧版 `register()` 无参，现为 `register(ModContainer container)`。变化原因是 `NEEExtraModels.onRegisterExtraModels` 不再靠 `@EventBusSubscriber` 自动发现（该类**没有**该注解），而是由 `ECOEClient` 通过 `container.getEventBus().addListener(...)` 显式挂接。

> ⚠️ 待确认：`NEEExtraModels.register()` 在 `StarPlanClient` 构造函数（注册期）即执行，但它内部调用的 `ECOComputationModels.registerCableModel(IECOTier, ResourceLocation, ResourceLocation)` / `registerCellModel(ItemEntry, ResourceLocation, ResourceLocation)` 来自上游 NeoECO AE，其是否要求「注册完成后」调用，无法从本仓库源码确认。

---

## 3 类清单（覆盖全部 34 类）

| # | 类 | 子包 | 行 | 一句话职责 |
| --- | --- | --- | --- | --- |
| 1 | `ECOExtra` | 根 | 81 | 模块入口与注册调度 |
| 2 | `NEECreativeTabs` | `all` | 24 | 建 `starplan:main` 创造标签页并设为 Registrate 默认 |
| 3 | `NEEItems` | `all` | 273 | 注册 20 个物品（组件/元件/闪存晶阵）并内联配方 |
| 4 | `NEEBlocks` | `all` | 379 | 注册 32 个方块并生成 blockstate/lang |
| 5 | `NEEBlockEntities` | `all` | 94 | 把 32 个方块绑定到 NeoECO AE 方块实体类型并挂 ticker |
| 6 | `NEEECOTiers` | `all` | 25 | 注册 `starplan:l13/l18/l24/l31` 四个 `IECOTier` 条目 |
| 7 | `NEEMultiBlocks` | `all` | 281 | 为四等级构建多方块定义，提供 tier→definition 映射 |
| 8 | `NEETooltips` | `all` | 171 | 监听 `ItemTooltipEvent`，给上游方块补 Shift 提示 |
| 9 | `NEERegistries` | `all` | 23 | 定义并持有 `starplan:eco_tier` 注册表对象 |
| 10 | `ECOETier` | `api` | 84 | 7 个等级（L4–L31）的数值枚举，实现 `IECOTier` |
| 11 | `ECOECellModels` | `api` | 25 | 把存储元件物品映射到 block/cell 外观模型 |
| 12 | `Integration` | `api.integration` | 9 | 标记注解，`String value()` = 目标 modid |
| 13 | `IntegrationInstance` | `api.integration` | 99 | 用 `MethodHandle` 持有集成类对象与 `apply`/`applyClient` 句柄 |
| 14 | `IntegrationManager` | `api.integration` | 70 | 扫描注解、按 modid 存在性实例化并调用 |
| 15 | `ECOEStorageSystemBlockEntity` | `blocks.entity.storage` | 32 | 唯一自写方块实体子类，提供 4 个等级绑定静态工厂 |
| 16 | `ECOEClient` | `client` | 16 | 客户端入口，转发两阶段初始化 |
| 17 | `NEEExtraModels` | `client.all` | 61 | 注册 16 个附加模型 + 4 组电缆模型 + 4 组计算单元模型 |
| 18 | `NEEDataGen` | `data` | 14 | 把配方 provider 挂到 `ProviderType.RECIPE` |
| 19 | `NEERecipeGenerator` | `data.recipe` | 9 | 转发层，调用 `ECOEMachineRecipes.init` |
| 20 | `ECOEMachineRecipes` | `data.recipe` | 288 | 全部 32 条方块/晶阵配方的真实生成逻辑 |
| 21 | `NEETextures` | `gui.theme` | 19 | 合成 GUI 的 8 个等级图标 `IGuiTexture` 常量 |
| 22 | `AE2LightningTechIntegration` | `integration.ae2lt` | 38 | 注册 4 个闪电元件、绑模型、挂升级卡 |
| 23 | `NEELightningItems` | `integration.ae2lt` | 47 | 4 个 `ECOStorageCellItem`，key 类型 `LightningKeyType.INSTANCE` |
| 24 | `AE2OmniCellsIntegration` | `integration.ae2omnicells` | 65 | 注册 12 个万能元件、双阶段模型注册、挂升级卡 |
| 25 | `NEEOmniItems` | `integration.ae2omnicells` | 141 | 3 族 × 4 等级万能元件 |
| 26 | `AppFluxIntegration` | `integration.appflux` | 43 | 注册 4 个 FE 元件、绑模型、挂升级卡 |
| 27 | `NEEAppFluxItems` | `integration.appflux` | 112 | 4 个 `ECOFeStorageCellItem`，key `NEAppFluxCellTypes.FLUX` |
| 28 | `AppMekIntegration` | `integration.appmek` | 41 | 注册 4 个化学品元件、绑模型、挂升级卡 |
| 29 | `NEEAppMekItems` | `integration.appmek` | 109 | 4 个 `ECOChemicalStorageCellItem` |
| 30 | `DataEnergisticsIntegration` | `integration.dataenergistics` | 37 | 注册 4 个数据元件与模型、挂升级卡 |
| 31 | `ECOEDataStorageCellItem` | `integration.dataenergistics` | 62 | 自定义数据元件子类，解决上游容量模型不支持 tier 4+ |
| 32 | `NEEDataItems` | `integration.dataenergistics` | 50 | 4 个数据元件的 Registrate 定义（含条件配方） |
| 33 | `ILDLibPlugin` | `integration.ldlib` | 18 | LDlib2 插件，注册两个类型访问器 |
| 34 | `NEMultiBlocksMixin` | `mixin` | 33 | 在 `RETURN` 处替换三个 `getXxxSystemDefinition` 返回值 |

---

## 4 子包逐个说明

### 4.0 模块内结构图

```mermaid
graph TB
    subgraph Entry["入口层"]
        E["ECOExtra"]
        C["client/ECOEClient"]
    end
    subgraph All["all（8 类，注册层）"]
        CT["NEECreativeTabs"]
        IT["NEEItems"]
        BL["NEEBlocks"]
        BE["NEEBlockEntities"]
        TI["NEEECOTiers"]
        MB["NEEMultiBlocks"]
        TP["NEETooltips"]
        RG["NEERegistries"]
    end
    subgraph API["api（2）+ api.integration（3）"]
        TR["ECOETier"]
        CM["ECOECellModels"]
        IN["@Integration"]
        II["IntegrationInstance"]
        IM["IntegrationManager"]
    end
    subgraph Impl["实现子包"]
        BEE["blocks.entity.storage<br/>ECOEStorageSystemBlockEntity"]
        MX["mixin<br/>NEMultiBlocksMixin"]
        CL["client.all<br/>NEEExtraModels"]
        DG["data<br/>NEEDataGen"]
        RT["data.recipe<br/>NEERecipeGenerator"]
        MC["data.recipe<br/>ECOEMachineRecipes"]
        GTH["gui.theme<br/>NEETextures"]
    end
    subgraph Int["integration（6 子包，13 类）"]
        I1["ae2lt"]
        I2["ae2omnicells"]
        I3["appflux"]
        I4["appmek"]
        I5["dataenergistics"]
        I6["ldlib"]
    end

    E --> CT --> BL
    E --> IT
    E --> BL
    E --> BE --> BEE
    E --> TI --> TR
    E --> IM --> II
    E --> DG --> RT --> MC
    E -.->|"addListener"| TP
    BL --> TR
    BE --> TR
    IT --> TR
    CM --> IT
    C --> CL
    C --> CM
    MX --> MB
    MB --> BL
    Int --> CM
    I6 --> RG
    GTH -.->|"import 但未使用"| TR
```

### 4.1 `all`（8 类）

| 类 | 一句话职责 |
| --- | --- |
| `NEECreativeTabs` | 建 `starplan:main` 创造标签页，并把它设为 Registrate 默认标签页 |
| `NEEItems` | 注册 20 个物品（组件/元件/闪存晶阵）并内联配方 |
| `NEEBlocks` | 注册 32 个方块（三条子系统 × 四等级）并生成 blockstate/lang |
| `NEEBlockEntities` | 把 32 个方块绑定到 NeoECO AE 的方块实体类型并挂 ticker |
| `NEEECOTiers` | 注册 `starplan:l13/l18/l24/l31` 四个 `IECOTier` 条目 |
| `NEEMultiBlocks` | 为四等级构建多方块定义，并提供 tier→definition 映射 |
| `NEETooltips` | 监听 `ItemTooltipEvent`，给上游方块补 Shift 提示 |
| `NEERegistries` | 定义并持有 `starplan:eco_tier` 注册表对象 |

#### `NEEItems`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEEItems` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEItems.java`（273 行） |

**职责**：ecoextra 全部 20 个物品的 Registrate 定义。配方全部内联在注册链上（`.recipe(...)`），因此数据生成与注册耦合。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `ECO_CELL_COMPONENT_1G/4G/16G/64G` | `ItemEntry<MaterialItem>` | 4 个存储组件，配方为 `IntegratedWorkingStationRecipe`（能量 144000，需上一级组件 ×3 + 超导锭 ×64 + 超导处理器 ×64 + 晶体锭） |
| `ECO_ITEM_CELL_1G/4G/16G/64G` | `ItemEntry<ECOStorageCellItem>` | 物品元件，`AEKeyType.items()` + `NECellTypes.ITEM`，对应 L13/L18/L24/L31 |
| `ECO_BULK_ITEM_CELL_1G/4G/16G/64G` | `ItemEntry<ECOStorageCellItem>` | Bulk 元件，`NECellTypes.BULK_ITEM`，容量取 `tier.getStorageTotalBytes()` |
| `ECO_FLUID_CELL_1G/4G/16G/64G` | `ItemEntry<ECOStorageCellItem>` | 流体元件，`AEKeyType.fluids()` + `NECellTypes.FLUID` |
| `ECO_COMPUTATION_CELL_L13/L18/L24/L31` | `ItemEntry<ECOComputationCellItem>` | 闪存晶阵，`stacksTo(8)` + `Rarity.EPIC` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static ItemEntry<ECOComputationCellItem> createComputationCell(String tierString, IECOTier tier)` | 建闪存晶阵；英文名 `<tierString>.replace("l", "CE")`，如 `l13` → `ECO - CE13 Flash Crystal Matrix` |
| `private static ItemEntry<ECOStorageCellItem> bulkItemCell(String name, ECOETier tier, String size, ItemEntry<?> component)` | 建 Bulk 元件：容量 `tier.getStorageTotalBytes()`，类型数 `Math.toIntExact(Math.min(capacity, Integer.MAX_VALUE))`，空闲耗电 `capacity / 1048576.0F` |
| `public static void register()` | **空方法**，仅用于触发类加载与静态块 |

**Bulk 元件的三个特殊处理**：

1. `.model(ItemModelUtil.cellModel("bulk_item", size))` —— 走 `starplan:item/cell/bulk_item_<size>` 模板。
2. `.removeTab(NEECreativeTabs.AECO.getKey())`（`:51`）—— **不出现在创造标签页**，但配方仍会生成。
3. 英文名用 `"ECO - LE" + level + " Storage Matrix (Bulk Item)"`，其中 `level = tier.name().substring(1)`（如 `L13` → `13`）。

**协作关系**：依赖上游 `NEItems` 的 `ECO_CELL_COMPONENT_256M` / `ENERGIZED_SUPERCONDUCTIVE_INGOT` / `SUPERCONDUCTING_PROCESSOR` / `CRYSTAL_INGOT` / `CRYSTAL_MATRIX` / `ECO_ITEM_CELL_HOUSING` / `ECO_FLUID_CELL_HOUSING`；`ECOECellModels`、`NEETooltips`、`NEEExtraModels`、`ECOExtra.initUpgrades` 依赖其字段。

#### `NEEBlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEEBlocks` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEBlocks.java`（379 行） |

**职责**：**32 个方块**（8 类 × 4 等级）的 Registrate 定义，每个都带完整的 `blockstate` provider 与物品模型。方块类全部来自 NeoECO AE，ecoextra 只提供实例与资产映射。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static BlockEntry<ECOStorageSystemBlock> createStorageSystem(String level, Rarity rarity)` | 7 个模型（`controller_<level>_off` / `_formed` / `_formed_mirrored` / `_formed_input` / `_formed_input_mirrored` / `_formed_output` / `_formed_output_mirrored`）按 `FORMED` + `STORAGE_MODE` + `MIRRORED` 三级嵌套选择 |
| `private static BlockEntry<ECOEnergyCellBlock> createEnergyCell(String tierLevel, BlockEntry<ECOEnergyCellBlock> stapleA)` | 模型随 `ECOEnergyCellBlock.LEVEL` 变化（`cell_<tier>_<level>`）；配方 `AAA/ABA/AAA`，A = 上一级能量单元（L13 用上游 `ENERGY_CELL_L9`），B = 超导处理器 |
| `private static BlockEntry<ECOCraftingParallelCore> createParallelCore(String level, IECOTier tier, Rarity rarity)` | 合成并行核心，`(p, tier)` 构造 |
| `private static BlockEntry<ECOCraftingSystem> createCraftingSystem(String level, Rarity rarity)` | 含 `NETWORK_SWITCH` / `HIGH_ENERGY_NETWORK_SWITCH` 专有模型 |
| `private static BlockEntry<ECOComputationSystem> createComputationSystem(String level, Rarity rarity)` | 同上；额外 `noOcclusion()` |
| `private static BlockEntry<ECOComputationParallelCore> createComputationParallelCore(String level, IECOTier tier, Rarity rarity)` | 计算并行核心 |
| `private static BlockEntry<ECOComputationThreadingCore> createComputationThreadingCore(String level, IECOTier tier, Rarity rarity)` | 三态模型 off / formed / working（`WORKING` 优先级最高） |
| `private static BlockEntry<ECOComputationCoolingController> createComputationCoolingController(String level, Rarity rarity)` | 成型时旋转 +270°，未成型 +180° |
| `private static String getTierLevel(String tierLevel)` | 配方解锁判据：映射 `l13→l9`、`l18→l13`、`l24→l18`、`l31→l31` |

**全部方块统一属性**：

- `initialProperties(() -> Blocks.IRON_BLOCK)`（铁块硬度/抗爆基线）
- 标签 `BlockTags.MINEABLE_WITH_PICKAXE` + `BlockTags.NEEDS_STONE_TOOL`
- 物品 `Rarity.EPIC`
- 方块状态高度依赖 NeoECO AE 的属性：`FORMED`、`MIRRORED`、`STORAGE_MODE`（`ECOStorageInterfaceMode.INPUT/OUTPUT`）、`NETWORK_SWITCH`、`HIGH_ENERGY_NETWORK_SWITCH`、`WORKING`、`LEVEL`、`HORIZONTAL_FACING`

**协作关系**：静态块首行 `REGISTRATE.defaultCreativeTab(NEECreativeTabs.AECO)`；被 `NEEBlockEntities`（`.forBlock(...)`）、`NEEMultiBlocks`（多方块定义）、`NEETooltips`（提示集合）、以及**跨模块**的 `generallogistics/datagen/GLBlockTagsProvider`（合并 mineable/pickaxe 标签）引用。

#### `NEEBlockEntities`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEEBlockEntities` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEBlockEntities.java`（94 行） |

**职责**：把 32 个方块与 NeoECO AE 的方块实体类型配对，并为其中 **12 个**（4 存储控制器 + 4 合成控制器 + 4 计算控制器）挂服务端 ticker。**这是 ecoextra 里唯一决定 tick 行为的注册点**。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static NEBlockEntityEntry<ECOCraftingSystemBlockEntity> createCraftingSystem(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOCraftingSystemBlockEntity>> block)` | `tierBlockEntityBlockLinked("crafting_system_" + tierString, tier, ...)` + `.serverTicker(ECOCraftingSystemBlockEntity::tick)` |
| `private static NEBlockEntityEntry<ECOComputationSystemBlockEntity> createComputationSystem(IECOTier tier, String tierString, BlockEntry<? extends NEBlock<ECOComputationSystemBlockEntity>> block)` | 同上，`computation_system_` 前缀 + `.serverTicker(ECOComputationSystemBlockEntity::tick)` |
| `private static NEBlockEntityEntry<...> createCraftingParallelCore / createComputationParallelCore / createComputationThreadingCore / createComputationCoolingController` | 均**不挂 ticker** |
| `public static void register()` | 空方法，触发类加载 |

存储控制器的 tick 在静态块里直接指定：`REGISTRATE.blockEntityBlockLinked("storage_system_l13", ECOEStorageSystemBlockEntity::createL13).forBlock(...).validBlock(...).serverTicker(ECOStorageSystemBlockEntity::tick).register()`（`:60-63`）。能量单元（`:64-67`）用 `tierBlockEntityBlockLinked("energy_cell_" + tierString, ECOETier.Lxx, ECOEnergyCellBlockEntity::new)` 且不挂 ticker。

两条注册 API 的分工：

- `blockEntityBlockLinked(name, factory)` —— 工厂签名为 `(type, pos, state)`，用于存储控制器（它需要额外传 `IECOTier`，由 `ECOEStorageSystemBlockEntity.createL1x` 提供）。
- `tierBlockEntityBlockLinked(name, tier, factory)` —— 工厂带 `IECOTier` 形参，用于其余 7 类。

#### `NEEMultiBlocks`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEEMultiBlocks` |
| 类型 | 多方块定义构建器 / 查找表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEMultiBlocks.java`（281 行） |

**职责**：为 L13/L18/L24/L31 四等级分别生成存储 / 计算 / 合成三条子系统的 `MultiBlockDefinition`，并提供 `IECOTier → MultiBlockDefinition` 的分派方法供 Mixin 调用。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `AddLength` | `private static final int`（值 `0`） | 预留的长度修正量，当前为 0 |
| `SSMaxLength` | `public static final int` | `NEConfig.storageSystemMaxLength + AddLength` |
| `CoSMaxLength` | `public static final int` | `NEConfig.computationSystemMaxLength + AddLength` |
| `CrSMaxLength` | `public static final int` | `NEConfig.craftingSystemMaxLength + AddLength` |
| `STORAGE_SYSTEM_L13..L31` | `public static final MultiBlockDefinition` | 4 个存储多方块 |
| `COMPUTATION_SYSTEM_L13..L31` | 同上 | 4 个计算多方块 |
| `CRAFTING_SYSTEM_L13..L31` | 同上 | 4 个合成多方块 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static MultiBlockDefinition getComputationSystemDefinition(IECOTier tier)` | `switch (tier.getTier())`：`case 1..3` 返回上游 `COMPUTATION_SYSTEM_L4/L6/L9`（经 `import static cn.dancingsnow.neoecoae.all.NEMultiBlocks.*`），`case 4..7` 返回本模块 L13/L18/L24/L31，`default` 返回 `null` |
| `public static MultiBlockDefinition getStorageSystemDefinition(IECOTier tier)` | 同上，存储侧 |
| `public static MultiBlockDefinition getCraftingSystemDefinition(IECOTier tier)` | 同上，合成侧 |
| `private static MultiBlockDefinition createCraftingSystem(BlockEntry<ECOCraftingSystem> main, BlockEntry<ECOCraftingParallelCore> parallelCore)` | 18 个固定格 + 6 个 `setBlockRepeatable` + 6 个 `setBlockWithRepeatShifted`；`expandMin(1)` / `expandMax(CrSMaxLength - 4)` |
| `private static MultiBlockDefinition createComputationSystem(...)` | 同上，`CoSMaxLength - 4`，含冷却控制器占位 |
| `private static MultiBlockDefinition storageSystem(Holder<Block> owner, BlockState system, BlockState energyCell)` | 存储三方块：固定格 + repeatable（驱动 + 能量单元 + 通风口）+ shifted casing；`SSMaxLength - 4` |
| `private static BlockPos pos(int x, int y, int z)` | 相对坐标辅助 |

**多方块轮廓**（三套结构共用同一主控制器朝向约定，`pos(x,y,z)` 均为相对坐标）：

| 位置 | 存储 | 计算 | 合成 |
| --- | --- | --- | --- |
| `(1,1,0)` | 本等级存储控制器 | 本等级计算控制器 | 本等级合成控制器 |
| `(2,1,1)` | `STORAGE_INTERFACE` | `COMPUTATION_INTERFACE` | `CRAFTING_INTERFACE` |
| `(2,0,1)` / `(2,2,1)` | casing | casing | `OUTPUT_HATCH` / `INPUT_HATCH` |
| `(-1,y,0)` 可重复 | `ECO_DRIVE` ×3（y=0/1/2） | `COMPUTATION_TRANSMITTER`（y=1）、`COMPUTATION_DRIVE` ×2（y=0/2） | `CRAFTING_WORKER`（y=1）、`<parallelCore>` ×2（y=0/2） |
| `(-1,y,1)` 可重复 | `energyCell`（y=0/2）+ `STORAGE_VENT`（y=1） | `parallelCore`（y=0/2）+ `threadingCore`（y=1） | `CRAFTING_PATTERN_BUS` ×2（y=0/2）+ `CRAFTING_VENT`（y=1） |
| shifted casing | `(0,y,z)` 偏移 **1** | `(-1,y,z)` 偏移 0（`(-1,1,0)` 换 `cooler`） | `(-1,y,z)` 偏移 0 |
| `expandMax` | `SSMaxLength - 4` | `CoSMaxLength - 4` | `CrSMaxLength - 4` |

`onFormed` 回调统一做三件事：置 `NEBlock.FORMED = true`、按需设置 `ECOMachineCasing.INVISIBLE`、写回世界。存储/合成的隐形判定是「距控制器中心 `(1.5,1.5,0.5)` 的平方距离 ≤ 3」；计算系统则无条件 `INVISIBLE = true`，且额外保存/恢复方块实体（`level.setBlockAndUpdate` 后 `level.setBlockEntity(be)`）。

**协作关系**：静态块引用 `NEEBlocks` 32 个方块；`DEFINITIONS::add`（来自上游 `NEMultiBlocks` 的静态导入）把定义登记进上游表；被 `NEMultiBlocksMixin` 调用。

**一处注册登记差异（源码可验证）**：三个构建器的收尾调用不同——

| 构建器 | 收尾调用 | 位置 |
| --- | --- | --- |
| `createCraftingSystem` | `.create(DEFINITIONS::add)` | `NEEMultiBlocks.java:90` |
| `createComputationSystem` | `.create(DEFINITIONS::add)` | `:148` |
| `storageSystem` | **`.create()`**（**无** `DEFINITIONS::add`） | `:205` |

即 4 个存储多方块定义**未被登记进上游 `DEFINITIONS` 表**，而计算/合成各 4 个已登记。是否影响存储多方块的成型判定取决于上游如何使用 `DEFINITIONS`（⚠️ 上游代码不在本仓库，无法验证）。见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 N3。

**两套 `onFormed` 隐形判定也不同**（旧文档未区分）：

| 子系统 | `ECOMachineCasing.INVISIBLE` 判定 |
| --- | --- |
| 存储（`:187-205`） | `myPos.distanceToSqr(new Vec3(1.5, 1.5, 0.5)) <= 3`（按距控制器中心距离，`:198`） |
| 计算（`:133-148`） | **无条件 `true`**（`:140`），且额外 `level.getBlockEntity(pos)` → `setBlockAndUpdate` → `level.setBlockEntity(be)`（`:145`）保存/恢复方块实体 |
| 合成（`:75-90`） | 与存储相同（按距离 ≤ 3，`:84`） |

#### `NEETooltips`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEETooltips` |
| 类型 | 事件处理器 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEETooltips.java`（171 行） |

**职责**：在 `ItemTooltipEvent` 上为 ecoextra 与上游 NeoECO AE 的方块物品追加 Shift 展开提示。文本全部来自上游翻译键（`tooltip.neoecoae.*`），ecoextra 只负责「在正确的物品上出现」。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `HOLD_SHIFT` | `private static final Component` | `tooltip.neoecoae.holdshift`，灰色 |
| `STORAGE_SYSTEMS` / `COMPUTATION_SYSTEMS` / `CRAFTING_SYSTEMS` | `private static final Set<Item>` | 各 4 个 ecoextra 控制器物品 |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void register(ItemTooltipEvent event)` | 按物品分流追加提示；Shift 未按下时只追加一条 `HOLD_SHIFT` |
| `private static void addTooltips(List<Component> tooltip, TooltipFlag flags, Component... tooltips)` | 判定 Shift 状态并批量追加 |

**协作关系**：`ECOExtra` 构造里 `NeoForge.EVENT_BUS.addListener(NEETooltips::register)`（`ECOExtra.java:44`）。依赖 `NEConfig.storageSystemMaxLength` / `computationSystemMaxLength` / `craftingSystemMaxLength`，因此提示中的最大长度反映上游配置文件。

#### `NEEECOTiers` 与 `NEERegistries`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEEECOTiers` / `...all.NEERegistries` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEECOTiers.java`（25 行）、`.../NEERegistries.java`（23 行） |

**职责**：`NEEECOTiers extends NEEcoTiers`（上游类），把 4 个 `ECOETier` 枚举常量注册成 `starplan:eco_tier` 注册表条目；`NEERegistries` 持有该注册表本体与其 `ResourceKey`。

**关键成员**：

| 成员 | 说明 |
| --- | --- |
| `NEEECOTiers.L13/L18/L24/L31` | `RegistryEntry<IECOTier, ECOETier>`，`REGISTRATE.ecoTier("<name>", () -> ECOETier.Lxx).register()` |
| `NEERegistries.ECO_TIER` | `Registry<IECOTier>`，静态块 `new RegistryBuilder<>(Keys.ECO_TIER).sync(true).maxId(256).create()` |
| `NEERegistries.Keys.ECO_TIER` | `ResourceKey<Registry<IECOTier>>` = `starplan:eco_tier` |

#### `NEECreativeTabs`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.all.NEECreativeTabs` |
| 类型 | 注册表 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/all/NEECreativeTabs.java`（24 行） |

**关键字段**：`public static final RegistryEntry<CreativeModeTab, CreativeModeTab> AECO`，经 `REGISTRATE.defaultCreativeTab("main", builder)` 创建。

| 项 | 值 |
| --- | --- |
| 注册名 | `starplan:main` |
| 标题翻译键 | `itemGroup.starplan.main` = `Neo ECO AE Addon`（经 `REGISTRATE.addLang("itemGroup", StarPlan.id("main"), ...)`） |
| 图标 | `NEEBlocks.STORAGE_SYSTEM_L31.asStack()` |

### 4.2 `api`（2 类）

#### `ECOETier`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.api.ECOETier` |
| 类型 | 枚举 / 等级数据模型 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/api/ECOETier.java`（84 行） |

**职责**：实现 `cn.dancingsnow.neoecoae.api.IECOTier`，是 ecoextra 全部数值扩展的唯一来源。它**同时包含**上游 L4/L6/L9 与本模块 L13/L18/L24/L31 七个常量——L4–L9 的数值在此重复声明并与上游对齐，L13+ 是本模块新增。

**枚举数值表**（源码 `ECOETier.java:26-32`，构造形参顺序：`tier, crafterParallel, overclockedCrafterParallel, cpuAccelerators, cpuThreads, cpuTotalBytes, storageTotalBytes, powerStorageSize, cpuOverlayTexture`）：

| 常量 | tier | crafterParallel | overclocked | cpuAccelerators | cpuThreads | cpuTotalBytes | storageTotalBytes | powerStorageSize | CPU 覆盖贴图 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| L4 | 1 | 24 | 32 | 64 | 4 | `1L<<26` | `1L<<24` | 10,000,000 | `neoecoae:...l4.png` |
| L6 | 2 | 72 | 96 | 192 | 16 | `1L<<28` | `1L<<26` | 100,000,000 | `neoecoae:...l6.png` |
| L9 | 3 | 256 | 384 | 576 | 64 | `1L<<30` | `1L<<28` | 1,000,000,000 | `neoecoae:...l9.png` |
| L13 | 4 | 768 | 1152 | 1728 | 64 | `1L<<32` | `1L<<30` | 10,000,000,000 | `starplan:...l13.png` |
| L18 | 5 | 2304 | 3456 | 5184 | 64 | `1L<<34` | `1L<<32` | 10,000,000,000 | `starplan:...l18.png` |
| L24 | 6 | 6912 | 10368 | 15552 | 64 | `1L<<36` | `1L<<34` | 100,000,000,000 | `starplan:...l24.png` |
| L31 | 7 | 20736 | 31104 | 46656 | 64 | `1L<<38` | `1L<<36` | 100,000,000,000 | `starplan:...l31.png` |

（贴图完整路径为 `textures/gui/cpu_overlay/l*.png`；`cpuTotalBytes` / `storageTotalBytes` 以位运算为准确值。）

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public int getCPUAccelerators()` | 计算并行加速器数 |
| `public int getCPUThreads()` | 计算线程数 |
| `public long getCPUTotalBytes()` | 计算单元总字节 |
| `public ResourceLocation getCPUOverlayTexture()` | GUI 上的 CPU 等级覆盖贴图 |
| `public int getTier()` | 等级序号（1–7），`NEEMultiBlocks` 的三个 switch 依赖它（Lombok `@Generated`） |
| `public long getStorageTotalBytes()` | 存储总字节，`NEEItems` / `NEEOmniItems` / `NEEDataItems` 用它算元件容量（Lombok `@Generated`） |
| `public long getPowerStorageSize()` | 能量单元容量（Lombok `@Generated`） |
| `getCrafterParallel()` / `getOverclockedCrafterParallel()` | 由 Lombok `@Getter` 生成 |

> **类注释与实现不符（以代码为准）**：`ECOETier.java:16-23` 的类注释写的是「L13 等级实现 (tier=4)」并列出 4 个公式（如 `cpuThreads: 4^tier`、`cpuTotalBytes: 1<<(24+2*tier)`），但实际枚举含 7 个常量，且 `cpuThreads` 在 L13 之后恒为 64（不再按 4^tier 增长）、`powerStorageSize` 在 L18/L24/L31 恒为 10B/100B/100B（不随公式增长）。类注释已自行标注「以代码为准」。**以枚举常量为准。**

**协作关系**：被 `NEEBlocks`、`NEEBlockEntities`、`NEEItems`、`NEEECOTiers`、`ECOEStorageSystemBlockEntity`、`client.all.NEEExtraModels` 与六条集成类使用；`ECOEMachineRecipes` 通过 `NEEBlocks` 间接依赖。

#### `ECOECellModels`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.api.ECOECellModels` |
| 类型 | 静态注册表（继承上游 `cn.dancingsnow.neoecoae.api.ECOCellModels`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/api/ECOECellModels.java`（25 行） |

**职责**：静态块里把 12 个存储元件映射到 `starplan:block/cell/storage_cell_l{13,18,24,31}_{item,bulk,fluid}` 外观模型。上游 `ECOCellModels` 的静态块在本类之前跑（子类先初始化父类），因此上游元件先注册、ecoextra 元件后追加。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void runDeferredRegistration()` | **空方法**（`:23-24`），仅作为客户端延迟注册的占位入口 |

**协作关系**：被 `ECOEClient.onClientSetup()` 调空方法；其真正注册发生在**类初始化**时（首次静态访问）。六条集成类在 `apply()` 里继续调用父类的 `register(...)`。

> ⚠️ 待确认：静态块直接引用 `NEEItems.*` 字段，这些字段在 `NEEItems` 静态块中由 Registrate 创建。若 `ECOECellModels` 首次初始化早于 `NEEItems` 静态块完成，字段将为 `null`。本仓库内可验证的调用点只有 `ECOEClient.onClientSetup()`（客户端 setup 期，晚于注册），但从静态初始化时序角度无编译期保证。`runDeferredRegistration()` 为空说明「延迟」这一步在此版本并未真正实现。

> ⚠️ 待确认：`_item` / `_fluid` 系列的 8 个外观模型在 `assets/starplan/models/block/cell/` 下**真实存在**，但静态块引用的 4 个 **bulk** 外观模型（`storage_cell_l13/l18/l24/l31_bulk.json`）**在该目录下不存在**（该目录实测只有 `_chemical`/`_complex_omni`/`_data`/`_fe`/`_fluid`/`_item`/`_lightning`/`_mana`/`_omni`/`_quantum_omni`/`_source` 十一族）。运行时上游 `ECOCellModels` 对缺失模型的行为（回退/报错）无法从本仓库源码确认。见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 3。

### 4.3 `api/integration`（3 类）

| 类 | 一句话职责 |
| --- | --- |
| `Integration` | 标记注解，`String value()` = 目标 modid |
| `IntegrationInstance` | 用 `MethodHandle` 持有一个集成类的类对象、实例、`apply`/`applyClient` 句柄 |
| `IntegrationManager` | 扫描 `ModFileScanData` 找注解、按 modid 存在性实例化并调用 |

#### `Integration`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.api.integration.Integration` |
| 类型 | 注解（`@Target(ElementType.TYPE)`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/api/integration/Integration.java`（9 行） |

**职责**：唯一成员 `String value()`，填写目标模组的 **modid**（不是显示名）。当前 5 处用法：`@Integration("ae2lt")`、`@Integration("ae2omnicells")`、`@Integration("appflux")`、`@Integration("appmek")`、`@Integration("data_energistics")`。

#### `IntegrationInstance`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.api.integration.IntegrationInstance` |
| 类型 | 反射包装（`public final class`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/api/integration/IntegrationInstance.java`（99 行） |

**职责**：把一个集成类从「字符串类名」变成「可调用实例」。构造时不加载类，`newInstance()` 时才 `Class.forName` 并解析句柄——这是**类隔离的关键**：只有目标模组存在时才会触碰其类。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `log` | `private static final Logger` | `LoggerFactory.getLogger(IntegrationInstance.class)`，日志以本类名义输出 |
| `modid` | `private final String` | 目标 modid |
| `className` | `private final String` | 集成类的全限定名（来自注解的 `memberName()`） |
| `clazz` | `private Class<?>` | 延迟解析 |
| `instance` | `private Object` | 延迟构造 |
| `constructor` | `private MethodHandle` | `()V` 构造句柄 |
| `loader` | `private MethodHandle` | `apply()V`，不存在则为 `null` |
| `clientLoader` | `private MethodHandle` | `applyClient()V`，不存在则为 `null` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public IntegrationInstance(String modid, String className)` | 只存两个字符串，零类加载 |
| `public void newInstance()` | 首次调用解析类与三个句柄；两者都为 `null` 时 `log.warn("Integration {} does not declare any loader method.")`；句柄齐备后构造实例 |
| `public void invoke()` | 有 `loader` 则调用 `apply()` |
| `public void invokeClient()` | 有 `clientLoader` 则调用 `applyClient()` |
| `public String modid()` / `public Object instance()` | 访问器 |
| `public boolean equals(Object obj)` / `public int hashCode()` | 基于 `(modid, className)`，供 `Multimap` 去重 |
| `public String toString()` | 便于日志 |

> `newInstance()` / `invoke()` / `invokeClient()` 失败时抛出带 `RuntimeException` 包装的异常（消息形如 `Failed to invoke integration <className>#applyClient`）。

#### `IntegrationManager`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.api.integration.IntegrationManager` |
| 类型 | 注册表 / 分发器 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/api/integration/IntegrationManager.java`（70 行） |

**职责**：两阶段加载——「编译期扫描」与「运行期按需实例化」。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `instances` | `private final Multimap<String, IntegrationInstance>` | `MultimapBuilder.hashKeys().hashSetValues().build()`，key = modid |
| `INTEGRATION_NAME` | `public static final String` | `"L" + Integration.class.getName().replace(".", "/") + ";"`，即注解的 JVM 描述符，用于匹配 `ModFileScanData` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public void compileContent()` | 遍历 `LoadingModList.get().getModFiles()`，对 `annotation.annotationType().getDescriptor().equals(INTEGRATION_NAME)` 且 `targetType() == ElementType.TYPE` 的注解建 `IntegrationInstance`（每个候选打 `log.info("Considering integration {} for {}", ...)`）；用 `StartupNotificationManager.addProgressBar(...)` / `popBar(...)` 推启动进度条 |
| `public void load(String modid)` | 转发 `load(modid, false)` |
| `public void loadClient(String modid)` | 转发 `load(modid, true)` |
| `private void load(String modid, boolean client)` | 对该 modid 全部实例 `newInstance()` 后 `invoke()`（或 `invokeClient()`） |
| `public void loadAllIntegrations()` | `loadAll(this::load)` |
| `public void loadAllClientIntegrations()` | `loadAll(this::loadClient)` — **全仓库无调用方**，见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 7 |
| `private void loadAll(Consumer<String> loader)` | **软依赖闸门**：仅当 `LoadingModList.get().getMods()` 中存在该 modid 才触发 |

`compileContent()` **不加载任何目标模组的类**：它只读注解数据与字符串。真正的 `Class.forName` 发生在 `newInstance()`，而 `newInstance()` 只在 `loadAll` 的 modid 判定通过后被调用。这是 ecoextra 能安全引用 `appmek` / `appflux` 类而不强依赖它们的根本原因。

### 4.4 `blocks.entity.storage`（1 类）

#### `ECOEStorageSystemBlockEntity`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.blocks.entity.storage.ECOEStorageSystemBlockEntity` |
| 类型 | 方块实体（继承上游 `cn.dancingsnow.neoecoae.blocks.entity.storage.ECOStorageSystemBlockEntity`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/blocks/entity/storage/ECOEStorageSystemBlockEntity.java`（32 行） |

**职责**：一个极薄的子类，唯一作用是提供四个**带等级绑定的静态工厂**，让 `NEEBlockEntities` 的方法引用可写成三参数形式，从而适配 `blockEntityBlockLinked(name, factory)` 的签名。类本身零行为、零字段。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public ECOEStorageSystemBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState, IECOTier tier)` | 直接 `super(...)` |
| `public static ECOStorageSystemBlockEntity createL13(BlockEntityType<?> type, BlockPos pos, BlockState blockState)` | 返回 `new ECOEStorageSystemBlockEntity(..., ECOETier.L13)` |
| `createL18` / `createL24` / `createL31` | 同上，返回类型均为上游 `ECOStorageSystemBlockEntity` |

**协作关系**：被 `NEEBlockEntities` 静态块（`:60-63`）引用；只在存储控制器上使用，其余 7 类方块实体直接引用上游类构造器（因为 `tierBlockEntityBlockLinked` 的工厂自带 tier 形参）。

### 4.5 `client` / `client.all`（2 类）

| 类 | 一句话职责 |
| --- | --- |
| `ECOEClient` | 客户端入口，转发两阶段初始化（见 [§2.3](#23-客户端-ecoeclient)） |
| `NEEExtraModels` | 注册 16 个附加模型 + 4 组电缆模型 + 4 组计算单元模型 |

#### `NEEExtraModels`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.client.all.NEEExtraModels` |
| 类型 | 客户端注册 / 事件处理器 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/client/all/NEEExtraModels.java`（61 行） |

**职责**：把 16 个不在方块/物品 JSON 里直接引用的「独立模型」显式塞进模型管理器（`ModelEvent.RegisterAdditional`），再把这些路径告诉上游 `ECOComputationModels`。

**关键字段**（全部 `ResourceLocation`，经私有 `id()` 自动加入 `MODELS` 集合）：

| 分组 | 常量 |
| --- | --- |
| 计算电缆（连通） | `CABLE_L13/L18/L24/L31` = `starplan:block/compute/cable_l*` |
| 计算电缆（断开） | `CABLE_L13/L18/L24/L31_DISCONNECTED` = `starplan:block/compute/cable_l*_disconnected` |
| 计算单元 | `COMPUTATION_CELL_L13/L18/L24/L31` = `starplan:block/compute/cell_l*` |
| 计算单元（成型） | `COMPUTATION_CELL_L13/L18/L24/L31_FORMED` = `starplan:block/compute/cell_l*_formed` |
| 集合 | `MODELS`（`private static final HashSet<ResourceLocation>`） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void onRegisterExtraModels(ModelEvent.RegisterAdditional event)` | 对 `MODELS` 逐个 `event.register(ModelResourceLocation.standalone(model))`。**无 `@SubscribeEvent` 注解**，由 `ECOEClient.register(container)` 通过 `container.getEventBus().addListener(...)` 挂接 |
| `public static void register()` | `ECOComputationModels.registerCableModel(tier, disconnected, connected)` ×4 + `registerCellModel(item, normal, formed)` ×4 |
| `private static ResourceLocation id(String path)` | `StarPlan.id(path)` 并顺手加入 `MODELS` |

**协作关系**：被 `ECOEClient.register(container)` 调用；引用的 16 个模型文件在 `src/main/resources/assets/starplan/models/block/compute/` 下真实存在（`cable_l13/18/24/31`、`cable_l*_disconnected`、`cell_l*`、`cell_l*_formed`）。

### 4.6 `data` / `data.recipe`（3 类）

| 类 | 一句话职责 |
| --- | --- |
| `NEEDataGen` | 把配方 provider 挂到 Registrate 的 `ProviderType.RECIPE` |
| `NEERecipeGenerator` | 转发层，调用 `ECOEMachineRecipes.init` |
| `ECOEMachineRecipes` | 全部 32 条方块/晶阵配方的真实生成逻辑 |

#### `NEEDataGen`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.data.NEEDataGen` |
| 类型 | 数据生成入口 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/data/NEEDataGen.java`（14 行） |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public static void configureDataGen()` | `REGISTRATE.addDataGenerator(ProviderType.RECIPE, NEERecipeGenerator::accept)`；`ProviderType.LANG` 那一行被注释掉（`//REGISTRATE.addDataGenerator(ProviderType.LANG, NELangGenerator::accept);`，`NELangGenerator` 不存在于本模块） |

> 注意：旧文档称本类 import 了未使用的 `EventBusSubscriber`——**该 import 现已不存在**，当前文件只有 3 个 import。本类不监听 `GatherDataEvent`，走 Registrate 的 provider 机制——由 Gradle `runData` 触发。

#### `NEERecipeGenerator`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.data.recipe.NEERecipeGenerator` |
| 类型 | 转发层 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/data/recipe/NEERecipeGenerator.java`（9 行） |

**关键方法**：`public static void accept(RegistrateRecipeProvider provider)` → `ECOEMachineRecipes.init(provider)`。

#### `ECOEMachineRecipes`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.data.recipe.ECOEMachineRecipes` |
| 类型 | 配方生成器 |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/data/recipe/ECOEMachineRecipes.java`（288 行） |

**职责**：单一 `init` 方法按顺序写 32 条配方，分两族。

**关键方法**：`public static void init(RegistrateRecipeProvider provider)` —— 全部配方在此。

**两族配方的分工**：

| 产物 | 配方族 | 材料要点 | 能量 |
| --- | --- | --- | --- |
| `eco_computation_cell_l13..l31` | `IntegratedWorkingStationRecipe` | `ECO_CELL_COMPONENT_xG` ×4 + 超导锭 ×64 + 超导处理器 ×64 + `CRYSTAL_MATRIX` | 1,024,000 |
| `storage_system_l13` | `IntegratedWorkingStationRecipe` | 上游 `STORAGE_SYSTEM_L9` + `AEBlocks.DRIVE` ×16 + 超导锭 ×64 + 处理器 ×64 | 640,000 |
| `storage_system_l18/24/31` | 同上 | 上一级 ecoextra 存储系统 + 同材料 | 640,000 |
| `computation_system_l13..l31` | 同上 | 上一级（L13 用上游 L9）+ **`COMPUTATION_PARALLEL_CORE_L9` ×2** + 材料 | 640,000 |
| `crafting_system_l13..l31` | 同上 | 上一级（L13 用上游 L9）+ **对应等级 `CRAFTING_PARALLEL_CORE` ×2** + 材料 | 640,000 |
| `computation_threading_core_l13..l31` | `ShapedRecipeBuilder` `ABA/ABA/ABA` | A = 上一级线程核心（L13 用上游 L9），B = 超导处理器 | — |
| `computation_parallel_core_l13..l31` | 同上 `ABA/ABA/ABA` | A = 上一级并行核心（L13 用上游 L9） | — |
| `computation_cooling_controller_l18..l31` | 同上 `ABA/DCD/ABA` | A = 低温晶体、B = 超导锭、C = 上一级冷却控制器、D = 处理器 | — |
| `crafting_parallel_core_l13..l31` | 同上 `AAA/ABA/AAA` | A = 上一级合成并行核心（L13 用上游 L9） | — |

> **新增观察（旧文档未记录）**：计算系统配方（`computation_system_l13/l18/l24`，`:82-113`）的并行核心材料**始终是上游 `NEBlocks.COMPUTATION_PARALLEL_CORE_L9` ×2**，不随等级提升而换成对应等级并行核心；而合成系统配方（`:224-255`）用的是**对应等级**的 `CRAFTING_PARALLEL_CORE_L13/L18/L24/L31`。两条产品线的材料策略不一致，源码无注释说明是有意还是遗漏。

**两处可从源码判定的异常**：

1. `ECOEMachineRecipes.java:181-190` 定义产物为**上游** `NEBlocks.COMPUTATION_COOLING_CONTROLLER_L9`，却把材料 `C` 也设为 `NEBlocks.COMPUTATION_COOLING_CONTROLLER_L9`——即「用自身合成自身」，该配方不可能成立（且该上游方块本身已有配方）。判为死配方 / 复制粘贴错误。
2. `init` 里第一个 ecoextra 冷却控制器产物是 `_L18`（`:191`），`NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L13` 在 `ECOEMachineRecipes` 与 `NEEBlocks` 的 `.recipe(...)` 链中均无对应配方，`src/generated` 下也无 `computation_cooling_controller_l13.json`。⚠️ 待确认：L13 冷却控制器缺配方是否有意为之。

### 4.7 `gui.theme`（1 类）

#### `NEETextures`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.gui.theme.NEETextures` |
| 类型 | 常量持有类（内部类 `Crafting`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/gui/theme/NEETextures.java`（19 行） |

**职责**：为合成 GUI 的 8 个等级图标提供 `IGuiTexture`（LDlib2 `SpriteTexture`）。L4/L6/L9 复用上游贴图，L13+ 用本模块贴图。

**关键字段**（全部 `IGuiTexture`，位于 `NEETextures.Crafting`）：

| 常量 | 贴图路径 |
| --- | --- |
| `F0` | `neoecoae:textures/gui/crafting/f0.png` |
| `F4` | `neoecoae:textures/gui/crafting/f4.png` |
| `F6` | `neoecoae:textures/gui/crafting/f6.png` |
| `F9` | `neoecoae:textures/gui/crafting/f9.png` |
| `F13` | `starplan:textures/gui/crafting/f13.png` |
| `F18` | `starplan:textures/gui/crafting/f18.png` |
| `F24` | `starplan:textures/gui/crafting/f24.png` |
| `F31` | `starplan:textures/gui/crafting/f31.png` |

**协作关系**：`f13/f18/f24/f31.png` 在 `src/main/resources/assets/starplan/textures/gui/crafting/` 下真实存在。

> ⚠️ 待确认：全仓库检索显示 **`NEETextures` 没有任何使用方**——`ECOETier.java:9` 导入它但未引用（`ECOETier` 用的是自己的 `ResourceLocation` 覆盖贴图），此外仅剩定义处 `NEETextures.java:8`。`F0` 指向 `f0.png`，而该文件不在 `assets/starplan/textures/gui/crafting/` 的现有列表中（属上游 `neoecoae` 命名空间，本仓库无法验证）。见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 4。

### 4.8 `integration`（13 类，6 子包）

六条集成，结构高度统一：`XxxIntegration`（`@Integration` 注解 + `apply()` + 私有 `initUpgrades`/`commonSetup`）+ `XxxItems`（Registrate 物品定义，静态块）。`dataenergistics` 比其他集成多一个自定义物品类 `ECOEDataStorageCellItem`。

| 子包 | 注解 | 类 | 是否实际加载 |
| --- | --- | --- | --- |
| `ae2lt` | `@Integration("ae2lt")` | `AE2LightningTechIntegration`、`NEELightningItems` | ✅ 视模组存在性（mods.toml `optional`） |
| `ae2omnicells` | `@Integration("ae2omnicells")` | `AE2OmniCellsIntegration`、`NEEOmniItems` | ✅ 视模组存在性 |
| `appflux` | `@Integration("appflux")` | `AppFluxIntegration`、`NEEAppFluxItems` | ✅ 视模组存在性 |
| `appmek` | `@Integration("appmek")` | `AppMekIntegration`、`NEEAppMekItems` | ✅ 视模组存在性 |
| `dataenergistics` | `@Integration("data_energistics")` | `DataEnergisticsIntegration`、`NEEDataItems`、`ECOEDataStorageCellItem` | ✅ 视模组存在性 |
| `ldlib` | 无（走 LDlib2 插件机制） | `ILDLibPlugin` | ✅ 由 LDlib2 发现 |

#### 4.8.1 `ae2lt`

| 类 | 一句话职责 |
| --- | --- |
| `AE2LightningTechIntegration` | 注册 4 个闪电存储元件、绑外观模型、挂 3 张升级卡 |
| `NEELightningItems` | 4 个 `ECOStorageCellItem`，key 类型为 `LightningKeyType.INSTANCE` |

`NEELightningItems.registerCell(String name, ECOETier tier, String size)`（`NEELightningItems.java:14-36`）的元件参数：容量 `(tier.getStorageTotalBytes() / 16) + 16L`、类型数固定 `8`、空闲耗电 `524288.0`、cell 类型 `NELightningCellTypes.LIGHTNING`、`stacksTo(1)` + `Rarity.EPIC`。

`AE2LightningTechIntegration.apply()` 顺序：`NEELightningItems.register()` → `ECOECellModels.register(...)` ×4（外观模型指向 `starplan:block/cell/storage_cell_l1x_lightning`）→ `ECOExtra.MOD_BUS.addListener(this::commonSetup)`。`commonSetup` 对 4 个元件各挂 `FUZZY_CARD` / `INVERTER_CARD` / `VOID_CARD` 1 张。

#### 4.8.2 `ae2omnicells`

| 类 | 一句话职责 |
| --- | --- |
| `AE2OmniCellsIntegration` | 注册 12 个万能元件、双阶段模型注册、挂升级卡 |
| `NEEOmniItems` | 3 族 × 4 等级万能元件，容量为对应等级存储的 ×4 |

`AE2OmniCellsIntegration` 是**唯一实现 `applyClient()`** 的集成类：

| 方法签名 | 说明 |
| --- | --- |
| `public void apply()` | 服务端：`NEEOmniItems.register()` + `registerModels("omni"/"complex_omni"/"quantum_omni", ...)`（传 `ItemEntry`）+ 挂 `commonSetup` 监听 |
| `public void applyClient()` | 客户端：`registerResolvedModels(...)`，对每个 `ItemEntry` 先 `.get()` 取到 `Item` 再注册 |
| `private void commonSetup(FMLCommonSetupEvent event)` | 对 `allCells()` 全部 12 个元件各挂 3 张升级卡 |
| `private static List<ItemEntry<ECOUniversalStorageCellItem>> allCells()` | 返回 12 个元件的列表 |
| `private static void registerModels(String family, ItemEntry<...> l13, l18, l24, l31)` | `ECOECellModels.register(ItemEntry, ResourceLocation)` 重载 |
| `private static void registerResolvedModels(String family, ItemEntry<...> l13, l18, l24, l31)` | `ECOECellModels.register(Item, ResourceLocation)` 重载（先 `.get()`） |

两条路径的存在说明 `ECOCellModels.register` 有两个重载（`ItemEntry` 与 `Item`）。

`NEEOmniItems` 数值（源码静态块，`:86-130`）：

| 族 | 类型数 | 空闲耗电 /t（1G/4G/16G/64G） | 材料处理器（数量） |
| --- | --- | --- | --- |
| `OMNI` | 63 | 11 / 12 / 13 / 14 | `OCItems.OMNI_LINK_PROCESSOR`（16/32/64/64） |
| `COMPLEX_OMNI` | 12800 / 25600 / 25600 / 25600 | 2048 / 4096 / 4096 / 4096 | `OCItems.COMPLEX_LINK_PROCESSOR`（16/32/64/64） |
| `QUANTUM_OMNI` | -1（不限） | 59049 | `OCItems.MULTIDIMENSIONAL_EXPANSION_PROCESSOR`（16/…） |

容量统一为 `ECOETier.Lxx.getStorageTotalBytes() * 4`（`LE13/18/24/31_CAPACITY`，`:20-23`）。

#### 4.8.3 `appflux`

| 类 | 一句话职责 |
| --- | --- |
| `AppFluxIntegration` | 注册 4 个 FE 存储元件、绑模型、挂升级卡 |
| `NEEAppFluxItems` | 4 个 `ECOFeStorageCellItem`，key 类型 `NEAppFluxCellTypes.FLUX` |

注册名 `starplan:eco_fe_storage_cell_1g/4g/16g/64g`（`NEEAppFluxItems.java:32/52/72/92`）。

配方用 `prov.withConditions(new ModLoadedCondition("appflux"))` 包裹（`:39/59/79/99`），即写出的配方 JSON 带 `neoforge:conditions`，模组缺席时配方自动失效。`initUpgrades` 对**全部 4 个**元件挂 3 张升级卡。

#### 4.8.4 `appmek`

| 类 | 一句话职责 |
| --- | --- |
| `AppMekIntegration` | 注册 4 个化学品元件、绑模型、挂升级卡 |
| `NEEAppMekItems` | 4 个 `ECOChemicalStorageCellItem` |

注册名 `starplan:eco_chemical_storage_cell_1g/4g/16g/64g`（`NEEAppMekItems.java:29/49/69/89`），配方带 `ModLoadedCondition("appmek")`。

`apply()` 顺序（`AppMekIntegration.java:17-26`）：`NEEAppMekItems.register()` → `ECOECellModels.register(...)` ×4（外观模型指向 `starplan:block/cell/storage_cell_l1x_chemical`）→ `ECOExtra.MOD_BUS.addListener(this::initUpgrades)`（`:25`）。

**遗留缺陷（源码级可验证，仍存在）**：`apply()` 已正确挂接 `initUpgrades` 监听器，但 `initUpgrades` 内的 `cells` 列表**仍只含 `ECO_CHEMICAL_CELL_1G`**（`AppMekIntegration.java:32-34`），另外 3 个等级（4G/16G/64G）**无法安装** `FUZZY_CARD` / `INVERTER_CARD` / `VOID_CARD`。对比 `AppFluxIntegration` 与 `DataEnergisticsIntegration` 均已列出全部 4 个，本处为半修复状态。见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 1。

#### 4.8.5 `dataenergistics`

| 类 | 一句话职责 |
| --- | --- |
| `DataEnergisticsIntegration` | 注册 4 个数据存储元件与模型、挂升级卡 |
| `NEEDataItems` | 4 个 `ECOEDataStorageCellItem` 的 Registrate 定义（含条件配方） |
| `ECOEDataStorageCellItem` | 自定义数据元件物品子类，解决上游容量模型不支持 tier 4+ 的问题 |

**集成已启用**：`DataEnergisticsIntegration.java:14` 的 `@Integration("data_energistics")` 已恢复（早期版本被注释导致整条集成不可达），`data_energistics` 在 mods.toml 中为 `optional [3.2.2,)`，模组存在即加载。

`DataEnergisticsIntegration.apply()`（`:16-23`）：`NEEDataItems.register()` → `ECOECellModels.register(...)` ×4（外观模型指向 `starplan:block/cell/storage_cell_l1x_data`，模型文件已存在）→ `ECOExtra.MOD_BUS.addListener(this::initUpgrades)`。`initUpgrades`（`:26-36`）对**全部 4 个**数据元件挂 3 张升级卡。

##### `ECOEDataStorageCellItem`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.integration.dataenergistics.ECOEDataStorageCellItem` |
| 类型 | 物品（继承上游 `cn.dancingsnow.neoecoae.items.ECOStorageCellItem`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/integration/dataenergistics/ECOEDataStorageCellItem.java`（62 行） |

**职责**：上游 `ECODataStorageCellItem` 的 `capacityFor` 只支持 tier 1–3（L4/L6/L9），tier ≥ 4 在构造时直接抛 `IllegalArgumentException`——这是早期直接启用 dataenergistics 集成即崩的根源。本类复刻其 data 语义并把容量按 `1L << (26 + 2 * tier.getTier())` 规律延伸：L13=16G、L18=64G、L24=256G、L31=1T 字节。

**关键字段**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `DIGITALIZATION` | `private static final ResourceLocation` | `data_energistics:digitalization` |
| `MANIFEST_BINARY` | `private static final ResourceLocation` | `data_energistics:manifest_binary` |

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public ECOEDataStorageCellItem(Properties properties, IECOTier tier)` | `super(properties, tier, () -> AEKeyTypes.get(DIGITALIZATION), NEDataCellTypes.DATA, 1L << (26 + 2 * tier.getTier()), 1 << (12 + tier.getTier()), (double) tier.getStorageTotalBytes() / (1 << 20))`；keyType 用 Supplier 延迟解析，避免在 data_energistics 的 AEKeyType 注册前取值 |
| `public Set<AEKeyType> getKeyTypes()`（重写） | 返回 `Set.of(AEKeyTypes.get(DIGITALIZATION), AEKeyTypes.get(MANIFEST_BINARY))` |
| `public boolean isBlackListed(ItemStack cellStack, AEKey what)`（重写） | 返回 `!supportsDataKey(what)` |
| `static boolean supportsDataKey(AEKey key)` | key 非空、类型为两种 data 类型之一且 `type.contains(key)` |
| `protected ECOStorageCell createCellInventory(ItemStack stack, @Nullable ISaveProvider host)`（重写） | 返回匿名 `ECOStorageCell`，其 `acceptsKey` 同样走 `supportsDataKey` |

**`NEEDataItems`**（`src/main/java/com/tqls/starplan/ecoextra/integration/dataenergistics/NEEDataItems.java`，50 行）定义 `ECO_DATA_CELL_1G/4G/16G/64G`（注册名 `starplan:eco_data_storage_cell_1g..64g`），私有工厂 `private static ItemEntry<ECOEDataStorageCellItem> registerCell(String name, ECOETier tier, String size, String langLevel, ItemEntry<?> component, int energy)` 生成 `.properties(p -> p.stacksTo(1).rarity(Rarity.EPIC))` + 条件配方（`prov.withConditions(new ModLoadedCondition("data_energistics"))` 包裹 `IntegratedWorkingStationRecipe`：`component ×10` + 上游 `NEDataItems.ECO_DATA_CELL_HOUSING`，能量 **192000/256000/288000/320000**）+ `StorageCellDisassemblyRecipe` 拆解配方，`.model(ItemModelUtil.cellModel("data", size))`。这些配方已在 `src/generated/resources/data/starplan/recipe/integrated_working_station/` 与 `disassembly/` 落盘（见 [§6.4](#64-配方数据流)）。

#### 4.8.6 `ldlib`

##### `ILDLibPlugin`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.integration.ldlib.ILDLibPlugin` |
| 类型 | LDlib2 插件（`@LDLibPlugin`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/integration/ldlib/ILDLibPlugin.java`（18 行） |

**职责**：把两个注册表（`ECOCellType` 与 ecoextra 的 `IECOTier`）教给 LDlib2 的同步字段系统，使含有这些类型字段的方块实体能被序列化/同步。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `public void onLoad()` | `AccessorRegistries.setPriority(101)`；`registerAccessor(RegistryAccessor.of(ECOCellType.class, NERegistries.CELL_TYPE))`（上游）与 `registerAccessor(RegistryAccessor.of(IECOTier.class, NEERegistries.ECO_TIER))`（本模块） |

**协作关系**：`@LDLibPlugin` 由 LDlib2 自行发现（不经过 ecoextra 的任何注册调用）。它依赖 `NEERegistries` 与上游 `NERegistries`，且要求 `starplan:eco_tier` 是 `sync(true)` 的注册表——见 [§5.6](#56-自定义注册表等级)。优先级 `101` 高于默认，意味着 ecoextra 的访问器会**覆盖**同类型（`IECOTier`）的低优先级访问器。

### 4.9 `mixin`（1 类）

#### `NEMultiBlocksMixin`

| 项 | 内容 |
| --- | --- |
| 全限定名 | `com.tqls.starplan.ecoextra.mixin.NEMultiBlocksMixin` |
| 类型 | Mixin（`@Mixin(NEMultiBlocks.class)`） |
| 源码 | `src/main/java/com/tqls/starplan/ecoextra/mixin/NEMultiBlocksMixin.java`（33 行） |

**职责**：上游 `cn.dancingsnow.neoecoae.all.NEMultiBlocks` 的三个静态查表方法只识别 L4/L6/L9，对 tier 4–7 返回 `null`。本 Mixin 在 `RETURN` 点把返回值**整体替换**为 ecoextra 的查表结果。

**关键方法**：

| 方法签名 | 说明 |
| --- | --- |
| `private static void starplan$getStorageSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir)` | `@Inject(method = "getStorageSystemDefinition", at = @At("RETURN"), cancellable = true)`（`:22`）→ `cir.setReturnValue(NEEMultiBlocks.getStorageSystemDefinition(tier))`（`:24`） |
| `private static void starplan$getComputationSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir)` | 同上，方法名 `getComputationSystemDefinition`（`:27`/`:29`） |
| `private static void starplan$getCraftingSystem(IECOTier tier, CallbackInfoReturnable<MultiBlockDefinition> cir)` | 同上，方法名 `getCraftingSystemDefinition`（`:32`/`:34`） |

**行为细节**：

- 三个都是**无条件覆盖**：`@At("RETURN")` + 无条件 `setReturnValue`。对 L4/L6/L9 也是如此——最终返回的是 `NEEMultiBlocks` 的 switch 结果，而它的 `case 1..3` 指向上游的 `STORAGE_SYSTEM_L4/L6/L9`（经 `import static cn.dancingsnow.neoecoae.all.NEMultiBlocks.*` 拿到）。因此 L4–L9 的行为等价于上游，L13+ 才真正新增。
- **`tier == null` 会抛 NPE**：`NEEMultiBlocks.getXxxSystemDefinition(tier)` 首行即 `switch (tier.getTier())`，无 null 检查。若上游任何调用方传 `null` 进来，本 Mixin 会把原本可能合法返回 `null` 的路径变成崩溃。⚠️ 待确认：上游是否可能传 `null`（需查 NeoECO AE 调用点，不在本仓库）。
- 类注释（`:13-17`）已**修正为与代码一致**：现明确写「无条件以 `NEEMultiBlocks` 的定义覆盖返回值」并说明「`NEEMultiBlocks` 的定义在 static 块中创建（类初始化时），非懒加载」。旧文档指出的「注释声称懒加载/条件触发但与代码不符」问题已消除。

**Mixin 配置挂载**：`src/main/resources/starplan.neoecoaeaddon.mixin.json`

```json
{
  "required": false,
  "package": "com.tqls.starplan.ecoextra.mixin",
  "compatibilityLevel": "JAVA_21",
  "minVersion": "0.8",
  "client": [],
  "server": [],
  "mixins": ["NEMultiBlocksMixin"],
  "injectors": { "defaultRequire": 1 },
  "overwrites": { "requireAnnotations": true }
}
```

该配置文件由 `src/main/templates/META-INF/neoforge.mods.toml:56-57` 的 `[[mixins]] config="${mod_id}.neoecoaeaddon.mixin.json"` 声明给 FML。

两点值得注意：`"required": false` 表示目标类缺失时不崩游戏；`"defaultRequire": 1` 表示注入点未命中会**报错**——两者组合意味着「NeoECO AE 存在但方法签名变了」会直接抛 Mixin 注入失败，而不是静默降级。`overwrites.requireAnnotations: true` 强制所有 `@Overwrite` 必须带 `@author`/`@reason`（本类未使用 `@Overwrite`）。

---

## 5 注册清单

全部注册名来自源码字符串常量。方块/物品/方块实体经共享注册器 `SPBlocks.BLOCKS` / `SPItems.ITEMS` / `SPBlockEntities.BLOCK_ENTITY_TYPES`（命名空间 `starplan`），其余经 Registrate `NERegister.REGISTRATE`（同样 `starplan`）。

### 5.1 创造模式标签页

| 字段 | 注册名 | 标题翻译键 | 图标 |
| --- | --- | --- | --- |
| `NEECreativeTabs.AECO` | `starplan:main` | `itemGroup.starplan.main` = `Neo ECO AE Addon` | `NEEBlocks.STORAGE_SYSTEM_L31` 物品 |

源码：`all/NEECreativeTabs.java:10-20`。

### 5.2 方块（32 个，`all/NEEBlocks`）

| 子系统 | 注册名 | 方块类 |
| --- | --- | --- |
| 存储 | `starplan:storage_system_l13` / `_l18` / `_l24` / `_l31` | `ECOStorageSystemBlock` |
| 存储 | `starplan:energy_cell_l13` / `_l18` / `_l24` / `_l31` | `ECOEnergyCellBlock` |
| 计算 | `starplan:computation_system_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationSystem` |
| 计算 | `starplan:computation_threading_core_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationThreadingCore` |
| 计算 | `starplan:computation_parallel_core_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationParallelCore` |
| 计算 | `starplan:computation_cooling_controller_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationCoolingController` |
| 合成 | `starplan:crafting_system_l13` / `_l18` / `_l24` / `_l31` | `ECOCraftingSystem` |
| 合成 | `starplan:crafting_parallel_core_l13` / `_l18` / `_l24` / `_l31` | `ECOCraftingParallelCore` |

> **数量修正**：旧文档写「30 个方块」，实测为 **32 个**（8 类 × 4 等级）。`NEEBlocks` 的 `public static final` 字段共 8 行 × 每行 4 个 = 32。

英文名（`lang`）规律——8 个工厂里只有前两个不做等级前缀改写，其余 6 个把 `level.toUpperCase()` 的 `L` 替换成不同字母：

| 工厂 | 模板 | `l13` 实际英文名 |
| --- | --- | --- |
| `createStorageSystem`（`:78`） | `ECO - %s Extensible Storage Subsystem Controller`（无 replace） | `ECO - L13 Extensible Storage Subsystem Controller` |
| `createEnergyCell`（`:110`） | `ECO - %s High Density Energy Cell`（无 replace） | `ECO - L13 High Density Energy Cell` |
| `createParallelCore`（`:139`） | `ECO - %s Parallel Core`，`.replace("L", "FT")` | `ECO - FT13 Parallel Core` |
| `createCraftingSystem`（`:178`） | `ECO - %s Extensible Crafting Controller`，`.replace("L", "F")` | `ECO - F13 Extensible Crafting Controller` |
| `createComputationSystem`（`:218`） | `ECO - %s Extensible Computation Subsystem Controller`，`.replace("L", "C")` | `ECO - C13 Extensible Computation Subsystem Controller` |
| `createComputationParallelCore`（`:244`） | `ECO - %s Parallel Core`，`.replace("L", "CT")` | `ECO - CT13 Parallel Core` |
| `createComputationThreadingCore`（`:281`） | `ECO - %sA Threading Core`，`.replace("L", "CM")` | `ECO - CM13A Threading Core`（注意 `%s` 后的字面量 `A`） |
| `createComputationCoolingController`（`:316`） | `Cooling System Controller - %s`，`.replace("L", "C")` | `Cooling System Controller - C13`（模板不含 `ECO -` 前缀） |

### 5.3 方块实体（32 个，`all/NEEBlockEntities`）

注册名与对应方块**完全同名**：

| 注册名 | 方块实体类 | 是否注册 `serverTicker` |
| --- | --- | --- |
| `starplan:storage_system_l13` / `_l18` / `_l24` / `_l31` | `ECOStorageSystemBlockEntity`（由 `ECOEStorageSystemBlockEntity.createL1x` 工厂产生） | ✅ `ECOStorageSystemBlockEntity::tick` |
| `starplan:energy_cell_l13` / `_l18` / `_l24` / `_l31` | `ECOEnergyCellBlockEntity` | ❌ |
| `starplan:crafting_system_l13` / `_l18` / `_l24` / `_l31` | `ECOCraftingSystemBlockEntity` | ✅ `ECOCraftingSystemBlockEntity::tick` |
| `starplan:crafting_parallel_core_l13` / `_l18` / `_l24` / `_l31` | `ECOCraftingParallelCoreBlockEntity` | ❌ |
| `starplan:computation_system_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationSystemBlockEntity` | ✅ `ECOComputationSystemBlockEntity::tick` |
| `starplan:computation_threading_core_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationThreadingCoreBlockEntity` | ❌ |
| `starplan:computation_parallel_core_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationParallelCoreBlockEntity` | ❌ |
| `starplan:computation_cooling_controller_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationCoolingControllerBlockEntity` | ❌ |

**挂 ticker 的共 12 个**（4 存储 + 4 合成 + 4 计算），其余 20 个不挂。

### 5.4 物品（常规 20 个，`all/NEEItems`）

| 分组 | 注册名 | 物品类 | 对应等级 |
| --- | --- | --- | --- |
| 组件 | `starplan:eco_cell_component_1g` / `_4g` / `_16g` / `_64g` | `MaterialItem` | — |
| 物品元件 | `starplan:eco_item_storage_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOStorageCellItem`，`AEKeyType.items()` | L13 / L18 / L24 / L31 |
| Bulk 元件 | `starplan:eco_bulk_item_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOStorageCellItem`，`NECellTypes.BULK_ITEM` | L13 / L18 / L24 / L31 |
| 流体元件 | `starplan:eco_fluid_storage_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOStorageCellItem`，`AEKeyType.fluids()` | L13 / L18 / L24 / L31 |
| 闪存晶阵 | `starplan:eco_computation_cell_l13` / `_l18` / `_l24` / `_l31` | `ECOComputationCellItem` | L13 / L18 / L24 / L31 |

注意：Bulk 元件在注册后执行 `.removeTab(NEECreativeTabs.AECO.getKey())`（`NEEItems.java:51`），因此**不出现在创造标签页**；其配方仍会生成。

### 5.5 集成物品（24 个，`integration/*`）

| 模组 | 注册名 | 物品类 |
| --- | --- | --- |
| `ae2lt` | `starplan:eco_lightning_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOStorageCellItem`（`LightningKeyType.INSTANCE`） |
| `ae2omnicells` | `starplan:eco_omni_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOUniversalStorageCellItem` |
| `ae2omnicells` | `starplan:eco_complex_omni_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOUniversalStorageCellItem` |
| `ae2omnicells` | `starplan:eco_quantum_omni_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOUniversalStorageCellItem` |
| `appflux` | `starplan:eco_fe_storage_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOFeStorageCellItem` |
| `appmek` | `starplan:eco_chemical_storage_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOChemicalStorageCellItem` |
| `data_energistics` | `starplan:eco_data_storage_cell_1g` / `_4g` / `_16g` / `_64g` | `ECOEDataStorageCellItem`（本模块自定义子类，见 [§4.8.5](#485-dataenergistics)） |

### 5.6 自定义注册表：等级

| 项 | 值 |
| --- | --- |
| 注册表 Key | `starplan:eco_tier`（`NEERegistries.Keys.ECO_TIER`） |
| 元素类型 | `cn.dancingsnow.neoecoae.api.IECOTier` |
| 构建方式 | `new RegistryBuilder<>(Keys.ECO_TIER).sync(true).maxId(256).create()` |
| 并入时机 | `ECOExtra.newRegistrate(NewRegistryEvent)` |
| 条目注册名 | `starplan:l13`、`starplan:l18`、`starplan:l24`、`starplan:l31`（`NEEECOTiers` 静态块，`REGISTRATE.ecoTier("l13", () -> ECOETier.L13)`） |

`sync(true)` 表示同步到客户端——这是 `IECOTier` 能作为同步字段类型的前提（配 `ILDLibPlugin` 的 `RegistryAccessor`，见 [§4.8.6](#486-ldlib)）。

### 5.7 配方类型

> `ecoextra` **不注册**任何配方类型（`RecipeType` / `RecipeSerializer`）。
>
> 它只**使用**上游 NeoECO AE 的 `IntegratedWorkingStationRecipe`（`cn.dancingsnow.neoecoae.recipe.IntegratedWorkingStationRecipe`）生成 `.json` 配方，以及 AE2 的 `StorageCellDisassemblyRecipe`（`appeng.recipes.game.StorageCellDisassemblyRecipe`）生成拆解配方。两者均以「按 id 写文件」的方式产出，不新增序列化器。

---

## 6 关键机制深入

### 6.1 方块实体 tick 逻辑

ecoextra **不自写 tick 实现**，只在注册时用 `serverTicker(...)` 把 12 个方块实体绑到上游实现：

| 注册方法 | ticker | 位置 |
| --- | --- | --- |
| `storage_system_l13..l31` | `ECOStorageSystemBlockEntity::tick` | `NEEBlockEntities.java:60-63` |
| `crafting_system_l13..l31` | `ECOCraftingSystemBlockEntity::tick` | `NEEBlockEntities.java:33` |
| `computation_system_l13..l31` | `ECOComputationSystemBlockEntity::tick` | `NEEBlockEntities.java:53` |

其余 20 个方块实体（能量单元、三种核心、冷却控制器）**不注册 ticker**——它们的行为由方块状态或上游的 `getTicker` 机制驱动，本仓库无对应代码。

tick 的输入来自哪里？从 ecoextra 侧可验证三条链路：

1. **等级**：`tierBlockEntityBlockLinked(name, ECOETier.Lxx, factory)` 把 `IECOTier` 注入方块实体构造，tick 内的并行数/线程数/容量都从该 tier 读。
2. **成型状态**：`NEEMultiBlocks` 的 `onFormed` 把 `NEBlock.FORMED` 置真；控制器 tick 依赖该状态决定是否工作。
3. **多方块引用**：上游通过 `NEMultiBlocks.getXxxSystemDefinition(tier)` 拿定义——即被 Mixin 劫持的那个入口。**L13+ 的多方块能成型，完全依赖 Mixin 生效。**

> ⚠️ 待确认：`ECOStorageSystemBlockEntity.tick` / `ECOCraftingSystemBlockEntity.tick` / `ECOComputationSystemBlockEntity.tick` 的具体实现不在本仓库（属 NeoECO AE 21.3.0 上游）。本文只陈述「谁注册了 ticker、tick 拿到什么输入」。

### 6.2 GUI 三件套的实际情况

**结论：ecoextra 里没有这三件套的任何一件。**

| 三件套 | ecoextra | 说明 |
| --- | --- | --- |
| `Menu`（`AbstractContainerMenu`） | ❌ 无 | 无 `MenuType` 注册，无 `IMenuTypeExtension` 使用 |
| `Screen`（`Screen`/`ContainerScreen`） | ❌ 无 | `client` 包只有模型注册 |
| GUI 渲染栈 | ✅ 间接 | 依赖 NeoECO AE 的 LDlib2 原生 GUI（`com.lowdragmc.lowdraglib2.gui.*`），ecoextra 只补「数据层」：`NEETextures.Crafting` 的等级图标、`ECOETier.getCPUOverlayTexture()` 的 CPU 覆盖贴图、`ILDLibPlugin` 的类型访问器 |

```mermaid
graph LR
    A["ECOETier<br/>(tier 枚举)"] -->|"getCPUOverlayTexture()"| B["LDlib2 GUI 覆盖层<br/>textures/gui/cpu_overlay/l*.png"]
    C["NEETextures.Crafting.F13..F31"] -->|"IGuiTexture 常量（当前无使用方）"| B
    D["ILDLibPlugin.onLoad()"] -->|"RegistryAccessor(IECOTier, starplan:eco_tier)"| E["LDlib2 syncdata<br/>方块实体字段同步"]
    E --> B
    F["NEERegistries.ECO_TIER<br/>sync(true)"] --> D
```

即：GUI 本身由上游方块实体（`ECOCraftingSystemBlockEntity` 等）持有，ecoextra 通过**注册同步访问器 + 提供等级贴图**参与其中。跨模块对照：真正的 Menu/Screen 实现在 `generallogistics`（`client/gui/RouterScreen.java`、`WirelessChannelMenu` 等），见 [04-generallogistics.md](./04-generallogistics.md)。

### 6.3 等级注册表与 CellModels 的延迟注册

```mermaid
graph TD
    A["NERegister.REGISTRATE (NERegistrate, ns=starplan)"] --> B["NEERegistries.ECO_TIER<br/>RegistryBuilder.sync(true).maxId(256)"]
    B -->|"ECOExtra.newRegistrate(NewRegistryEvent)"| C["Registry 系统"]
    A -->|"NEEECOTiers 静态块<br/>REGISTRATE.ecoTier('l13'..'l31')"| D["RegistryEntry&lt;IECOTier, ECOETier&gt;"]
    D --> C
    C -->|"值绑定"| E["ECOETier.L13..L31"]
    E -->|"ILDLibPlugin: RegistryAccessor.of(IECOTier.class, ECO_TIER)"| F["LDlib2 AccessorRegistries<br/>setPriority(101)"]
    F -->|"syncdata 读写"| G["方块实体同步字段"]
```

关键设计：`IECOTier` 是**注册表值类型**而非普通枚举引用。因为 `sync(true)`，客户端能收到 `starplan:l13` → `ECOETier.L13` 的映射，方块实体同步字段只需传注册 ID 而非整个对象。`ILDLibPlugin` 的 `AccessorRegistries.setPriority(101)` 让 ecoextra 的这个访问器优先于其他为 `IECOTier` 注册的访问器（⚠️ 上游默认优先级值未在本仓库验证）。

### 6.4 配方数据流

```mermaid
flowchart TD
    A["Gradle: ./gradlew runData"] --> B["DataGenerator 启动<br/>--mod starplan --all --output src/generated/resources"]
    B --> C["Registrate ProviderType.RECIPE<br/>（NEEDataGen.configureDataGen 注册）"]
    C --> D["NEERecipeGenerator.accept(provider)"]
    D --> E["ECOEMachineRecipes.init(provider)"]
    C --> F["各物品/方块的 .recipe((ctx, prov) -> ...) 回调"]
    F --> G1["IntegratedWorkingStationRecipe.save(prov)<br/>→ data/starplan/recipe/*.json"]
    F --> G2["ShapedRecipeBuilder.save(prov)<br/>→ data/starplan/recipe/*.json"]
    F --> G3["StorageCellDisassemblyRecipe<br/>prov.accept(id.withPrefix('disassembly/'), ...)<br/>→ data/starplan/recipe/disassembly/*.json"]
    E --> G1
    E --> G2
    H["prov.withConditions(new ModLoadedCondition('xxx'))"] -.->|"包裹"| G1
    H -.->|"包裹"| G3
```

两条数据流的区别：

| 流 | 触发者 | 走条件包裹 | 例子 |
| --- | --- | --- | --- |
| **内联配方** | 物品/方块注册链上的 `.recipe()` | 集成类全部走 `ModLoadedCondition` | `eco_fe_storage_cell_1g`、`eco_omni_cell_1g` |
| **集中配方** | `NEERecipeGenerator` → `ECOEMachineRecipes` | **不走** | `energy_cell_l13`、`computation_threading_core_l13` |

**已生成产物核对**（`src/generated/resources/data/starplan/recipe/`，HEAD 实测全量清单）：

- ✅ 存在：`energy_cell_l13..31`、`computation_threading_core_l13..31`、`computation_parallel_core_l13..31`、`crafting_parallel_core_l13..31`、`computation_cooling_controller_l18/24/31`、`eco_item_storage_cell_1g..64g`、`eco_bulk_item_cell_1g..64g`、`eco_fluid_storage_cell_1g..64g`、`eco_chemical_storage_cell_1g..64g`、`eco_fe_storage_cell_1g..64g`、`integrated_working_station/eco_omni_*`（含 complex/quantum/data 系列）、`disassembly/*`（item/bulk/fluid/chemical/fe/data 六族 × 4 等级），另有 `generallogistics` 模块的 12 条配方（pipe/router/wrench 等）。
- ❌ **未生成**：`storage_system_l13..31`、`computation_system_l13..31`、`crafting_system_l13..31`（即 `ECOEMachineRecipes` 里那些 `IntegratedWorkingStationRecipe` 方块配方）、`computation_cooling_controller_l13`、以及 4 个 `eco_computation_cell_l1x`。

见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 8。⚠️ 待确认：需重新执行 `./gradlew runData` 后才能判定这些配方是「未生成」还是「生成失败」。

### 6.5 集成软依赖检测

三层防护，从外到内：

```mermaid
sequenceDiagram
    participant SP as "StarPlan 构造"
    participant IM as "IntegrationManager"
    participant S as "ModFileScanData"
    participant L as "LoadingModList"
    participant II as "IntegrationInstance"
    participant T as "目标模组类"

    SP->>IM: compileContent()
    IM->>S: getAnnotations()
    S-->>IM: 只读注解数据（@Integration 描述符 + modid + 类名）
    Note over IM,T: 阶段一：不碰任何目标模组类
    SP->>IM: loadAllIntegrations()
    IM->>L: getMods().anyMatch(modId == key)
    alt 目标模组存在
        L-->>IM: true
        IM->>II: newInstance()
        II->>T: Class.forName + findConstructor + findVirtual(apply/applyClient)
        II-->>IM: instance
        IM->>II: invoke()
        II->>T: apply()
        T-->>II: 注册物品 / 挂监听器
    else 目标模组不存在
        L-->>IM: false
        Note over IM,T: 跳过：类从未被加载，无 NoClassDefFoundError
    end
```

三道闸门：

1. **编译期注解扫描**（`compileContent`）：只读 `ModFileScanData.AnnotationData`，用 JVM 描述符 `L.../Integration;` 匹配。零类加载。
2. **运行期 modid 判定**（`load` / `loadAll`）：`LoadingModList.get().getMods().stream().anyMatch(it -> it.getModId().equals(key))`。modid 必须与 `@Integration` 的 `value` 完全一致。
3. **配方条件**（数据生成期）：`prov.withConditions(new ModLoadedCondition("appflux"))` 等，保证模组缺席时配方 JSON 被跳过。

为什么必须这样做：所有集成类的物品类在**静态块**里直接 `new ECOStorageCellItem(...)`、`NeoECOAE` 类型参数、`OCItems.OMNI_LINK_PROCESSOR` 等目标模组符号。一旦类被加载，静态块立刻执行，符号缺失即 `NoClassDefFoundError`。因此「先判 modid、后 `Class.forName`」是唯一安全顺序——而 `IntegrationInstance.newInstance()` 正是这条边界。

**当前生效的五条**：

| 注解 | modid | mods.toml 声明 | 结果 |
| --- | --- | --- | --- |
| `@Integration("ae2lt")` | `ae2lt` | `optional [2.1.4-beta3,)` | 视存在性 |
| `@Integration("ae2omnicells")` | `ae2omnicells` | `optional [1.1.6,)` | 视存在性 |
| `@Integration("appflux")` | `appflux` | **`optional [1.0.0,)`**（已声明，见 [§8](#8-缺口状态已修复--仍存在--新增) 缺口 9） | 视存在性 |
| `@Integration("appmek")` | `appmek` | `optional [1.6.3,)` | 视存在性 |
| `@Integration("data_energistics")` | `data_energistics` | `optional [3.2.2,)` | 视存在性 |

---

## 7 依赖关系

### 7.1 外部依赖（从 import 与 build.gradle 交叉验证）

| 依赖 | 模块坐标 / 声明 | 用途（ecoextra 内可验证的符号） |
| --- | --- | --- |
| **NeoECO AE** | `curse.maven:neo-eco-ae-extension-1460639:9813970`（`build.gradle:190`）；mods.toml **`optional [21.3.0,)`** | 方块/方块实体/等级/配方/模型/注册 API 的**主要**来源：`NERegistrate`、`NEBlocks`、`NEItems`、`NEMultiBlocks`、`NEConfig`、`IECOTier`、`ECOStorageCellItem`、`IntegratedWorkingStationRecipe`、`ECOCellModels`、`ECOComputationModels`、`NEBlockEntityEntry` |
| **Applied Energistics 2** | `curse.maven:applied-energistics-2-223794:9676922`（`build.gradle:186`） | `AEKeyType`、`MaterialItem`、`AEItems`、`GuiText`、`Upgrades`、`StorageCellDisassemblyRecipe`、`AEBlocks.DRIVE` |
| **Registrate** | `api` + `jarJar` `com.tterrag.registrate:Registrate:MC1.21.1-1.4.8` | `BlockEntry`、`ItemEntry`、`RegistryEntry`、`RegistrateRecipeProvider`、`ProviderType`、`NEBlockEntityEntry`（NeoECO 对 Registrate 的包装） |
| **LDlib2** | `curse.maven:ldlib-626676:9304898`（`build.gradle:164`） | `IGuiTexture`、`SpriteTexture`、`LDLibPlugin`、`AccessorRegistries`、`RegistryAccessor` |
| **AE2LT** | `curse.maven:ae2-lightning-tech-1527395:9480008`（`build.gradle:214`）；mods.toml `optional [2.1.4-beta3,)` | `com.moakiee.ae2lt.me.key.LightningKeyType` |
| **AE2 Omni Cells** | `curse.maven:omni-cells-1359517:8050965`（`build.gradle:194`）；mods.toml `optional [1.1.6,)` | `com.wintercogs.ae2omnicells.common.init.OCItems` |
| **AppFlux** | `curse.maven:applied-flux-965012:8970797`（`build.gradle:242`）；mods.toml `optional [1.0.0,)` | `ECOFeStorageCellItem`、`NEAppFluxCellTypes`、`NEAppFluxItems.ECO_FE_CELL_HOUSING` |
| **Applied Mekanistics** | `curse.maven:applied-mekanistics-574300:7096962`（`build.gradle:257`）；mods.toml `optional [1.6.3,)` | `ECOChemicalStorageCellItem`、`NEAppMekItems.ECO_CHEMICAL_CELL_HOUSING` |
| **Data Energistics** | `curse.maven:data-energistics-1565514:9449535`（`build.gradle:198`）；mods.toml `optional [3.2.2,)` | `ECOEDataStorageCellItem`、`NEDataItems.ECO_DATA_CELL_HOUSING`、`NEDataCellTypes.DATA` |
| **Mekanism** | `curse.maven:mekanism-268560:7904058`（`build.gradle:251`）；mods.toml `optional [10.7.19,)` | ecoextra 源码无直接 import（化学类型来自 Applied Mekanistics 侧） |
| **Lombok** | `io.freefair.lombok` 插件 | `@Getter`（`ECOETier.crafterParallel`/`overclockedCrafterParallel`）、`lombok.Generated` |

仅出现在 build.gradle、ecoextra 源码无 import 的依赖：`guideme`、`glodium`、`geckolib`、`placebo`、`jei-unofficial`、`emi`、`mega-cells`、`advancedae`、`ae2-crystal-science`、`applied-generators`、`thunderbolt-core`、`me-beam-former`、`applied-enhancements`、`omnisequence-transfinite`、`ex-pattern-provider`、`extendedae-plus`、`ae2-wireless-terminals`、`ae2-wcwt`、`pattern-checker`、`ae2-batchcraft`、`mek-energistics`、`neoecoprototype`、`jade`。这些服务于其他模块。

### 7.2 被谁调用（入向）

| 调用方 | 调用内容 | 位置 |
| --- | --- | --- |
| `StarPlan`（`@Mod` 构造） | `new ECOExtra(modEventBus, modContainer)`，位于 `isLoaded("neoecoae")` 守卫内 | `StarPlan.java:45-46` |
| `StarPlanClient`（`@Mod` 客户端） | `ECOEClient.register(container)`、`ECOEClient.onClientSetup()`，**均在 `isLoaded("neoecoae")` 守卫内** | `StarPlanClient.java:20-28` |
| `generallogistics/datagen/GLBlockTagsProvider` | 引用 `NEEBlocks` 的 32 个字段，把 ecoextra 方块合并进 `mineable/pickaxe` 标签 | `GLBlockTagsProvider.java` |
| LDlib2 运行时 | 发现并执行 `ILDLibPlugin.onLoad()` | `@LDLibPlugin` |
| FML / Mixin | 按 `starplan.neoecoaeaddon.mixin.json` 加载 `NEMultiBlocksMixin` | mods.toml `[[mixins]]` :56-57 |

跨模块耦合只有一处（`GLBlockTagsProvider`），且是**数据生成期**的编译期引用，运行期无依赖。

### 7.3 ecoextra 的对外暴露（出向 API）

| 类 | 被谁用 |
| --- | --- |
| `ECOETier` | 六条集成类、`ecoextra` 内部全部注册类 |
| `ECOECellModels` | 六条集成类的 `apply()` |
| `NEERegistries` | `ECOExtra`、`ILDLibPlugin` |
| `NEEBlocks` / `NEEItems` | 本模块内部 + `GLBlockTagsProvider` |

---

## 8 缺口状态：已修复 / 仍存在 / 新增

本章逐条对照旧文档 §7 的 7 条缺口清单，按 HEAD `d8a537d` 实测核实。

### 8.1 已修复（2 条）

| # | 旧缺口 | 现状 | 证据 |
| --- | --- | --- | --- |
| **9** | `neoforge.mods.toml` 未声明 `appflux` 依赖 | ✅ **已修复** | `src/main/templates/META-INF/neoforge.mods.toml:134-136` 现有 `[[dependencies.${mod_id}]] modId = "appflux" / type = "optional" / versionRange = "[1.0.0,)"` |
| **—** | （旧文档附注）`NEEDataGen` 导入未使用的 `EventBusSubscriber` | ✅ **已修复** | `NEEDataGen.java` 现仅 3 个 import，无 `EventBusSubscriber` |

另有两项旧文档标注的「注释与代码不符」问题已消除：

| 项 | 现状 |
| --- | --- |
| `NEMultiBlocksMixin` 类注释声称「仅当 tier=4 且原方法返回 null 时触发」「有 `ensureInitialized()` 懒加载」 | ✅ 类注释已改为与代码一致（「无条件覆盖」+「非懒加载」） |
| `ECOExtra.REGISTRATE` 指向 `StarPlan.REGISTRATE` | ✅ 现为 `NERegister.REGISTRATE`；`StarPlan` 中该字段已不存在 |

### 8.2 仍存在（6 条）

| # | 问题 | 位置 | 影响 |
| --- | --- | --- | --- |
| **1** | `AppMekIntegration.initUpgrades` 的 `cells` 列表只含 1G 元件（监听器本身已挂接） | `src/main/java/com/tqls/starplan/ecoextra/integration/appmek/AppMekIntegration.java:32-34` | 4G/16G/64G 化学品元件无法装 `FUZZY_CARD`/`INVERTER_CARD`/`VOID_CARD`。对比 `AppFluxIntegration.java:34-39`、`DataEnergisticsIntegration.java:30-32` 均已列出 4 个 |
| **2** | `NEMultiBlocksMixin` 无条件覆盖且不判 `null` | `src/main/java/com/tqls/starplan/ecoextra/mixin/NEMultiBlocksMixin.java:22-34` | 若上游传 `null` 则 NPE（`NEEMultiBlocks.java:213` 首行即 `tier.getTier()`）；同时 L4–L9 路径被绕道 `NEEMultiBlocks` |
| **3** | `ECOECellModels` 引用的 4 个 bulk 外观模型文件不存在 | `src/main/java/com/tqls/starplan/ecoextra/api/ECOECellModels.java:13-16`；缺失文件 `assets/starplan/models/block/cell/storage_cell_l{13,18,24,31}_bulk.json` | Bulk 元件在 GUI 中的外观模型路径悬空 |
| **4** | `ECOETier` 对 `NEETextures` 的 import 未使用；`NEETextures` 全仓库零引用 | `src/main/java/com/tqls/starplan/ecoextra/api/ECOETier.java:9`、`src/main/java/com/tqls/starplan/ecoextra/gui/theme/NEETextures.java:8` | L13+ 合成 GUI 等级图标未接入 |
| **5** | `ECOECellModels.runDeferredRegistration()` 是空方法 | `src/main/java/com/tqls/starplan/ecoextra/api/ECOECellModels.java:23-24` | 「延迟注册」名不副实，实际靠类初始化时序 |
| **6** | `ECOEMachineRecipes` 里 L9 冷却控制器配方用自身作材料 | `src/main/java/com/tqls/starplan/ecoextra/data/recipe/ECOEMachineRecipes.java:181-190`（产物 `:181`，材料 `C` `:187`） | 该配方不可合成（死配方） |
| **7** | `loadAllClientIntegrations()` 无调用方 | `src/main/java/com/tqls/starplan/ecoextra/api/integration/IntegrationManager.java:59-61` | `AE2OmniCellsIntegration.applyClient()`（`AE2OmniCellsIntegration.java:25`）永不执行 |
| **8** | `src/generated` 缺存储/计算/合成系统方块配方、闪存晶阵配方与 L13 冷却控制器配方 | `src/generated/resources/data/starplan/recipe/` | 方块系统与闪存晶阵配方需重跑 `runData` 落盘（元件类配方已生成） |

> 说明：旧清单编号为 1–9，其中 #9 已修复移出，#1–#8 全部仍存在（共 8 条，上表按旧编号保留以便追溯）。

### 8.3 新增（2 条）

| # | 问题 | 位置 | 说明 |
| --- | --- | --- | --- |
| **N1** | 计算系统配方始终使用上游 L9 并行核心作材料，不随等级提升 | `src/main/java/com/tqls/starplan/ecoextra/data/recipe/ECOEMachineRecipes.java:82-113` | `computation_system_l13/l18/l24/l31` 四条配方全部 `.require(NEBlocks.COMPUTATION_PARALLEL_CORE_L9, 2)`；而合成系统配方（`:224-255`）用的是**对应等级**的 `CRAFTING_PARALLEL_CORE_L13/L18/L24/L31`。两条产品线材料策略不一致，源码无注释说明是否有意。⚠️ 待确认 |
| **N2** | `ae2ltaddon` 的创造标签页标题键缺语言条目 | `src/main/java/com/tqls/starplan/ae2ltaddon/AE2LTAddon.java:116` | `itemGroup.starplan.ae2ltaddon` 在 `en_us.json` / `zh_cn.json` 中均未检索到，标签页标题可能显示原始键名。详见 [05-ae2lt-addons.md](./05-ae2lt-addons.md) |
| **N3** | `storageSystem` 的多方块定义未登记进上游 `DEFINITIONS` 表 | `src/main/java/com/tqls/starplan/ecoextra/all/NEEMultiBlocks.java:205`（`.create()` 无参） | 计算（`:148`）与合成（`:90`）均用 `.create(DEFINITIONS::add)`，唯存储用无参 `.create()`；4 个存储多方块未进入上游定义表。是否影响存储多方块成型判定取决于上游如何使用该表（⚠️ 上游不在本仓库）。见 [§4.1 NEEMultiBlocks](#neemultiblocks) |

---

## 相关文档

- 项目整体与模块划分：[01-overview.md](./01-overview.md)
- 模组入口、注册体系、Mixin 配置总览：[02-core-and-registry.md](./02-core-and-registry.md)
- 物流网络模块（Menu/Screen 的真实实现所在）：[04-generallogistics.md](./04-generallogistics.md)
- AE2LT 两个附属模块（`ae2ltaddon` 15 类 + `ae2ltoverlimit` 死代码）：[05-ae2lt-addons.md](./05-ae2lt-addons.md)
- 构建、运行、数据生成：[06-build-and-run.md](./06-build-and-run.md)
