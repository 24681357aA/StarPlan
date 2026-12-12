# AGENT.md

本文件是 Star Plan（`starplan`）仓库的开发约束与协作准则，适用于任何人类、AI agent，以及六个月之后完全忘记自己写了什么的你。

**两部分**：前半「设计铁律」讲**不该做什么**（架构边界），后半「工作纪律」讲**怎么干活**（开工/构建/验证/收尾）。

新加入本项目时，请先读完本文件，再动代码。

---

## 1. 项目定位

Star Plan 是一个 **NeoForge 1.21.1 的一站式 AE2 生态增强模组**。它不是单一附属，而是**一个 mod 体里装了多个互相独立的模块**，所有外部前置全部为软依赖。

一句话定位：

```text
一个 mod 体，多个独立模块，全员软依赖，装了就能玩。
```

- 玩家**不装任何前置**，游戏也必须能正常启动——只是对应模块不加载。
- 各模块之间**互不依赖**，由主类按 `isLoaded` 条件装配，按需共存。
- AE2 / eco / AE2LT / Mekanism 已有的能力**复用、调用**，不重写。
- 只有我们自己的形态（物流传输、特殊过载控制器、eco tier 扩展）才写新代码。

### 当前模块一览

| 模块 | 包 / 入口 | 定位 | 前置 | 装载条件 |
| --- | --- | --- | --- | --- |
| General Logistics（GL） | `generallogistics/GLModule` | 通用物流：物品/流体/气/能量管道、路由器、无线物流 | Mekanism（软） | **常开**（无配置门控） |
| ecoextra | `ecoextra/ECOExtra` | NeoECO AE 的 tier 扩展（L13~L31 存储/计算/合成多方块 + 各附属集成） | NeoECO AE | `isLoaded("neoecoae")` |
| ae2ltaddon | `ae2ltaddon/AE2LTAddon` | AE2LT 三档特殊过载 ME 控制器（频道增益源） | AE2LT + thunderbolt | `isLoaded("ae2lt")` |
| ae2lt_excessive | `ae2lt_excessive/AE2LTEx` | AE2LT 超量级扩展 | AE2LT | **当前未启用**（主类中注释） |

---

## 2. 开始工作

每次开工前：

- 先 `git status --short --branch` 及相关 diff，**保留已有和无关改动**。确认当前仓库、分支、MC/加载器版本，**不套用其他版本工作区的结论**。
- 实际版本、依赖、任务以 `gradle.properties` / `build.gradle` / `src/main/templates/META-INF/neoforge.mods.toml` 为准，不在文档里维护第二份依赖版本表。
- 接入以本仓实际依赖和目标实例 JAR 为准。**最新版源码 ≠ 编译/运行版本**；签名/API/Mixin 目标不一致时，用 `javap` 核对。
- 先用 `rg` 定位实际入口，再读相关代码。按第 3 节「任务路由」查对应目录，**不要在每次开工时加载全部源码或文档**。
- **禁止发挥不必要的小巧思**；涉及新功能/新想法，先讨论再动手，不要直接写一堆代码再说。
- **IDEA 未保存**是常见坑：改了代码但没保存，磁盘仍是旧态。判断代码是否最新先看文件 mtime；构建产物与实际不符时先确认保存 + 重新编译。

---

## 3. 任务路由

按任务查对应位置，不要全量加载：

| 任务 | 优先读取 |
| --- | --- |
| 注册 / 依赖 / 软依赖 / 可选联动 | `StarPlan.java`、`gradle.properties`、`build.gradle`、`src/main/templates/META-INF/neoforge.mods.toml`、`register/` |
| GL 物流核心（管道/路由器/无线调度） | `generallogistics/logic/`、`generallogistics/api/`、`generallogistics/registry/`、`generallogistics/blockentity/` |
| GL 客户端 / GUI / 渲染 | `generallogistics/client/`（gui、model）、`generallogistics/menu/`、`generallogistics/network/` |
| GL 数据生成 | `generallogistics/datagen/`、`datagen/LangSink` |
| ecoextra tier / 多方块 | `ecoextra/all/`、`ecoextra/api/`、`ecoextra/blocks/`、`ecoextra/data/` |
| ecoextra 附属集成 | `ecoextra/integration/<modid>/`（ae2lt / ae2omnicells / appflux / appmek / dataenergistics / ldlib） |
| ae2ltaddon 特殊过载控制器 | `ae2ltaddon/block/`、`ae2ltaddon/blockentity/`、`ae2ltaddon/registry/`、`ae2ltaddon/mixin/` |
| Mixin | 各模块的 `mixin/` 子包 + `src/main/resources/starplan*.json` |
| 语言 / 模型 / 资源 | `src/main/resources/assets/starplan/`；`src/generated/resources/` 为 datagen 输出，勿手改 |
| 模块开发者文档 | `docs/modwiki/`、`docs/StarPlan_共享库存模块设计文档.md` |

---

## 4. 铁律一：一切外部前置都是软依赖

本项目**最重要的架构约束**。新增任何外部前置，以下三道必须同时齐全，缺一道就会让「未装前置的玩家」启动即崩：

```text
1) 声明侧   neoforge.mods.toml 里 type = "optional"
2) 代码侧   ModList.get().isLoaded("<modid>") 守卫住对该模块的实例化
3) mixin 侧 mixin config 里 "required": false
```

- **只改 optional 不改代码**：入口照旧无条件 `new 模块`，而模块的方块/类继承前置 mod 的类 → 类加载即 `NoClassDefFoundError`。
- **只加代码守卫不改 mixin**：`@Mixin(Xxx.class)` 类字面量在前置缺失时解析即崩。
- **`required:false` 是官方软依赖机制**：目标不可用时整包跳过、只 warn，**不需要写 `IMixinConfigPlugin`**（见第 8 节反面教材）。

当前已声明为 optional 的前置：`neoecoae ae2lt thunderbolt mekanism data_energistics ae2omnicells appmek appflux`。
除 `neoforge`/`minecraft` 外，**本项目不允许出现任何 required 的外部 mod 依赖**。

新增前置检查清单：

```text
[ ] mods.toml 增加 [[dependencies.starplan]]，type="optional" + 版本范围
[ ] 模块入口用 if (ModList.get().isLoaded("<modid>")) 包住 new
[ ] 该模块的 mixin config 是 "required": false
[ ] 软依赖模块源码里不出现前置库类型的 import（见第 6 节）
[ ] 用「未装前置的独立实例」实测能启动（见第 11 节）
```

---

## 5. 铁律二：单一注册体系

全项目所有注册器集中在 `com.tqls.starplan.register` 包，由主类构造器统一绑定，**任何模块不得自建第二套**。

### 共享注册器（每个命名空间只 new 一次，只 register 一次）

```text
SPBlocks.BLOCKS                    DeferredRegister.Blocks
SPItems.ITEMS                      DeferredRegister.Items
SPBlockEntities.BLOCK_ENTITY_TYPES DeferredRegister<BlockEntityType<?>>
SPModMenuTypes.MENUS               DeferredRegister<MenuType<?>>
StarPlan.CREATIVE_MODE_TABS        DeferredRegister<CreativeModeTab>
```

### 模块侧怎么写

各模块 registry 类（GL 的 `ModBlocks`/`ModItems`/…、ae2ltaddon 的 `ModABlocks`/`ModABlockEntities`）一律：

```java
import static com.tqls.starplan.register.SPBlocks.BLOCKS;
// 然后直接 BLOCKS.register(name, supplier)
```

**禁止**各自 `DeferredRegister.create*(...)`。同一注册器全项目 `register(modEventBus)` 只允许一次（重复=重复注册崩溃）。

### 时序铁律

注册器绑定必须在**主类构造器内**（早于 `RegisterEvent`），且在**所有 `new 模块` 之后**：

```java
new GLModule(...);                     // 模块构造器触发其 registry 静态初始化，把 entry 塞进共享注册器
...
SPBlocks.BLOCKS.register(modEventBus); // 再统一绑定，各一次
SPItems.ITEMS.register(modEventBus);
SPBlockEntities.BLOCK_ENTITY_TYPES.register(modEventBus);
SPModMenuTypes.MENUS.register(modEventBus);
CREATIVE_MODE_TABS.register(modEventBus);
```

**禁止**把 `register(bus)` 塞进 `commonSetup.enqueueWork`——那时 `RegisterEvent` 已跑完，注册不上 → 进游戏冻结崩溃（GL 历史上真实踩过）。

---

## 6. 铁律三：前置类型隔离（出口抽象化）

软依赖模块源码**不得出现前置库类型**（`cn.dancingsnow.neoecoae.*`、`com.moakiee.ae2lt.*`、`com.tterrag.registrate.*`）。否则前置缺失时，仅类加载/静态字段解析就崩。

### 两条硬规则

- 主类 `StarPlan` 的**静态字段禁止持有前置类型**（例如不得把 `NERegistrate` 作为字段类型）。
- 软依赖模块要用前置能力时，走**出口抽象**：

```text
定义自己的单方法 @FunctionalInterface 作为「出口」（如 datagen/LangSink）
  ↓
主类/公共层提供桥接方法，把前置库实现适配成该出口（register/NERegister.addLang）
  ↓
模块侧只依赖出口接口 + 用 isLoaded 守卫调用
```

实例：GL、ae2ltaddon 要往 `en_us.json` 写语言，但不 import Registrate/neoecoae → 只依赖 `LangSink`，经 `NERegister.addLang(...)` 桥接。

### NERegister 的使用范围（务必分清）

`register/NERegister` 持有全项目唯一的 `NERegistrate`，它**本来就是 ecoextra 的主力注册器**，但对不同模块规则不同：

| 模块类型 | 能用 `NERegister.REGISTRATE` 注册吗 | 说明 |
| --- | --- | --- |
| 硬依赖 NEOECO（如 ecoextra） | ✅ 可以，这是它的主力注册器 | 正常 `.item()` / `.blockEntityBlockLinked()` / `.defaultCreativeTab()` |
| 不硬依赖 NEOECO（GL、ae2ltaddon 等） | ❌ 禁止 | 只能调 `addLang(...)` 写语言；注册走 `register` 包共享注册器 |

细节见 `NERegister` 的类级 javadoc。

---

## 7. 模块职责与边界

判断标准：**表里不属于该模块的能力，就不该出现该模块自己写的算法。**

| 能力 | 归属模块 | 做法 |
| --- | --- | --- |
| 物品/流体/气体/能量管道与路由器 | GL | GL 自有核心 |
| 无线物流管理器 | GL | GL 自有核心 |
| eco tier（L13~L31）存储/计算/合成扩展 | ecoextra | 复用 NeoECO 多方块框架 |
| AE2LT 特殊过载控制器（频道增益） | ae2ltaddon | Mixin 注入 thunderbolt 最大流建源边 |
| AE2 合成 / 频道 / 网络 | AE2 / AE2LT | 调用公开 API，不重写 |
| eco 存储/计算体系 | NeoECO | 复用，不自建存储引擎/CPU |
| 各附属集成（appmek/appflux/data_energistics/ae2omnicells/ae2lt） | ecoextra.integration | 软依赖集成，缺前置则跳过 |

---

## 8. 明确禁止

### 用 IMixinConfigPlugin + Class.forName 探测前置（本项目真实事故）

mixin 软依赖**唯一正解**是 `"required": false`。本项目曾加过 `IMixinConfigPlugin`，在 `onLoad` 里用 `Class.forName("...OverloadedControllerBlockEntity")` 探测前置——`initialize=false` 只跳过静态初始化，**仍会加载整条父类链**（→ AE2 `AEBaseBlockEntity` → MC `BlockEntity`），把 MC 核心类提前拉进内存，导致 ldlib2 的 `BlockEntityMixin` 抛 `MixinTargetAlreadyLoadedException`，启动即崩。已删除。

```text
错误：IMixinConfigPlugin + Class.forName 探测类是否存在
正确：mixin config "required": false，目标不可用时整包跳过
```

### 不要各模块自建注册器 / 不要把注册塞 commonSetup

见第 5 节。

### 不要在软依赖模块里 import 前置类型

见第 6 节。

### 不要修改依赖 jar / trae 下的参考源码

`libs/`、`trae/` 下是只读参考，不提交、不修改、不打补丁。需要兼容性处理优先用公开 API；确实需要 Mixin 时必须有明确理由。

### 目录约定

- Mixin 按模块分包：`<module>/mixin/`（如 `ecoextra/mixin/`、`ae2ltaddon/mixin/`），各自 `starplan*.json` 配置；顶层 `starplan.mixins.json` 目前为空壳。
- 附属集成按前置 modid 分包：`ecoextra/integration/<modid>/`（ae2lt / ae2omnicells / appflux / appmek / dataenergistics / ldlib）。
- 集成间共用代码放 `ecoextra/integration/common/`（如出现时）。

---

## 9. 环境与版本

| 组件 | 版本 |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.250 |
| Java | 21 |
| 构建 | ModDevGradle（`net.neoforged.moddev`） |
| Parchment | 1.21.1 / 2024.11.17 |

模组 id `starplan`，版本见 `gradle.properties` 的 `mod_version`，包根 `com.tqls.starplan`。仓库已配置中国大陆镜像源（Aliyun / forgecdn CDN / BMCLAPI），首次构建下载可能较慢。

---

## 10. 资源与构建

始终用 Gradle wrapper，先确认 Java 21 可用：

```powershell
java -version
.\gradlew.bat build          # 编译 + 打包
.\gradlew.bat compileJava --console=plain
.\gradlew.bat runData        # 数据生成（改 registrate/lang/model 后必跑）
.\gradlew.bat runClient      # 启动开发客户端
```

- `src/generated/resources/` 是 **datagen 输出**。改生成源后跑 `runData`，核对实际 diff；**不要手改生成文件当最终结果**。预期零变化，有 diff 说明接错。
- 避免多个 Gradle 进程同时写同一构建/生成目录。缓存完备可用 `--offline`；缺失依赖导致的离线失败**不要归为源码错误**。
- 按变更选择编译 / 打包 / datagen / 真实客户端验证，**分别报告**；`测试通过 ≠ 界面、玩家交互或整合包兼容通过`。
- 纯文档变更检查链接、源码引用与 diff 即可，不要求跑 Gradle。

---

## 11. 游戏内验证与客户端

- **仅在任务要求启动游戏/游戏内验证时**启动客户端。启动前先关闭旧实例，**只启动一个**，不并行多开。
- **软依赖验证**：dev 环境 `build.gradle` 恒含前置依赖，**无法靠注释依赖重编译来模拟未装**（源码硬引用，注释后编译必失败）。正确做法：构建出 jar，丢进一个**不含对应前置的独立实例**启动，确认：能正常启动、日志有该模块 skipped 提示、无 `NoClassDefFoundError` / Mixin 崩溃。这是**发布前检查项**。

---

## 12. GUI 约定

GL 有 5 个容器屏（Pipe / Router / UniversalPipe / WirelessConnector / WirelessChannel），统一遵循：

- 玩家可见文本用**中文**；日志保留英文便于排查。
- **`imageWidth` 恒 176，不缩放**。EMI / JEI 物品面板按 `leftPos/imageWidth/imageHeight` 贴靠，任何 `pose` 缩放都会让物品管理器不跟随、面板溢出。要小窗让玩家用 MC 自带 GUI 缩放。
- 状态行按**像素宽度**换行（中文约 9px、ASCII 约 6px），不按字符数。
- 只给**真正的问题行**上色：红=失败/未连接/不足，绿=已完成/可执行。不要为「看起来一致」把正常信息也标绿。
- 贴图拆分粒度：会被不同模式独立引用的元素（轨道、边框、色标）**独立成 sprite**，不画进内容块；色值以 PNG 为唯一来源，Java 只传索引。
- 页签集必须与 menu 状态一一对应，不要因为某屏当前「只有按键+开关」就假设它没有页面概念。

---

## 13. 实现约束与热路径

- 游戏状态变更在**所属服务器线程**执行；异步/跨 tick 规划使用**已捕获快照**；不在 tick 中阻塞等待 Future。
- 描述/探测回调（SIMULATE）**不修改世界、不加载区块、不移动资源**。
- 输入/能量/产物**按实际接收量记账**：明确模拟/执行、单份/整批的区别；拒收可回滚；不确定接收时**停止核对**；不能退款后重试造成复制。
- 大数量（流体/化学 `long`、UltraCell `UInt192`）走**有界投影**，不用截断值覆盖精确账本。
- 可选模组类仅在存在且版本适配后加载；公共/服务端入口**不提前链接客户端专用类型**；Mixin 目标按实际依赖版本检查。
- 持久化/迁移改动验证**重载、失败恢复与资源守恒**，不把无法恢复的数据静默丢弃。
- **能力/容器访问热路径禁止 BFS、能力扫描、世界访问**，必须缓存（GL 曾因 `bridgedMachines` 现算跨组导致服务端卡死）。
- 「探测（SIMULATE）→ 分配 → 执行（EXECUTE）」链路：分配只用目标自身属性（容量/空位），**不能用「本次传入量」算份额**。
- 聚合 handler（`getSlots` 代表下游多目标）：**写入口只认 slot 0，其余 return no-op**，守卫必须是方法第一句；读视图按目标分槽。
- 跨 mod capability 的面方向用「容器侧接触面」（`dir.getOpposite()`）。玩家手动操作走 `side=null` 永远成功——「手动能放、自动化不能」强烈指向面方向/面配置。
- 同一功能若有两套实现副本（管道 vs 无线），改一侧必须核对另一侧。

---

## 14. 完成任务前必须确认（含收尾）

```text
[ ] 新增外部前置是 optional，且 mods.toml / isLoaded 守卫 / mixin required:false 三道齐全
[ ] 没有在软依赖模块里 import 前置库类型
[ ] 没有新增第二套注册器，register(modEventBus) 每个注册器仅一次
[ ] 注册仍发生在主类构造器内、早于 RegisterEvent
[ ] .\gradlew.bat build 通过
[ ] 改 registrate/lang/model 时，runData 后 src/generated 无异常 diff
[ ] 涉及 GUI 改动时，已在真实客户端确认（imageWidth 未缩放、EMI 面板贴合）
[ ] 新增/删除前置时，已在不含该前置的独立实例实测能启动
[ ] git diff --check 通过
```

收尾约定：

- 用户要求提交时，**只暂存当前任务的明确路径**，检查 `git diff --cached --check` 与暂存内容，用清晰的中文提交信息；**未经要求不提交、不推送**。
- 不提交缓存、日志、临时测试产物或无关文件，不用破坏性操作清理用户工作区。
- `docs/` 只维护文档（API / 模块 wiki / 设计文档），不堆一次性验收记录或历史流水。

如果某功能无法在保持以上约束的前提下实现，应先回到「定位/边界」讨论，而不是先把代码写出来再说。

---

## 15. 反面教材速查

| 错误做法 | 正确做法 |
| --- | --- |
| 用 `IMixinConfigPlugin` + `Class.forName` 探测前置 | mixin config 写 `"required": false` |
| 各模块自己 `DeferredRegister.create*` | 用 `register` 包共享注册器 + `import static` |
| 把 `register(bus)` 塞进 `commonSetup.enqueueWork` | 主类构造器内、`new 模块` 之后统一绑定 |
| 主类静态字段直接持有 `NERegistrate` 等前置类型 | 出口抽象（`LangSink`）+ 桥接（`NERegister`） |
| 软依赖模块 import Registrate/neoecoae 类型 | 只依赖出口接口 + `isLoaded` 守卫 |
| 用 pose 缩放把 GUI 缩小 | 保持 `imageWidth` 176，交给 MC GUI 缩放 |
| 把轨道/边框画进内容贴图块 | 独立成 sprite，按需单独引用 |
| 热路径里现算能力表 / 做能力扫描 | 缓存，禁止热路径 BFS/世界访问 |
| 探测-分配用「本次传入量」算份额 | 只用目标容量/空位算份额 |
| 按「看起来一致」把正常信息标绿 | 只标真正的问题行 |
| 手改 `src/generated` 作为最终结果 | 改生成源后跑 `runData` |
| 注释 build.gradle 依赖来模拟「未装前置」 | 构建 jar + 不含前置的独立实例实测 |

---

## 16. 我们要加的「自己的东西」

不是再造一套 AE2/eco 的轮子，而是：

1. **一站式**：物品/流体/气/能量物流、eco tier 扩展、AE2LT 频道增益，收进一个 mod。
2. **全员软依赖**：任何前置缺失都能启动、只是对应模块不加载——装了哪个前置就解锁哪块内容。
3. **模块化共存**：各模块互不依赖，由主类按 `isLoaded` 条件装配。
4. **不接管、不复制**：复用 AE2/eco/AE2LT 的公开 API 与框架，只在形态与交互上做自己的东西。
5. **性能是生存底线**：跨 mod 调用放大、热路径开销必须有缓存与预算兜底。

这五点才是 Star Plan 的价值所在。
