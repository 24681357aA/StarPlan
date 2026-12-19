# Star Plan · MODWiki

> Minecraft NeoForge 1.21.1 模组 **Star Plan**（`starplan`）的完整开发者文档。
> 一个模组外壳内聚合了 4 个功能模块，围绕 **AE2（Applied Energistics 2）** 生态扩展，并对 **NEOECO AE**、**AE2 Lightning Tech** 保持软依赖。
> 版本 1.1.3（`gradle.properties` 的 `mod_version`）。

## 这是什么

Star Plan 是一个 **1.21.1 / NeoForge 21.1.x** 的 AE2 附属 mod 集合（"多模块单体"）。
`mod_id = starplan`，包根 `com.tqls.starplan`。
它通过一个 `@Mod` 入口（`StarPlan`）按**软依赖守卫**依次实例化各模块，注册走 `register/` 包里的**共享 `DeferredRegister`** 统一入口，
向 AE2 生态补充扩展机械（ecoextra）、通用物流网络（generallogistics）与特殊过载控制器（ae2ltaddon）。

## 模块一览

| 模块 | 包 | 规模 | 一句话定位 |
| --- | --- | --- | --- |
| 核心 | `com.tqls.starplan` | 3 类 | 模组入口、客户端入口、通用配置（4 段 13 项） |
| `register` | `com.tqls.starplan.register` | 5 类 | 共享 `DeferredRegister`（SPBlocks/SPItems/SPBlockEntities/SPModMenuTypes）+ `NERegister` 语言桥接 |
| `datagen` | `com.tqls.starplan.datagen` | 1 类 | `LangSink` 语言出口抽象（让软依赖模块零 neoecoae import） |
| `ecoextra` | `com.tqls.starplan.ecoextra` | 34 类 | 主体模块：AE2/NeoECO 扩展方块、GUI、配方、多方块 Mixin、5 条生效集成（**硬依赖 NEOECO**） |
| `generallogistics` (GL) | `com.tqls.starplan.generallogistics` | 127 类 | 通用物流网络：路由器、管道、线缆、频道、AE2 风格 GUI 组件库、过滤标记体系 |
| `ae2ltaddon` | `com.tqls.starplan.ae2ltaddon` | 15 类 | T1/T2/T3 特殊过载 ME 控制器（频道增益源）+ 频道倍率 Mixin（**软依赖 ae2lt**） |
| `ae2ltoverlimit` | `com.tqls.starplan.ae2ltoverlimit` | 3 类 | AE2LT 扩展晶体；`StarPlan` 中实例化被注释，当前为死代码 |

> 规模统计口径：`src/main/java` 下 `.java` 文件数（2026-12-12 实测，总计 **188 文件 / 26,935 行**，不含 `trae/` 参考副本）。

## 文档目录

| 文档 | 行数 | 内容 |
| --- | --- | --- |
| [01-overview.md](./01-overview.md) | 554 | 项目整体架构、模块职责、软依赖分层、启动时序、横切机制 |
| [02-core-and-registry.md](./02-core-and-registry.md) | 807 | 模组入口、共享注册体系、`NERegister`/`LangSink` 语言桥接、配置四段分组、Mixin、mods.toml |
| [03-ecoextra.md](./03-ecoextra.md) | 1326 | `ecoextra`：方块/方块实体、等级体系、GUI、配方、数据生成、集成框架与生效集成 |
| [04-generallogistics.md](./04-generallogistics.md) | 1401 | `generallogistics`：三条运输管线、能力缓存与挂账、路由器、管道、频道、GUI 组件库、过滤标记体系、Jade 集成 |
| [05-ae2lt-addons.md](./05-ae2lt-addons.md) | 582 | `ae2ltaddon`（T1/T2/T3 特殊过载控制器 + 频道倍率 Mixin）与 `ae2ltoverlimit`（死代码结论） |
| [06-build-and-run.md](./06-build-and-run.md) | 792 | Gradle/NeoForge 构建、依赖清单、optional 声明、运行配置、命令手册、排错 |
| [STYLE.md](./STYLE.md) | 72 | 本文档集的写作规范（事实核对清单） |

> 行数列由各章写作完成后统一回填。

## 阅读路径建议

- **想快速跑起来** → [06-build-and-run.md](./06-build-and-run.md)
- **想理解整体设计** → [01-overview.md](./01-overview.md)
- **要加注册/写语言/改配置** → [02-core-and-registry.md](./02-core-and-registry.md)
- **要改 AE2 扩展机械** → [03-ecoextra.md](./03-ecoextra.md)
- **要改物流管道网络** → [04-generallogistics.md](./04-generallogistics.md)
- **要改特殊过载控制器/频道倍率** → [05-ae2lt-addons.md](./05-ae2lt-addons.md)

## 事实核对约定

所有文档遵守 [STYLE.md](./STYLE.md)：每条断言都必须能从源码验证；无法确认处标注 `⚠️ 待确认`。

## 关键架构约定（v1.0.3 后期重构）

### 软依赖分层

| 依赖 | 声明 | 代码守卫 |
| --- | --- | --- |
| NEOECO AE（`neoecoae`） | `mods.toml` optional | `StarPlan` 构造器 `ModList.get().isLoaded("neoecoae")` 守卫 `new ECOExtra(...)`；语言走 `NERegister.addLang` |
| AE2 Lightning Tech（`ae2lt`） | `mods.toml` optional | 同法守卫 `new AE2LTAddon(...)`；mixin 层由 `IMixinConfigPlugin` 探测 |
| Thunderbolt Core | `mods.toml` optional | ae2ltaddon 的频道倍率 mixin 目标 |
| Mekanism | `mods.toml` optional | `MekanismUtils.isMekanismInstalled()` 方法体内守卫 |

> **要点**：声明 optional 只是声明侧；**必须**在入口代码侧用 `ModList.get().isLoaded(...)` 守卫住该模块的 `new`，否则未装前置时类加载即 `NoClassDefFoundError` 导致整体启动崩溃。

### 共享注册器

- `register/SPBlocks.BLOCKS`、`SPItems.ITEMS`、`SPBlockEntities.BLOCK_ENTITY_TYPES`、`SPModMenuTypes.MENUS` 是**命名空间级共享 `DeferredRegister`**：各模块 `import static` 引用同一实例、各自 `.register(name, supplier)`，最终由 `StarPlan` 构造器各 `.register(modEventBus)` **一次**。
- 铁律：同一 `DeferredRegister` 每个命名空间只能 `new` 一次；`register(modEventBus)` 只能调一次（重复即崩溃）。
- `NERegister.REGISTRATE`（NEOECO 的 `NERegistrate`）**只供硬依赖模块（ecoextra）注册**；软依赖模块（GL、ae2ltaddon）**只能**用 `NERegister.addLang(Consumer<LangSink>)` 写语言，禁止自建 `LanguageProvider`（会双 writer 静默覆盖）。

## 已知实现缺口速查

详细分析见各章（均带文件名与行号）。

**结构性 / 观察项：**

| 模块 | 事项 | 位置 |
| --- | --- | --- |
| 全局 | `ae2ltoverlimit` 整体死代码（`StarPlan.java:51` 实例化被注释，`overlimit_crystal` 永不注册） | `StarPlan.java:51` |
| GL | `RouterTileEntity` 残留 `[GL diag]` 临时诊断日志（受 `debug && pipeDiagLog` 控制，默认静默） | `blockentity/RouterTileEntity.java` |
| GL | 管道 BE 的 item/fluid handler 为 0 槽/0 罐直通且**有意不注册**官方能力（管道互连走 `isPipe`；`GasPipe` 化学能力已注册） | `api/GLCapabilities.java` |
| GL | 无线调度主干与管道侧仍是两套独立实现（叶节点已共享，调度未抽公共内核） | `logic/WirelessManagerTransferHandler` vs `logic/PipeTransferHandler` |
| ae2ltaddon | T1/T2/T3 同网络只有最高等级一台生效；倍率可配置（默认频道 2/4/8，AE 充能 2/4/7） | `util/ChannelBoostLogic.java`、`StarPlanConfig` |
