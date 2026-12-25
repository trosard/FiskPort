<p align="center">
  <img src="src/main/resources/fiskport-big.png" alt="FiskPort" width="560" />
</p>

<h3 align="center">Unofficial Minecraft 1.21.1 NeoForge Port of Fisk's Superheroes</h3>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-1.21.1-brightgreen" alt="Minecraft 1.21.1" />
  <img src="https://img.shields.io/badge/NeoForge-21.1.268-orange" alt="NeoForge 21.1.268" />
  <img src="https://img.shields.io/badge/Java-21-blue" alt="Java 21" />
  <img src="https://img.shields.io/badge/Version-2.4.0--r25-purple" alt="Version 2.4.0-r25" />
</p>

> [!IMPORTANT]
> **Unofficial Port Disclaimer**
> **FiskPort** is an **unofficial community port** of **Fisk's Superheroes (v2.4.0)**, originally created by **FiskFille** for Minecraft 1.7.10, ported to **Minecraft 1.21.1 (NeoForge 21.1.268)**.
> This project is not affiliated with, endorsed by, or maintained by FiskFille. All rights to the original mod concept, designs, and built-in assets belong to **FiskFille**.

---

## Features

- **HeroPack Runtime (`mod_id: fiskheroes`):** Preserves the `fiskheroes` namespace for compatibility with existing 1.7.10 HeroPack `.zip` files placed in `<gameDir>/fiskheroes/` (tested with 8 packs, 322 heroes / 578 iterations, 408 powers).
- **64×64 Dual-Layer Suit Rendering:** Full suit layers, emissive light overlays, dynamic `.tx.json` textures, authentic pixel-art armor icons, and vanilla outer-layer skin / cape hiding while suited.
- **Tabula v2 & v5 3D Models:** Full Blaze3D loader for both Tabula v2 (`cubes`/`cubeGroups`) and Tabula v5 (`parts`/`boxes`) `.tbl` models with nested part indexing and delta-based FSK animation support.
- **3D FiskTag Weapons & Captain America's Shield:** Evaluates `renderers/fisktag/weapons/*.js` scripts for 3D held weapons (Mjölnir, Stormbreaker, Double-Edged Sword, firearms, etc.), auto-crops 32×32 quadrant inventory icons, and renders Captain America's curved 3D vibranium shield.
- **FSK Skeletal Animations & First-Person Suit Arms:** Compiles and runs `.fsk` / `.anim.json` scripts (flight, hovering, aiming, blocking, web-swinging) plus suited first-person arms (`RenderArmEvent`) with overlays and shields.
- **Real 4 TPS Slow Motion:** Uses Minecraft 1.21.1's native `ServerTickRateManager` to slow world tickrate to **4 TPS (5× slower)** when active, paired with pitch-shifted slow-motion audio and instant `InputEvent.Key` responsiveness.
- **Speedster Lightning Trails:** Colored dynamic lightning trails per speedster suit.
- **Suit Database & Fabricators:** Crisp, regular equilateral hexagonal Suit Database tree (`HeroTreeScreen`), Suit Data Drive download screen, and 2-block **Suit Fabricator** & **Cosmic Suit Fabricator** capsules with animated scanning lasers.
- **Radial Wheels & HUD:** Blooming Spell Wheel + W/A/S/D spell sequence minigame, 3D-tilted Utility Belt / Web Shooter wheel, Weapon Wheel, circular crosshair charge ring, and context-aware keybind list.

---

## Installation

1. Install **Minecraft 1.21.1** with **NeoForge 21.1+** and **Java 21**.
2. Download the latest JAR (`fiskport-neoforge-1.21.1-2.4.0-r25.jar`) from the [Releases](https://github.com/trosard/FiskPort/releases) page.
3. Place the JAR into your instance's `mods/` folder.
4. *(Optional)* Place compatible HeroPack `.zip` files into `<gameDir>/fiskheroes/` (do not unzip them into `mods/`).

> [!NOTE]
> External HeroPack `.zip` files are **not** bundled in this repository or release.

---

## Building from Source

Requires **Java 21 (JDK 21)**.

```bash
./gradlew build
```

The built mod JAR will be written to `build/libs/fiskport-neoforge-1.21.1-<version>.jar`.

To launch a dev client:

```bash
./gradlew runClient
```

---

## Contributors & Credits

- **FiskFille** — Original creator of *Fisk's Superheroes* (Minecraft 1.7.10)
- **[@trosard](https://github.com/trosard)** — Project owner, testing, QA, branding & release maintenance
- **Antigravity (Google DeepMind)** — AI engineering contributor (decompilation analysis, 1.7.10 → 1.21.1 NeoForge port implementation, Blaze3D/Tabula/FSK/HeroPack engine & bug fixes)

---

## License / Rights

This is an unofficial port of **Fisk's Superheroes** (All Rights Reserved by FiskFille). Please do not redistribute original assets commercially or present this port as an official release.
