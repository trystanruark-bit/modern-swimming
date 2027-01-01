# Modern Swimming & Crawling

A lightweight, zero-dependency Forge mod that faithfully backports **Minecraft 1.13+ Update Aquatic swimming** and **Minecraft 1.14+ crawling** mechanics to older versions of Minecraft.

## Features

- **1.13+ Update Aquatic Swimming**
  - Hold Sprint or double-tap `W` while submerged to start swimming.
  - Exact `0.9F` horizontal water drag, pitch-guided vertical propulsion (`0.085` diving / `0.06` ascending), smooth surface gliding, zero passive sinking gravity while swimming, Depth Strider compatibility, and 3D limb-swing animation when diving or surfacing vertically.
  - Wall collisions (`collidedHorizontally`) and holding Shift to descend underwater never prematurely cancel swimming.
  - Fixes legacy `Entity.handleWaterMovement()` bounding-box collapse on `0.6`-tall swimming players so flowing/shallow water doesn't randomly kick you back to standing.
- **1.14+ Crawling & Pose System**
  - **Standing:** `0.6 × 1.8` hitbox, `1.62` eye height
  - **Crouching:** `0.6 × 1.5` hitbox, `1.27` eye height (fits under 1.5-block slab gaps)
  - **Swimming / Crawling:** `0.6 × 0.6` hitbox, `0.4` eye height (fits under closed trapdoors, pistons, and through 1×1 tunnels)
  - Seamless water-to-land crawling transition when swimming into a 1×1 opening, with `0.3×` crawling speed and sprint prevention on land.
- **Animations, Smooth Camera & Multiplayer**
  - Smooth `swimAmount` interpolation (`0.09F`/tick) for prone body rotation and the 26-unit freestyle arm stroke & flutter kick animation across player skins and all armor pieces.
  - Smooth exponential camera eye-height interpolation (`0.5F`/tick) in both first-person and third-person views.
  - Full client/server synchronization via `EntityDataManager` — works in singleplayer and multiplayer.
- **Zero External Dependencies**
  - No MixinBooter or library mods required — just drop the JAR into your `mods/` folder.

## Installation

1. Install **Minecraft Forge** for your Minecraft version (currently **1.12.2**).
2. Download the latest JAR from [Releases](../../releases).
3. Place the JAR into your `.minecraft/mods/` folder (and server `mods/` folder for multiplayer).

## Building from Source

```bash
./gradlew build
```

The built mod JAR will be in `build/libs/`.

## License

MIT License — see [LICENSE](LICENSE).
