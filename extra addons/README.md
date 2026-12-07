# DelightAddons (Nova 2.0)

Models, blocks, items, placement rules, visual block-state mechanics, and matched hitboxes from **Farmer's Delight**, **Rustic Delight**, and **Brewin' and Chewin'** ported as separate [Nova 2.0](https://github.com/YusufKGD/Nova-2.0-Dev) addons for Paper 26.3.

> GUIs and cooking/brewing recipe processing will come in a later update.

## Addons

| Module | Addon Name | Namespace | Blocks | Items | Dependencies |
| --- | --- | --- | ---: | ---: | --- |
| `:farmersdelight` | `FarmersDelight` | `farmersdelight` | 98 | 193 | `Nova` |
| `:rusticdelight` | `RusticDelight` | `rusticdelight` | 55 | 163 | `Nova`, `FarmersDelight` |
| `:brewinandchewin` | `BrewinAndChewin` | `brewinandchewin` | 11 | 47 | `Nova`, `FarmersDelight` |

## Placement, Visual States & Hitboxes

- **FarmersDelight:**
  - **Skillet:** Can only be placed on campfires, soul campfires (`skillet_tray`) or stoves (`skillet`); updates dynamically and breaks if support is removed.
  - **Cooking Pot:** Switches between `cooking_pot_tray` (on campfires), `cooking_pot_handle` (hanging under ropes/chains/fences/ceilings), and `cooking_pot` (on stoves/counters).
  - **Stove:** Starts lit (light level 13); extinguish with any shovel or water bucket, relight with flint & steel or fire charge.
  - **Cabinets (11 wood types):** Right-click toggles open/closed model with barrel sounds.
  - **Tatami & Mats:** 2-block-long `full_tatami_mat` (foot + head synchronized placement/breaking), `half_tatami_mat`, and pairing `tatami` cubes.
  - **Rope, Rope Fence & Gate:** Multipart rope connections, bell-tie detection, downward rope extension on right-click, full `Fence` and `FenceGate` behaviors.
  - **Crops, Wild Plants, Soils & Compost:** Multi-stage random-tick + bonemeal growth on vanilla farmland / `rich_soil_farmland`, hydrating `rich_soil_farmland`, maturing `organic_compost`, 2-block `wild_rice`, and mushroom colonies.
  - **Pies, Feasts & Canvas Signs:** Interactive slice/serving progression on all 4 pies and 6 feasts; standing signs attach to floor/wall only and hanging signs attach to ceiling/wall only.
- **RusticDelight:**
  - **Pancake Stacks (7 flavors):** 1..12 dynamic stacks (right-click with matching pancake to add, empty/other hand to eat) with height-scaled hitboxes.
  - **Cheesecakes & Feasts:** Interactive bite/serving progression across all 3 cheesecakes, 3 bell pepper medleys, and `rice_roll_royale`.
  - **Crops, Wild Plants & Potted Plants:** Multi-stage crops (`bell_peppers`, `dark_bell_peppers`, `pale_bell_peppers`, `coffee`, `cotton`), wild bushes, and exact flower-pot hitboxes for all 5 potted plants.
- **BrewinAndChewin:**
  - **Keg:** Sneak-place for upright `vertical_keg`, normal place for horizontal `keg`.
  - **Fondue Pot, Cheese Wheels, Pizza & Quiche:** Interactive level/serving/bite stepping and ripening unripe cheese wheels via random ticks or bonemeal.
- **Matched Colliders:** Every non-cube block uses the closest zero-worldgen, zero-BER vanilla collider (1px plate, 2px repeater, 3px iron trapdoor pad, 6px dry sea pickle wheel, 8px cake / petrified slab, flower pot, tall narrow sniffer egg pot, tripwire crops, bush/double-plant/rope colliders, fences & gates).

## Building

Requires JDK 25 and Nova `0.25.0-alpha.10` available in `mavenLocal()`.

```bash
./gradlew addonJar
```

Built JARs are written to `<module>/build/libs/`.
