# Hollow Parry (`hollow_parry`)

[中文](#中文简介) | [English](#english)

---

## 中文简介

适用于 **Minecraft 1.21.1 (NeoForge 21.1.267)** 的原创战斗模组，以 **[Strike After Swing](https://modrinth.com/mod/strike-after-swing)**（[CurseForge](https://www.curseforge.com/minecraft/mc-mods/strike-after-swing)）为前置，将《空洞骑士》（Hollow Knight）风格的**拼刀招架（Parry）**与**空中下劈弹反（Pogo）**机制引入 Minecraft。

### 主要功能
- **拼刀招架**：成功拼刀后提供 0.25s 无敌帧、干脆的顿帧冻结（hitstop）、刀锋碰撞特效/音效与水平击退。
- **空中下劈弹反（Pogo）**：支持在空中向下挥砍命中时弹起。

### 前置依赖
- `Minecraft 1.21.1`
- `NeoForge >= 21.1.267`
- `Strike After Swing`

### 构建方式
```powershell
.\gradlew.bat build
```

> 本地编译前请将 `StrikeAfterSwing-neoforge-1.21.1-1.0.5.jar` 放入 `libs/` 目录。

### 许可证
本项目采用 [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) 协议开源，详见 [LICENSE](LICENSE)。

---

## English

An original combat mod for **Minecraft 1.21.1 (NeoForge 21.1.267)** requiring **[Strike After Swing](https://modrinth.com/mod/strike-after-swing)** ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/strike-after-swing)), bringing **Hollow Knight**'s nail-clashing parry mechanic to Minecraft.

### Key Features
- **Nail-Clashing Parry**: Grants 0.25s i-frames, crisp hitstop freeze, blade clash VFX/SFX, and horizontal recoil on successful parry.
- **Airborne Down-Slash Pogo**: Supports pogo bouncing on airborne downward strikes.

### Dependencies
- `Minecraft 1.21.1`
- `NeoForge >= 21.1.267`
- `Strike After Swing`

### Build & Run
```powershell
.\gradlew.bat build
```

> Place `StrikeAfterSwing-neoforge-1.21.1-1.0.5.jar` into `libs/` before building locally.

### License
Licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/). See [LICENSE](LICENSE) for details.
