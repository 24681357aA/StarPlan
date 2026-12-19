# 构建与运行（Gradle / NeoForge）

> Star Plan 的完整构建、运行、数据生成与发布手册：工具链版本矩阵、仓库镜像策略、逐条依赖清单、模组元数据依赖声明、运行配置、资源目录与 datagen 现状、命令速查与排错。

**本文覆盖**：

- 工具链与版本矩阵（[工具链与版本矩阵](#工具链与版本矩阵)）
- 插件与仓库镜像策略（[插件与仓库策略](#插件与仓库策略)）
- 依赖清单（[依赖清单](#依赖清单)）——含自基线的增删改摘要
- 模组元数据与依赖声明（[模组元数据与依赖声明](#模组元数据与依赖声明)）
- 运行配置 runs（[运行配置](#运行配置runs)）
- 资源目录与数据生成（[资源目录与数据生成](#资源目录与数据生成)）
- 命令手册（[命令手册](#命令手册)）
- 排错（[常见问题与排错](#常见问题与排错)）
- 产物位置（[产物位置](#产物位置)）

## 事实来源

本文所有配置均摘自仓库真实文件，**未执行任何 Gradle 构建**（无 `build`/`runData` 实跑记录）：

| 文件 | 行数 | 用途 |
| --- | --- | --- |
| `build.gradle` | 344 | 插件、仓库、依赖、runs、资源、发布 |
| `settings.gradle` | 21 | pluginManagement 镜像、插件版本 |
| `gradle.properties` | 41 | 全部版本号与镜像 URL |
| `src/main/templates/META-INF/neoforge.mods.toml` | 143 | 模组元数据与依赖声明 |
| `gradle/wrapper/gradle-wrapper.properties` | 7 | Gradle 发行版版本 |
| `libs/` | 1 个 jar | 本地文件依赖（当前未被引用，见下） |

> 本文核对基准：**git `d8a537d`**（`mod_version=1.1.3`）。上一版文档基线为 `d37e003`（v1.0.3），期间经 `d410451`（依赖整体升级 + ae2ltaddon 三档特殊过载控制器 + ecoextra NEOECO 21.3.0 适配）、`d8ca4ec`（补 thunderbolt optional 依赖声明）、`456cbfe`/`27c0e48`/`300c875`（NEOECO / ae2lt 转软依赖）、`e54c992`/`181bd84`（语言出口与注册桥接提升到公共层）等 19 个提交。

## 工具链与版本矩阵

| 项 | 值 | 来源 |
| --- | --- | --- |
| Minecraft | `1.21.1` | `gradle.properties` `minecraft_version`（第 15 行） |
| MC 版本范围 | `[1.21.1]`（闭区间，仅此一版） | `minecraft_version_range`（第 19 行） |
| NeoForge | `21.1.250` | `neo_version`（第 21 行） |
| Loader 范围 | `[1,)` | `loader_version_range`（第 23 行） |
| Parchment MC | `1.21.1` | `parchment_minecraft_version`（第 10 行） |
| Parchment mappings | `2024.11.17` | `parchment_mappings_version`（第 11 行） |
| Java | 21（`JavaLanguageVersion.of(21)`） | `build.gradle` 第 72 行 |
| Gradle wrapper | `9.2.1`（`-bin` 发行版） | `gradle-wrapper.properties` 第 3 行 |
| ModDevGradle 插件 | `2.0.142` | `settings.gradle` 第 19 行 |
| FreeFair Lombok 插件 | `8.7.1` | `settings.gradle` 第 20 行 |
| foojay-resolver-convention | `1.0.0` | `settings.gradle` 第 18 行 |
| mod_id | `starplan` | `gradle.properties` 第 29 行 |
| mod_name | `Star Plan` | 第 31 行 |
| mod_version | `1.1.3` | 第 35 行 |
| mod_license | `All Rights Reserved` | 第 33 行 |
| mod_group_id（= group） | `com.tqls.starplan` | 第 39 行；`build.gradle` 第 19 行 |

### Java 版本与工具链

```gradle
// build.gradle 第 71-72 行
// Mojang 在 1.21.1 中向终端用户提供 Java 21，因此模组应以 Java 21 为目标版本。
java.toolchain.languageVersion = JavaLanguageVersion.of(21)
```

- 1.21.1 官方运行时是 Java 21，模组以 Java 21 为目标（源码注释第 71 行亦如此说明）。
- `foojay-resolver-convention` 负责在缺少 JDK 21 时**自动下载** toolchain，本机无需手工安装 JDK 21（但需网络可达 foojay 解析源）。
- 编译编码强制 UTF-8：`tasks.withType(JavaCompile).configureEach { options.encoding = 'UTF-8' }`（第 334-336 行）。

### Gradle 守护进程与缓存属性

`gradle.properties` 第 2-6 行（全部为 Gradle 原生属性，非模组相关）：

```properties
org.gradle.jvmargs=-Xmx3G
org.gradle.daemon=true
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configuration-cache=true
```

> 注意 `configuration-cache=true`：Gradle 配置缓存开启后，修改 `build.gradle`/`gradle.properties` 会触发配置阶段整体失效重算；若出现难以复现的配置期报错，可临时用 `--no-configuration-cache` 对比。

## 插件与仓库策略

### plugins 块（`build.gradle` 第 1-7 行）

```gradle
plugins {
    id 'java-library'
    id 'maven-publish'
    id 'net.neoforged.moddev'
    id 'idea'
    id 'io.freefair.lombok'
}
```

`net.neoforged.moddev` 与 `io.freefair.lombok` 的**版本在 `settings.gradle` 中统一 pin**（`apply false`），`build.gradle` 只按 id 引用。

### pluginManagement（`settings.gradle` 第 1-15 行）

| 仓库 | URL | 作用 |
| --- | --- | --- |
| 腾讯云 Gradle 插件镜像 | `https://mirrors.cloud.tencent.com/gradle-plugins/` | 镜像 Gradle Plugin Portal 的插件 marker 与实现，放第一位命中插件本体（lombok、foojay） |
| NeoForged CDN | `https://neoforged.forgecdn.net/releases/` | 解析 `net.neoforged.moddev` 及其依赖 |
| `gradlePluginPortal()` | — | 兜底官方插件门户 |

### repositories（`build.gradle` 第 30-65 行）

| # | 仓库名 | URL | 作用 |
| --- | --- | --- | --- |
| 1 | Aliyun Maven Central | `https://maven.aliyun.com/repository/central/` | 阿里云镜像的 Maven Central，优先解析 ASM/Guava 等常规 Java 依赖 |
| 2 | NeoForged CDN | `https://neoforged.forgecdn.net/releases/` | NeoForge 发行工件 |
| 3 | NeoForged Mojang Meta CDN | `https://neoforged.forgecdn.net/mojang-meta/` | Gradle Module Metadata（`minecraft-dependencies` 依赖元数据） |
| 4 | Minecraft Libraries (BMCLAPI) | `https://bmclapi2.bangbang93.com/maven/` | Mojang 原生库（LWJGL、OpenAL 等）经 BMCLAPI 镜像 |
| 5 | （未命名，第 54-56 行） | `https://cursemaven.com` | 全部 `curse.maven:*` 依赖（本项目 60 条） |
| 6 | Modrinth | `https://api.modrinth.com/maven` | 当前 `dependencies` 未使用，保留备用 |
| 7 | Registrate | `https://maven.gegy.dev/releases` | `com.tterrag.registrate:Registrate` 的宿主仓库 |

**镜像策略要点**（第 33-34 行注释）：全部仓库**手写显式声明**，不依赖任何"默认 central"——`import` 顺序即解析优先级，先 central 镜像可减少逐仓库探测超时；NeoForge 与 Mojang 元数据走 forgecdn CDN；MC 原生库走 BMCLAPI 是国内直连 Mojang 库慢的主要解法。

### gradle.properties 中的镜像钩子

```properties
neoForge.neoFormRuntime.launcherManifestUrl=https://bmclapi2.bangbang93.com/mc/game/version_manifest_v2.json
```

NeoForm Runtime（负责下载并反编译官方 MC 产物的组件）默认从 Mojang `launchermeta.mojang.com` 拉版本清单。该属性把它改指向 **BMCLAPI 镜像**，避免国内直连超时。详见 [排错](#neoforge-neoformruntimelaunchermanifesturl-为什么指向-bmclapi)。

## 依赖清单

### 作用域口径

| 作用域 | 语义 |
| --- | --- |
| `api` | 参与本项目编译，并**传递给下游**（编译契约的一部分） |
| `jarJar` | 由 NeoForge JarJar 机制**嵌套打进产物 JAR**（`META-INF/jarjar/`） |
| `implementation` | 仅本项目编译与开发运行时可见，不发布、不 jarJar |
| `compileOnly` | 仅编译期可见（当前**无生效声明**，只有注释模板） |
| `localRuntime` | 仅开发运行时可见（当前**无生效声明**，只有注释模板） |

### `dependencies {}` 逐项表

`dependencies { }` 位于 `build.gradle` 第 153-294 行。"注释中的 mod"列取自该坐标上一行（或同行）的注释原文。

#### 1. 基础库（第 154-156 行）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 155 | `com.tterrag.registrate:Registrate:MC1.21.1-1.4.8` | （`//jar`） | `api` |
| 156 | `com.tterrag.registrate:Registrate:MC1.21.1-1.4.8` | （同一坐标） | `jarJar` |

#### 2. 前置库 MOD（第 158-176 行，9 条）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 160 | `curse.maven:ferritecore-429235:7524151` | 铁氧体磁心（FerriteCore） | `implementation` |
| 162 | `curse.maven:guideme-1173950:9366366` | 指南（Guideme） | `implementation` |
| 164 | `curse.maven:ldlib-626676:9304898` | Ldlib2aw | `implementation` |
| 166 | `curse.maven:glodium-957920:5821676` | Glodium | `implementation` |
| 168 | `curse.maven:geckolib-388172:8350073` | Geckolib | `implementation` |
| 170 | `curse.maven:placebo-283644:8463693` | Placebo | `implementation` |
| 172 | `curse.maven:kotlin-for-forge-351264:9641139` | Kotlin For Forge | `implementation` |
| 174 | `curse.maven:simple-updates-checker-1742631:9235503` | 简易更新检查（Simple Updates Checker） | `implementation` |
| 176 | `curse.maven:mezzconfig-1689768:9527937` | MEZZConfig | `implementation` |

#### 3. JEI 类（第 178-182 行，2 条）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 180 | `curse.maven:jei-unofficial-1642978:9943941` | JEI（非官方移植） | `implementation` |
| 182 | `curse.maven:emi-580555:8081408` | emi | `implementation` |

#### 4. AE2 系列（第 184-248 行，34 条生效）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 186 | `curse.maven:applied-energistics-2-223794:9676922` | 应用能源2（AE2） | `implementation` |
| 190 | `curse.maven:neo-eco-ae-extension-1460639:9813970` | NEOECO | `implementation` |
| 192 | `curse.maven:mega-cells-622112:7952621` | MEGA Cells | `implementation` |
| 194 | `curse.maven:omni-cells-1359517:8050965` | 全能单元（Omni Cells） | `implementation` |
| 196 | `curse.maven:advancedae-1084104:8564177` | 高级AE（Advancedae AE） | `implementation` |
| 198 | `curse.maven:data-energistics-1565514:9449535` | 数据能源（Data Energistics） | `implementation` |
| 200 | `curse.maven:ae2-crystal-science-1435174:8498888` | AE2 水晶科学（AE2 Crystal Science） | `implementation` |
| 202 | `curse.maven:applied-generators-1320369:8388947` | 应用能源发电机（Applied Generators） | `implementation` |
| 204 | `curse.maven:ae2-overclocked-1472240:7930483` | AE2 超频（AE2 Overclocked） | `implementation` |
| 206 | `curse.maven:ae2-crafting-tree-1086241:7182163` | AE2 合成树（AE2 Crafting Tree） | `implementation` |
| 208 | `curse.maven:bigger-ae2-1013772:9224112` | 更大的AE2（Bigger AE2） | `implementation` |
| 210 | `curse.maven:ae2-import-export-card-982512:8961599` | AE2 输入输出卡（AE2 Import Export Card） | `implementation` |
| 212 | `curse.maven:thunderbolt-core-1631756:9363797` | thunderbolt | `implementation` |
| 214 | `curse.maven:ae2-lightning-tech-1527395:9480008` | AE2 闪电科技（ae2lt） | `implementation` |
| 216 | `curse.maven:neoecoprototype-1695260:9872871` | NeoECO 原型（NeoECO Prototype） | `implementation` |
| 218 | `curse.maven:me-beam-former-1351545:7765462` | ME 光束成型器（ME Beam Former） | `implementation` |
| 219 | `curse.maven:ae2-pattern-disk-1698612:9865804` | （无注释） | `implementation` |
| 221 | `curse.maven:torcherinoae-1680384:8820828` | AE2 加速火把（torcherinoae） | `implementation` |
| 222 | `curse.maven:wcwt-omniversal-bridge-1721300:9131726` | （无注释） | `implementation` |
| 223 | `curse.maven:ae2-sampleintegration-1505429:7981132` | （无注释） | `implementation` |
| 224 | `curse.maven:applied-enhancements-1665696:10048497` | （无注释） | `implementation` |
| 225 | `curse.maven:ae2-modular-energy-units-1745043:9236582` | （无注释） | `implementation` |
| 226 | `curse.maven:omnisequence-transfinite-1624558:10048484` | （无注释） | `implementation` |
| 227 | `curse.maven:ae2-split-cpu-1820962:9883040` | （无注释） | `implementation` |
| 229 | `curse.maven:crazyae-1111042:9360488` | 疯狂的AE2（crazyae） | `implementation` |
| 230 | `curse.maven:appliedagriculture-1807905:9951633` | （无注释） | `implementation` |
| 232 | `curse.maven:ex-pattern-provider-892005:9884657` | AE2 扩展（EAE） | `implementation` |
| 234 | `curse.maven:extendedae-plus-1337639:9677920` | AE2 扩展 plus（EAEP） | `implementation` |
| 238 | `curse.maven:applied-energistics-2-wireless-terminals-459929:8450398` | AE2 无线终端（AE2WT） | `implementation` |
| 240 | `curse.maven:ae2-wcwt-1546802:10039075` | AE2 综合终端（AE2WCWT） | `implementation` |
| 242 | `curse.maven:applied-flux-965012:8970797` | 应用通量（AppFlux） | `implementation` |
| 244 | `curse.maven:pattern-checker-1653507:9024304` | 样板检查器（Pattern Checker） | `implementation` |
| 246 | `curse.maven:ae2-batchcraft-1637278:9930232` | AE2 批量合成（AE2Batchcraft） | `implementation` |
| 248 | `curse.maven:ultra-cell-1708221:8990398` | 究极元件（UltraCell） | `implementation` |

#### 5. Mekanism 及附属（第 250-258 行，8 条）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 251 | `curse.maven:mekanism-268560:7904058` | （`//mekanism及附属`） | `implementation` |
| 252 | `curse.maven:mekanism-more-machine-1275257:9393169` | （无注释） | `implementation` |
| 253 | `curse.maven:mekanism-empowered-core-1256399:8064667` | （无注释） | `implementation` |
| 254 | `curse.maven:mekanism-empowered-1256390:8064666` | （无注释） | `implementation` |
| 255 | `curse.maven:mekanism-extras-1026040:9476799` | （无注释） | `implementation` |
| 256 | `curse.maven:mekanism-card-1495058:8498626` | （无注释） | `implementation` |
| 257 | `curse.maven:applied-mekanistics-574300:7096962` | Applied Mekanistics（同行注释） | `implementation` |
| 258 | `curse.maven:mek-energistics-1564287:9666689` | Mek Energistics（同行注释） | `implementation` |

#### 6. 其他（第 260-271 行，7 条）

| 行号 | 坐标 | 注释中的 mod | 作用域 |
| --- | --- | --- | --- |
| 261 | `curse.maven:some-useless-things-1401600:9814364` | 无用之物（UseLess） | `implementation` |
| 264 | `curse.maven:pipez-443900:8351631` | pipez | `implementation` |
| 265 | `curse.maven:pipez-optimizer-1643017:9525322` | （无注释） | `implementation` |
| 266 | `curse.maven:mekanism-pipez-fix-1233861:7661970` | （无注释） | `implementation` |
| 267 | `curse.maven:jade-324717:8591319` | Jade（同行注释） | `implementation` |
| 270 | `curse.maven:sophisticated-core-618298:9806995` | 精致储存 | `implementation` |
| 271 | `curse.maven:sophisticated-storage-619320:9806975` | （同上组） | `implementation` |

### 统计

| 项 | 数量 |
| --- | --- |
| 生效声明总数 | **62** |
| `api` | 1（Registrate） |
| `jarJar` | 1（Registrate，与 `api` 同坐标） |
| `implementation` | **60**（全部为 `curse.maven:*`） |
| `compileOnly` / `localRuntime` | 0（仅注释模板） |
| 本地 `files(...)` | 0（已注释，见下） |
| 去重后的独立坐标数 | 61（Registrate 声明两次） |

分组口径：基础库 2 + 前置库 9 + JEI 类 2 + AE2 系列 34 + Mekanism 8 + 其他 7 = 62。

### 自基线 `d37e003` 的变更摘要

按 **mod slug** 归一化比对（同一 slug 的 fileId 变化计为"升级"，而非"新增+移除"）：

| 类别 | 数量 | 说明 |
| --- | --- | --- |
| 生效声明总数 | 47 → **62**（净 +15） | `implementation` 45 → 60（净 +15）；`api`/`jarJar` 不变 |
| **新增** | **17** | 见下表 |
| **升级** | **17** | 见下表 |
| **移除** | **2** | `fantasy-pattern-1637179:8631947`、本地 `libs/ae2vm-*.jar` |
| 未变 | 27 | 含 Registrate 与 26 条 cursemaven |

**新增 17 条**：

| mod slug | 坐标 |
| --- | --- |
| `ae2-crafting-tree` | `curse.maven:ae2-crafting-tree-1086241:7182163` |
| `ae2-import-export-card` | `curse.maven:ae2-import-export-card-982512:8961599` |
| `ae2-modular-energy-units` | `curse.maven:ae2-modular-energy-units-1745043:9236582` |
| `ae2-overclocked` | `curse.maven:ae2-overclocked-1472240:7930483` |
| `ae2-pattern-disk` | `curse.maven:ae2-pattern-disk-1698612:9865804` |
| `ae2-sampleintegration` | `curse.maven:ae2-sampleintegration-1505429:7981132` |
| `ae2-split-cpu` | `curse.maven:ae2-split-cpu-1820962:9883040` |
| `appliedagriculture` | `curse.maven:appliedagriculture-1807905:9951633` |
| `bigger-ae2` | `curse.maven:bigger-ae2-1013772:9224112` |
| `crazyae` | `curse.maven:crazyae-1111042:9360488` |
| `ferritecore` | `curse.maven:ferritecore-429235:7524151` |
| `mezzconfig` | `curse.maven:mezzconfig-1689768:9527937` |
| `simple-updates-checker` | `curse.maven:simple-updates-checker-1742631:9235503` |
| `some-useless-things` | `curse.maven:some-useless-things-1401600:9814364` |
| `torcherinoae` | `curse.maven:torcherinoae-1680384:8820828` |
| `ultra-cell` | `curse.maven:ultra-cell-1708221:8990398` |
| `wcwt-omniversal-bridge` | `curse.maven:wcwt-omniversal-bridge-1721300:9131726` |

**升级 17 条**（旧 fileId → 新 fileId）：

| mod slug | 旧 | 新 |
| --- | --- | --- |
| `advancedae` | `7849217` | `8564177` |
| `ae2-batchcraft` | `8661856` | `9930232` |
| `ae2-lightning-tech` | `9374836` | `9480008` |
| `ae2-wcwt` | `8692608` | `10039075` |
| `applied-energistics-2` | `7027323` | `9676922` |
| `applied-enhancements` | `8990232` | `10048497` |
| `data-energistics` | `8841396` | `9449535` |
| `ex-pattern-provider` | `8511901` | `9884657` |
| `extendedae-plus` | `8701596` | `9677920` |
| `guideme` | `8420861` | `9366366` |
| `jei-unofficial` | `8940589` | `9943941` |
| `ldlib` | `8940836` | `9304898` |
| `mek-energistics` | `8698196` | `9666689` |
| `neo-eco-ae-extension` | `9204890` | `9813970` |
| `neoecoprototype` | `9208770` | `9872871` |
| `omnisequence-transfinite` | `8941493` | `10048484` |
| `pattern-checker` | `8688599` | `9024304` |

**移除 2 条**：

| 项 | 旧坐标 | 现状 |
| --- | --- | --- |
| Fantasy Pattern | `curse.maven:fantasy-pattern-1637179:8631947` | 整条消失，无替代 |
| AE2VM（本地 jar） | `files("libs/ae2vm-nodetect-1.10.10_neoforge_1.21.1.jar")` | 第 188 行改为注释；jar 文件仍留在 `libs/`；`src/` 内对 `ae2vm` 的引用数 = **0** |

> `thunderbolt-core` 与 `kotlin-for-forge` 属于"未变"——`thunderbolt-core` 的 fileId `9363797` 自基线起未动，变化只在 `neoforge.mods.toml` 里**新增了 thunderbolt 的 optional 依赖声明**（提交 `d8ca4ec`），不在 Gradle 依赖侧。

### 被注释、当前不生效的依赖

| 行号 | 坐标 | 注释 |
| --- | --- | --- |
| 188 | `implementation files("libs/ae2vm-nodetect-1.10.10_neoforge_1.21.1.jar")` | `//AE2虚拟机(AE2VM)` |
| 236 | `implementation "curse.maven:advanced-quantum-engineering-1608643:8688196"` | `//AQE` |
| 275-278 | JEI 的 `compileOnly` + `localRuntime` 三行模板 | 官方模板示例，占位 |
| 283 | `implementation "blank:coolmod-${mc_version}:${coolmod_version}"` | flat-dir 仓库示例 |
| 286 | `implementation files("libs/coolmod-${mc_version}-${coolmod_version}.jar")` | 本地文件依赖示例 |
| 289 | `implementation project(":myproject")` | 子项目依赖示例 |

> `libs/` 目录当前仍只有 `ae2vm-nodetect-1.10.10_neoforge_1.21.1.jar`（107,353 字节），无 `README.txt`。该 jar **不再参与构建**，仅作为历史残留保留。

### `api` + `jarJar` Registrate 的含义

```gradle
api "com.tterrag.registrate:Registrate:MC1.21.1-1.4.8"
jarJar "com.tterrag.registrate:Registrate:MC1.21.1-1.4.8"
```

同一坐标声明两次，是 NeoForge 生态的标准组合：

- **`api`**：Registrate 出现在 `compileClasspath` 与 `apiElements` 中——本模组公开 API 泄露了 Registrate 类型（`NERegister.REGISTRATE` 为 `public static NERegistrate`，`NERegistrate` 继承 Registrate），下游编译依赖 StarPlan 时需要它。
- **`jarJar`**：由 NeoForge JarJar 机制把 Registrate 作为**嵌套 jar 打进产物**（`META-INF/jarjar/metadata.json`），使玩家在未单独安装 Registrate 时也能启动。
- 两者共存的意义：`api` 保证编译契约，`jarJar` 保证运行期自包含。

> 其余 60 条均为 `implementation`，**不会**被 jarJar 打包，玩家需自行安装（除 `neoforge.mods.toml` 显式声明的 optional 依赖外）。

### `localRuntime` 配置

```gradle
// build.gradle 第 149-151 行
configurations {
    runtimeClasspath.extendsFrom localRuntime
}
```

- `localRuntime` 是 ModDevGradle 模板约定的自定义配置：依赖**只在开发运行时（`runClient`/`runServer`/`runData`）可见**，不进编译类路径，也不发布/传递给下游。
- 典型用途：在不发布前置依赖的前提下测试"可选集成"（第 277-278 行注释模板即此用法）。
- **本项目当前没有任何生效的 `localRuntime` 依赖**，该配置只作为扩展点存在。

## 模组元数据与依赖声明

### `neoforge.mods.toml` 模板机制

`src/main/templates/META-INF/neoforge.mods.toml` 是**唯一**的模板文件，经 `generateModMetadata` 任务展开 `${...}` 占位符后写入 `build/generated/sources/modMetadata`，再作为资源根合入 `main` 资源集（`build.gradle` 第 298-318 行）。缺属性会直接报错（第 297 行注释）。

```gradle
var generateModMetadata = tasks.register("generateModMetadata", ProcessResources) {
    var replaceProperties = [
            minecraft_version      : minecraft_version,
            minecraft_version_range: minecraft_version_range,
            neo_version            : neo_version,
            loader_version_range   : loader_version_range,
            mod_id                 : mod_id,
            mod_name               : mod_name,
            mod_license            : mod_license,
            mod_version            : mod_version,
    ]
    inputs.properties replaceProperties
    expand replaceProperties
    from "src/main/templates"
    into "build/generated/sources/modMetadata"
}
sourceSets.main.resources.srcDir generateModMetadata
neoForge.ideSyncTask generateModMetadata
```

> 可用的 `${...}` 变量**只有上表 8 个**。模板里出现其他占位符会在 `processResources` 阶段直接失败。

### `[[dependencies.starplan]]` 当前声明（第 70-137 行，共 10 条）

| # | modId | type | versionRange | 其他 |
| --- | --- | --- | --- | --- |
| 1 | `neoforge` | `required` | `[21.1.250,)` | `ordering="NONE"`、`side="BOTH"` |
| 2 | `minecraft` | `required` | `[1.21.1]` | `ordering="NONE"`、`side="BOTH"` |
| 3 | `neoecoae` | **`optional`** | `[21.3.0,)` | — |
| 4 | `ae2lt` | **`optional`** | `[2.1.4-beta3,)` | — |
| 5 | `thunderbolt` | **`optional`** | `[2.0.3,3.0.0)` | `ordering="AFTER"`、`side="BOTH"` |
| 6 | `mekanism` | `optional` | `[10.7.19,)` | — |
| 7 | `data_energistics` | `optional` | `[3.2.2,)` | — |
| 8 | `ae2omnicells` | `optional` | `[1.1.6,)` | — |
| 9 | `appmek` | `optional` | `[1.6.3,)` | — |
| 10 | `appflux` | `optional` | `[1.0.0,)` | — |

统计：**2 required + 8 optional = 10 条**。

### 软依赖状态（三个重点 modId）

| modId | 声明 | 入口代码守卫 | 结论 |
| --- | --- | --- | --- |
| `neoecoae` | `optional` `[21.3.0,)` | `StarPlan.java:45` `if (ModList.get().isLoaded("neoecoae")) new ECOExtra(...)` | **真软依赖** |
| `ae2lt` | `optional` `[2.1.4-beta3,)` | `StarPlan.java:48` `if (ModList.get().isLoaded("ae2lt")) new AE2LTAddon(...)` | **真软依赖** |
| `thunderbolt` | `optional` `[2.0.3,3.0.0)`，`ordering=AFTER` | 无独立模块入口；由 `ae2lt` 传递引入，mixin 经 `required=false` 的 mixin 配置加载 | 声明为 optional，见下方待确认 |

`StarPlan` 构造器（第 42-72 行）的模块装载顺序：

```java
if (ModList.get().isLoaded("neoecoae")) { new ECOExtra(modEventBus, modContainer); }
if (ModList.get().isLoaded("ae2lt"))    { new AE2LTAddon(modEventBus, modContainer); }
//new AE2LTOverlimit(modEventBus, modContainer);
new GLModule(modEventBus, modContainer);
```

`GLModule`（通用物流）**无条件加载**，因此不依赖 NEOECO / ae2lt。

> 声明侧改 `optional` 只是必要条件；真正的软依赖还要求入口用 `isLoaded` 守卫住模块实例化——否则模块内继承前置 mod 类型的类一旦被加载就触发 `NoClassDefFoundError`。当前三处守卫齐备（`StarPlan.java:45`、`StarPlan.java:48`，以及 `ae2ltoverlimit` 模块整体注释停用，`StarPlan.java:51`）。

> ⚠️ 待确认：`thunderbolt` 的 optional 声明是否已在**运行期**验证——`starplan.ae2ltaddon.mixins.json` 声明 `required=false`，理论上 thunderbolt 缺失时该 mixin 配置会被跳过；但 `AE2LTAddon` 的 `ChannelBoostMixin` 注入目标属 thunderbolt 类，若 ae2lt 存在而 thunderbolt 缺失，本仓库未提供验证记录。本次核对未运行游戏。

### `[[mixins]]` 声明（第 52-60 行）

```toml
[[mixins]]
config="${mod_id}.mixins.json"

[[mixins]]
config="${mod_id}.neoecoaeaddon.mixin.json"

[[mixins]]
config="${mod_id}.ae2ltaddon.mixins.json"
```

## 运行配置（runs）

`build.gradle` 第 88-133 行定义四套 run 与一个 `configureEach` 公共段。

| run | 类型 | 关键参数 | 用途 |
| --- | --- | --- | --- |
| `client` | `client()` | `systemProperty 'neoforge.enabledGameTestNamespaces', project.mod_id` | 开发客户端，同时启用 `starplan` 命名空间的 GameTest |
| `server` | `server()` | `programArgument '--nogui'` + 同上 systemProperty | 无 GUI 开发服务端 |
| `gameTestServer` | `type = "gameTestServer"` | 同上 systemProperty | 跑完所有已注册游戏测试后退出；**无测试时会崩溃**（源码注释第 102 行） |
| `data` | `data()` | `--mod starplan --all --output <src/generated/resources/> --existing <src/main/resources/>` | 数据生成器 |

### configureEach 公共段（第 120-132 行）

| 参数 | 值 | 说明 |
| --- | --- | --- |
| `systemProperty 'forge.logging.markers'` | `REGISTRIES` | 打开注册表事件日志（可选 `SCAN`、`REGISTRYDUMP`） |
| `logLevel` | `org.slf4j.event.Level.DEBUG` | 全部 run 的控制台日志级别 |

`data` run 中 `gameDirectory = project.file('run-data')` 的覆盖示例处于注释状态（第 113 行）。

> ⚠️ 待确认：`configureEach` 未显式设置 `gameDirectory`，ModDevGradle 默认工作目录为 `run/`（由其内部默认值决定）。仓库根存在 `run/`（已列入 `.gitignore`），未见 `run-data/`。

> ⚠️ 当前 `src/` 内**未检索到任何 GameTest 注册**（无 `@GameTestHolder` / `RegisterGameTestsEvent` / `GameTest` 相关类），因此 `runGameTestServer` 按源码注释（第 102-103 行）会因"无测试"而崩溃，属预期行为而非配置错误。

## 资源目录与数据生成

### sourceSets 配置（`build.gradle` 第 21-28 行）

```gradle
sourceSets.main.resources {
    srcDir('src/generated/resources')
    exclude("**/*.bbmodel")            // BlockBench 项目文件
    exclude("src/generated/**/.cache") // datagen 缓存
}
```

| 目录 | 角色 |
| --- | --- |
| `src/main/resources` | **手写/唯一真源**：`assets/starplan/**`（模型、贴图、`zh_cn.json`、`ae2guide/`）、3 个 mixin 配置 JSON |
| `src/generated/resources` | **datagen 输出**目录，作为额外资源根合并进 `main`；`data` run 的 `--output` 也指向这里 |
| `src/main/templates` | 元数据模板：仅 `META-INF/neoforge.mods.toml` |

> `src/generated/resources` 与 `src/main/resources` 同入 `processResources`，**同名文件会冲突**——同一资源不要在两处各写一份。

### datagen 挂载链

全仓有两个 datagen 挂点，均由模块构造器触发：

```mermaid
graph TD
    A["StarPlan 构造器"] --> B["new ECOExtra"]
    A --> C["new AE2LTAddon"]
    A --> D["new GLModule"]
    B --> E["NEEDataGen.configureDataGen()"]
    E --> F["Registrate RECIPE provider<br/>NEERecipeGenerator → ECOEMachineRecipes"]
    C --> G["if isLoaded('neoecoae')<br/>NERegister.addLang(LTALangProvider)"]
    D --> H["GLDataGen.init(modEventBus)"]
    H --> I["GatherDataEvent 监听<br/>GLLoot / GLRecipe / GLBlockTags / GLItemTags"]
    H --> J["if isLoaded('neoecoae')<br/>NERegister.addLang(GLLangProvider)"]
```

| 挂点 | 位置 | 注册内容 |
| --- | --- | --- |
| `NEEDataGen.configureDataGen()` | `ECOExtra.java:36` | 仅 `ProviderType.RECIPE`（`LANG` 行第 11 行已注释）；委托 `NEERecipeGenerator` → `ECOEMachineRecipes.init` |
| `GLDataGen.init(modEventBus)` | `GLModule.java:53` | `GatherDataEvent` 监听，注册 4 个 provider |
| `AE2LTAddon` LANG 接入 | `AE2LTAddon.java:48-50` | `isLoaded("neoecoae")` 守卫下 `NERegister.addLang(LTALangProvider::accept)` |

`GLDataGen` 注册的 4 个 provider（`GLDataGen.java:58-66`）：

| provider | 产出 |
| --- | --- |
| `GLLootProvider` | 方块自掉落（对齐 `starplan:blocks/<path>`） |
| `GLRecipeProvider` | 通用物流 12 条配方 |
| `GLBlockTagsProvider` | `minecraft:mineable/pickaxe`、`needs_stone_tool` |
| `GLItemTagsProvider` | `c:tools/wrench`、`c:wrenches` |

> `GLGuiTextureProvider` 已于 2026-11-28 移除：`assets/starplan/textures/gui/*.png` 由作者手绘直接提交，代码不再生成或兜底（`GLDataGen.java:25-28`、`67-69`）。

### 语言出口的统一桥接

`en_us.json` 只有一份，由 Registrate 的 LANG provider 持有。为避免多个 provider 写同一路径（`DataGenerator` 判重只看 provider 名、不看输出路径 → 后写静默覆盖），全仓收敛到**唯一入口** `NERegister.addLang(Consumer<LangSink>)`（`src/main/java/com/tqls/starplan/register/NERegister.java:101`）：

```java
public static void addLang(Consumer<LangSink> consumer) {
    REGISTRATE.addDataGenerator(
            ProviderType.LANG,
            (RegistrateLangProvider provider) -> consumer.accept(provider::add)
    );
}
```

调用方只需实现 `LangSink.add(String, String)`（`src/main/java/com/tqls/starplan/datagen/LangSink.java`），**零** Registrate / NEOECO import。当前三个调用方：

| 调用方 | 位置 | 守卫 |
| --- | --- | --- |
| `GLLangProvider::accept` | `GLDataGen.java:47` | `isLoaded("neoecoae")` |
| `LTALangProvider::accept` | `AE2LTAddon.java:49` | `isLoaded("neoecoae")` |
| ecoextra 自身 | `ECOExtra` 经 `REGISTRATE.lang(...)` 链式注册 | 硬依赖 NEOECO，无需守卫 |

硬约束（`NERegister.java:58-68`）：`addLang` 必须在 Registrate 根 provider 构造**前**调用，否则抛 `IllegalStateException("Cannot add data generator after construction of root generator")`；因此它只能从模块构造器内触发。

### `src/generated/resources` 当前产物概况

总计 **318 个文件**（不含 `.cache/` 下 5 个缓存文件）。

| 类别 | 路径 | 数量 |
| --- | --- | --- |
| 配方（starplan 命名空间，根） | `data/starplan/recipe/*.json` | 51 |
| 配方（拆卸） | `data/starplan/recipe/disassembly/` | 24 |
| 配方（集成工作站） | `data/starplan/recipe/integrated_working_station/` | 16 |
| 配方（neoecoae 命名空间） | `data/neoecoae/recipe/` | 21 |
| 战利品表（方块） | `data/starplan/loot_table/blocks/` | 40 |
| 进度（配方解锁） | `data/starplan/advancement/recipes/` | 51 |
| 进度（neoecoae 命名空间） | `data/neoecoae/advancement/recipes/misc/` | 1 |
| 方块状态 | `assets/starplan/blockstates/` | 32 |
| 物品模型 | `assets/starplan/models/item/` | 76 |
| 语言（英文） | `assets/starplan/lang/en_us.json` | 250 键 |
| 语言（颠倒英文） | `assets/starplan/lang/en_ud.json` | 250 键 |
| 方块 tag | `data/minecraft/tags/block/` | 2 |
| 物品 tag | `data/c/tags/item/` | 2 |

按命名空间分布：`starplan` 182、`neoecoae` 22、`c` 2、`minecraft` 2。

**与旧文档的关键差异（重要修正）**：旧版称 `storage_system_l13..31`、`computation_system_l13..31`、`crafting_system_l13..31`、`eco_computation_cell_l1x` "仍未生成"——**这些配方当前已全部落盘**，只是位于 `data/neoecoae/recipe/` 而非 `data/starplan/recipe/`：

```text
data/neoecoae/recipe/
├── computation_cooling_controller_l9.json
├── computation_system_l13|l18|l24|l31.json
├── crafting_system_l13|l18|l24|l31.json
├── eco_cell_component_1g|4g|16g|64g.json
├── eco_computation_cell_l13|l18|l24|l31.json
└── storage_system_l13|l18|l24|l31.json
```

原因：这些是 `neoecoae:integrated_working_station` 自定义配方类型（见 `storage_system_l13.json` 的 `"type": "neoecoae:integrated_working_station"`），Registrate 的 recipe provider 按**配方类型的命名空间**落盘，因此不落在 `starplan` 下。查找配方时不能只搜 `data/starplan/recipe/`。

> ⚠️ 待确认：`NEEBlocks.COMPUTATION_COOLING_CONTROLLER_L13` 已声明（`NEEBlocks.java`），但 `data/starplan/recipe/` 根下只有 `computation_cooling_controller_l18/l24/l31.json`，未见 `l13` 同名文件；`data/neoecoae/recipe/` 下只有 `computation_cooling_controller_l9.json`（对应 NEOECO 原版 L9）。L13 冷却控制器的配方是否以其他文件名存在，本次核对未定位到。配方完备性的逐条分析见 [03-ecoextra.md §5.4](./03-ecoextra.md#54-配方数据流)。

### 三个 mixin 配置的当前内容

均位于 `src/main/resources/`，且**三个都是 `"required": false`**（软依赖前提）：

| 文件 | `package` | `mixins` 数组 | 生效情况 |
| --- | --- | --- | --- |
| `starplan.mixins.json` | `com.tqls.starplan.mixin` | **空数组 `[]`** | 无任何 mixin 生效 |
| `starplan.neoecoaeaddon.mixin.json` | `com.tqls.starplan.ecoextra.mixin` | `["NEMultiBlocksMixin"]` | 1 个 |
| `starplan.ae2ltaddon.mixins.json` | `com.tqls.starplan.ae2ltaddon.mixin` | `["ChannelBoostMixin", "WirelessOverloadedControllerGridMixin"]` | 2 个 |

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
  "injectors": { "defaultRequire": 1 },
  "overwrites": { "requireAnnotations": true }
}
```

- `com.tqls.starplan.mixin` 包目录**存在但为空**（0 个 `.java`），与 `starplan.mixins.json` 的空 `mixins` 数组一致——该配置目前是空壳，保留用于将来放不依赖前置 mod 的 mixin。
- 生效的 3 个 mixin 类与磁盘文件一一对应：`ecoextra/mixin/NEMultiBlocksMixin.java`、`ae2ltaddon/mixin/ChannelBoostMixin.java`、`ae2ltaddon/mixin/WirelessOverloadedControllerGridMixin.java`。
- `client` / `server` 两个数组均为空，所有 mixin 走通用 `mixins` 数组（双端生效）。

### 语言文件分布

| 文件 | 位置 | 键数 | 来源 |
| --- | --- | --- | --- |
| `en_us.json` | `src/generated/resources/assets/starplan/lang/` | 250 | datagen（Registrate LANG provider 合写：ecoextra `.lang()` + GL + ae2ltaddon） |
| `en_ud.json` | 同上 | 250 | datagen（Registrate 自动生成的颠倒英文变体） |
| `zh_cn.json` | `src/main/resources/assets/starplan/lang/` | 265 | **手写**，不经 datagen |

> 中文只维护 `zh_cn.json` 一份手写文件；英文在 datagen 侧生成。**不要**在 `src/main/resources` 下新建 `en_us.json`——会与 datagen 输出同名冲突（见 [sourceSets](#sourcesets-配置buildgradle-第-21-28-行)）。

## 命令手册

以下命令在项目根目录 `D:\IdeaProjects\StarPlan` 执行。Windows 用 `gradlew.bat`，Git Bash / WSL 用 `./gradlew`。

### 构建

```bash
# 完整构建（编译 + 资源处理 + jar）
./gradlew build

# 只打 jar，跳过测试
./gradlew jar

# 清空后重建
./gradlew clean build

# 查看编译警告详情
./gradlew compileJava --warning-mode all

# 只同步资源（改了 src/main/resources 后让 dev 客户端可见，再游戏内 F3+T）
./gradlew processResources
```

### 运行

```bash
# 开发客户端
./gradlew runClient

# 开发服务端（--nogui）
./gradlew runServer

# 运行全部 GameTest 后退出（当前无 GameTest 注册，会崩溃，见上）
./gradlew runGameTestServer

# 数据生成：输出到 src/generated/resources
./gradlew runData
```

### 依赖与缓存

```bash
# 刷新全部依赖（忽略缓存）
./gradlew build --refresh-dependencies

# 查看某配置的依赖树，排查冲突
./gradlew dependencies --configuration runtimeClasspath
./gradlew dependencies --configuration compileClasspath

# 在 IDEA 里下载源码与 Javadoc（idea 插件已开 downloadSources/downloadJavadoc）
./gradlew idea
```

### 发布（maven-publish）

```gradle
// build.gradle 第 321-332 行
publishing {
    publications {
        register('mavenJava', MavenPublication) { from components.java }
    }
    repositories {
        maven { url "file://${project.projectDir}/repo" }
    }
}
```

```bash
# 发布到项目内 ./repo 目录
./gradlew publish
./gradlew publishMavenJavaPublicationToMavenLocal   # 发布到 ~/.m2
```

- 目标仓库是项目内 `repo/` 目录（`file://` 协议）。当前 `repo/` **不存在**，首次 `publish` 时创建；`.gitignore` 已含 `repo/`。

### 清理

```bash
./gradlew clean          # 清 build/
rm -rf build .gradle     # 彻底重置（慎用，需重新下载 NeoForm）
```

> ⚠️ 待确认：`cleanCache` 任务名由 ModDevGradle 2.0.x 提供，本次未执行 Gradle 验证其存在性（未运行构建）。

## 常见问题与排错

### 镜像不可达 / 依赖下载卡住

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 解析 `curse.maven:*` 超时 | `cursemaven.com` 在部分地区不稳；本项目有 60 条此类依赖 | 保留镜像；或先用 `--offline` 走已有缓存 |
| 插件解析失败 | 腾讯云插件镜像与 NeoForged CDN 均未命中 | 确认能访问 `mirrors.cloud.tencent.com`；必要时把 `gradlePluginPortal()` 提到首位试一次 |
| `Could not find org.parchmentmc.data:parchment-...` | Parchment 仓库不在 `build.gradle` 的显式仓库列表中 | 见下条 |

### Parchment / mapping 下载失败

- Parchment 由 ModDevGradle 的 `parchment { }` 块驱动（`build.gradle` 第 78-81 行），工件为 `org.parchmentmc.data:parchment-<mc>:<mappings>`。
- 本机已缓存 `parchment-1.21.1-2024.11.17.zip`（`~/.gradle/caches/modules-2/files-2.1/org.parchmentmc.data/`）。
- 临时关闭：`neoForge.parchment.enabled=false`。
- 可覆盖的插件属性：`neoForge.parchment.parchmentArtifact`、`neoForge.parchment.minecraftVersion`、`neoForge.parchment.mappingsVersion`、`neoForge.parchment.conflictResolutionPrefix`（默认 `p_`）。

> ⚠️ 待确认：Parchment 工件的默认解析仓库。`build.gradle` 中 7 个仓库均非 Parchment 官方仓库，而本机能解析成功，说明依赖要么由插件内部注入仓库、要么命中本地缓存。本次未做网络验证。

### Java 版本不符

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| `Unsupported class file major version` | 用 JDK 8/17 跑 Gradle 9.2.1 | Gradle 9 需 JDK 17+，本项目还需 21 toolchain |
| toolchain 自动下载失败 | 无法访问 foojay 解析源 | 手动装 JDK 21 并配 `org.gradle.java.installations.paths` |
| 编译报 `release 21 not supported` | 编译器版本过低 | 至少用 JDK 21 |

### wrapper 版本

- `gradle-wrapper.properties` 固定 **Gradle 9.2.1**（`-bin`）。
- `build.gradle` 第 9-16 行的 `tasks.named('wrapper', Wrapper)` 把 `distributionType` 定为 `BIN`：**不要**手工改成 `ALL` 后只跑一次 wrapper，源码注释（第 13 行）要求改后跑两次 `gradlew wrapper` 才能让 `distributionUrl` 变 `-all`。
- 升级 wrapper：`./gradlew wrapper --gradle-version 9.x.x`。

### `neoForge.neoFormRuntime.launcherManifestUrl` 为什么指向 BMCLAPI

```properties
neoForge.neoFormRuntime.launcherManifestUrl=https://bmclapi2.bangbang93.com/mc/game/version_manifest_v2.json
```

NeoForm Runtime 生成 MC 产物时需先读 **Mojang 版本清单**获取下载地址与哈希。默认地址是 `piston-meta.mojang.com` / `launchermeta.mojang.com`，中国大陆访问经常超时，导致首次 `build` 卡在 "NeoForm Runtime" 阶段。该属性把清单地址改到 BMCLAPI 镜像。

组合拳：清单走 BMCLAPI，**下载文件**（客户端/服务端 jar、libraries）由 `repositories` 里的 `Minecraft Libraries (BMCLAPI)`（`https://bmclapi2.bangbang93.com/maven/`）承接；两者缺一仍可能慢。

### 软依赖 / mixin 相关

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 未装 NEOECO 时启动崩 `NoClassDefFoundError: cn/dancingsnow/...` | `NERegister.REGISTRATE` 字段类型为 `NERegistrate`，类初始化即要求 NEOECO 存在 | 所有对 `NERegister` 的调用（含 `addLang`）必须在 `isLoaded("neoecoae")` 守卫内 |
| 未装 ae2lt 时崩 | `AE2LTAddon` 未守卫实例化 | 已在 `StarPlan.java:48` 守卫；新增模块时勿忘 |
| `Cannot add data generator after construction of root generator` | `addLang` 调用晚于 Registrate 根 provider 构造 | 只能在模块构造器内、且早于 `runData` 的 provider 构造前调用 |
| datagen 后 `en_us.json` 少了一批键 | 有两个 provider 写同一路径，后写静默覆盖 | 全仓只允许经 `NERegister.addLang` 追加，禁止自建 `LanguageProvider` |

### 其他

| 现象 | 处理 |
| --- | --- |
| `runGameTestServer` 失败退出 | 当前无 GameTest 注册（源码注释第 102-103 行），属预期行为 |
| 中文乱码 | 编译已强制 UTF-8（第 334-336 行）；IDE 控制台乱码需改 IDE 编码设置 |
| `processResources` 报缺属性 | `neoforge.mods.toml` 用了未在 `replaceProperties` 声明的 `${...}`（仅支持 8 个） |
| 改了 `src/main/resources` 但 dev 客户端无变化 | dev 读 `build/resources/main`，需先 `gradlew processResources`，再游戏内 F3+T |
| `src/generated` 与 `src/main` 同名资源冲突 | 同一资源只能有一处真源；`processResources` 会撞车 |

## 产物位置

| 项 | 值 |
| --- | --- |
| 产物文件名 | `starplan-1.1.3.jar` |
| 目录 | `build/libs/` |
| 决定因素 | `base { archivesName = mod_id }`（第 67-69 行）+ `version = mod_version`（第 18 行） |
| 现有产物 | `starplan-1.0.3.jar`（1,393,745 B）、`starplan-1.1.2.jar`（1,398,324 B）、`starplan-1.1.3.jar`（1,402,562 B）——历史构建残留 |

其他构建输出：

| 路径 | 内容 |
| --- | --- |
| `build/classes/java/main` | 编译后的 class |
| `build/resources/main` | 处理后的资源（含 `src/generated/resources` 合并内容） |
| `build/generated/sources/modMetadata` | 展开变量后的 `neoforge.mods.toml` |
| `build/libs/*.jar` | 最终模组 jar |

### 产物内嵌内容

- `META-INF/neoforge.mods.toml`（变量已展开）
- `META-INF/jarjar/`（Registrate 嵌套 jar，来自 `jarJar`）
- `starplan.mixins.json`、`starplan.neoecoaeaddon.mixin.json`、`starplan.ae2ltaddon.mixins.json` 三份 mixin 配置
- `assets/starplan/**`（模型、贴图、`zh_cn.json`、`ae2guide/`）+ datagen 产出的 `data/**` 与 `assets/starplan/lang/en_us.json`、`en_ud.json`
- `libs/ae2vm-*.jar` **不**入包（该依赖已注释）

## 相关文档

- [05-ae2lt-addons.md](./05-ae2lt-addons.md)——ae2lt / thunderbolt 依赖在哪个模块被使用，三档特殊过载控制器
- [03-ecoextra.md](./03-ecoextra.md)——ecoextra 的 NEOECO 21.3.0 适配与配方数据流
- [02-core-and-registry.md](./02-core-and-registry.md)——三个 mixin 配置对应的 Java 包、共享 DeferredRegister 与 `NERegister` 桥接
- [01-overview.md](./01-overview.md)——项目整体结构与启动流程
