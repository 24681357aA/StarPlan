# AGENT.md

本文件是 Star Plan（`starplan`）仓库的开发约束与协作准则，适用于任何人类、AI agent，以及六个月之后完全忘记自己写了什么的你。**开工前先读完再动代码。**

前半「设计铁律」讲**不该做什么**（架构边界），后半「工作纪律」讲**怎么干活**（开工/构建/验证/收尾）。

---

## 1. 项目定位

Star Plan 是一个 **NeoForge 1.21.1 的一站式 AE2 生态增强模组**。它不是单一附属，而是**一个 mod 体里装了多个互相独立的模块**，所有外部前置全部为软依赖。一句话：

```text
一个 mod 体，多个独立模块，全员软依赖，装了就能玩。
```

- **一站式**：物品/流体/气/能量物流、eco tier 扩展、AE2LT 频道增益，收进一个 mod。
- **全员软依赖**：不装任何前置也能启动，只是对应模块不加载；装了哪个前置就解锁哪块内容。
- **模块化共存**：各模块互不依赖，由主类按 `isLoaded` 条件装配。
- **不接管、不复制**：复用 AE2/eco/AE2LT 公开 API 与框架，只有我们自己的形态（物流传输、特殊过载控制器、eco tier 扩展）才写新代码。
- **性能是生存底线**：跨 mod 调用放大、热路径开销必须有缓存与预算兜底。

### 模块一览

| 模块 | 包 / 入口 | 定位 | 前置 | 装载条件 |
| --- | --- | --- | --- | --- |
| General Logistics（GL） | `generallogistics/GLModule` | 物品/流体/气/能量管道、路由器、无线物流 | Mekanism（软） | **常开**（无配置门控） |
| ecoextra | `ecoextra/ECOExtra` | NeoECO AE tier 扩展（L13~L31 多方块 + 附属集成） | NeoECO AE | `isLoaded("neoecoae")` |
| ae2ltaddon | `ae2ltaddon/AE2LTAddon` | AE2LT 三档特殊过载 ME 控制器（频道增益源） | AE2LT + thunderbolt | `isLoaded("ae2lt")` |
| ae2ltoverlimit | `ae2ltoverlimit/AE2LTOverlimit` | AE2LT 超限科技 | AE2LT | `isLoaded("ae2lt")` |

---

## 2. 开始工作

每次开工前：

- 先 `git status --short --branch` 及相关 diff，**保留已有和无关改动**。确认当前仓库、分支、MC/加载器版本，**不套用其他版本工作区的结论**。
- **实际版本、依赖、任务以文件为准**：`gradle.properties` / `build.gradle` / `src/main/templates/META-INF/neoforge.mods.toml`，**不在文档里维护第二份依赖版本表**。基线：MC 1.21.1 / NeoForge 21.1.250 / Java 21 / ModDevGradle（Parchment 1.21.1）；模组 id `starplan`，包根 `com.tqls.starplan`，构建走中国大陆镜像。
- 接入以本仓实际依赖和目标实例 JAR 为准。**最新版源码 ≠ 编译/运行版本**；签名/API/Mixin 目标不一致时用 `javap` 核对。
- 先用 `rg` 定位实际入口，再按第 3 节「任务路由」查对应目录，**不要全量加载源码或文档**。
- **禁止发挥不必要的小巧思**；新功能/新想法先讨论再动手。
- **IDEA 未保存**是常见坑：改了代码但没保存磁盘仍是旧态；构建产物与实际不符时先确认保存 + 重新编译。

---

## 3. 任务路由

按任务查对应位置，不要全量加载：

| 任务 | 优先读取 |
| --- | --- |
| 注册 / 依赖 / 软依赖 / 可选联动 | `StarPlan.java`、`gradle.properties`、`build.gradle`、`...neoforge.mods.toml`、`register/` |
| GL 物流核心（管道/路由器/无线调度） | `generallogistics/logic/`、`api/`、`registry/`、`blockentity/` |
| GL 客户端 / GUI / 渲染 | `generallogistics/client/`（gui、model）、`menu/`、`network/` |
| GL 数据生成 | `generallogistics/datagen/`、`datagen/LangSink` |
| ecoextra tier / 多方块 | `ecoextra/all/`、`api/`、`blocks/`、`data/` |
| ecoextra 附属集成 | `ecoextra/integration/<modid>/`（ae2lt / ae2omnicells / appflux / appmek / dataenergistics / ldlib） |
| ae2ltaddon 特殊过载控制器 | `ae2ltaddon/block/`、`blockentity/`、`registry/`、`mixin/` |
| Mixin | 各模块 `mixin/` 子包 + `src/main/resources/starplan*.json` |
| 语言 / 模型 / 资源 | `src/main/resources/assets/starplan/`；`src/generated/resources/` 为 datagen 输出，勿手改 |
| 模块开发者文档 | `docs/modwiki/`、`docs/StarPlan_共享库存模块设计文档.md` |

---

## 4. 铁律一：一切外部前置都是软依赖

**最重要的架构约束。** 新增任何外部前置，以下三道必须同时齐全，缺一道「未装前置的玩家」启动即崩：

1. **声明侧**：`neoforge.mods.toml` 里 `type = "optional"`
2. **代码侧**：`ModList.get().isLoaded("<modid>")` 守卫住对该模块的 **`new`**
3. **mixin 侧**：mixin config 里 `"required": false`

- 只改 optional 不改代码 → 入口无条件 `new`，模块类继承前置类型 → `NoClassDefFoundError`。
- 只加代码守卫不改 mixin → `@Mixin(Xxx.class)` 类字面量在前置缺失时解析即崩。
- `required:false` 是官方机制（目标不可用整包跳过、只 warn），**不需 `IMixinConfigPlugin`**（见第 8 节）。

当前 optional 前置：`neoecoae ae2lt thunderbolt mekanism data_energistics ae2omnicells appmek appflux`。除 `neoforge`/`minecraft` 外，**不允许任何 required 外部 mod 依赖**。

新增前置检查清单：`mods.toml` 加 optional + 版本范围 → 入口 `isLoaded` 包住 `new` → mixin `required:false` → 软依赖模块不 import 前置类型（第 6 节）→ 不含前置的独立实例实测（第 10 节）。

---

## 5. 铁律二：单一注册体系

所有注册器集中在 `com.tqls.starplan.register` 包，由主类构造器统一绑定，**任何模块不得自建第二套**。共享注册器（每个命名空间**只 new 一次、只 register 一次**）：

```text
SPBlocks.BLOCKS / SPItems.ITEMS / SPBlockEntities.BLOCK_ENTITY_TYPES
SPModMenuTypes.MENUS / StarPlan.CREATIVE_MODE_TABS
```

模块 registry 类一律 `import static com.tqls.starplan.register.SPBlocks.BLOCKS;` 后直接 `BLOCKS.register(name, supplier)`；**禁止**各自 `DeferredRegister.create*(...)`。

**时序铁律**：`register(modEventBus)` 必须在**主类构造器内**（早于 `RegisterEvent`）、且在**所有 `new 模块` 之后**各调一次。**禁止**塞进 `commonSetup.enqueueWork`——那时 `RegisterEvent` 已跑完，注册不上 → 进游戏冻结崩溃（GL 真实踩过）。

---

## 6. 铁律三：前置类型隔离（出口抽象化）

软依赖模块源码**不得出现前置库类型**（`cn.dancingsnow.neoecoae.*`、`com.moakiee.ae2lt.*`、`com.tterrag.registrate.*`），否则前置缺失时仅类加载/静态字段解析就崩。

- 主类 `StarPlan` 的**静态字段禁止持有前置类型**（如不得把 `NERegistrate` 作字段类型）。
- 软依赖模块要用前置能力，走**出口抽象**：自定义单方法 `@FunctionalInterface`（如 `datagen/LangSink`）→ 主类/公共层提供桥接把前置实现适配成该出口（`register/NERegister.addLang`）→ 模块侧只依赖出口接口 + `isLoaded` 守卫调用。实例：GL、ae2ltaddon 要写 `en_us.json`，但不 import Registrate/neoecoae → 只依赖 `LangSink`，经 `NERegister.addLang(...)` 桥接。

**`NERegister` 使用范围**：`register/NERegister` 持有全项目唯一 `NERegistrate`，本来就是 ecoextra 主力注册器——硬依赖 NEOECO 的模块（ecoextra）可正常用 `.item()/.blockEntityBlockLinked()/.defaultCreativeTab()`；不硬依赖 NEOECO 的模块（GL、ae2ltaddon）**禁止**用 REGISTRATE 注册，只能调 `addLang(...)` 写语言、注册走共享注册器。细节见其类级 javadoc。

---

## 7. 铁律四：模块职责与内容归属

**判断标准：表里不属于该模块的能力，就不该出现该模块自己写的算法；不属于主体的内容，就不该放进根包。**

| 能力 | 归属 | 做法 |
| --- | --- | --- |
| 物品/流体/气体/能量管道、路由器、无线物流 | GL | GL 自有核心 |
| eco tier（L13~L31）存储/计算/合成、附属集成 | ecoextra | 复用 NeoECO 多方块框架 |
| AE2LT 特殊过载控制器（频道增益） | ae2ltaddon | Mixin 注入 thunderbolt 最大流建源边 |
| AE2 合成/频道/网络、eco 存储/计算体系 | AE2/AE2LT/NeoECO | 调用公开 API，不重写 |

**内容物理归属：主体是壳，模块是内容。** 主体（根包 `com.tqls.starplan`）**只放装配/绑定/桥接**——`StarPlan`/`StarPlanClient`（`new 模块`+`isLoaded`、`register(bus)`、`registerConfig`、挂事件总线、`id()`、日志，保持纯装配器不塞逻辑）、`register/`（共享注册器 + `NERegister` 桥接）、`datagen/LangSink`（出口接口）。

**所有内容进所属模块包**：方块/物品/BE/菜单/屏幕/Capability/Mixin/事件/网络/渲染/数据生成/资源/子注册表/创造页/**配置项**。判断口诀：**新内容先问「属于哪个模块的能力」→ 进该模块包；只有「多模块共用的机制」才进主体。**

**配置按模块分文件（已实施）**：三个各自持 `ModConfigSpec` 的 Config 类、各自独立 toml、在各自模块构造器 `registerConfig`——`core/GlobalConfig`→`starplan-common.toml`（只留全局 `debug`）、`generallogistics/GLConfig`→`starplan-gl-common.toml`、`ae2ltaddon/AE2LTConfig`→`starplan-ae2ltaddon-common.toml`（仅装 `ae2lt` 时）。`StarPlanConfig` 已删除。要点：新增配置项进对应模块 Config 类、别再回主体；换文件后旧 `starplan-common.toml` 除 `debug` 外需重设；「改配置→热重载」监听方要用**本模块自己的 `XXXConfig.SPEC`** 判等 `evt.getConfig().getSpec()`。

---

## 8. 明确禁止 & 反面教材

- **不要用 `IMixinConfigPlugin` + `Class.forName` 探测前置**（本项目真实事故）：`initialize=false` 只跳过静态初始化、**仍加载整条父类链**（→ AE2 `AEBaseBlockEntity` → MC `BlockEntity`），把 MC 核心类提前拉进内存，导致 ldlib2 `BlockEntityMixin` 抛 `MixinTargetAlreadyLoadedException` 启动即崩。正解就是 `"required": false`。
- 不要各模块自建注册器 / 不要把 `register(bus)` 塞 `commonSetup`（见第 5 节）。
- 不要在软依赖模块里 import 前置类型（见第 6 节）。
- **不要修改 `libs/`、`trae/` 下的依赖 jar 和参考源码**：只读、不提交、不打补丁；需兼容优先用公开 API，确需 Mixin 须有明确理由。
- **目录约定**：Mixin 按模块分包 `<module>/mixin/` + 各自 `starplan*.json`；附属集成按 modid 分包 `ecoextra/integration/<modid>/`。

| 错误做法 | 正确做法 |
| --- | --- |
| `IMixinConfigPlugin` + `Class.forName` 探测前置 | mixin config `"required": false` |
| 各模块自己 `DeferredRegister.create*` | `register` 包共享注册器 + `import static` |
| `register(bus)` 塞 `commonSetup.enqueueWork` | 主类构造器内、`new 模块` 之后统一绑定 |
| 主类静态字段持有 `NERegistrate` 等前置类型 | 出口抽象（`LangSink`）+ 桥接 |
| 软依赖模块 import Registrate/neoecoae 类型 | 只依赖出口接口 + `isLoaded` 守卫 |
| 用 pose 缩放把 GUI 缩小 | `imageWidth` 恒 176，交给 MC GUI 缩放 |
| 把轨道/边框画进内容贴图块 | 独立成 sprite，按需单独引用 |
| 热路径里现算能力表 / 能力扫描 | 缓存，禁止热路径 BFS/世界访问 |
| 探测-分配用「本次传入量」算份额 | 只用目标容量/空位算份额 |
| 手改 `src/generated` 当最终结果 | 改生成源后跑 `runData` |
| 注释 build.gradle 依赖模拟「未装前置」 | 构建 jar + 不含前置的独立实例实测 |
| 模块专用配置项写进主体容器 | 进所属模块自己的 Config 类（见第 7 节） |

---

## 9. 资源与构建

始终用 Gradle wrapper，先确认 Java 21：

```powershell
.\gradlew.bat build                      # 编译 + 打包
.\gradlew.bat compileJava --console=plain
.\gradlew.bat runData                    # 数据生成（改 registrate/lang/model 后必跑）
.\gradlew.bat runClient                  # 启动开发客户端
```

- `src/generated/resources/` 是 **datagen 输出**；改生成源后跑 `runData` 核对 diff，**不要手改生成文件当结果**（预期零变化，有 diff 说明接错）。
- 避免多个 Gradle 进程同时写同一构建/生成目录；缓存完备可 `--offline`，缺依赖的离线失败**不要归为源码错误**。
- 按变更分别编译/打包/datagen/真实客户端验证并**分别报告**；`测试通过 ≠ 界面/玩家交互/整合包兼容通过`。纯文档变更检查链接与 diff 即可。

---

## 10. 游戏内验证与客户端

- **仅在任务要求时**启动客户端；启动前先关旧实例，**只启一个**，不并行多开。
- **软依赖验证**：dev 环境 `build.gradle` 恒含前置，**无法靠注释依赖重编译来模拟未装**（源码硬引用，注释后编译必失败）。正解=构建 jar 丢进**不含对应前置的独立实例**启动，确认：能启动、日志有该模块 skipped、无 `NoClassDefFoundError`/Mixin 崩溃。**发布前检查项**。

---

## 11. GUI 约定

GL 的 5 个容器屏（Pipe / Router / UniversalPipe / WirelessConnector / WirelessChannel）统一遵循：

- 玩家可见文本用**中文**；日志保留英文。
- **`imageWidth` 恒 176、不缩放**：EMI/JEI 按 `leftPos/imageWidth/imageHeight` 贴靠，任何 `pose` 缩放都会让物品管理器不跟随、面板溢出；要小窗交 MC 自带 GUI 缩放。
- 状态行按**像素宽度**换行（中文约 9px、ASCII 约 6px），不按字符数。
- 只给**真正的问题行**上色（红=失败/未连接/不足，绿=已完成/可执行），不要为「看起来一致」标绿正常信息。
- 贴图拆分：会被不同模式独立引用的元素（轨道、边框、色标）**独立成 sprite**；色值以 PNG 为唯一来源，Java 只传索引。
- 页签集必须与 menu 状态一一对应，不要因为某屏「只有按键+开关」就假设它没有页面概念。

---

## 12. 实现约束与热路径

- 游戏状态变更在**所属服务器线程**执行；异步/跨 tick 规划用**已捕获快照**；不在 tick 中阻塞等待 Future。
- 描述/探测回调（SIMULATE）**不改世界、不加载区块、不移动资源**。
- 输入/能量/产物**按实际接收量记账**：区分模拟/执行、单份/整批；拒收可回滚；不确定接收时**停止核对**；不能退款后重试造成复制。
- 大数量（流体/化学 `long`、UltraCell `UInt192`）走**有界投影**，不用截断值覆盖精确账本。
- 可选模组类只在存在且版本适配后加载；公共/服务端入口**不提前链接客户端专用类型**；Mixin 目标按实际依赖版本检查。
- 持久化/迁移验证**重载、失败恢复与资源守恒**，不静默丢弃无法恢复的数据。
- **能力/容器访问热路径禁止 BFS、能力扫描、世界访问**，必须缓存（GL 曾因 `bridgedMachines` 现算跨组卡死服务端）。
- 「探测（SIMULATE）→ 分配 → 执行（EXECUTE）」链路：分配只用目标自身属性（容量/空位），**不能用「本次传入量」算份额**。
- 聚合 handler（`getSlots` 代表下游多目标）：**写入口只认 slot 0，其余 return no-op**，守卫必须是方法第一句；读视图按目标分槽。
- 跨 mod capability 面方向用「容器侧接触面」（`dir.getOpposite()`）；玩家手动 `side=null` 永远成功——「手动能放、自动化不能」强烈指向面方向/面配置。
- 同一功能若有两套实现副本（管道 vs 无线），改一侧必须核对另一侧。

---

## 13. 完成任务前必须确认（含收尾）

```text
[ ] 新增外部前置 optional，三道齐全（mods.toml / isLoaded 守卫 / mixin required:false）
[ ] 软依赖模块没有 import 前置库类型
[ ] 没有新增第二套注册器，register(modEventBus) 每个注册器仅一次
[ ] 注册仍在主类构造器内、早于 RegisterEvent
[ ] .\gradlew.bat build 通过
[ ] 改 registrate/lang/model 时，runData 后 src/generated 无异常 diff
[ ] GUI 改动已在真实客户端确认（imageWidth 未缩放、EMI 面板贴合）
[ ] 新增/删除前置时，已在不含该前置的独立实例实测能启动
[ ] 新增内容落在所属模块包内，没塞进主体
[ ] git diff --check 通过
```

收尾约定：

- 用户要求提交时，**只暂存当前任务的明确路径**，检查 `git diff --cached --check` 与暂存内容，用清晰中文提交信息；**未经要求不提交、不推送**。
- 不提交缓存/日志/临时产物/无关文件，不用破坏性操作清理工作区。`docs/` 只维护文档（API / 模块 wiki / 设计文档），不堆一次性验收记录。

如果某功能无法在保持以上约束下实现，先回到「定位/边界」讨论，不要先把代码写出来再说。
