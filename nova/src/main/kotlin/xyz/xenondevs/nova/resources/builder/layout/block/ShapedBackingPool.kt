package xyz.xenondevs.nova.resources.builder.layout.block

import org.bukkit.Axis
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.world.block.behavior.Button
import xyz.xenondevs.nova.world.block.behavior.DirectionalAttached
import xyz.xenondevs.nova.world.block.behavior.Door
import xyz.xenondevs.nova.world.block.behavior.Fence
import xyz.xenondevs.nova.world.block.behavior.FenceGate
import xyz.xenondevs.nova.world.block.behavior.HangingSign
import xyz.xenondevs.nova.world.block.behavior.Lantern
import xyz.xenondevs.nova.world.block.behavior.Pane
import xyz.xenondevs.nova.world.block.behavior.PressurePlate
import xyz.xenondevs.nova.world.block.behavior.Shelf
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.behavior.Slab
import xyz.xenondevs.nova.world.block.behavior.Stairs
import xyz.xenondevs.nova.world.block.behavior.Trapdoor
import xyz.xenondevs.nova.world.block.behavior.Wall
import xyz.xenondevs.nova.world.block.state.model.ShapedBackingStateConfigType
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Shaped backing pools for non-full-cube custom building-set blocks, aligned with the
 * Minecraft 26.3 zero-worldgen backing block specification.
 *
 * Each pool routes custom block states onto an audited shared vanilla collider (via
 * [fallbackStateSelector], configurable for craftable bases under
 * `resource_pack.generation.backing_blocks`) and optionally routes full-cube states
 * (such as double slabs) to a real state-backed category like [BackingStateCategory.NOTE_BLOCK].
 *
 * Keeping [slots] free of risky unwaxed-copper and hand-openable door/trapdoor/gate overrides
 * avoids client-side oxidation/wax/toggle prediction bugs and prevents state-stealing collisions
 * across multiple custom blocks and addons.
 */
enum class ShapedBackingPool(
    internal val slots: List<ShapedBackingStateConfigType<*>>,
    internal val fallbackStateSelector: BlockSelectorScope.() -> BlockData,
    internal val fallbackStateBackedPredicate: (BlockSelectorScope.() -> Boolean)? = null,
    internal val fallbackStateBackedCategory: BackingStateCategory? = null
) {

    /**
     * Slabs: double slabs use real [BackingStateCategory.NOTE_BLOCK] states (zero display entities),
     * while single slabs use shared `petrified_oak_slab` (unobtainable in survival, zero worldgen).
     */
    SLAB(
        slots = emptyList(),
        fallbackStateSelector = Slab.collider(),
        fallbackStateBackedPredicate = Slab.isDouble,
        fallbackStateBackedCategory = BackingStateCategory.NOTE_BLOCK
    ),

    /**
     * Stairs: shared configurable craftable stair collider (default `end_stone_brick_stairs`,
     * zero worldgen in Minecraft 26.3).
     */
    STAIRS(
        slots = emptyList(),
        fallbackStateSelector = Stairs.collider()
    ),

    /**
     * Doors: shared `iron_door` impossible states (`powered == !open`, 32 states never produced
     * by survival vanilla doors and zero client right-click toggle prediction).
     */
    DOOR(
        slots = emptyList(),
        fallbackStateSelector = Door.collider()
    ),

    /**
     * Trapdoors: shared `iron_trapdoor` impossible states (`powered == !open`, 32 states never
     * produced by survival vanilla trapdoors and zero client right-click toggle prediction).
     */
    TRAPDOOR(
        slots = emptyList(),
        fallbackStateSelector = Trapdoor.collider()
    ),

    /**
     * Fences: shared configurable craftable fence collider (default `crimson_fence`, zero worldgen).
     */
    FENCE(
        slots = emptyList(),
        fallbackStateSelector = Fence.collider()
    ),

    /**
     * Fence gates: shared configurable craftable fence gate collider (default `crimson_fence_gate`,
     * zero worldgen, `powered=false`).
     */
    FENCE_GATE(
        slots = emptyList(),
        fallbackStateSelector = FenceGate.collider()
    ),

    /**
     * Walls: shared configurable craftable wall collider (default `end_stone_brick_wall`,
     * zero worldgen; degenerate `up=false, all=none` state is never stolen).
     */
    WALL(
        slots = emptyList(),
        fallbackStateSelector = Wall.collider()
    ),

    /**
     * Buttons: shared configurable craftable button collider (default `crimson_button`, zero worldgen).
     */
    BUTTON(
        slots = emptyList(),
        fallbackStateSelector = Button.collider()
    ),

    /**
     * Pressure plates: shared configurable craftable pressure plate collider
     * (default `crimson_pressure_plate`, zero worldgen).
     */
    PRESSURE_PLATE(
        slots = emptyList(),
        fallbackStateSelector = PressurePlate.collider()
    ),

    /**
     * Lanterns: shared configurable craftable lantern collider
     * (default `waxed_weathered_copper_lantern`, zero worldgen).
     */
    LANTERN(
        slots = emptyList(),
        fallbackStateSelector = Lantern.collider()
    ),

    /**
     * Panes / bars: shared configurable craftable bars collider
     * (default `waxed_weathered_copper_bars`, zero worldgen).
     */
    PANE(
        slots = emptyList(),
        fallbackStateSelector = Pane.collider()
    ),

    /**
     * 6-way directional rods / clusters: shared configurable craftable rod collider
     * (default `waxed_weathered_lightning_rod`, zero worldgen).
     */
    DIRECTIONAL_ROD(
        slots = emptyList(),
        fallbackStateSelector = DirectionalAttached.collider()
    ),

    /**
     * Progressive 6-way waterloggable crystal buds & clusters using zero-worldgen colliders
     * (never stealing vanilla amethyst buds or clusters):
     * - [SMALL_BUD]: `pink_candle[candles=2, lit=false]` (`6x6x3` floor)
     * - [MEDIUM_BUD]: `pink_candle[candles=4, lit=false]` (`6x6x5` floor)
     * - [LARGE_BUD]: `heavy_core` (`8x8x8` floor)
     * - [CLUSTER]: `dead_tube_coral` (`12x15x12` floor)
     * Walls use `dead_brain_coral_wall_fan` and ceilings use `waxed_weathered_lightning_rod[down, powered=true]`.
     */
    SMALL_BUD(
        slots = emptyList(),
        fallbackStateSelector = DirectionalAttached.progressiveBudCollider(BlockTypeEntries.PINK_CANDLE, candleCount = 2)
    ),

    MEDIUM_BUD(
        slots = emptyList(),
        fallbackStateSelector = DirectionalAttached.progressiveBudCollider(BlockTypeEntries.PINK_CANDLE, candleCount = 4)
    ),

    LARGE_BUD(
        slots = emptyList(),
        fallbackStateSelector = DirectionalAttached.progressiveBudCollider(BlockTypeEntries.HEAVY_CORE)
    ),

    CLUSTER(
        slots = emptyList(),
        fallbackStateSelector = DirectionalAttached.progressiveBudCollider(BlockTypeEntries.DEAD_TUBE_CORAL)
    ),

    /**
     * 3-axis thin rods / chains (`3x16x3`): shared configurable craftable chain collider
     * (default `waxed_weathered_copper_chain`, zero worldgen).
     */
    CHAIN(
        slots = emptyList(),
        fallbackStateSelector = {
            val data = BackingBlockConfig.chain()
            data.axis = getPropertyValueOrNull(AXIS) ?: Axis.Y
            if (data is Waterlogged) {
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            }
            data
        }
    ),

    /**
     * Small `6x6x6` floor decorations / pots: shared configurable craftable flower pot collider
     * (default `potted_wither_rose`, zero worldgen).
     */
    POT(
        slots = emptyList(),
        fallbackStateSelector = { BackingBlockConfig.pot() }
    ),
    
    /**
     * Standing and wall signs: backed by real vanilla `warped_sign` / `warped_wall_sign`
     * (zero worldgen, exact vanilla hitboxes, native `SignBlockEntity` text rendering, custom GUI silhouette).
     */
    SIGN(
        slots = emptyList(),
        fallbackStateSelector = Sign.collider()
    ),
    
    /**
     * Ceiling and wall hanging signs: backed by real vanilla `warped_hanging_sign` / `warped_wall_hanging_sign`
     * (zero worldgen, exact vanilla hitboxes, native `SignBlockEntity` text rendering, custom GUI silhouette).
     */
    HANGING_SIGN(
        slots = emptyList(),
        fallbackStateSelector = HangingSign.collider()
    ),

    /**
     * Shelves: wall-mounted 3-slot display shelf using `iron_trapdoor[open=true, powered=false]`
     * (zero worldgen, solid wall-aligned collider with waterlogging).
     */
    SHELF(
        slots = emptyList(),
        fallbackStateSelector = Shelf.collider()
    );

}
