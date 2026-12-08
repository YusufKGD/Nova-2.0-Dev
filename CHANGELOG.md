# Changelog — Nova 2.0-Dev (Minecraft 26.3)

All notable changes and GitHub releases for **Nova 2.0-Dev** (`Paper / Purpur 26.3`, Java 25, Kotlin `2.4.21`).

---

## [v0.25.0-alpha.10-mc26.3-39d784d](https://github.com/YusufKGD/Nova-2.0-Dev/releases/tag/v0.25.0-alpha.10-mc26.3-39d784d) — 2026-12-09

**Commits:** `39d784d` (Nova 2.0-Dev) · `65c1a3f` (Nova-2.0-Addons / NovaShowcase `1.0.0`)  
**Verification:** `258/258` JUnit tests passing (`:nova:test`), `:nova:_oriMixin` verified, 0 Kotlin warnings.

### Block & Plant Behaviors
- **BerryBush (`Strawberry Bush`)**: Removed vanilla `sweet_berry_bush` stealing. Added `BerryBush.backingCategories(...)` mapping young/growing/mature stages onto `TRIPWIRE_ATTACHED` → `TRIPWIRE_UNATTACHED` → illegal `SUGAR_CANE` backing states, plus `BerryBushSlowdownManager` (smooth transient `MOVEMENT_SPEED` slowdown and movement-triggered prick damage matching vanilla `SweetBerryBushBlock`).
- **DirectionalAttached (Crystal Buds & Clusters)**: Replaced vanilla `*_amethyst_bud` / `amethyst_cluster` colliders in `DirectionalAttached` and `ShapedBackingPool` with zero-worldgen waterloggable progressive colliders (`pink_candle`, `heavy_core`, `dead_tube_coral`, `dead_brain_coral_wall_fan`, `waxed_weathered_lightning_rod`) so vanilla amethyst blocks remain untouched.
- **Signs & Hanging Signs**: Expanded `SignHostWood` to all 13 MC 26.3 wood types, added `editorWood` and opt-in `overwriteHostGuiTexture = false` so vanilla `warped_sign` / `warped_hanging_sign` models and editor GUI textures are never corrupted. `SignEditorManager` opens custom sign editors with `editorWood` and restores the real backing state + native text immediately on close.
- **Multiface (`Barnacles`)**: Switched off `resin_clump` to ONLY the 2 illegal unused `glow_lichen` states (`all 6 faces = false`, `waterlogged = false/true`, light emission `0`), matching vanilla `MultifaceBlock` ray-exit placement and replacement semantics (`NovaBlock.canBeReplaced`).
- **Sittable Furniture**: Switched seat mount from `ArmorStand` (`LivingEntity`) to `TextDisplay` (non-living) so sitting on chairs and sofas never displays vehicle/horse hearts on the player HUD.
- **TallCrop**: Added public synchronized `resolveBottomBlock`, `setAge`, and `wither` helpers so 2-block-tall crops shrink/wither cleanly across both halves together.

### Items & Tools
- **FishingRod (Hooking Enchant & Echo Rod)**: Normal right-click now reels ONLY the single bobber the player is looking at (promoting any remaining extra hook if primary is pulled), while **Shift + right-click** reels all active bobbers together. `FishingRod.autoReel` reels biting hooks one-by-one without disturbing other active bobbers.

### Resource Pack & WAILA
- **WAILA PUA Codepoints**: Fixed `WailaTask` to allocate Private Use Area (`0xE000..0xF8FF`) font codepoints via `CustomFontContent.addEntry(...)` instead of starting at ASCII `0`, eliminating missing tofu `[]` icons on vanilla blocks (`grass_block`, `birch_log`, etc.).
- **Synchronized Pack Rebuilds**: `ResourceGeneration.calculateResourcesHash()` now hashes `NOVA_JAR` and every addon JAR's bytes, `BlockStateContent.PreLoadAll` strips `.json` cleanly, `VanillaBlockModelOverrideTask` filters empty particle-only models, and `DisplayEntityModelProviderManager.reloadAllLoadedChunks()` refreshes active display models after pack builds.

---

## Previous Milestone Commits (2026-12-08)

- **`859e3f0`** — Fixed 4-way `+` wall center post logic (`Wall`), vanilla button/pressure-plate click volume & pitch and `BlockItemMixin` placement sounds (`SoundEngine`), and automatic Nova WAILA rendering via `WailaTask`.
- **`0d202db`** — Reworked custom boat visuals with analytical unit quaternions (`BoatGeometry`, `BoatDisplayManager`), fixed Creative-mode break sounds, and added waterloggable shoreline `DoublePlant` support.
- **`90e4589`** — Added real sign backing & editor GUI support (`Sign`, `HangingSign`, `SignGuiTask`), `TallCrop`, modular `Sofa` / `Sittable`, and multi-bobber fishing hooks (`FishingHookMixin`).
- **`2977df5`** — Added MC 26.3 `Shelf` (`ShelfTileEntity`), `Boat` / `ChestBoat`, `JukeboxSongBuilder`, and 16-angle signs.
- **`8d75ee6`** ([v0.25.0-alpha.10-mc26.3-8d75ee6](https://github.com/YusufKGD/Nova-2.0-Dev/releases/tag/v0.25.0-alpha.10-mc26.3-8d75ee6)) — Added buried occlusion culling, pack-time model face culling (`ModelFaceCullingTask`), `MultiBlock`, block particles, model-shaped break overlays, and vanilla item behaviors.
