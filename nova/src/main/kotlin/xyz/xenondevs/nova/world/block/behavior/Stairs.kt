/*
 * Implemented for Nova 2.0 following vanilla StairBlock semantics with directional/half placement,
 * inner and outer corner shape calculation, bidirectional vanilla stair interoperability,
 * waterlogging, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Stairs as BukkitStairs
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nextCartesianCounterclockwise
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.STAIRS_SHAPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate stair behavior:
 * - Faces in the player's horizontal look direction and selects `BOTTOM` / `TOP` half from click face & height
 * - Dynamically resolves `STRAIGHT`, `INNER_LEFT`, `INNER_RIGHT`, `OUTER_LEFT`, and `OUTER_RIGHT` corners
 *   against neighboring custom stairs and (when [connectToVanilla] is `true`) vanilla stairs
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`)
 * - Automatically adds [FACING_HORIZONTAL], [HALF], [STAIRS_SHAPE], and [WATERLOGGED] plus `#minecraft:stairs`
 *
 * @param connectToVanilla Whether these stairs form corners with vanilla `StairBlock` neighbors.
 */
open class Stairs(
    private val connectToVanilla: Boolean = true
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL, HALF, STAIRS_SHAPE, WATERLOGGED)

    override val tags = provider { setOf(BlockTypeTags.STAIRS) }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = false

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val facing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: state[FACING_HORIZONTAL]
            ?: BlockFace.NORTH
        val half = computePlacementHalf(
            clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE),
            clickedY = ctx.resolve(BlockPlace.CLICKED_LOCATION)?.y,
            blockY = block.y
        )
        val shape = computeShape(facing, half) { dir ->
            readStairOrientation(block.getRelative(dir).blockData, connectToVanilla)
        }
        val inWater = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[HALF] = half
            this[STAIRS_SHAPE] = shape
            this[WATERLOGGED] = inWater
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (changedDir.axis == Axis.Y)
            return state

        val facing = state[FACING_HORIZONTAL] ?: return state
        val half = state[HALF] ?: return state
        val newShape = computeShape(facing, half) { dir ->
            val data = if (dir == changedDir) neighborState else block.getRelative(dir).blockData
            readStairOrientation(data, connectToVanilla)
        }

        if (newShape == state[STAIRS_SHAPE])
            return state

        return state.clone().apply {
            this[STAIRS_SHAPE] = newShape
        }
    }

    /**
     * Minimal orientation descriptor of a neighboring stair block used for corner calculation.
     */
    data class StairOrientation(val facing: BlockFace, val half: Bisected.Half)

    companion object : Stairs(connectToVanilla = true) {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping stair properties
         * onto the configured vanilla stair backing block (`resource_pack.generation.backing_blocks.stairs`,
         * defaulting to `minecraft:end_stone_brick_stairs`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyStairProperties(BackingBlockConfig.stairs())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping stair properties
         * onto an explicit vanilla stair [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyStairProperties(baseBlock.get().createBlockData() as BukkitStairs)
        }

        private fun BlockSelectorScope.applyStairProperties(data: BukkitStairs): BlockData {
            data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            data.half = getPropertyValueOrNull(HALF) ?: Bisected.Half.BOTTOM
            data.shape = getPropertyValueOrNull(STAIRS_SHAPE) ?: BukkitStairs.Shape.STRAIGHT
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            return data
        }

        internal fun computePlacementHalf(
            clickedFace: BlockFace?,
            clickedY: Double?,
            blockY: Int
        ): Bisected.Half = when {
            clickedFace == BlockFace.DOWN -> Bisected.Half.TOP
            clickedFace == BlockFace.UP -> Bisected.Half.BOTTOM
            clickedY != null && (clickedY - blockY) > 0.5 -> Bisected.Half.TOP
            else -> Bisected.Half.BOTTOM
        }

        internal fun computeShape(
            facing: BlockFace,
            half: Bisected.Half,
            neighborLookup: (BlockFace) -> StairOrientation?
        ): BukkitStairs.Shape {
            fun allowsCorner(sideDir: BlockFace): Boolean {
                val side = neighborLookup(sideDir) ?: return true
                return side.facing != facing || side.half != half
            }

            // Outer corner check against the block in front (direction of ascent)
            val front = neighborLookup(facing)
            if (front != null && front.half == half && front.facing.axis != facing.axis) {
                if (allowsCorner(front.facing.oppositeFace)) {
                    return if (front.facing == facing.nextCartesianCounterclockwise) {
                        BukkitStairs.Shape.OUTER_LEFT
                    } else {
                        BukkitStairs.Shape.OUTER_RIGHT
                    }
                }
            }

            // Inner corner check against the block behind
            val back = neighborLookup(facing.oppositeFace)
            if (back != null && back.half == half && back.facing.axis != facing.axis) {
                if (allowsCorner(back.facing)) {
                    return if (back.facing == facing.nextCartesianCounterclockwise) {
                        BukkitStairs.Shape.INNER_LEFT
                    } else {
                        BukkitStairs.Shape.INNER_RIGHT
                    }
                }
            }

            return BukkitStairs.Shape.STRAIGHT
        }

        internal fun readStairOrientation(data: BlockData, connectToVanilla: Boolean): StairOrientation? {
            if (data is NovaBlockState) {
                val facing = data[FACING_HORIZONTAL] ?: return null
                val half = data[HALF] ?: return null
                // Ensure this Nova block is actually stair-shaped (has STAIRS_SHAPE)
                data[STAIRS_SHAPE] ?: return null
                return StairOrientation(facing, half)
            }
            if (connectToVanilla && data is BukkitStairs) {
                return StairOrientation(data.facing, data.half)
            }
            return null
        }

    }

}
