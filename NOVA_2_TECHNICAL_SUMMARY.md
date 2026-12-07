# Nova 2.0 Engineering Technical Summary & Audit Report

**Target Platform:** Paper / Purpur `26.3` (`io.papermc.paper:dev-bundle:26.3.build.273-stable`), Kotlin `2.4.21`, JDK `25`, Origami Mixin/AccessWidener  
**Build & Test Status:** `177/177` JUnit tests passing (`:nova:test`), Origami Mixin verification passing (`:nova:_oriMixin`), `Nova-0.25.0-alpha.10+MC-26.3.jar`, `NovaShowcase`, and `DelightAddons` (`farmersdelight`, `rusticdelight`, `brewinandchewin`) compiled and packaged cleanly.

This document summarizes everything implemented across the new Nova 2.0 block, fluid, lighting, display-entity, projectile, and trident subsystems—**including a candid audit of known limitations, unverified runtime paths, and areas that merit manual review/playtesting**.

---

## 1. Architecture Overview

| Subsystem | Key Modules / Packages | Purpose |
|---|---|---|
| **Block Behavior Library** | `nova/.../world/block/behavior/` | 38+ reusable vanilla-faithful block & plant behaviors + `CompositeBlockBehavior` + `PlaceOnLiquid` item behavior |
| **Block State Properties** | `nova/.../world/block/state/property/DefaultBlockStateProperties.kt` | Native NMS-backed properties (`STAIRS_SHAPE`, `SLAB_TYPE`, `DOOR_HINGE`, `DOUBLE_BLOCK_HALF`, `ATTACH_FACE`, `WALL_*`, `AGE_1/2/3/4/5/7/15/25`, `STAGE`, `DISTANCE`, `PERSISTENT`, `HANGING`, `LIT`, `OPEN`, `IN_WALL`, `BERRIES`, `SNOWY`, `NORTH/EAST/SOUTH/WEST/UP/DOWN`, `PICKLES`, `CANDLES`, `EGGS`, `FLOWER_AMOUNT`, `LAYERS`, `BITES`) |
| **Vanilla Interop Mixins** | `nova/.../mixin/block/{stairs,fencegate,pane,fluid,sound}/` | Bidirectional vanilla connectivity (`StairBlockMixin`, `FenceBlockMixin`, `WallBlockMixin`, `IronBarsBlockMixin`), per-face fluid occlusion (`FlowingFluidMixin`), and overridden-sound player inclusion (`ServerLevelMixin`) |
| **Hybrid Per-State Backing** | `BlockModelLayout.Hybrid`, `NovaBlockBuilder.hybridBacked`, `BlockModelTask`, `VanillaBlockModelOverrideTask` | Mixes native `StateBacked` (`NOTE_BLOCK` smooth lighting + AO) for full-cube states (e.g. `Slab.isDouble`) with `EntityBacked` for partial states on the same block |
| **Fluid Flow Defaults** | `BlockBehavior.defaultFluidFlowMode`, `AbstractNovaBlockBuilder`, `FlowingFluidMixin`, `NovaBlock` | Automatic waterlogged outgoing flow & plant wash-away behavior matching vanilla |
| **Display-Entity Latency & Lighting** | `nova-packet-entity/.../PacketEntityManager.kt`, `DisplayEntityModelProvider.kt`, `DisplayEntityModelProviderManager.kt` | Event-driven sub-millisecond display updates + neighbor light sampling fallback for solid `entityBacked` blocks |
| **General-Purpose Projectile Engine** | `nova/.../world/entity/projectile/`, `nova/.../world/item/behavior/ProjectileBehavior.kt`, `nova-network` | Wire-level `ItemDisplay` packet rewriting, native physics/enchantment retention, configurable flight physics, callbacks, trails, and sounds |
| **Custom Trident System** | `nova/.../world/item/behavior/Trident.kt`, `ItemModelDefinitionBuilder.tridentModel(...)` | Native `ThrownTrident` charging/throwing/Loyalty/Riptide/Channeling/Impaling + 3-state client item model |
| **Model & Resource Helpers** | `BlockModelSelectorScope.kt`, `ItemModelSelectorScope.kt`, `ModelBuilder.kt` | Stairs/Slab/Pillar/Cross/Crop model helpers, stair inventory model helper, UV-lock geometry baking for display entities |
| **Example Addon** | `example-addon/` (`NovaShowcase`) | Standalone Paper addon exercising Palm wood set (including strippable logs), Topaz ores/wall/tools, Topaz Trident, and Throwing Pebble |

---

## 2. Detailed Implementation Breakdown

### 2.1 Block Behavior Library (`nova/src/main/kotlin/xyz/xenondevs/nova/world/block/behavior/`)

#### Structural & Building Bases
- **`Stairs.kt`**: Full vanilla placement (`HALF` from click face + click Y, horizontal `FACING`), automatic `STRAIGHT` / `INNER_LEFT` / `INNER_RIGHT` / `OUTER_LEFT` / `OUTER_RIGHT` corner calculation, bidirectional interop with vanilla `StairBlock` (paired with `StairBlockMixin.java`), `WATERLOG_OUT`, default collider `WAXED_WEATHERED_CUT_COPPER_STAIRS`.
- **`Slab.kt`**: `BOTTOM` / `TOP` placement, in-place merging into `DOUBLE` via `canBeReplaced` (including clicking an adjacent block face into a single slab), `canPlaceLiquid = false` on `DOUBLE`, extra drop on breaking `DOUBLE`, `WATERLOG_OUT` for single / `BLOCK` for double, `Slab.isDouble` predicate for `NovaBlockBuilder.hybridBacked(...)` (giving double slabs native `NOTE_BLOCK` smooth lighting + AO), default collider `WAXED_WEATHERED_CUT_COPPER_SLAB` for single and `BARRIER` for double.
- **`Fence.kt`**: 4-way connectivity to sturdy faces, matching wooden/non-wooden fences, and perpendicular fence gates (`FenceBlockMixin.java` adds reverse vanilla connectivity), mob leashing via `LeadItem.bindPlayerMobs`, `WATERLOG_OUT`, default collider `WARPED_FENCE`.
- **`Wall.kt`**: `NONE` / `LOW` / `TALL` wall arms based on overhead collision face coverage, vanilla center post (`UP`) raising/lowering logic, connects to walls, iron bars/panes, sturdy faces, and fence gates (`WallBlockMixin.java` adds reverse vanilla connectivity for both fence gates and Nova panes), `WATERLOG_OUT`, default collider `PRISMARINE_WALL`.
- **`FenceGate.kt`**: `IN_WALL` lowering next to walls, hand-opening away from player, redstone toggling with `BlockRedstoneEvent`, collider-aware sound override integration (`SoundEngine.shouldExcludeInteractingPlayer` + `SoundOverridesContent`), default collider `MANGROVE_FENCE_GATE`.
- **`Door.kt`**: Two-block placement headroom & sturdy-floor validation, vanilla hinge calculation (solid neighbor bias, double-door pairing, click quadrant), upper/lower half synchronization, clean upper-half breaking without duplicate drops, hand + redstone toggling, sound-override aware sound playback, default collider `IRON_DOOR`.
- **`Trapdoor.kt`**: Face/click-Y placement, hand + redstone toggling, `WATERLOG_OUT`, sound-override aware sound playback, default collider `IRON_TRAPDOOR`.
- **`Pillar.kt`**: 3-axis (`X`, `Y`, `Z`) log/column orientation from clicked face.
- **`Strippable.kt`**: Configurable axe right-click conversion (`canStrip`, `preserveProperties`, `damageTool`, `fireChangeEvent`) to a target `RegistryEntry.Paper<BlockType>`. Default `isAxe` detects `minecraft:axes`, `DataComponents.BLOCK_TRANSFORMER` (`BlockTransformers.AXE`), Nova's `Stripping` behavior, and `#minecraft:mineable/axe` rules in `DataComponents.TOOL` (so custom axes without `minecraft:axes` work seamlessly). Fires `EntityChangeBlockEvent`, copies shared properties, damages tool in survival, plays `stripSound`.
- **`Pane.kt`**: Configurable 4-way glass pane / iron bar connectivity (`connectToVanillaPanes`, `connectToWalls`, `connectToCustomPanes`), bidirectional vanilla interop via `IronBarsBlockMixin` and `WallBlockMixin`, `WATERLOG_OUT`, default collider `LIGHT_GRAY_STAINED_GLASS_PANE`.
- **`Ladder.kt`**: Horizontal sturdy-wall attachment, `minecraft:climbable` tag, `WATERLOG_OUT`, default collider `LADDER`.
- **`Lantern.kt`**: Floor or ceiling (`HANGING`) center-support attachment, `WATERLOG_OUT`, default collider `SOUL_LANTERN`.
- **`Carpet.kt`**: Non-air support check beneath, `minecraft:wool_carpets` tag, default collider `GRAY_CARPET`.
- **`FaceAttached.kt`**: Reusable floor/wall/ceiling sturdy-surface attachment base.

#### Redstone Bases
- **`Button.kt`** (extends `FaceAttached`): Wooden (30t, arrow-activatable) & `Button.STONE` (20t) presets, weak + directional strong redstone signal (15), scheduled tick release, collider-aware sound override integration (`SoundEngine.shouldExcludeInteractingPlayer` + `SoundOverridesContent` so stone/custom sounds work even on the default mangrove collider), default collider `MANGROVE_BUTTON`.
- **`PressurePlate.kt`**: Wooden (`Sensitivity.EVERYTHING`) & `PressurePlate.STONE` (`Sensitivity.MOBS`) presets, entity AABB trigger + scheduled tick release, weak + downward direct redstone signal (15), default collider `POLISHED_BLACKSTONE_PRESSURE_PLATE`.
- **`RedstoneLamp.kt`**: `LIT` property, instant turn-on when indirectly powered, 4-tick delayed turn-off via scheduled tick.

#### Farming, Aquatic, Growing & Surface Plants
- **`Bush.kt`**: Configurable soil tags/blocks (`allowedSoilTags`, `allowedSoilBlocks`, `requireFarmland`, `blacklistMode`, `customSoilCheck`, `stackable`/`maxStackHeight`), neighbor-break when soil is removed, `FluidFlowMode.BREAK`, default collider `FERN`.
- **`DoublePlant.kt`** (extends `Bush`): 2-block-tall plant (`DOUBLE_BLOCK_HALF`), headroom & soil validation, optional `bonemealClone`, synchronized cleanup without duplicate drops.
- **`MultiHighBlock.kt`**: Arbitrary N-block-tall (`height >= 2`) plants/columns with integer part indexing, headroom validation, and synchronized column cleanup.
- **`WaterPlant.kt`** & **`DoubleWaterPlant.kt`**: Strictly underwater short & tall aquatic plants (Seagrass / Tall Seagrass) with `getFixedFluid = Fluid.WATER` (zero air pockets), full water source placement/survival, optional `bonemealGrowInto` short→tall upgrade (`BlockGrowEvent`), and water-restoring cleanup.
- **`FloatingPlant.kt`** + **`PlaceOnLiquid.kt`** (item behavior): Floating water/ice/lava surface plants (Lily Pad / Water Lotus / Magma Lotus) with direct fluid-surface ray-trace placement (`FluidCollisionMode.SOURCE_ONLY`).
- **`NearLiquid.kt`**: Requires adjacent water/ice/lava at configurable relative offsets (defaulting to the 4 cardinal neighbors below, matching Sugar Cane / Flame Cane) with `stackable` upper-stalk support.
- **`VerticalCrop.kt`**: Block-by-block vertical growing columns (`UP` or `DOWN`, Sugar Cane / Cactus / Bamboo / Flame Cane / Reed) with `ageProperty`, `maxHeight`, fractional `growSpeed`, `BlockGrowEvent`, optional `bonemealGrow`, and optional `contactDamage`.
- **`GrowingPlantHead`** & **`GrowingPlantBody`** (`GrowingPlant.kt`): Bidirectional (`UP`/`DOWN`) head+body vines & kelp (`underwaterOnly` mode for Kelp, `BERRIES` + right-click harvest + `GROW_STEM`/`GROW_BERRIES` bonemeal for Cave Vines / Glow Berries, automatic Head↔Body conversion, optional `minecraft:climbable`).
- **`Stem`** & **`AttachedStem`** (`Stem.kt`): Vanilla Melon/Pumpkin/Hami Melon stem lifecycle (grows `0..7` with farmland speed + bonemeal, spawns adjacent fruit block on valid soil with `BlockGrowEvent`, converts into facing `AttachedStem`, reverts to mature `Stem` when fruit is harvested).
- **`Crop.kt`** (extends `Bush`): Lazy `ageProperty` (default `AGE_7`, bootstrap-safe), vanilla 3×3 farmland moisture + crowding growth speed formula, random-tick growth, bone meal fertilization, `BlockGrowEvent`, optional `harvestOnRightClick` + `replantAge`.
- **`BerryBush.kt`** (extends `Crop`): Sweet Berry / Magma Bush with entity slowdown, movement-triggered thorn/burn damage (with `exemptEntityTypes`), and repeated right-click berry harvesting.
- **`Sapling.kt`** (extends `Bush`): 2-stage `STAGE` (`0..1`), random-tick & bonemeal, `BlockGrowEvent` + `StructureGrowEvent`, `Sapling.ofCustomTree` (`TreeBuilder`), `Sapling.ofTreeType`.
- **`Leaves.kt`**: `DISTANCE` (`1..7`), `PERSISTENT`, `WATERLOGGED`, 1-tick scheduled distance recalculation, random-tick decay with `LeavesDecayEvent` & `decayDrops`, `Leaves.withDrops`/`withLazyDrops` with vanilla Fortune scaling + vanilla/custom shears & Silk Touch self-drops.
- **`Multiface.kt`**: 4-horizontal or 6-face clinging plants (Vines, Glow Lichen, Sculk Vein) supporting in-place multi-face addition, bonemeal & random-tick spreading (`BlockSpreadEvent`), optional `climbable` & waterlogging.
- **`Hanging.kt`**: Ceiling-anchored hanging plants (Hanging Roots, Spore Blossom, Hanging Moss) with optional downward stacking.

#### Interactive, Environmental & Block-Based Seating Bases
- **`DirectionalAttached.kt`**: 6-face (`FACING_CARTESIAN`) or 4-wall (`FACING_HORIZONTAL`) sturdy attachment with host tag/block filtering and optional waterlogging (Amethyst Clusters, Cocoa, Wall Torches).
- **`Stackable.kt`**: Multi-count ground stacking (Pebbles 1–3, Mushrooms 1–3, Candles/Pickles/Petals/Eggs 1–4) via `canBeReplaced` + count-multiplied drops.
- **`SpreadingSoil.kt`** & **`Snowy.kt`**: Grass/Mycelium/Nylium random-tick spreading (`BlockSpreadEvent`), suffocation decay (`BlockFadeEvent`), and `#minecraft:snow` top tracking.
- **`Budding.kt`**: Amethyst-style 6-face directional bud spawning & stage progression (`BlockSpreadEvent` / `BlockGrowEvent`, automatic waterlogging).
- **`LiquidSolidifiable.kt`**: Concrete Powder / Gunpowder Block hardening on water/lava contact (placement, neighbor change, and `Gravity` landing) with `BlockFormEvent`.
- **`AgeableTransform.kt`**: Random-tick stage progression (Copper oxidation / weathering) with property preservation, `BlockFormEvent`, honeycomb waxing, and axe scraping.
- **`Toggleable.kt`**: Right-click and/or redstone-pulse `LIT` toggling (Table Lamps, Candelabrums, Lanterns, Copper Bulbs).
- **`Bouncy.kt`**: Slime/trampoline/cushion fall-damage scaling, bounce launch, and optional sticky walking via `BlockBehavior.handleFallOn` & `handleStepOn`.
- **`ExperienceDrops.kt`**: Configurable `IntRange` XP orb drops respecting Silk Touch (custom ores).
- **`Sittable.kt`** & **`Sofa.kt`**: 100% genuine block-based seating and modular auto-corner sofas on real `NovaBlock`s (normal hardness, mining, colliders, drops—no entity-only furniture hacks) with automatic seat entity lifecycle cleanup.
- **`Sign.kt`** (`Sign`, `HangingSign`, `SignTextLayout`, `SignFaceLayout`) + **`SignTileEntity.kt`** + **`SignEditorManager.kt`**: First-class vanilla-parity Standing/Wall Signs and Ceiling/Wall Hanging Signs. Supports native Minecraft `SignEditScreen` / `HangingSignEditScreen` on placement and right-click (via temporary client-only vanilla sign block state + pre-populated `SignBlockEntity` data packet, firing Bukkit's `SignChangeEvent`), double-sided 4-line persisted text rendered via zero-tick reactive `PacketTextDisplay` entities (zero entities on blank sides), honeycomb waxing, 16 vanilla dyes, Glow Ink / Ink Sac, waterlogging, and zero-worldgen `ShapedBackingPool.SIGN` / `ShapedBackingPool.HANGING_SIGN` colliders.

#### Composition & Shape Hooks
- **`CompositeBlockBehavior`** (in `BlockBehavior.kt`): Bundles multiple `BlockBehavior`s into one reusable unit (including `defaultFluidFlowMode` delegation).
- **`BlockShapeProvider`** (`nova/.../world/block/BlockShapeProvider.kt`): Allows behaviors to supply custom `Boxes` or `FromBlockData` collision/outline shapes independently of the model provider.
- **Bootstrap safety**: Every `collider(...)` factory takes a lazy `RegistryEntry.Paper<BlockType>` (`BlockTypeEntries.*`) and `Crop` takes `() -> IntProperty` so calling them during `InitStage.PRE_PACK` never triggers premature `BuiltInRegistries` or `BlockStateProperties` initialization.

---

### 2.2 Mixins & Access Wideners

#### Mixins Added / Modified (`nova/src/main/resources/nova.mixins.json`)
1. **`block.stairs.StairBlockMixin`** (`StairBlock`): Makes vanilla stairs recognize custom Nova stairs (via `BlockTags.STAIRS` + horizontal facing / half properties) so vanilla stairs form inner/outer corners with Nova stairs.
2. **`block.fencegate.FenceBlockMixin`** (`FenceBlock`): Makes vanilla fences connect to custom Nova fence gates oriented perpendicularly.
3. **`block.fencegate.WallBlockMixin`** (`WallBlock`): Makes vanilla walls connect to both custom Nova fence gates (oriented perpendicularly) and custom Nova `Pane` blocks.
4. **`block.pane.IronBarsBlockMixin`** (`IronBarsBlock`): Makes vanilla glass panes and iron bars connect to custom Nova `Pane` blocks via `Pane.isConnectablePane(state)`.
5. **`block.fluid.FlowingFluidMixin`** (`FlowingFluid` — modified): Updated `nova$getFluidOcclusionShape` so when `source && mode.allowsOutgoingFlow`, non-full blocks return `state.getCollisionShape(level, pos)` instead of `Shapes.empty()`. Water now exits open faces of stairs/slabs/trapdoors/fences/walls/ladders/panes/lanterns/leaves while remaining blocked by solid stair backs/bottoms and closed trapdoor faces. Full-block colliders with explicit `WATERLOG_OUT` fall back to `Shapes.empty()`.
6. **`block.sound.ServerLevelMixin`** (`ServerLevel` — modified): Added `@ModifyVariable` on `playSeededSound` to clear `except` when `SoundEngine.overridesSound(sound)` is `true`, ensuring genuine vanilla fence gates, buttons, doors, and trapdoors whose interaction sounds were silenced in `SoundOverridesContent` still replay their `nova:` sound to the clicking player.

#### Access Wideners Added (`nova/src/main/resources/nova.accesswidener`)
- `accessible/mutable field net/minecraft/server/level/ServerEntity updateInterval` — allows `ProjectileManager` to switch tracked custom projectiles to `UpdateInterval.periodic(1)` in flight and `UpdateInterval.NEVER` when stationary in ground.
- `accessible field net/minecraft/world/entity/Display DATA_*` (`TRANSFORMATION_INTERPOLATION_*`, `TRANSLATION`, `SCALE`, `LEFT_ROTATION`, `RIGHT_ROTATION`, `BILLBOARD_RENDER_CONSTRAINTS`, `VIEW_RANGE`) and `Display$ItemDisplay DATA_ITEM_STACK_ID / DATA_ITEM_DISPLAY_ID` — builds native `ClientboundSetEntityDataPacket` entries without reflection.
- `accessible field net/minecraft/world/level/block/{FenceGateBlock,ButtonBlock,TrapDoorBlock} type` — lets `SoundOverridesContent` and `SoundEngine` inspect collider interaction sounds (`fenceGateOpen`/`Close`, `buttonClickOn`/`Off`, `trapdoorOpen`/`Close`) without reflection.

---

### 2.3 Display-Entity Latency & Solid-Block Lighting

- **Sub-millisecond display entity dispatch (`PacketEntityManager.kt`)**: Replaced `Thread.sleep(50)` in the per-world worker thread with `LockSupport.parkNanos(50_000_000L)` and `LockSupport.unpark(workerThread)` on every `queueUpdate`, `queueViewChange`, and `shutdown`. Eliminated the 0–50 ms visual lag between block state updates and display entity spawns/updates.
- **Neighbor light sampling (`DisplayEntityModelProvider.kt`, `DisplayEntityModelProviderManager.kt`, `NovaBlock.kt`)**:
  - Replaced the broken `info.collider.material.requiresLight` check (which inspected `BlockType.defaultBlockState()` rather than the actual state, missing `SlabBlock[type=double]`, and hardcoded `Brightness(15, 15)` fullbright).
  - Now checks `clientsideBlockState.isSolidRender || clientsideBlockState.lightDampening > 0 || clientsideBlockState.isCollisionShapeFullBlock(...)` and samples the maximum `(blockLight, skyLight)` of the block and its 6 adjacent neighbors on the server main thread.
  - Also refreshes neighbor brightness 1 tick after adjacent block changes in `NovaBlock.updateShape` (after Starlight completes light propagation).
- **UV-lock geometry baking (`ModelBuilder.kt`)**: `buildDisplayEntity` detects `RotationTransform` with `uvLock = true` (`requiresGeometryBaking()`) and bakes geometry via `buildScaled(context)` instead of attempting matrix rotation (which threw `UnsupportedOperationException`).

---

### 2.4 Projectile Engine & Custom Trident System

- **Core classes**:
  - `CustomProjectile.kt`: `ProjectileType` (11 native types), `ProjectileDisplay` (`trident(...)` default `scale = (1, 1, 1)`, `viewRange = 1.5f`, `ofItem(RegistryEntry.Paper<ItemType>)`), `ProjectileSounds`, `ProjectileTrail`, `ProjectileEvents`, `ProjectileMeta` + Kotlin DSL (`projectileMeta { ... }`).
  - `ProjectileManager.kt`: Tracks active custom projectiles across launch, `EntityAddToWorldEvent`, chunk load/unload, portal, hit, pickup, and removal; persists item stack via PDC when the projectile type lacks native item storage; tunes `ServerEntity.updateInterval`; detects Loyalty return (`ThrownTrident.clientSideReturnTridentTickCount > 0`); spawns trails & water bubbles.
  - `ProjectilePacketHandler.kt`: Intercepts `ClientboundAddEntityPacket`, `ClientboundSetEntityDataPacket`, `ClientboundEntityPositionSyncPacket`, `ClientboundMoveEntityPacket.PosRot`, `ClientboundMoveEntityPacket.Rot`, and `ClientboundTeleportEntityPacket` via `nova-network` to render tracked projectiles client-side as `EntityTypes.ITEM_DISPLAY` while keeping 100% native server physics/hitboxes/enchantments.
  - `PacketHandler.kt` (`nova-network`): Fixed `injectOutgoing(msg, promise)` to default `promise ?: ctx.voidPromise()` (and null-check pipeline context), fixing a silent Netty `NullPointerException("promise")` that dropped initial `ItemDisplay` metadata whenever `ServerEntity.sendPairingData` omitted `SetEntityData` (e.g., unenchanted `ThrownTrident`).
  - `ClientboundEntityPositionSyncPacketEvent.kt` (`nova-network`): Added handwritten packet event for MC 26.3's `PositionPath`-based position sync packet.
- **Vanilla-default configurable physics (`ProjectileMeta`)**:
  - Defaults match vanilla Minecraft exactly (`velocityMultiplier = 1.0f`, `gravity = null`, `gravityScale = 1.0f`, `acceleration = 1.0f`, `waterDragMultiplier = 1.0f`, `maxSpeed = null`).
  - For a `Trident`, default launch speed is vanilla `2.5` blocks/tick, gravity `0.05`, air/water inertia `0.99`.
  - Addons can tune any of those parameters per item. Physics deltas skip `ageTicks == 1` because Bukkit scheduler ticks run before `ServerLevel` entity ticks.
- **`Trident.kt` + `ItemModelDefinitionBuilder.tridentModel(...)`**:
  - Delegates release/riptide/loyalty/channeling/impaling/durability directly to vanilla `TridentItem.releaseUsing` while preserving Nova item identity (`pickupItemStack`) and client-side `ItemType.TRIDENT` charging animation.
  - `NovaShowcase`'s `TOPAZ_TRIDENT` uses vanilla physics defaults and `scale = Vector3f(2.0f, 2.0f, 2.0f)` because `topaz_trident_in_hand.json` is modeled at 0.5× vanilla trident dimensions (matching its own `thirdperson_righthand: [2, 2, 2]`).

---

## 3. Honest Audit: Known Limitations, Unverified Paths & Potential Pitfalls

Use this checklist when auditing the code or testing on a live server:

### A. Verified vs. Unverified Coverage
- **Verified in unit tests (`177/177` passing)**: Pure placement/shape math (`Stairs`, `Slab`, `Wall`, `FenceGate`, `Door`, `Trapdoor`, `FaceAttached`, `Button`, `PressurePlate`, `Pillar`, `Ladder`, `Sign`/`HangingSign` front-back side detection, text yaw, layouts, and `SignTileEntity` formatting, `Crop` growth speed, `Leaves` distance/decay/Fortune loot rolls, `FloatingPlant` surface rules, `VerticalCrop` age progression, `Stackable` drops, `Bouncy` bounce velocity, `ExperienceDrops` rolls, `Sittable` seat rotation, `Sofa` corner shapes, `MultiHighBlock` part validation), bootstrap-safety of all 40+ collider/behavior factories without NMS bootstrap, `ProjectileMeta` DSL & `clampPitch`, `ModelBuilder` UV-lock display entity baking, and `BlockModelTask` blockstate merging.
- **Verified by Origami Mixin task (`:nova:_oriMixin`)**: All Mixin descriptors, targets, and MixinExtras expressions (including `IronBarsBlockMixin`, `WallBlockMixin`, and `ServerLevelMixin.includePlayerForOverriddenSound`) apply cleanly against Paper `26.3.build.273-stable`.
- **Previously playtested on Purpur 26.3**: Palm wood set (`Planks`, `Log`, `Stairs`, `Slab`, `Fence`, `FenceGate`, `Door`, `Trapdoor`, `Button`, `PressurePlate`), `Deepslate Topaz Wall`, `Topaz Trident`, `Throwing Pebble`.
- **NOT YET playtested in-game (new in latest rounds)**:
  - `Bush`, `Crop`, `Sapling`, `Leaves` (with decay drops), `Strippable` (custom axes & `EntityChangeBlockEvent`), `Pane` (`IronBarsBlockMixin` + `WallBlockMixin`), `Lantern`, `Carpet`, `RedstoneLamp`, `DoublePlant`.
  - `hybridBacked` double-slab state transitions (`PALM_SLAB[type=bottom/top]` <-> `NOTE_BLOCK` double slab) and interaction sound override playback on `FenceGate`/`Button` (both custom non-wood sounds and genuine vanilla mangrove/oak gates & buttons).
  - `acceleration` / `waterDragMultiplier` / `maxSpeed` physics modifiers on `ProjectileManager`.

### B. Known Limitations & Edge Cases to Review

1. **Hybrid Backing vs. Pure Entity-Backed Solid Blocks (`BlockModelLayout.Hybrid` / `DisplayEntityModelProvider.kt`)**
   - **Resolved for slabs & mixed blocks**: `NovaBlockBuilder.hybridBacked(...)` (used by `NovaShowcase`'s `PALM_SLAB` with `Slab.isDouble`) assigns full-cube states to real `NOTE_BLOCK` backing states—giving **native smooth lighting, Ambient Occlusion (AO), instant client light updates at any distance, and zero display entities**—while partial states (`bottom`/`top`) remain entity-backed.
   - **Remaining caveat for pure `entityBacked` full-cube blocks**: If an addon deliberately uses `entityBacked` (not `hybridBacked` or `stateBacked`) on an opaque full-cube block, its fallback neighbor light sampling (`DisplayEntityModelProvider`) only refreshes on immediate neighbor changes (`NovaBlock.updateShape`) and lacks per-vertex AO.

2. **Erased Vanilla Collider Blocks (`VanillaBlockModelOverrideTask`)**
   - `Crop.collider()` defaults to `POTATOES`, `Bush` to `FERN`, `Sapling` to `JUNGLE_SAPLING`, `Leaves` to `AZALEA_LEAVES`, `Pane` to `LIGHT_GRAY_STAINED_GLASS_PANE`, `Lantern` to `SOUL_LANTERN`, `Carpet` to `GRAY_CARPET`. Any vanilla block state selected by `eraseSelectedVanillaModels = true` is converted into display entities by `VanillaBlockModelOverrideTask` (note: with `hybridBacked`, `stateBacked` states like double slabs are *skipped* so vanilla double slabs remain chunk-meshed).

3. **`Sapling` Tree Generation & Vanilla `World.generateTree`**
   - `Sapling.ofCustomTree(...)` collects every planned trunk/leaf `BlockState` into a complete `StructureGrowEvent` before mutating the world.
   - `Sapling.ofTreeType(TreeType)` and raw 3-arg `Sapling(...)` callbacks fire a pre-check `StructureGrowEvent` containing the sapling's own `BlockState` before invoking Bukkit's `World.generateTree(...)` (so WorldGuard/protection plugins can cancel growth, though `World.generateTree` itself does not enumerate generated log/leaf states into the event beforehand).
   - Programmatically placed `Leaves` (e.g., from a custom `Sapling` tree builder using `defaultBlockState`) start with `PERSISTENT = false` and `DISTANCE = 7`, so tree builders should set `DISTANCE` (or trigger neighbor updates) so leaves stay attached to logs.

4. **Projectile Engine Edge Cases**
   - **Vanilla trident vs. custom trident scale**: `ProjectileDisplay.trident()` defaults to `scale = (1, 1, 1)` (neutral 1:1), while `topaz_trident_in_hand.json` needs `scale = (2, 2, 2)` because its model geometry is half-scale.
   - **Physics approximation in `ProjectileManager.tickProjectiles()`**: `gravityScale`, `acceleration`, and `waterDragMultiplier` adjust `deltaMovement` from the Bukkit scheduler (before `Entity.tick()`). Extreme `acceleration` values interact with vanilla's `0.99` air inertia multiplicatively (`effectiveDrag = 0.99 * acceleration`).
   - **Duplicate `SetEntityData` on enchanted tridents**: When `ServerEntity.sendPairingData` *does* send a `SetEntityData` (e.g. Loyalty/glint trident), `handleSetEntityData` rewrites it **and** `handleAddEntity` also injects a `SetEntityData` on the event loop. Both carry identical `ItemDisplay` metadata, so it is visually harmless, though slightly redundant on spawn for enchanted tridents.

5. **Sound Overrides for Interactive Colliders (`SoundOverridesContent` & `SoundEngine`)**
   - **Resolved**: `SoundOverridesContent` now also overrides open/close/click sounds of `FenceGateBlock`, `ButtonBlock`, and hand-openable `DoorBlock`/`TrapDoorBlock` colliders, `ServerLevelMixin` clears `except` for overridden sounds so genuine vanilla gates/buttons/doors still play `nova:` sounds to the clicking player, and `FenceGate`/`Button`/`Door`/`Trapdoor` query `SoundEngine.shouldExcludeInteractingPlayer` so non-wood custom sounds play cleanly to all players with zero wood-click mismatch.
   - **Caveat**: Clients that decline or bypass the server resource pack will still hear the un-silenced vanilla mangrove click locally in addition to the server's custom sound (standard limitation of Minecraft server resource-pack sound overrides).

---

## 4. Recommended Next Verification Steps

1. **Live survival test of new behaviors & events**: Verify bone-mealing `Crop`/`Sapling` (`BlockGrowEvent` / `StructureGrowEvent` + `ItemAction.Consume(1)`), axe-stripping `PALM_LOG` -> `STRIPPED_PALM_LOG` with both vanilla and custom Nova axes (`EntityChangeBlockEvent` + `ItemAction.Damage(1)`), `Leaves.withDrops` natural decay + shears/Silk Touch/Fortune, and bidirectional `Pane` connection with vanilla glass panes & walls.
2. **Live lighting test of `PALM_SLAB` (`hybridBacked`)**: Merge two `PALM_SLAB`s into a double slab next to `PALM_PLANKS` — verify identical smooth lighting, Ambient Occlusion, and instant response to torches placed several blocks away.
3. **Live sound test of `FenceGate` & `Button`**: Test both `PALM_FENCE_GATE` / `PALM_BUTTON`, a custom stone/metal sound on a default mangrove collider, and genuine vanilla mangrove/oak fence gates & buttons to confirm single, accurate sounds for the clicking player and bystanders.
4. **Live trident test**: Compare `novashowcase:topaz_trident` side-by-side against a vanilla `minecraft:trident` for throw speed, arc, scale, mid-air visibility, Loyalty return, and enchanted glint.

---

## 5. Real-First Backing State Pools & Shared Plant Solutions

To eliminate unnecessary entity-backed state stealing (which replaces common vanilla blocks across the world with display entities), Nova now allocates **real unused/masked vanilla block states first** and automatically falls back to **state stealing only when real slots are exhausted**:

### 5.1 Shaped Real-First Pools (`ShapedBackingPool` & `NovaBlockBuilder.shapedBacked`)
- **`SLAB`** (5 real slots): `petrified_oak_slab` (masked to `oak_slab`) + 4 unwaxed cut copper slabs (masked to `waxed_*`). Overflow falls back to `NOTE_BLOCK` for double slabs and state stealing on `waxed_weathered_cut_copper_slab` for single slabs.
- **`STAIRS`** (4 real slots): 4 unwaxed cut copper stairs (masked to `waxed_*`).
- **`DOOR`** (21 real slots): `iron_door[powered=true]`, 8 unwaxed copper door slots (`powered=false/true` masked to `waxed_*`), and 12 wooden `powered=true` door slots.
- **`TRAPDOOR`** (21 real slots): `iron_trapdoor[powered=true]`, 8 unwaxed copper trapdoor slots, and 12 wooden `powered=true` trapdoor slots.
- **`FENCE_GATE`** (12 real slots): all 12 wooden `powered=true` fence gates masked to `powered=false`.
- **`LANTERN`** (4 real slots): 4 unwaxed copper lanterns masked to `waxed_*`.
- **`PANE`** (4 real slots): 4 unwaxed copper bars masked to `waxed_*`.
- **`DIRECTIONAL_ROD`** (4 real slots): 4 unwaxed lightning rods (`powered=false`) masked to `waxed_*`.
- Untouched vanilla variants are preserved by `BlockModelTask.writeBlockStateFiles()`, and `VanillaBlockModelOverrideTask` only erases states actually needed by explicit entity-backed blocks or overflow fallbacks (`BlockModelTask.stolenFallbackProviders`).

### 5.2 Shared Plant Solutions & Real Plant Categories (`BackingStateCategory` & `SharedPlantColliders`)
- **Saplings**: Real `BackingStateCategory.SAPLING` (8 `*_sapling[stage=1]` slots masked to `stage=0`) -> shared fallback `pitcher_crop[half=upper, age=4]` (`10x15x10`, zero XZ jitter).
- **Flowers (`Bush`, `DoublePlant`)**: Shared `torchflower_crop[age=1]` collider (`6x10x6`, centered, zero XZ jitter).
- **Growable Crops (`Crop`, `Stem`, `BerryBush`)**: Per-state `stateBacked(categorySelector = Crop.backingCategories(...))` assigns young stages to `TRIPWIRE_ATTACHED` (1.5px hitbox) and grown/near-grown stages to `TRIPWIRE_UNATTACHED` (8px hitbox), overflowing to `torchflower_crop[age=0/1]`.
- **Simple Water Plants (`WaterPlant`, `DoubleWaterPlant`)**: Real `BackingStateCategory.DEAD_CORAL` (9 `dead_*_coral[waterlogged=true]` slots) + `BackingStateCategory.KELP` (25 `kelp[age=1..25]` slots) -> shared fallback `dead_tube_coral[waterlogged=true]` (never steals ocean seagrass).
- **Sugar Cane & Cactus (`VerticalCrop`)**: Real `BackingStateCategory.SUGAR_CANE` (15 slots) and `BackingStateCategory.CACTUS` (15 slots) -> shared fallback `pitcher_crop[half=upper, age=4]`.
- **Hanging / Climbing Vines (`GrowingPlantHead/Body`, `Hanging`)**: Real `CAVE_VINES` (48 slots), `WEEPING_VINES` (25 slots), and `TWISTING_VINES` (25 slots) -> shared fallback `pitcher_crop[half=upper, age=4]`.
- **Transparent Full Cubes**: `BackingStateCategory.COPPER_GRATE` (4 waterloggable unwaxed copper grates masked to `waxed_*`).

