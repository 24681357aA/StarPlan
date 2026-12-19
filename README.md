# Star Plan

> 一个 NeoForge 1.21.1 的一站式 AE2 生态增强模组：**通用物流 + eco tier 扩展 + AE2LT 频道增益**，全部前置软依赖。

**一个 mod 体，多个独立模块，全员软依赖，装了就能玩。**

---

## 特性

### 通用物流（General Logistics / GL）

一套完整的四通道物流体系，物品、流体、气体、能量统一调度。

| 方块 | 说明 |
| --- | --- |
| 物品管道 | 物品传输 |
| 流体管道 | 流体传输 |
| 气体管道 | 气体（Mekanism 化学）传输 |
| 通用管道 | 四通道合一 |
| 路由器 | 聚合下游机器，统一收发 |
| 能量路由器 | 能量专用路由 |
| 无线连接器 | 跨距离接入无线频道 |
| 无线物流管理器 | 集中管理多频道无线物流 |

**配套工具**

| 物品 | 说明 |
| --- | --- |
| 扳手 | 配置管道/机器的面角色与连接 |
| 幽灵扳手 | 幽灵/虚拟面配置 |
| 工厂扳手 | 工厂类批量配置 |
| 物流核心 | 物流组件合成材料 |

**核心能力**

- 源/汇双向角色配置，支持提取与送货名单
- 传输模式多档（就近 / 最远 / 轮转等），按需选择
- 过滤系统：物品 / 流体 / 化学三类 ghost 过滤器，支持标签（Tag）过滤
- 无线物流：跨维度频道 + 挂账（parked）补投，保证守恒
- 面向性能设计：能力缓存、时间预算、探测-执行一致性

### ecoextra —— NeoECO AE tier 扩展

在 NeoECO AE 基础上扩展 **L13 / L18 / L24 / L31** 四个高阶 tier，每个 tier 覆盖八个子系统：

```text
存储子系统   存储系统控制器、能量单元
计算子系统   计算系统、线程核心、并行核心、冷却控制器
合成子系统   合成系统、并行核心
```

以及对应的高阶存储元件（物品 / 流体 / 化学 / FE / 数据 / 万能 / 量子 / 闪电）与多方块结构。

**附属集成**（均为软依赖，缺前置自动跳过）：AE2LT、AE2 Omni Cells、AppFlux、AppMek、Data Energistics、LDLib。

### ae2ltaddon —— AE2LT 特殊过载控制器

三档（T1 / T2 / T3）特殊过载 ME 控制器，作为网络内的**频道增益源**：

- 自身不额外贡献频道台数，而是让网络中普通过载控制器的频道产出**乘以自身倍率**
- 同一网络只有**等级最高的一台**生效
- 与 AE2LT / thunderbolt 的最大流频道分配引擎深度集成

---

## 安装

1. 安装 **NeoForge 21.1.250**（Minecraft 1.21.1）
2. 将 `starplan-x.y.z.jar` 放入 `mods/`
3. 按需安装前置（见下表），**不装也能启动**

### 前置依赖

**全部为可选（optional）**。不装任何前置时，Star Plan 仍可正常启动，只是对应模块不加载。

| 前置 | 解锁内容 | 版本要求 |
| --- | --- | --- |
| NeoECO AE Extension (`neoecoae`) | ecoextra 全部内容 | `[21.3.0,)` |
| AE2 Lightning Tech (`ae2lt`) | ae2ltaddon 特殊过载控制器 | `[2.1.4-beta3,)` |
| Thunderbolt (`thunderbolt`) | AE2LT 频道引擎（随 ae2lt） | `[2.0.3, 3.0.0)` |
| Mekanism (`mekanism`) | GL 气体通道 + 化学过滤 | `[10.7.19,)` |
| Data Energistics (`data_energistics`) | ecoextra 数据存储集成 | `[3.2.2,)` |
| AE2 Omni Cells (`ae2omnicells`) | ecoextra 万能元件集成 | `[1.1.6,)` |
| AppMek (`appmek`) | ecoextra 化学元件集成 | `[1.6.3,)` |
| AppFlux (`appflux`) | ecoextra FE 元件集成 | `[1.0.0,)` |

> Applied Energistics 2（AE2）是生态基础，实际游玩需自行安装。

---

## 模块加载条件

| 模块 | 装载条件 |
| --- | --- |
| 通用物流（GL） | **常开**（无配置门控） |
| ecoextra | 检测到 `neoecoae` |
| ae2ltaddon | 检测到 `ae2lt` |
| ae2ltoverlimit | 检测到 `ae2lt` |

启动日志会明确打印各模块加载结果：

```text
[StarPlan] ecoextra已加载成功
[StarPlan] ae2ltaddon已加载成功
[StarPlan] general_logistics已加载成功
```

---

## 环境与版本

| 组件 | 版本 |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.250 |
| Java | 21 |

模组 id：`starplan` · 包根：`com.tqls.starplan`

---

## 从源码构建

```powershell
# 需要 Java 21
java -version

.\gradlew.bat build        # 编译 + 打包，产物在 build/libs/
.\gradlew.bat runClient    # 启动开发客户端
.\gradlew.bat runData      # 数据生成（改动模型/语言后必跑）
```

仓库已配置中国大陆镜像源（Aliyun / forgecdn CDN / BMCLAPI），首次构建依赖下载可能较慢。

---

## 开发文档

| 文档 | 内容 |
| --- | --- |
| [AGENT.md](AGENT.md) | 开发约束与协作准则（软依赖铁律、注册体系、GUI 约定、完成清单） |
| [docs/modwiki/](docs/modwiki/) | 模块开发者文档集 |
| [docs/StarPlan_共享库存模块设计文档.md](docs/StarPlan_共享库存模块设计文档.md) | 共享库存模块设计 |

> 注意：`docs/modwiki/` 部分章节基线较早，阅读时请以当前代码为准。

---

## 设计原则

1. **全员软依赖**——任何前置缺失都能启动，装了哪个前置就解锁哪块内容。
2. **模块化共存**——各模块互不依赖，由主类按 `isLoaded` 条件装配。
3. **不接管、不复制**——复用 AE2 / eco / AE2LT 的公开 API 与框架。
4. **单一注册体系**——全项目共享注册器，主类构造器统一绑定。
5. **性能是生存底线**——跨 mod 调用放大、热路径开销必须有缓存与预算兜底。

详见 [AGENT.md](AGENT.md)。

---

## 许可

All Rights Reserved.
