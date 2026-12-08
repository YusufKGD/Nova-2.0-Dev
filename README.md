[![Banner](https://i.imgur.com/X4Q2ycT.png)](https://hangar.papermc.io/xenondevs/Nova)

<p align="center">
  <a href="https://github.com/xenondevs/Nova/stargazers">
    <img src="https://img.shields.io/github/stars/xenondevs/Nova">
  </a>
  <a href="https://github.com/xenondevs/Nova/actions/workflows/ci.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/xenondevs/Nova/ci.yml">
  </a>
  <a href="">
    <img alt="Modrinth Game Versions" src="https://img.shields.io/modrinth/game-versions/nova-framework">
  </a>
</p>
<p align="center">
  <a href="https://hangar.papermc.io/xenondevs/Nova">
    <img src="https://img.shields.io/modrinth/v/nova-framework?color=0552eb&label=Hangar">
  </a>
  <a href="https://modrinth.com/plugin/nova-framework">
    <img src="https://img.shields.io/modrinth/v/nova-framework?label=Modrinth">
  </a>
</p>


# Nova

Nova is a server-side modding framework for Paper servers that aims to streamline adding custom content like items, blocks,
guis, and more, without client-side modifications, using resource pack tricks.  
As a server administrator, you can choose from a set of Nova addons, which will add content to the game.

# Building

To build Nova, run the `loaderJar` task:

```powershell
.\gradlew.bat :nova:loaderJar
```

To publish Nova to Maven Local for addon development:

```powershell
.\gradlew.bat publishToMavenLocal
```

You can specify an output directory using the `outDir` property: `-PoutDir="<path>"`.

# Nova 2.0-Dev Notes (Minecraft 26.3)

This development fork targets **Paper / Purpur 26.3** (Java 25, Kotlin 2.4.21) and extends Nova with vanilla-accurate building, plant, vehicle, audio, and WAILA systems for addon developers:

- **Vanilla-accurate block behaviors**: `Stairs`, `Slab`, `Fence`, `FenceGate`, `Wall` (full 4-way `+`, corner, T-junction, and stacked-post parity), `Door`, `Trapdoor`, `Button`, `PressurePlate`, `Shelf` (3-slot MC 26.3 shelf with redstone hotbar swap & comparator output), `Sign` & `HangingSign` (writable double-sided 16-angle signs with custom editor GUI textures), `Multiface` (`resin_clump` 6-face placement), `BerryBush`, `Crop`, `TallCrop`, `VerticalCrop`, `DoublePlant` (including `waterloggable` shoreline plants), `DoubleWaterPlant`, `FloatingPlant`, `GrowingPlantHead`/`Body`, `Budding`, `Pillar`, `Strippable`, `Pane`, `Lantern`, `Carpet`, `Sofa`, `Sittable`, and more.
- **Custom Boats & Chest Boats**: SVD-free analytical unit-quaternion rendering (`BoatGeometry`, `BoatDisplayManager`) with instant driver yaw sync via `ServerboundMoveVehiclePacketEvent`, keeping vanilla `AbstractBoat` buoyancy, physics, water masking, chest GUI, and 2-seat capacity untouched.
- **SoundEngine parity**: Vanilla-accurate button/pressure-plate click volume & pitch, `BlockItem` placement sound delivery when placing vanilla blocks against `NoteBlock`/interactive-backed Nova blocks, and accurate Creative-mode `levelEvent(2001)` break sound resolution.
- **Automatic WAILA rendering**: `WailaTask` runs after all model/item/blockstate/texture writes so `TesseraRenderer` renders every Nova block item icon automatically (plus an automatic block-model fallback for itemless blocks such as crops and growth stages).
- **Reference Addon**: See [Nova-2.0-Addons](https://github.com/YusufKGD/Nova-2.0-Addons) (`NovaShowcase`) for a complete example addon exercising these systems.

# Plugin- and Addon API

If you're planning to make your own plugin compatible with Nova, you might be interested in our [Plugin API documentation](https://xenondevs.xyz/docs/nova/api).   
If you're interested in creating a Nova addon, check out our [Addon API documentation](https://xenondevs.xyz/docs/nova/addon/) and the [Nova-Addon-Template](https://github.com/xenondevs/Nova-Addon-Template).

# Translating

If you would like to help translate Nova, you can do so [here](https://translate.xenondevs.xyz/).

# License

Nova is licensed under the GNU Lesser General Public License v3.0 or later (LGPL-3.0-or-later).