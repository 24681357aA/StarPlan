# StarPlan 共享库存模块设计文档（v2）

> v2 变更摘要：融入 2026-11 评审结论与用户澄清决策——修正 4 处在 NeoForge 1.21.1 上不成立的 API 假设（`LivingHurtEvent`、`FoodLevelChangeEvent`、`server.scheduleTick`、顶层 `PlayerRespawnEvent`）；新增"技术路线"章节（共享库存引擎 / 饥饿 mixin / 伤害新管线 / 效果重算器 / 掉落接管）；新增"选中格与特殊物品锁定"机制；补齐组管理 GUI、入组合并、keepInventory 联动、维度一致性等规则；数据结构区分持久/瞬态字段；核心代码骨架全部按 21.1.250 实证 API 重写。

## 1. 模块概述

共享库存模块为组内玩家提供统一的背包、装备、末影箱、经验和状态效果共享，并在死亡、伤害、饥饿等事件中按规则分摊和同步。组管理通过 GUI 界面完成。

## 2. 共享范围

| 类型 | 是否共享 | 说明 |
|---|---|---|
| 快捷栏 | 共享 | 对应主背包槽位 0-8 |
| 主背包 | 共享 | 对应槽位 9-35 |
| 装备栏 | 共享 | 头盔、胸甲、护腿、靴子 |
| 副手 | 共享 | 副手槽 |
| 末影箱 | 共享 | 组内共用 27 格 |
| 经验值 | 共享 | 组内共享总经验点数，实时刷新到所有在线成员 |
| 状态效果 | 共享 | 实时同步给所有成员，同名效果按等级优先合并 |
| 生命值 | 分摊 | 不直接同步数值，按规则分摊伤害 |
| 饥饿值 | 分摊 | 不直接同步数值，按规则分摊消耗 |
| 热键选中槽 | 各自独立 | 每个成员保留自己的 selected slot 指针，不共享；特殊物品锁定规则见第 4 章 |

## 3. 组管理

### 3.1 GUI 管理

- 组的创建、邀请、踢出、退出、解散等操作通过 GUI 界面完成。
- GUI 采用本项目 Menu 与 Screen 分离的既有约定（Menu 管数据与槽位，Screen 管渲染），入口按键打开。
- 具体界面布局与按键绑定在实施阶段设计。

### 3.2 入组规则

- 玩家入组时，其个人主背包（36 格）、装备栏（4 格）、副手（1 格）、末影箱（27 格）中的物品**逐格尝试存入**共享库存的对应栏位。
- 对应栏位装不下的剩余物品（含对应共享栏位满时的全部剩余），生成普通掉落物掉落在该玩家脚下。
- 其当前总经验点数一次性并入组内共享经验池，个人经验归零后由共享池回填显示。

### 3.3 成员退出

- 退出成员净身出户。
- 不带走共享背包、装备、副手、末影箱、经验和状态效果。

### 3.4 组解散

- 共享物品按成员数均分。
- 无法放入个人背包的物品掉落在解散发起者脚下。
- 共享经验按成员数均分。
- 解散后清空共享库存和组数据。

## 4. 选中格与特殊物品锁定

- 每个成员的热键选中槽（selected slot）**各自独立**，指向共享列表的槽位序号；成员间可以选中不同的格子。
- **特殊物品锁定**：当某成员主手持有"特殊物品"时，该格进入锁定状态：
  - 其他成员不能对该格进行任何操作（拿取、放入、交换）；
  - 其他成员**不能将选中槽指向该格**，即不能通过选中来使用这一格的物品；
  - 锁定发起者本人始终可操作该格。
- "特殊物品"的定义采用**物品标签（Item Tags）机制**：由标签（规划命名 `starplan:special_lock_items`）标记的物品视为特殊物品，默认为空集合，由服务器管理员通过数据包/配置维护。具体物品清单属于运营配置，不在本设计内固定。
- 锁定释放时机：该格不再被特殊物品手持、持有成员死亡、离线或退组。
- 锁定状态为瞬态数据（不持久化），服务器重启后按当前手持状态重新计算。

## 5. 死亡规则

### 5.1 死亡判定

- 玩家进入死亡结算即视为死亡。
- 立刻重生、延迟重生、死亡界面停留不影响"已经死亡"的判定。
- 玩家完成重生后，从死亡集合中移除，视为脱离死亡状态。
- 创造模式、旁观模式不计入死亡判定。

### 5.2 同时死亡

- 同时死亡指组内所有成员都处于死亡状态。
- 不要求同一 tick 死亡。
- 若多名成员同时使组进入全员死亡状态，随机选择其中一人作为掉落源。
- 掉落位置按**最后一个死亡玩家**的位置处理。

### 5.3 掉落规则

| 共享内容 | 单人死亡 | 全员死亡 |
|---|---|---|
| 快捷栏 + 主背包 | 不掉落 | 掉落 |
| 装备栏 | 不掉落 | 掉落 |
| 副手 | 不掉落 | 掉落 |
| 末影箱 | 不掉落 | 不掉落 |
| 经验值 | 不掉落 | 掉落经验球 |

- 掉落物为普通掉落物，所有玩家均可拾取。
- 全员死亡掉落触发时：**取消 vanilla 对每个成员各自的死亡掉落**（物品与经验），由本模块从共享库存**统一掉落一次**（清单见上表），随后清空共享库存并重置死亡记录。
- 单人死亡不掉落的实现：取消该成员的 vanilla 掉落（物品与经验），共享库存不动，重生后从共享库存恢复。
- **keepInventory 联动**：当游戏规则 `keepInventory` 开启时，同组成员死亡一律不掉落（含全员死亡场景），行为与原版一致；本模块的掉落接管逻辑仅在 `keepInventory=false` 时生效。
- 经验球不经过物品掉落事件（见 11.5），经验掉落需在死亡结算时单独转移处理，不得依赖 `LivingDropsEvent`。

## 6. 经验规则

- 玩家进组时，将其当前总经验点数直接加入组内共享经验。
- 任意成员获得（或失去）经验时，视为整个组获得（失去）经验，更新组内共享经验值。
- 共享池每次变动后**实时刷新所有在线成员**的经验显示。
- 成员上线、复活、切换维度时，将其经验同步为组内共享值。
- 全员死亡时，按最后一个死亡玩家的位置掉落经验球（见 11.5 的转移实现）。

## 7. 生命与饥饿分摊规则

### 7.1 分摊方式

- 本人承担 50%，剩余 50% 由组内其他在线成员均摊。
- **创造模式、旁观模式的成员不参与分摊**（从均摊基数中剔除；他们仍可正常读写共享库存）。
- 单人组或其余成员全部不参与分摊时，本人承担 100%。
- 余数逐个分配给其他成员，保证总量不变。

### 7.2 离线挂起

- 离线成员无法立即承受的分摊伤害或饥饿消耗会被挂起。
- 离线成员上线时，一次性扣除挂起的伤害和饥饿。
- **补扣不可致死**：补扣伤害后被扣减至至少保留 1 点生命（1 HP）；补扣为直扣，**不走分摊逻辑**、不再扩散给组员。
- 挂起上限不超过玩家最大生命值或饥饿值上限，超出部分丢弃。离线玩家 maxHealth 不可查，按常量 20（原版满血）兜底，预留补扣安全余量。

### 7.3 防循环

- 分摊份额的扣减**不进入伤害/饥饿事件管线**（直扣血量与 exhaustion，见第 11 章），因此天然不存在递归分摊路径。
- 仍保留 tick 级结算标记作为防御性保护：同一 tick 内同一成员只结算一次分摊，防止未来挂点变化引入的重入。

## 8. 状态效果同步规则

- 任意成员获得、移除或刷新状态效果时，同步给组内所有在线成员。
- 同名效果合并规则：**优先高等级**；等级相同时取持续时间更长。
- 不同名效果正常叠加。
- 客户端显示以服务端同步结果为准。
- 同步实现采用"组内理想效果表 + 事件触发重算"（见 11.4），禁止在事件处理器内互相直接 `addEffect`（该写法在本版本会无限递归）。
- 事件处理器内对组内成员的同步施加必须携带**同步标记**，被标记成员的 `MobEffectEvent` 不再触发组内同步。

## 9. 跨维度与距离规则

- 分摊和同步不受维度影响、不受距离影响。
- **组数据全局唯一一份**，所有维度访问同一数据（挂载于主世界 overworld 的持久化存储，见第 14 章），保证跨维度一致性。
- 离线成员通过挂起机制处理，上线后补扣。

## 10. 数据结构

```java
public class SharedInventoryGroup {
    // ===== 持久化字段（随组数据保存）=====
    UUID groupId;
    Set<UUID> members = new HashSet<>();

    NonNullList<ItemStack> mainInventory = NonNullList.withSize(36, ItemStack.EMPTY);
    NonNullList<ItemStack> armorInventory = NonNullList.withSize(4, ItemStack.EMPTY);
    NonNullList<ItemStack> offhand = NonNullList.withSize(1, ItemStack.EMPTY);
    NonNullList<ItemStack> enderChest = NonNullList.withSize(27, ItemStack.EMPTY);

    int sharedTotalExp = 0;

    Map<UUID, Float> pendingDamage = new HashMap<>();      // 离线挂起伤害
    Map<UUID, Integer> pendingHungerLoss = new HashMap<>(); // 离线挂起饥饿消耗

    // ===== 瞬态字段（不持久化，重启后按现状重建）=====
    Set<UUID> deadMembers = new HashSet<>();               // 重启丢失影响可忽略：全员死亡时共享库存已清空
    UUID lastDeadCandidate = null;
    Map<UUID, Integer> lockedSlots = new HashMap<>();      // 成员UUID -> 被特殊物品锁定的槽位（-1 表示无）
    Set<UUID> syncGuard = new HashSet<>();                 // 效果/经验同步防递归标记
    long lastSettleTick = 0;                               // 分摊 tick 级结算标记
}
```

- 序列化仅覆盖持久化字段；ItemStack 列表使用 ItemStack codec 编码为 NBT。

## 11. 技术路线

> 本章为实施的技术骨架。背景结论均来自 NeoForge 21.1.250 源码实证：`LivingHurtEvent` 与 `FoodLevelChangeEvent` 在本版本不存在（后者是 Bukkit 事件名）；`Inventory` 无任何变更事件 hook；`MobEffectEvent.Added` 在 `addEffect` 合并判断之前无条件触发；物品死亡掉落可经 `LivingDropsEvent` 取消/改写，但经验球不经过该事件。

### 11.1 共享库存引擎（权威列表 + 镜像收敛）

- 共享列表（第 10 章四个 NonNullList）是**唯一权威数据**；每个成员的 `player.getInventory()` / `getEnderChestInventory()` 是其镜像。
- 同步采用**每 tick 双向收敛**：先"成员 → 权威"回写（把各成员背包/装备/副手差异收敛进权威列表，跳过锁定槽），再"权威 → 成员"广播（把权威列表写回各成员，并刷新容器菜单）。
- 全量恢复的显式时机（不走 tick 收敛，直接覆盖）：入组、重生、登录、切换维度、组解散分配。
- **锁定槽拦截**：镜像回写与菜单操作处检查第 4 章锁定映射，锁定槽对非持有者拒绝写入。
- 防复制要点：
  - 死亡、丢弃、入组、解散等"读-改-写"路径全部走显式处理，不依赖 tick 收敛；
  - 同 tick 双写冲突按"后写覆盖"语义接受，复制高危路径（死亡掉落、 GUI 拿取后的丢弃）必须有事件级拦截；
  - 每 tick diff 为纯内存槽位比较（组员数 × 68 槽），开销可接受，禁止在此路径做世界访问。
- 盔甲可见性由 vanilla 每 tick 装备差异广播自动处理，镜像写入后无需额外刷新。

### 11.2 饥饿分摊（mixin exhaustion）

- `FoodLevelChangeEvent` 在 NeoForge 1.21.1 不存在，饥饿消耗无事件挂点；vanilla 消耗原子为 `FoodData.addExhaustion(float)`（exhaustion 累计超过 4 时依次扣饱和度、饥饿值）。
- mixin `FoodData#addExhaustion`：成员产生的 exhaustion × 50% 保留本人，剩余 50% 由其他参与分摊成员均摊（余数给浮点：按顺序分配或按比例累计）。
- 分给其他成员时**直接调用其 exhaustion 累加字段并携带防回环标记**，不得再次进入分摊逻辑。
- 该方案分摊的是"消耗原因"，各成员按自身饱和度状态转化为饥饿值扣减，exhaustion 口径上总量守恒；进食恢复不在分摊范围内。

### 11.3 伤害分摊（新伤害管线 + 直扣）

- 伤害监听挂 `LivingDamageEvent.Post`（伤害管线已重构，`LivingHurtEvent` 不存在）：读取受害者**实际扣血量**（管线减伤后的最终值），保证分摊口径守恒。
- 本人伤害不修改（原伤害完整走 vanilla 减伤管线）；在 Post 阶段按"实际扣血 × 50%"分摊给其他参与成员。
- 被分摊成员的份额采用**直扣 `setHealth`**（绕过减伤管线与无敌帧），保证 §7.1 总量不变：
  - 扣至 ≤0 时显式调用 `die(原伤害源)`，按正常死亡处理（计入死亡判定）；
  - 直扣不消耗其吸收护盾（absorption），属已知语义边界。
- 防递归天然成立：`setHealth` 不触发伤害事件；保留 tick 结算标记（§7.3）作防御。
- 备选方案（不采用，除非产品要求保留击杀归属/盔甲交互）：对其他成员调用完整 `hurt()` 管线，代价是减伤后总量不守恒、密集小额分摊被无敌帧吞。

### 11.4 状态效果同步（理想效果表 + 重算器）

- 组内维护"理想效果表"：`effectId -> (最高等级成员的 MobEffectInstance)`（等级优先，平级取最长）。
- 任何成员的 `MobEffectEvent.Added / Remove / Expired` 触发重算：更新理想效果表 → 对全组在线成员对账（缺少则施加、等级/时长落后则刷新、多余则移除），施加与移除均携带同步标记（防递归）。
- 效果过期由 Expired 事件驱动重算，避免"组内最优效果丢失"。

### 11.5 死亡与掉落接管

- 物品掉落：监听 `LivingDropsEvent`（可取消）。
  - 组员死亡且 `keepInventory=false`：取消其 vanilla 掉落（drops 清空）；
  - 全员死亡：取消所有成员的 vanilla 掉落后，从权威列表按 §5.3 清单**统一生成一次掉落**（位置 = 最后死亡玩家），随后清空共享库存；
  - 末影箱内容始终不进入掉落。
- 经验掉落：经验球不经过 `LivingDropsEvent`。实现为：组员死亡结算时（`LivingDeathEvent`，先于掉落发生）把该成员个人经验值并入共享池并清零个人经验，随后由全组死亡流程统一在最后死亡者位置按共享池生成经验球；单人死亡场景经验留在共享池（等效"不掉落"）。
- 经验同步到玩家显示：直接写 `experienceLevel / experienceProgress / totalExperience` 三字段并置 `lastSentExp = -1` 强制重发（本版本无 `setExperiencePoints`），不走 `giveExperiencePoints` 以免再次触发事件。

### 11.6 经验共享

- 监听 `PlayerXpEvent.XpChange`（`giveExperiencePoints` 内触发，正负变化均覆盖）：成员经验变动 → 记入共享池 → 实时刷新全组显示（11.5 的同步方式）+ 防递归标记。
- 成员显示值与共享池的差额在 tick 收敛中不处理（经验不走背包镜像），仅在事件、上线、重生、换维度时对账，避免与死亡转移逻辑打架。

### 11.7 组管理 GUI

- `SharedGroupMenu` + `SharedGroupScreen`，遵循本项目 Menu 不入 client 包、注册入 registry 的约定。
- 菜单数据：组成员列表、共享库存摘要、操作按钮（创建/邀请/踢出/退出/解散）。
- 服务端按钮动作经 Menu 的自定义按钮协议处理（1.21.1 `Serverbound` 自定义 payload 或 menu `clickMenuButton` 路径），实施时按项目既有网络层选型。

## 12. 事件监听总表

| 事件（1.21.1 实际类名） | 处理内容 |
|---|---|
| LivingDeathEvent | 标记死亡；个人经验并入共享池；判断全员死亡并触发统一掉落；释放锁定 |
| LivingDropsEvent | 取消组员 vanilla 掉落；全员死亡时生成统一掉落（仅 keepInventory=false） |
| PlayerEvent.PlayerRespawnEvent | 移除死亡标记；从共享库存全量恢复背包/装备/副手/末影箱/经验；应用挂起补扣（保留 1 HP、不走分摊） |
| LivingDamageEvent.Post | 按 50% + 均摊规则分摊实际扣血（直扣 setHealth；创造/旁观剔除） |
| mixin FoodData#addExhaustion | 按 50% + 均摊规则分摊饥饿消耗（防回环标记） |
| MobEffectEvent.Added / Remove / Expired | 更新理想效果表并全组对账（同步标记防递归） |
| PlayerXpEvent.XpChange | 经验入池 + 实时刷新全组（防递归标记） |
| PlayerEvent.PlayerChangedDimensionEvent | 同步经验与状态；全量恢复镜像 |
| PlayerEvent.PlayerLoggedInEvent | 同步共享数据；扣除挂起伤害/饥饿（不可致死） |
| PlayerEvent.PlayerLoggedOutEvent | 释放该成员锁定；维护离线挂起 |
| PlayerEvent.PlayerChangeGameModeEvent | 重算分摊参与名单（创造/旁观豁免） |
| tick（ServerTickEvent 或玩家 tick） | 共享库存镜像收敛；锁定状态维护 |

## 13. 核心代码骨架

> 与 v1 的差异：全部类名与方法按 21.1.250 实证；补齐防递归与守恒逻辑；`server` 由事件实体获取。

### 13.1 死亡监听

```java
@SubscribeEvent
public void onPlayerDeath(LivingDeathEvent event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    GameType mode = player.gameMode.getGameModeForPlayer();
    if (mode == GameType.CREATIVE || mode == GameType.SPECTATOR) return;

    MinecraftServer server = player.server;
    SharedInventoryGroup group = getGroup(server, player.getUUID());
    if (group == null) return;

    // 个人经验先并入共享池并清零（单人死亡等效不掉经验；全员死亡时由统一掉落取池）
    group.sharedTotalExp = Math.max(0, group.sharedTotalExp + player.totalExperience);
    player.totalExperience = 0;
    player.experienceLevel = 0;
    player.experienceProgress = 0.0F;
    player.lastSentExp = -1;

    group.deadMembers.add(player.getUUID());
    group.lastDeadCandidate = player.getUUID();
    group.lockedSlots.remove(player.getUUID()); // 释放锁定

    if (!server.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)
            && group.deadMembers.size() >= group.members.size()) {
        triggerGroupWipeDrop(server, group, player); // 统一掉落 + 清空共享库存（见 11.5）
    }
}
```

### 13.2 重生监听

```java
@SubscribeEvent
public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    SharedInventoryGroup group = getGroup(player.server, player.getUUID());
    if (group == null) return;

    group.deadMembers.remove(player.getUUID());
    restoreFromShared(player, group);          // 背包/装备/副手/末影箱/经验 全量恢复
    applyPendingStates(player, group);          // 补扣挂起伤害/饥饿：clamp 至保留 1 HP，不走分摊
}
```

### 13.3 伤害分摊

```java
@SubscribeEvent
public void onDamage(LivingDamageEvent.Post event) {
    if (!(event.getEntity() instanceof ServerPlayer victim)) return;
    SharedInventoryGroup group = getGroup(victim.server, victim.getUUID());
    if (group == null) return;

    float actualDamage = event.getContainer().getNewDamage(); // 减伤后实际值，守恒口径
    if (actualDamage <= 0) return;

    List<ServerPlayer> sharers = group.members.stream()
            .map(id -> victim.server.getPlayerList().getPlayer(id))
            .filter(p -> p != null && p != victim)
            .filter(p -> {
                GameType m = p.gameMode.getGameModeForPlayer();
                return m != GameType.CREATIVE && m != GameType.SPECTATOR; // 创造/旁观豁免
            })
            .toList();
    if (sharers.isEmpty()) return;

    float shared = actualDamage * 0.5F;
    float per = shared / sharers.size();
    int i = 0;
    float remainder = shared - per * sharers.size(); // 浮点余量分配给前几名，保证总量不变
    for (ServerPlayer member : sharers) {
        float take = per + (i < (int)(remainder > 0 ? 1 : 0) ? remainder : 0);
        i++;
        float after = member.getHealth() - take;
        if (after <= 0.0F) {
            member.setHealth(0.0F);
            member.die(event.getSource());      // 直扣致死按正常死亡处理，计入死亡判定
        } else {
            member.setHealth(after);            // 不进入伤害管线：无递归、无敌帧不吞、总量守恒
        }
    }
    group.lastSettleTick = victim.server.getTickCount();
}
```

### 13.4 饥饿分摊（mixin 注入点）

```java
// @Mixin(FoodData.class) 注入 addExhaustion 头部；仅服务端、仅对组员生效
@Inject(method = "addExhaustion(F)V", at = @At("HEAD"), cancellable = true)
private void starplan$shareExhaustion(float exhaustion, CallbackInfo ci, Player owner /* 投影 */) {
    SharedInventoryGroup group = getGroup(owner.server, owner.getUUID());
    if (group == null || EXHAUSTION_GUARD.get()) return; // 防回环：分摊写入时置位 ThreadLocal
    if (isCreativeOrSpectator(owner)) return;

    List<ServerPlayer> sharers = listEligibleSharers(owner.server, group, owner);
    if (sharers.isEmpty()) return;

    EXHAUSTION_GUARD.set(true);
    try {
        float self = exhaustion * 0.5F;
        owner.getFoodData().addExhaustion(self);            // 本人保留 50%
        float per = (exhaustion - self) / sharers.size();
        for (ServerPlayer member : sharers) {
            member.getFoodData().addExhaustion(per);        // 分摊写入，GUARD 置位不再递归
        }
    } finally {
        EXHAUSTION_GUARD.set(false);
    }
    ci.cancel();
}
```

### 13.5 状态效果同步（重算器入口）

```java
@SubscribeEvent
public void onEffectAdded(MobEffectEvent.Added event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    SharedInventoryGroup group = getGroup(player.server, player.getUUID());
    if (group == null || group.syncGuard.contains(player.getUUID())) return; // 防递归

    recalcIdealEffects(group);            // 理想效果表：等级优先，平级取最长
    applyIdealEffects(group, player.server); // 对账：施加/刷新/移除，全部带 syncGuard 标记
}
```

```java
// 对账施加示例：必须经 syncGuard，否则 MobEffectEvent.Added 的无条件触发会形成死循环
void applyTo(ServerPlayer member, MobEffectInstance ideal) {
    group.syncGuard.add(member.getUUID());
    try {
        member.addEffect(new MobEffectInstance(ideal));
    } finally {
        group.syncGuard.remove(member.getUUID());
    }
}
```

### 13.6 经验共享

```java
@SubscribeEvent
public void onXpChange(PlayerXpEvent.XpChange event) {
    if (!(event.getEntity() instanceof ServerPlayer player)) return;
    SharedInventoryGroup group = getGroup(player.server, player.getUUID());
    if (group == null || group.syncGuard.contains(player.getUUID())) return;

    group.sharedTotalExp = Math.max(0, group.sharedTotalExp + event.getAmount());
    group.syncGuard.add(player.getUUID());
    try {
        for (UUID memberId : group.members) {
            ServerPlayer member = player.server.getPlayerList().getPlayer(memberId);
            if (member != null) syncExpDisplay(member, group.sharedTotalExp); // 直写三字段 + lastSentExp=-1
        }
    } finally {
        group.syncGuard.remove(player.getUUID());
    }
}
```

## 14. 持久化方案

- 组数据全局唯一，挂载于 **overworld**：优先 NeoForge Data Attachment（`AttachmentType` + `IAttachmentSerializer`，level 级 attachment 随 level data 保存），备选自写 `SavedData`。
- 持久化字段见第 10 章；瞬态字段不参与序列化。
- ItemStack 列表用 `ItemStack.CODEC`（含 registryAccess）编码；成员挂起数据为简单标量映射。
- 玩家个人末影箱在入组并入共享池后，个人存档 NBT 中的末影箱数据不再作为恢复来源（登录/重生恢复一律以共享池为准），避免个人旧数据覆盖共享内容。

## 15. 实现注意事项

- 数据持久化使用 NeoForge 1.21.1 的 Data Attachments 系统，注册附件类型时配置序列化器。
- `FoodLevelChangeEvent` 在本版本**不存在**（Bukkit 概念），饥饿分摊走 11.2 的 mixin 方案。
- 伤害分摊挂 `LivingDamageEvent.Post`；如需更早介入（取消/改伤）用 `LivingIncomingDamageEvent`。
- 效果同步禁止在事件处理器内无标记互相 `addEffect`（21.1.250 实证会无限递归）。
- 经验同步直写三字段 + `lastSentExp = -1`，不走 `giveExperiencePoints`。
- 经验球不掉落接管走 `LivingDropsEvent`（其不经过该事件），死亡结算时转移。
- 装备栏变化后盔甲模型由 vanilla 装备差异广播自动刷新，镜像写入即可。
- 服务端调度统一用 `server.execute(...)`（不存在 `scheduleTick`）；防递归标记用 `syncGuard` 集合而非裸 boolean（组内多事件链路共用）。
- 镜像收敛为每 tick 纯内存比较，禁止在收敛路径做 BFS / 能力扫描 / 世界访问（本项目性能纪律）。

## 16. 目标平台

- 游戏版本：Minecraft 1.21.1
- 加载器：NeoForge（本项目 21.1.250）
- Java 版本：Java 21

## 17. 已知实现风险与验收要点

| 风险 | 要点 | 验收用例 |
|---|---|---|
| 物品复制 | 死亡掉落双份、同 tick 双写、丢弃读改写窗口 | 双人同 tick 操作同格压力测试；全员死亡后清点地面掉落与共享库存一致性 |
| 物品丢失 | 镜像收敛方向错误覆盖玩家操作 | 拾取/丢弃/合成/装备交换后权威列表与成员背包逐格 diff |
| 事件递归 | 效果/经验同步无标记互写 | 高等级短时长 vs 低等级长时长叠加、牛奶清效果、连续进食场景 |
| 补扣边界 | 补扣致死、离线 maxHealth | 挂起 19 点伤害的成员上线，验证保留 1 HP |
| 锁定语义 | 特殊物品手持时他人经选中槽绕过 | A 手持特殊物品于格 X，B 尝试选中格 X 与容器操作格 X，均应被拒 |
| keepInventory | 规则开启时接管器误触发 | 开启规则后全员死亡不掉落、共享库存不清空 |
