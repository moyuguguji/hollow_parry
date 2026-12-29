# Hollow Parry (`hollow_parry`) 测试清单与验收指南

适用版本：**Minecraft 1.21.1** / **NeoForge 21.1.267**  
构建产物：`build/libs/hollow_parry-1.0.0.jar`

---

## 1. 测试环境准备

### 1.1 必需与可选模组
| 模组 | 必需性 | 版本要求 | 说明 |
|---|---|---|---|
| **Strike After Swing** (`strikeafterswing`) | 必需 | `>= 1.0.5` | 提供原版怪物延迟挥砍窗口 |
| **Hollow Parry** (`hollow_parry`) | 必需 | `1.0.0` | 本模组 |
| **KubeJS** (`kubejs`) | 可选（脚本测试） | `>= 2101.7` | 测试 `HollowParryEvents` 与 `HollowParry` 绑定 |
| **L_Ender's Cataclysm** (`cataclysm`) | 可选（专项测试） | `1.21.1-3.33` | 测试焰魔/咒翼灵骸/斯库拉等数据驱动招式 |
| **Mowzie's Mobs** (`mowziesmobs`) | 可选（专项测试） | `1.21.1-1.8.2` | 测试钢铁守护者/霜冻巨兽/伊洛科萨等招式 |

### 1.2 测试前快捷指令（建议在超平坦世界执行）
```mcfunction
/gamerule keepInventory true
/gamerule doMobSpawning false
/effect give @s minecraft:resistance 9999 1 true
/effect give @s minecraft:saturation 9999 0 true
/give @s minecraft:netherite_sword
/give @s minecraft:bow
/give @s minecraft:arrow 64
/gamemode survival @s
```
> 提示：测试真实受伤与免伤时可先 `/effect clear @s minecraft:resistance`，观察血量是否扣减。

---

## 2. 自动化测试（开发/构建验收）

在项目根目录 `g:\Mods\hollow_parry` 运行：
```powershell
.\gradlew.bat test --rerun-tasks --no-daemon
```
预期结果：**全部单元测试通过（19 项）**，覆盖：
- `ParryWindowMathTest`（8 项）：6 tick / 快速 / Boss 慢速拼刀窗口、空中下劈 Pogo、连拼升调、3D 扇区判定、玩家前方刀光坐标、攻击冷却与双端防不同步校验。
- `StrikeAfterSwingLifecycleTest`（1 项）：与 `StrikeAfterSwing` 延迟攻击周期一致。
- `StrikeAfterSwingMixinRuntimeTest`（1 项）：真实 NeoForge + Mixin 运行时中注入并验证取消/推迟待结算攻击。
- `AttackRuleManagerTest`（4 项）：全部 12 份内置 JSON 规则校验、焰魔刀砍 vs 盾击与 `COMBO2` 第 32 帧排除、钢铁守护者斧击 vs 重踏、数据包 `replace` 合并/覆盖语义。
- `ParryEventAndKubeJSTest`（5 项）：原生事件参数净化与取消、KubeJS 事件组与插件注册、实体 `ResourceKey` 定向/全局监听与取消传播、`HollowParryKubeJSBridge` 桥接、绑定空值与未加载配置安全性、默认配置与 `SwingClashPayload` 编解码。

---

## 3. 基础拼刀机制测试（基于 StrikeAfterSwing）

### T1. 贴脸拼刀（核心流程）
- **准备**：`/summon minecraft:vindicator ~ ~ ~3` 或 `/summon minecraft:zombie ~ ~ ~3`
- **操作**：等怪物抬手挥砍并出现白色闪点提示（进入拼刀窗口）时，手持下界合金剑直接左键攻击怪物。
- **预期结果**：
  - [ ] 玩家**不掉血**（怪物本次挥砍被取消，同时玩家获得 0.25s / 5 tick 无敌帧）。
  - [ ] 触发约 180ms 画面定格（客户端顿帧），同时怪物短暂停顿后弹出击退。
  - [ ] 武器交汇点出现**白色十字刀光 + 扩散光环 + 火花粒子**，屏幕边缘闪白并轻微震动。
  - [ ] 播放清脆的多层金属交击声。
  - [ ] 玩家自身受到轻微水平后坐力（可通过 `horizontalRecoil = 0.0` 关闭）。
  - [ ] 默认 `dealDamageOnDirectParry = true`：怪物正常吃到玩家本次挥剑伤害。

### T2. 安全距离空挥拼刀（Air-Swing Clash）
- **准备**：与正在挥刀的僵尸/卫道士保持约 `3.2–3.6` 格距离（准星对准怪物前方空气，不直接点中怪物碰撞箱）。
- **操作**：在怪物挥砍窗口内左键空挥。
- **预期结果**：
  - [ ] 触发完整拼刀反馈（免伤、顿帧、刀光、音效、后坐力）。
  - [ ] 怪物**不受到本体伤害**（纯武器交锋），但受到轻微击退硬直。

### T3. 时机边界判定（过早 / 窗口内 / 过晚）
- **过早**：怪物刚靠近尚未开始挥砍或刚抬手第 0–1 tick 挥剑 → 只结算普通攻击，**不触发拼刀**。
- **窗口内**：白色闪点亮起到命中前挥剑 → **稳定触发拼刀**。
- **过晚**：怪物挥砍已结算命中后再挥剑 → 玩家正常受伤，不触发拼刀。

### T4. 连续拼刀与攻击冷却推进
- **准备**：同时召唤 2–3 只僵尸 `/summon minecraft:zombie ~2 ~ ~3`、`/summon minecraft:zombie ~-2 ~ ~3`。
- **操作**：连续对着交替出刀的僵尸挥剑。
- **预期结果**：
  - [ ] 顿帧结束后能立即接下一刀完成**连拼**（冷却计时器在顿帧期间继续推进）。
  - [ ] 2.5 秒内连续拼刀时，金属交击音调逐次略微升高。
  - [ ] 两只怪物同时挥砍时，一次空挥可同时拼掉多只（`allowMultiMobParry = true`）。

### T5. 空中下劈弹跳（Down-Slash Pogo）
- **准备**：面对挥刀中的僵尸/卫道士或大体型 Boss。
- **操作**：跳跃滞空，将视角向下压（俯角 ≥ 40°，或在怪物腰部以上且俯角 ≥ 20°），在窗口内出刀拼刀。
- **预期结果**：
  - [ ] 玩家不向后水平击退，而是**垂直向上弹起**。
  - [ ] 玩家 `fallDistance` 被重置，落地不吃额外摔落伤害。

### T6. 武器限制、冷却限制与黑名单
- [ ] **空手**：默认 `allowBareHandParry = false`，空手挥击不触发拼刀。
- [ ] **武器冷却中**：默认 `minAttackStrength = 1.0`，武器蓄力未满或处于 `ItemCooldowns` 冷却时（含空挥与直击）不触发拼刀。
- [ ] **弓箭/远程**：拉弓射箭命中挥刀中的怪物，不触发拼刀。
- [ ] **苦力怕**：`/summon minecraft:creeper ~ ~ ~3` 位于 `unparryable_mobs`，不触发拼刀。
- [ ] **模组武器**：使用灾变/其他模组带正值 `ATTACK_DAMAGE` 的近战武器（如焚灭者、巨斧），自动识别可拼刀。
- [ ] **默认关闭前摇星芒提示**：默认 `showParryTelegraph = false`、`enableTelegraphVfx = false`，怪物抬手时不显示白色星芒闪光与 `END_ROD` 粒子提示。

---

## 4. 灾变（L_Ender's Cataclysm 3.33）专项测试

### C1. 焰魔 `cataclysm:ignis` —— 刀砍 vs 盾击核心验收
召唤指令：`/summon cataclysm:ignis ~ ~ ~8`

| 观察招式 | 触发方式/特征 | 预期拼刀结果 | 验收勾选 |
|---|---|---|---|
| **竖劈 / 魂火竖劈 / 狂暴竖劈** (`SWING_ATTACK*`) | 右手举刀纵劈，带白色闪点 | **可拼刀**，免伤且不叠炽焰烙印 | [ ] |
| **大横斩 / 小横斩 / 旋风斩** (`HORIZONTAL_*`, `SPIN_ATTACK`) | 刀刃横扫 | **可拼刀** | [ ] |
| **焚灭者突刺** (`POKE_ATTACK` 1/2/3) | 长剑蓄力前刺 | **可拼刀**，且成功拼刀后**不会被刺穿抓起** | [ ] |
| **格挡反击斩** (`STRIKE`, `SHIELD_BREAK_STRIKE`) | 攻击其格挡姿态触发反击劈砍 | **可拼刀**（刀刃挥出瞬间） | [ ] |
| **剑舞四连斩** (`COMBO1`) | 破盾后四段连续斩击 | **4 段均可独立连续拼刀** | [ ] |
| **盾撞接三连斩** (`COMBO2`) | 先冲撞（第32帧）后接三刀（59/74/108帧） | **首段冲撞不可拼，后 3 刀均可拼刀** | [ ] |
| **盾击** (`SHIELD_SMASH_ATTACK`) | 盾牌重砸地面 | **不可拼刀**（无闪点，硬砍会正常受伤） | [ ] |
| **举盾冲撞** (`BODY_CHECK_ATTACK*`) | 顶盾贴身撞击 | **不可拼刀** | [ ] |
| **落地砸地 / 大地撼动 / 火球 / 终极大招** | 震波/弹幕/大招 | **不可拼刀** | [ ] |

### C2. 灾变其他 Boss 与精英怪抽测
- **咒翼灵骸**：`/summon cataclysm:maledictus ~ ~ ~8`
  - [ ] 挥斩 / 二连旋斩 / 连斩 / 上挑斩 / 战戟横扫 **可拼刀**；射箭 / 飞天砸地 / 突进抓取 **不可拼刀**。
- **斯库拉**：`/summon cataclysm:scylla ~ ~ ~8`
  - [ ] 十字挥斩 / 二连斩 / 雷鞭 **可拼刀**；船锚砸地 / 海浪 / 雷暴 / 投矛 **不可拼刀**。
- **精英怪抽测**：
  - [ ] 炽焰狂战士 `/summon cataclysm:ignited_berserker ~ ~ ~5`：交叉双刀、左右四连剑舞可拼；绞肉旋风不可拼。
  - [ ] 狗头人角斗士 `/summon cataclysm:kobolediator ~ ~ ~6`：巨剑重劈、三连斩可拼；冲撞、格挡不可拼。
  - [ ] 瓦吉特 `/summon cataclysm:wadjet ~ ~ ~6`：长矛突刺与横扫可拼；沙暴法术不可拼。
  - [ ] 重斧尸鬼 `/summon cataclysm:aptrgangr ~ ~ ~5`：巨斧横扫可拼；砸地与冲撞不可拼。
  - [ ] 深海蛮兵 `/summon cataclysm:deepling_brute ~ ~ ~5`：近战挥砍可拼；远程投掷三叉戟不可拼。
  - [ ] 皇家尸鬼 `/summon cataclysm:royal_draugr ~ ~ ~4`：走 `StrikeAfterSwing` 自动可拼。

---

## 5. Mowzie's Mobs 1.8.2 专项测试

### M1. 钢铁守护者 `mowziesmobs:ferrous_wroughtnaut`
召唤指令：`/summon mowziesmobs:ferrous_wroughtnaut ~ ~ ~6`
- [ ] **正面拼刀巨斧一/二/三连横扫**（`ATTACK_ANIMATION` / `ATTACK_TWICE_ANIMATION` / `ATTACK_THRICE_ANIMATION`）：即便正面无敌甲弹刀，拼刀仍成功免除高额斧击伤害。
- [ ] **巨斧竖劈**（`VERTICAL_ATTACK_ANIMATION`）：在劈下窗口（tick 21–27）正面拼刀免伤，随后趁斧头卡地绕背输出弱点。
- [ ] **重踏震波**（`STOMP_ATTACK_ANIMATION`）：**不可拼刀**。

### M2. 霜冻巨兽 `mowziesmobs:frostmaw`
召唤指令：`/summon mowziesmobs:frostmaw ~ ~ ~8`
- [ ] 单爪挥击（`SWIPE_ANIMATION`）与双爪连挥（`SWIPE_TWICE_ANIMATION`）**可拼刀**。
- [ ] 重砸（`SLAM_ANIMATION`）、冰霜吐息、冰球、咆哮 **不可拼刀**。

### M3. 乌姆武塔纳 & 伊洛科萨
- [ ] `/summon mowziesmobs:umvuthana_raptor ~ ~ ~5`：近战劈砍（`umvuthana_attack`）可拼，咆哮不可拼。
- [ ] `/summon mowziesmobs:elokosa_howler ~ ~ ~6`：爪击、二连斩、尾镰斩、飞扑斩可拼；尖啸不可拼。

---

## 6. 数据驱动热重载与配置项验证

### D1. 数据包增量覆盖 + `/reload` 测试
在存档 `datapacks/test_parry/data/test_parry/hollow_parry/attack_rules/ignis_override.json` 放入：
```json
{
  "entity": "cataclysm:ignis",
  "replace": false,
  "attacks": [
    {
      "id": "SHIELD_SMASH_ATTACK",
      "label": "Test Override: Enable Shield Smash Parry",
      "parryable": true,
      "windows": [
        { "start_tick": 28, "hit_tick": 34 }
      ]
    }
  ]
}
```
- [ ] 游戏内执行 `/reload`，日志输出 `Loaded 12 hollow_parry data-driven entity attack rule set(s)`（或包含新增实体数）。
- [ ] 此时焰魔盾击变为可拼刀，且其他刀砍招式规则仍然保留（`replace: false` 合并生效）。
- [ ] 删除该测试数据包并再次 `/reload`，恢复“盾击不可拼刀”。

### D2. 配置文件与 `neo_mod_menu` 游戏内配置界面验证
- [ ] **游戏内配置界面**：在安装 `neo_mod_menu`（或 NeoForge 原生 Mods 界面）中选中 **Hollow Parry**，点击配置按钮可打开服务端/客户端设置界面并实时保存（含中英文翻译与 Tooltip）。
- **服务端** `saves/<世界名>/serverconfig/hollow_parry-server.toml`：
  - [ ] `dealDamageOnDirectParry = false`：贴脸拼刀仅抵消攻击，不再对怪物造成伤害。
  - [ ] `horizontalRecoil = 0.0`：关闭水平后坐力（稳定之体手感）。
  - [ ] `showParryTelegraph = true`：可重新开启怪物进入拼刀窗口时的白色星芒提示（默认 `false`）。
  - [ ] `minAttackStrength = 1.0`：默认需蓄力满才能拼刀；冷却中不可拼刀。
- **客户端** `config/hollow_parry-client.toml`：
  - [ ] `enableClientHitstop = false`：关闭客户端画面定格，仅保留音效、刀光与免伤。
  - [ ] `enableTelegraphVfx = true`：客户端允许显示白色星芒与 `END_ROD` 前摇粒子提示（默认 `false`，需同时开启服务端 `showParryTelegraph`）。
  - [ ] `enableScreenFlash = false` / `cameraShakeIntensity = 0.0`：关闭屏幕白闪与镜头抖动。

---

## 7. 原生 NeoForge 事件与 KubeJS 7.2 集成验收

### E1. 原生 NeoForge 事件与公共 API（Java 模组开发）
- `ParryAttemptEvent`（`NeoForge.EVENT_BUS`，可取消）：拼刀提交前触发，可读取 `player` / `attacker` / `source`（`STRIKE_AFTER_SWING` 或 `ANIMATED_RULE`）/ `directHit` / `attackId` / `windowLabel` / `upcomingStreak`，并可动态修改 `pogo`、`dealDamageOnDirectHit`、`freezeMob`、`hitstopTicks`、`postFreezeInvulnTicks`、`clientHitstopDurationMs`、`horizontalRecoil`、`pogoBounceVelocity`、`mobKnockback`、`clashPoint`。取消时不会取消怪物攻击、不计连拼、不耗空挥冷却。
- `ParrySuccessEvent`（`NeoForge.EVENT_BUS`，不可取消）：拼刀成功并应用反馈后触发，适合发放 Buff、回血、回耐久、计分或反击。
- `ParryTelegraphEvent`（`NeoForge.EVENT_BUS`，可取消）：白光闪点提示发送前触发，取消可抑制提示包。
- `HollowParryAPI`：提供 `isPlayerParryInvulnerable`、`grantParryInvulnerability`、`getParryStreak`、`isMobHitstopFrozen`、`isValidParryWeapon`、`isMobParryable`、`getLoadedAttackRules`、`getEntityAttackRule`。

### E2. KubeJS 7.2 脚本测试（`kubejs/server_scripts/hollow_parry_test.js`）
```js
// 1) 拼刀尝试事件（可取消、可按实体 ID 定向过滤）
HollowParryEvents.parryAttempt('cataclysm:ignis', event => {
    // 示例：禁用焰魔刺击的直接伤害，但延长无敌帧与顿帧
    if (event.attackId === 'POKE_ATTACK') {
        event.setDealDamageOnDirectHit(false)
        event.setPostFreezeInvulnTicks(8)
        event.setClientHitstopDurationMs(220)
    }
    // 取消拼刀示例：event.cancel()
})

// 2) 拼刀成功事件（全局监听；event.source 为字符串，event.parrySource 为 ParrySource 枚举）
HollowParryEvents.parrySuccess(event => {
    event.player.tell(`拼刀成功! 来源=${event.source}, 攻击者=${event.attackerId}, 连拼=${event.parryStreak}`)
    if (event.parrySource === ParrySource.ANIMATED_RULE) {
        // 仅针对数据驱动动画招式（如灾变/Mowzie Boss）
    }
    // 读取/调用全局绑定工具（仅 server_scripts 可用）
    if (HollowParry.getParryStreak(event.player) >= 3) {
        HollowParry.grantParryInvulnerability(event.player, 10)
    }
})

// 3) 白光提示事件（可取消，按实体 ID 过滤）
HollowParryEvents.parryTelegraph('minecraft:zombie', event => {
    // 隐藏僵尸白光提示：event.cancel()
})
```
- [ ] 在安装 KubeJS 7.2 的环境下执行 `/reload`，日志无插件加载报错，且 `HollowParryEvents` 与 `HollowParry` / `ParrySource` 全局绑定可用。
- [ ] 在**未安装 KubeJS** 的环境下启动客户端与服务端，模组正常启动，无 `NoClassDefFoundError`。
- [ ] 取消 `parryAttempt` 时：僵尸/Boss 攻击正常结算，玩家连拼数与空挥攻击冷却不被消耗。
- [ ] 取消 `parryTelegraph` 时：目标生物进入拼刀窗口不再出现白色闪点，但仍可正常拼刀。

---

## 8. 联机与稳定性回归检查

- [ ] **多人联机**：玩家 A 拼刀时，只有玩家 A 画面短暂顿帧，玩家 B 画面流畅无卡顿，且 32 格内玩家 B 能听到清脆金属交击声并看到 3D 白色十字刀光。
- [ ] **存档切换**：退出世界再重新进入（或 `/reload`），无残留僵直怪物、无永久无敌帧泄漏、日志无 Mixin 或反射报错。
