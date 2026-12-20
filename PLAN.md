# PLAN.md — com.tqls.biguint 多档位大整数库（A 阶段 · 方案）

- 阶段：A（方案）；日期：2026-12-21
- 依据：`D:\IdeaProjects\StarPlan\trae\多档位大整数模组方案_2026-12-19.md`（761 行设计稿，下称「设计」）、`D:\IdeaProjects\StarPlan-bigintlib\AGENT.md`
- 状态：待 B（骨架）→ C（内容）→ D（审查/验证）执行

## 0. 一句话目标 + 成功标准

**目标**：在 StarPlan 单工程内新增纯 Java 包 `com.tqls.biguint`，提供 7 档定长无符号饱和整数（UIntWidth.U128…U512）及格式化、NBT、StreamCodec 支持；零注册内容、无 mixin、无事件、无 tick。

| # | 成功标准（D 逐条核对） |
|---|---|
| S1 | `mc_gradle ... compileJava` 通过；`build` 通过 |
| S2 | `UIntNSelfTest` 7 档全绿（BigInteger oracle 对拍 + 边界用例） |
| S3 | 只新增 `com.tqls.biguint` 包 + 自测文件；`build.gradle` / `settings.gradle` 未改；现有 `com.tqls.starplan` 源码零改动 |
| S4 | 纯 Java 核心（UIntN / UIntWidth / UIntAccumulator / UIntNFormat）零 `net.minecraft` / `net.neoforged` import；主源码零 `java.math.BigInteger` import（仅自测用） |
| S5 | 语义符合设计 §14.1：饱和不可观测（无 addExact）、equals 同宽同值 / compareTo 跨宽、混宽算术抛 WidthMismatchException |

## 1. 平台 / MC 版本 / era 判定

| 项 | 值 | 依据 |
|---|---|---|
| 平台 | NeoForge | AGENT.md:39 |
| MC 版本 | **1.21.1** | AGENT.md:39；设计 §13.1（gradle.properties 锁定 MC 1.21.1） |
| NeoForge 目标 | 21.1.250 | AGENT.md:39 |
| Java | **21** | AGENT.md:39；设计 §2.3 |
| 构建 | ModDevGradle（Parchment 1.21.1）+ wrapper | AGENT.md:39；设计 §13.1（moddev 2.0.142） |
| era | **Modern 1.20.5–1.21.x** | JDK 21；NeoForge 用 `META-INF/neoforge.mods.toml`；官方 mojmap；`StreamCodec` 自 1.20.5 起存在（本库网络层依赖它） |
| 工程形态 | 当前 StarPlan **单工程**内的平级包 `com.tqls.biguint`，源码 `src/main/java/com/tqls/biguint/` | 已定约束 1；设计 §13.1–13.2 |

**era 理由**：MC 1.21.1 属 modern 1.20.5–1.21.x 时代（JDK 21 自动工具链、ModDevGradle、mojmap、neoforge.mods.toml），不存在 legacy 时代的 JDK 8 / MCP 映射 / mcmod.info 问题。`StreamCodec` 是 1.20.5+ 才有的 API，正好匹配本 era。

**版本决定**：项目基线已锁定（见上），无「decide」歧义，**不另做版本选择，不改任何构建文件**。新包会被现有 sourceSet 自动收录（设计 §13.1）；不新建工程、不加 Gradle 子模块。零注册、零 mixin、零事件、零 tick、零资源文件；不加任何新 mod 依赖。

## 2. 文件清单与所有权（B 骨架 / C 内容 / D 审查）

```text
src/main/java/com/tqls/biguint/
├── UIntWidth.java                7 档枚举 U128..U512（ordinal 固定 = StreamCodec 的 width ordinal）
├── UIntN.java                    核心：表示 + 加减 + 移位 + 比较 + 饱和 + 转换 + 跨档
├── UIntAccumulator.java          零分配可变累加器
├── WidthMismatchException.java   混宽算术异常（extends IllegalArgumentException）
├── format/UIntNFormat.java       人类可读格式化（K~Q / (M.MMx10^e)Q）+ hex
└── serde/
    ├── UIntSerde.java            NBT LongArray 读写（唯一可 import MC 的层之一）
    └── UIntStreamCodecs.java     网络 StreamCodec（width ordinal + 逐 limb VAR_LONG）
src/selftest/java/com/tqls/biguint/UIntNSelfTest.java   纯 Java 自测（零依赖 main，BigInteger oracle）
PLAN.md                                                本文件（A）
```

| 文件（相对项目根） | 职责 | B（骨架） | C（内容） | D（审查） |
|---|---|---|---|---|
| `src/main/java/com/tqls/biguint/UIntWidth.java` | 7 档枚举 + bits/limbs/max | 枚举项 + 方法签名 + 字段 | `bits()/limbs()/max()` 实现 | 全量 review |
| `src/main/java/com/tqls/biguint/UIntN.java` | 唯一算法实现 | 类字段、全部 public 签名（方法体 `throw new UnsupportedOperationException("TODO")`）+ 必要私有静态 helpers 签名 | 全部算法 | 全量 review |
| `src/main/java/com/tqls/biguint/UIntAccumulator.java` | 零分配累加器 | 类 + 方法签名 | 实现（复用 UIntN 的私有静态进位方法） | review |
| `src/main/java/com/tqls/biguint/WidthMismatchException.java` | 混宽异常 | 类声明 + 构造器签名 | 构造器 | review |
| `src/main/java/com/tqls/biguint/format/UIntNFormat.java` | 格式化 + hex | 方法签名 | 实现 | review |
| `src/main/java/com/tqls/biguint/serde/UIntSerde.java` | NBT 读写 | 方法签名 | 实现（含 §9.1 饱和截断 + WARN） | review |
| `src/main/java/com/tqls/biguint/serde/UIntStreamCodecs.java` | 网络 StreamCodec | 方法签名 | 手写循环实现 | review |
| `src/selftest/java/com/tqls/biguint/UIntNSelfTest.java` | 自测 main | main + 方法骨架 | 全部用例/断言 | 运行核对 |
| `PLAN.md` | 本方案 | —（A 已写） | — | — |

> 不得新增/修改其它文件（不碰 build.gradle / settings.gradle / 任何 starplan 源码 / 资源文件）。

### 2.1 关键 public 方法签名（B 的骨架以此为准）

**UIntWidth**（enum，ordinal 顺序必须是 U128→U512）
```java
public enum UIntWidth {
    U128(128), U192(192), U256(256), U320(320), U384(384), U448(448), U512(512);
    public int bits();           // 128..512
    public int limbs();          // bits/64 == 2..8（构造校验用 width.limbs()）
    public UIntN max();          // 2^bits - 1（每 limb 全 1）
    public static UIntWidth fromBits(int bits);   // 可选；找不到抛 IllegalArgumentException
}
```
（设计 §8.2 的 7 个镜像 MAX 常量 `MAX_UINT128…MAX_UINT512` 可选，放 UIntWidth 静态字段，C 决定；`max()` 够用。）

**UIntN**（`public final class UIntN implements Comparable<UIntN>`）
```java
public static UIntN zero(UIntWidth width);
public static UIntN maxValue(UIntWidth width);
public static UIntN fromLong(UIntWidth width, long value);  // value <= 0 → ZERO（非负语义）
public static UIntN of(UIntWidth width, long[] limbs);      // clone + 入口校验：length != width.limbs() → IllegalArgumentException

public UIntWidth width();
public int bitWidth();            // == width.bits()
public int limbCount();           // == width.limbs()
public long limbAt(int index);    // 只读
public long[] toLongArray();      // 拷贝，不暴露内部数组

public UIntN add(UIntN other);       // 同宽；异宽 → WidthMismatchException；饱和
public UIntN subtract(UIntN other);  // 同宽；先 compareTo<0 → ZERO
public UIntN min(UIntN other);
public UIntN max(UIntN other);
public int compareTo(UIntN other);   // 可跨宽（零扩展后比）
public boolean isZero();
public boolean equals(Object o);     // 同宽 && 同值
public int hashCode();

public UIntN shiftLeft(int k);       // 饱和：min(v*2^k, MAX)
public UIntN shiftRight(int k);      // floor(v/2^k)，≥位宽 → ZERO

public long saturatingToLong();
public int saturatingToInt();
public double toDouble();
public static double toDouble(long[] limbs);   // 零分配静态重载
public String toHexString();                    // 每 limb 16 位十六进制，高→低

public UIntN widenTo(UIntWidth target);          // 窄→宽，高位补 0
public UIntN narrowSaturating(UIntWidth target); // 宽→窄，超界 → target.max()
public static UIntN addPromoted(UIntN a, UIntN b); // 结果宽 = max(widths)
```

**WidthMismatchException**: `public final class WidthMismatchException extends IllegalArgumentException`（构造器至少 `(String message)`）。

**UIntAccumulator**（照设计 §8.6 原文）
```java
public final class UIntAccumulator {
    public UIntAccumulator(UIntWidth width);   // 初值 ZERO
    public void reset();
    public void add(UIntN v);
    public void add(long v);                   // 无符号 long 快路径
    public void add(long[] limbs);
    public void subtract(UIntN v);             // 下溢夹 0
    public UIntN freeze();                     // 唯一一次分配；必须 clone
    public boolean isZero();
    public UIntWidth width();
}
```

**UIntNFormat**（`com.tqls.biguint.format.UIntNFormat`）
```java
public static String format(UIntN value);         // <1000 直显；K~Q；>=1e33 → (M.MMx10^e)Q
public static String toHexString(UIntN value);    // 可委托 UIntN.toHexString()
public static UIntN parseHex(UIntWidth width, String hex);  // 可选（设计 §8.3「十六进制输出/解析」）
```

**UIntSerde**（`com.tqls.biguint.serde.UIntSerde`）
```java
public static void write(CompoundTag tag, String key, UIntN value);         // tag.putLongArray(key, limbs)
public static UIntN read(CompoundTag tag, String key, UIntWidth expected); // 短→高位补 0；长→取低位 N 个 limb + WARN
```

**UIntStreamCodecs**（`com.tqls.biguint.serde.UIntStreamCodecs`）
```java
public static final StreamCodec<FriendlyByteBuf, UIntN> CODEC;   // 先 width.ordinal（VarInt）+ 逐 limb VAR_LONG
public static void write(FriendlyByteBuf buf, UIntN value);
public static UIntN read(FriendlyByteBuf buf);
```

## 3. 实现顺序（分步 + 依赖）

| 步 | 内容 | 依赖 |
|---|---|---:|
| 0 | **B 骨架**：6 个主源码类 + WidthMismatchException 的类/字段/全部 public 签名（stub 抛 UnsupportedOperationException）；`mc_gradle compileJava` 须先过 | — |
| 1 | `UIntWidth` 枚举（枚举项 ordinal = U128→U512，StreamCodec 依赖它） | — |
| 2 | `UIntN` 表示 + 工厂：字段 `width`/`long[] limbs`、私有构造、`zero/maxValue/fromLong/of`（入口校验 + clone）、`width/bitWidth/limbCount/limbAt/toLongArray` | 1 |
| 3 | `UIntN` 比较 + 加减：`compareTo/isZero/equals/hashCode` → `add/subtract/min/max` | 2 |
| 4 | `UIntN` 移位：`shiftRight`、`shiftLeft` | 3 |
| 5 | `UIntN` 转换 + 跨档：`saturatingToLong/saturatingToInt/toDouble/toHexString`、`widenTo/narrowSaturating/addPromoted` | 2,3 |
| 6 | `UIntAccumulator`（复用第 3 步的私有静态进位方法，**不写第二份算法**） | 3 |
| 7 | `UIntNFormat`（纯 Java） | 2（`toDouble`） |
| 8 | `serde.UIntSerde` → `serde.UIntStreamCodecs`（唯一可 import MC 的层） | 1,2 |
| 9 | `UIntNSelfTest` 全量用例（依赖 §5） | 1–8 |
| 10 | **D**：审查 + compileJava + 纯 Java 自测 + build（见 §6） | 0–9 |

每步完成后可 `mc_gradle compileJava` 快检；步 0 和步 10 是 B / D 的交接门。

## 4. 关键算法要点（C 必读）

### 4.1 表示与不变量

- 小端 limb 序 `long[] limbs`：`value = Σ limb[i]·2^(64i)`，limb[0] 最低位。
- 位宽是 64 的整数倍 ⇒ 最高 limb 不需要 mask。
- **构造入口第一句**校验 `limbs.length == width.limbs()`，不符抛 `IllegalArgumentException`（设计 §8.1.1：不校验会造出「width=U128 给 4 limb」非法态 → 序列化静默丢高位）。`of()` 入参必须 clone（不可变：不暴露内部数组）。
- `MAX` = 每个 limb 全 1（`-1L`）；`ZERO` = 全 0。

### 4.2 进位 / 借位（手写 ripple）

```java
carryOut (a,b,sum ) = (( a & b) | (( a | b) & ~sum )) >>> 63;
borrowOut(a,b,diff) = ((~a & b) | ((~a | b) &  diff)) >>> 63;   // 把 ~a 当被减数
```

加法逐 limb（小端→高，carry 只能用 0/1）：
```
s = a[i] + b[i];  c1 = carryOut(a[i], b[i], s);
t = s + carry;   c2 = carryOut(s, carry, t);
out[i] = t;      carry = c1 | c2;
```
- 最高 limb 之后 `carry != 0` → 返回 `maxValue(width)`（饱和，不比较）。
- 减法：**先 `compareTo(other) < 0` → 返回 ZERO**（下溢饱和，不进循环）；否则同构走 borrowOut，因为已先判大小，最高 limb 后无残余借位。
- 共享一份私有静态 `addInto(long[] dst, long[] a, long[] b)`（UIntN.add 和 UIntAccumulator.add 都调它；dst 可与 a 同数组，读值后写）。别写第二份进位逻辑。

### 4.3 比较

- 从 `limb[n-1]` 到 `limb[0]`，逐个 `Long.compareUnsigned(a[i], b[i])`，第一个非 0 就是结果（**不能用 `<`**，bit63=1 会被当负数）。
- `compareTo` 可跨宽：对多出的高 limb 与 0 比（不分配数组）；`equals` 只认同宽同值。

### 4.4 跨 limb 移位（设计 §6.7）

- **`shiftRight(int k)`**：k<=0 → this；k>=bits → ZERO；`k%64==0` 走整 limb 搬移专用分支（否则 `<< (64-k)` 的 `<<64` 在 Java 里是 `<<0`！）。
  ```
  out[i] = (limb[i] >>> k) | (limb[i+1] << (64 - k));   // k%64 != 0，i+1 越界当 0
  ```
  从低 limb 往高遍历；最高位补 0。
- **`shiftLeft(int k)`**：k<=0 → this；k>=bits → MAX（输入 ZERO 时仍 ZERO）；`k%64==0` 同理专用分支。
  ```
  out[i] = (limb[i] << k) | (limb[i-1] >>> (64 - k));   // k%64 != 0
  ```
- **饱和判定（O(1) 预检）**：有效位宽 = `bitWidth - numberOfLeadingZeros`（最高非零 limb：`64*i + (64 - Long.numberOfLeadingZeros(limb[i]))`；全零则 0）；若 `有效位宽 + k > width.bits()` → 直接 MAX，不进循环；零输入特判为 ZERO。

### 4.5 饱和判定（汇总）

- 加：最高 carry != 0 → MAX。减：前置 compare → ZERO。shiftLeft：有效位宽预检 → MAX。narrowSaturating：任一高位 limb != 0 → target.max()。
- **不做溢出可观测**（无 addExact / 标志对象）——刻意取舍（设计 §8.1.2），Javadoc 要写明。

### 4.6 toDouble / 转换

```java
static double unsignedToDouble(long v) { return (double)(v >>> 1) * 2.0 + (v & 1L); }   // 不能直接 (double)v
double d = 0; for i: d += Math.scalb(unsignedToDouble(limb[i]), 64 * i);
```
- `saturatingToLong`：`limb[1..]` 任一非 0 → `Long.MAX_VALUE`；`limb[0] < 0`（bit63=1，无符号 ≥2^63）→ `Long.MAX_VALUE`；否则 `limb[0]`。
- `saturatingToInt`：先 saturatingToLong 再夹到 `Integer.MAX_VALUE`。
- `toHexString`：从最高 limb 到最低 `%016x`（Locale.ROOT，补零）；纯位模式，不做除法。
- `hashCode`：`31 * width.ordinal() + Arrays.hashCode(limbs)` 之类，保持 equals/hashCode 契约。
- 跨档：`widenTo`（target 更窄 → 抛 IllegalArgumentException）、`narrowSaturating`（检查高 limbs 再拷贝低位）、`addPromoted`（取 max(widths) → 两边 widenTo → add）。

### 4.7 UIntAccumulator 要点

- 内部 `long[] limbs` 复用；`add(UIntN)` 用 `addInto(this.limbs, this.limbs, v.limbs)`；最高 carry → 全填 -1；一旦 MAX 再加仍 MAX（幂等）。
- `add(long v)`：把 v 当无符号 64 位，从 limb0 起同一 ripple（`carryOut` 检测）。
- `subtract(UIntN)`：compare<0 → 全 0；否则 borrow ripple。
- `freeze()` **必须 clone**（否则后续 add 改到已冻结 UIntN）；非线程安全（单线程局部变量）。
- `acc.add(a).add(b).freeze()` 必须恒等于 `a.add(b)`（可测）。

### 4.8 NBT / StreamCodec

- **UIntSerde**：`tag.putLongArray(key, limbs)` 原样写（小端序）；读：`long[] raw = tag.getLongArray(key)` →
  不足（旧小位宽）→ 新建 `long[width.limbs()]` 高 limb 补 0；过多 → 只取前 `width.limbs()` 个（低位），丢高位，并打 `WARN` 日志（`[StarPlan/BigUint]` 前缀，说明期望/实际 limb 数、高位丢弃）——**不能抛异常**（BE 读档抛异常 = 数据全丢，设计 §9.1）。key 缺失按 zero 兜底（可用 contains 判断）。
- **UIntStreamCodecs**：`buf.writeVarInt(width.ordinal())` → 对每个 limb `buf.writeVarLong(limb[i])`；读反向：`readVarInt` 得 ordinal（越界抛 IllegalArgumentException）→ `UIntWidth.values()[ord]` → 逐 limb `readVarLong` → `UIntN.of`。
  **必须手写循环**：`StreamCodec.composite` 只有 1–6 参重载（上一轮已核），8 个 limb 放不下。写用 `StreamCodec.of(...)`（签名 UNVERIFIED，见 §7.3；退路：匿名实现 StreamCodec 的 encode/decode 两个方法）。
- 原则：序列化只是 limb 位模式原样搬运，零编码运算、不做十进制/除法。

### 4.9 格式化（UIntNFormat，设计 §10）

- <1000 直接整数；1000 ≤ v < 1e33 → K/M/G/T/P/E/Z/Y/R/Q（Q=10^30，两位小数，四舍五入到 1000.00 时进下一档）。
- ≥1e33 → `(M.MMx10^e)Q`：先 /1e30 再科学计数，尾数规格化 [1,10)（9.995 进位要回规格化）；**小写 e 是 exponent，与单位 E（exa）无关**。
- 例：MAX_UINT128 → `(3.40x10^8)Q`；MAX_UINT192 → `(6.28x10^27)Q`；MAX_UINT512 → `(1.34x10^124)Q`。double 近似只用于显示；Locale.ROOT 输出小数点。

## 5. 测试计划

入口：`src/selftest/java/com/tqls/biguint/UIntNSelfTest.java` — 纯 Java `public static void main(String[])`，零外部依赖（无 JUnit），失败打印 `FAIL` 并 `System.exit(1)`，成功打印 `ALL PASS ...`。**7 档参数化**（for UIntWidth.values()）。`BigInteger` 只在自测里 import（主源码禁止）。

### 5.1 用例分类 / 边界清单（每档全跑）

| 类别 | 必须覆盖 | 期望 |
|---|---|---|
| 构造不变量 | `of(U128, new long[4])` → IllegalArgumentException；`of` 后改原数组实例不变（clone）；zero 全 0、maxValue 全 -1；`fromLong(-1)==ZERO`、`fromLong(5)`；bitWidth()==bits、limbCount()==limbs | 抛/相等 |
| 加法 | 0+0；1+1；`MAX.add(1)==MAX`；`MAX.add(MAX)==MAX`；逐 limb 进位 `[−1,0]+1→[0,1]`；最高 limb 溢出→MAX | 饱和不回转 |
| 减法 | `0-1==0`；a<b→0；跨 limb 借位；`MAX-MAX==0` | 下溢夹 0 |
| 比较 | 0<1<MAX；**0x8000000000000000 > 0x7fffffffffffffff**（无符号陷阱）；跨宽 compareTo==0（同数值）；跨宽 equals==false | 符号正确 |
| 移位 | §6.7 全表：shift(0) 自身；shift(63)；shift(64) 整 limb 不是移 0 位；shift(k≥位宽)：右→ZERO、左→MAX（0→ZERO）；`MAX.shiftLeft(1)==MAX`；`ZERO.shiftRight(k)==ZERO` | 逐条 |
| 转换 | saturatingToLong: `2^63−1` 原样 / `2^63` → Long.MAX / limb[1]≠0 → Long.MAX；saturatingToInt 边界；toDouble 近 2^N；toHexString 0/1/MAX | 边界值 |
| 跨档 | widenTo 无损（compareTo==0）；narrowSaturating：能放下→同值，高位有值→target.max()；widenTo 更窄→抛；addPromoted 结果宽=max(widths) | |
| equals/hash | 同宽同值 equals 且 hash 同；异宽 equals false 但 compareTo==0；HashMap 行为注记（文档） | |
| 累加器 | `acc.add(a).add(b).freeze()==a.add(b)`（7 档）；reset()；add(long)；subtract 下溢→0；饱和到 MAX 后 add 仍 MAX；freeze 后继续 add 不影响已 freeze 值；新实例 isZero | |
| 格式化 | <1000 直显；1000→`1.00K`；999.995 进位到下一档；≥1e33 边界；7 档 MAX 的显示值（§5 表）；小写 e | 与 §10 例一致 |
| NBT | putLongArray→read round-trip 全 7 档；短数组→高位补 0；长数组→取低位 N limb 丢弃高位 + WARN（不抛）；缺 key→zero | round-trip |
| StreamCodec | 全 7 档 encode→decode round-trip；width ordinal 保持；ordinal 越界→IllegalArgumentException；`0`/`1` 的字节数可对 §9.2 抽查 | |
| 异常 | 混宽 `add/subtract` → WidthMismatchException；构造长度不符 → IllegalArgumentException | 抛对类型 |

### 5.2 Oracle 对拍

- 由 limbs 造 `BigInteger`：`Σ BigInteger.valueOf(limbUnsigned) << 64i`（`limbUnsigned = new BigInteger(Long.toUnsignedString(v))` 或字节数组）。
- 对每档 × ≥300 个随机值（随机 uint64 limbs，另掺边界：0/1/MAX/±1/高位仅 bit63 置位）：
  - expected = clamp(bigA ± bigB, 0, 2^bits−1) → 与 UIntN 结果逐 limb 比较；
  - 随机 k∈[0,bits+10] 的 shiftLeft / shiftRight 对拍；
  - 不变量：`UIntN.toLongArray` 逐 limb 与真值一致；
  - toDouble 对拍用相对误差容限（1e-12 级别）与 `BigInteger.doubleValue()` 比——**不能要求 exact**（设计 §4.4/§10）。
- 断言失败要打印 width、op、操作数值、期望/实际。

### 5.3 验收门槛

7 档 × 全部类别通过；全 7 档 round-trip 一致；主源码 grep `BigInteger` 为空（仅 selftest 命中）。

## 6. 验证步骤（D 执行）

**顺序（每一步通过再下一步）**

1. **骨架/编译门**：`mc_gradle(projectDir="D:\\IdeaProjects\\StarPlan-bigintlib", task="compileJava", timeoutMs=300000)` → 期望 exit 0。失败先读输出 head/tail 的编译错误。
2. **纯 Java 自测（不走 Gradle、不启动游戏）**：
   ```powershell
   $out = "$env:TEMP\biguint-selftest"
   Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue; New-Item -ItemType Directory $out | Out-Null
   javac -d $out src\main\java\com\tqls\biguint\UIntWidth.java src\main\java\com\tqls\biguint\UIntN.java src\main\java\com\tqls\biguint\UIntAccumulator.java src\main\java\com\tqls\biguint\format\UIntNFormat.java src\selftest\java\com\tqls\biguint\UIntNSelfTest.java
   java -cp $out com.tqls.biguint.UIntNSelfTest
   ```
   期望打印 `ALL PASS`、exit 0。**不要**把 serde 两个类拉进这条 javac（它们 import MC，无 classpath 编不过）。若拿到 Gradle 的 classpath 可另跑 serde round-trip，否则以 compileJava 通过为准。
3. **全量构建**：`mc_gradle(projectDir="D:\\IdeaProjects\\StarPlan-bigintlib", task="build", timeoutMs=600000)` → 期望 exit 0。首次构建要下依赖，可能 5–10 分钟；超时可把 timeoutMs 提到 900000 重试一次。**不要**多个 Gradle 进程并行；`mc_gradle` 返回非零先读输出 head/tail 定位，不要直接归为源码错。
4. **静态核对（无需 Gradle）**：grep `net.minecraft|net.neoforged` → 只应命中 `serde/`；grep `BigInteger` → 只应命中 selftest；`git status --short` → 只有 `src/main/java/com/tqls/biguint/**`、`src/selftest/**`、`PLAN.md` 新增；`git diff --check` 干净。
5. **不需要**：`runData`（零注册/零资源）、`runClient`（无游戏内可见内容）、`processResources`。

**mc_gradle 任务清单 & 超时建议**

| task | 用途 | timeoutMs |
|---|---|---:|
| `compileJava` | 快编译门（每批改动后） | 300000 |
| `build` | 最终验收（编译 + 打包） | 600000（首次可 900000） |
| （不跑）`runData` / `runClient` | 无内容（零注册） | — |

网络失败时 `mc_gradle(..., mirrors=true)`（项目走大陆镜像）。

## 7. 风险 / 易错点

### 7.1 设计 §18.3 的 8 条易错点（C 必看，逐条防）

| # | 坑 | 说明 | 章节 |
|---|---|---|---:|
| 1 | `<< 64` 不是零 | Java long 移位 mod 64：`x << 64 == x << 0`；跨 limb 移位必须先单独处理 `k % 64 == 0` 分支 | 6.7 |
| 2 | 负数 limb 比较 | 必须 `Long.compareUnsigned`，普通 `<` 把 bit63=1 判成负数 | 4.4 |
| 3 | 构造不校验 | width 说 2 limb、实际给 4 limb → 序列化静默丢高位（入口第一句校验） | 8.1.1 |
| 4 | Map key 跨档 | `UInt128(5).compareTo(UInt256(5))==0` 但 `equals==false`，Map 查不到（key 必须固定档位） | 8.1.3 |
| 5 | 循环里直接 add | 6912 次累加 ≈774 KB/pass 分配 → 用 `UIntAccumulator` | 11.3 |
| 6 | 饱和不可观测 | `MAX.add(1)` 与 `MAX.add(0)` 同结果；下溢静默归零（不提供 addExact） | 8.1.2 |
| 7 | VAR_LONG 负 limb | `-1` 编 10 B、`Long.MAX_VALUE` 编 9 B，满值比定长更贵（已知，接受） | 9.2 |
| 8 | NBT 过长 | 不能抛异常（BE 读档失败=数据全丢），要饱和截断 + WARN | 9.1 |

再补三条实现细节：`Long.numberOfLeadingZeros(0)==64` 要跳过零 limb 才算有效位宽；`shift` 的 k 为负 → 返回自身；`fromLong` 负数 → ZERO（不是取值截断）。

### 7.2 环境 / 工程风险

- **不许动构建文件**：只认现有 sourceSet 自动收录新包（设计 §13.1）。若 `compileJava` 没看到新包，报告 host，**不要**改 build.gradle。
- **无 vendored jar、无新依赖、无新 maven 坐标**：全部 JDK 标准库 + MC 自带 API；不需要 libs/。
- **Java 21 / wrapper**：一律用 mc_gradle 走工程自带 gradlew；不要手写 wrapper。
- **纯 Java 核心零 MC**：grep 确认；`serde` 以外出现 `net.minecraft.*` import 即违规（会毁掉「直跑自测」的前提）。
- **selftest 不进 Gradle sourceSet**：放 `src/selftest/java/`（不属于 src/main/java 或 src/test/java），避免被 build 的 test task 卷进去。
- **日志后端**：WARN 日志候选 `org.slf4j.LoggerFactory.getLogger("StarPlan/BigUint")` 未验证 → fallback `System.getLogger(...)`（见 7.3）。
- 超时/冷启动：build 第一次慢属正常；不要多进程并行写同一构建目录。

### 7.3 API 点与来源（UNVERIFIED 必标）

| API 点 | 状态 / 来源 |
|---|---|
| `CompoundTag` LongArray 存取（`putLongArray(String, long[])` / `getLongArray(String)`）：L292 / L434 | **VERIFIED** — 上一轮对 1.21.1 源码核对过（行号 L292/L434） |
| `FriendlyByteBuf.writeVarLong(long)` / `readVarLong()`：L526 / L564 | **VERIFIED** — 上一轮对 1.21.1 源码核对过 |
| `StreamCodec.composite` 只有 1–6 参重载（无 7+）→ 8 limb 必须手写循环 | **VERIFIED** — 上一轮已核对 |
| `StreamCodec.of(encoder, decoder)` 的精确签名 / 1.21.1 是否存在 | **UNVERIFIED** — D 编译确认；退路：匿名实现 StreamCodec 的 encode/decode（或 `new StreamCodec<>() {...}`） |
| `FriendlyByteBuf.writeVarInt(int)` / `readVarInt()` | **UNVERIFIED** — D 编译确认（MC 常规 API，预期存在） |
| `CompoundTag.contains(...)` / 缺失 key 时 `getLongArray` 行为 | **UNVERIFIED** — 以实际源码为准；缺 key 按 zero 兜底 |
| `org.slf4j.LoggerFactory` 日志 | **UNVERIFIED** — 不可用则 `System.getLogger` |
| NeoForge 21.1.250 / MC 1.21.1 / Java 21 | **VERIFIED** — AGENT.md:39 |
| 单工程、settings.gradle 无 include、sourceSet 自动收录 | **VERIFIED** — 设计 §13.1 + 上一轮现状核对 |
| `Long.compareUnsigned`、`Math.scalb`、`Long.numberOfLeadingZeros`、`Arrays.hashCode` | **VERIFIED** — JDK 标准库 |

### 7.4 已定约束（评审定案，不得推翻）

1. 工程形态：`com.tqls.biguint`，源码 `src/main/java/com/tqls/biguint/`；不新建工程/不加子模块/不改 build.gradle 或 settings.gradle。
2. 7 档位宽：128/192/256/320/384/448/512（UIntWidth.U128..U512）。
3. 纯 Java 核心零 MC 依赖：UIntN / UIntWidth / UIntAccumulator / UIntNFormat；`serde/` 的 UIntSerde、UIntStreamCodecs 可依赖 MC。
4. 语义：无符号、定长、饱和（上溢→MAX，下溢→0）。
5. 运算：add、subtract、min、max、compareTo、isZero、equals、hashCode、shiftLeft/shiftRight（饱和）、widenTo/narrowSaturating/addPromoted、saturatingToLong/saturatingToInt/toDouble/toHexString/bitWidth/limbCount；不做乘除模及其它位运算。
6. 构造不变量：工厂入口校验 `limbs.length == width.limbs()`，不符抛 IllegalArgumentException。
7. UIntAccumulator：可变零分配累加器（复用 long[]，freeze() 才分配）。
8. 不提供溢出可观测性（无 addExact）——刻意。
9. equals 同宽同值；compareTo 跨宽。
10. NBT：LongArray，过长→饱和截断+WARN，过短→高位补 0。
11. StreamCodec：width ordinal + 逐 limb VAR_LONG，手写循环。
12. 格式化：K~Q 单位，≥1e33 → (M.MMx10^e)Q（小写 e）。
13. 自测：可脱离 Gradle 直跑的纯 Java 自测，7 档参数化，BigInteger 只当测试 oracle（主源码不 import）。
14. 零注册内容、无 mixin、无事件、无 tick。
