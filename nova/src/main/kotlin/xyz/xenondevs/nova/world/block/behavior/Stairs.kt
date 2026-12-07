/*
 * Ported and adapted from CraftEngine's StairsBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS BlockState integration,
 * vanilla stair interoperability, and Nova BlockBehavior/collider support.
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
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.STAIRS_SHAPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate stair placement, orientation, top/bottom half selection,
 * automatic inner/outer corner formation, neighbor-driven shape updates, and waterlogging.
 *
 * Automatically adds [FACING_HORIZONTAL], [HALF], [STAIRS_SHAPE], and [WATERLOGGED] state properties,
 * as well as the `minecraft:stairs` block tag. Connects seamlessly with both other custom Nova stairs
 * and vanilla Minecraft stairs.
 */
open class Stairs(
    private val connectToVanilla: Boolean = true
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(
            FACING_HORIZONTAL,
            HALF,
            STAIRS_SHAPE,
            WATERLOGGED
        )

    override val tags = provider { setOf(BlockTypeTags.STAIRS) }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val clickedLocation = ctx.resolve(BlockPlace.CLICKED_LOCATION)
        val facing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: state[FACING_HORIZONTAL]
            ?: BlockFace.NORTH

        val half = computePlacementHalf(clickedFace, clickedLocation?.y, block.y)
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        val shape = computeShape(facing, half) { dir ->
            readStairOrientation(block.getRelative(dir).blockData, connectToVanilla)
        }

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[HALF] = half
            this[WATERLOGGED] = waterlogged
            this[STAIRS_SHAPE] = shape
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == null || direction.axis == Axis.Y)
            return state

        val facing = state[FACING_HORIZONTAL] ?: return state
        val half = state[HALF] ?: return state
        val newShape = computeShape(facing, half) { dir ->
            val data = if (dir == direction) neighborState else block.getRelative(dir).blockData
            readStairOrientation(data, connectToVanilla)
        }

        if (newShape == state[STAIRS_SHAPE])
            return state

        return state.clone().apply {
            this[STAIRS_SHAPE] = newShape
        }
    }

    /**
     * Minimal orientation descriptor of an adjacent stair block used for corner calculation.
     */
    data class StairOrientation(val facing: BlockFace, val half: Bisected.Half)

    companion object : Stairs(connectToVanilla = true) {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` that maps this block's
         * stair properties (`facing`, `half`, `shape`, `waterlogged`) onto the configured vanilla
         * stair backing block (`resource_pack.generation.backing_blocks.stairs`, defaulting to
         * `minecraft:end_stone_brick_stairs`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyStairProperties(BackingBlockConfig.stairs())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` that maps this block's
         * stair properties (`facing`, `half`, `shape`, `waterlogged`) onto an explicit vanilla stair [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyStairProperties(baseBlock.get().createBlockData() as BukkitStairs)
        }

        private fun BlockSelectorScope.applyStairProperties(data: BukkitStairs): BukkitStairs {
            data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            data.half = getPropertyValueOrNull(HALF) ?: Bisected.Half.BOTTOM
            data.shape = getPropertyValueOrNull(STAIRS_SHAPE) ?: BukkitStairs.Shape.STRAIGHT
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            return data
        }

        /**
         * Determines top or bottom half from placement face and world-space click Y coordinate,
         * matching vanilla `StairBlock.getStateForPlacement`.
         */
        internal fun computePlacementHalf(clickedFace: BlockFace?, clickedY: Double?, blockY: Int): Bisected.Half {
            return if (clickedFace != BlockFace.DOWN && (clickedFace == BlockFace.UP || clickedY == null || (clickedY - blockY) <= 0.5)) {
                Bisected.Half.BOTTOM
            } else {
                Bisected.Half.TOP
            }
        }

        /**
         * Computes the vanilla stair [BukkitStairs.Shape] given this stair's [facing], [half],
         * and a lookup returning the [StairOrientation] of adjacent horizontal blocks.
         */
        internal fun computeShape(
            facing: BlockFace,
            half: Bisected.Half,
            neighborLookup: (BlockFace) -> StairOrientation?
        ): BukkitStairs.Shape {
            val front = neighborLookup(facing)
            if (front != null && front.half == half) {
                val frontFacing = front.facing
                if (frontFacing.axis != facing.axis && canTakeShape(
                        facing,
                        half,
                        neighborLookup(frontFacing.oppositeFace)
                    )
                ) {
                    return if (frontFacing == facing.nextCartesianCounterclockwise) {
                        BukkitStairs.Shape.OUTER_LEFT
                    } else {
                        BukkitStairs.Shape.OUTER_RIGHT
                    }
                }
            }

            val back = neighborLookup(facing.oppositeFace)
            if (back != null && back.half == half) {
                val backFacing = back.facing
                if (backFacing.axis != facing.axis && canTakeShape(facing, half, neighborLookup(backFacing))) {
                    return if (backFacing == facing.nextCartesianCounterclockwise) {
                        BukkitStairs.Shape.INNER_LEFT
                    } else {
                        BukkitStairs.Shape.INNER_RIGHT
                    }
                }
            }

            return BukkitStairs.Shape.STRAIGHT
        }

        private fun canTakeShape(facing: BlockFace, half: Bisected.Half, side: StairOrientation?): Boolean {
            if (side == null)
                return true
            return side.facing != facing || side.half != half
        }

        internal fun readStairOrientation(data: BlockData, connectToVanilla: Boolean): StairOrientation? {
            if (data is NovaBlockState) {
                val facing = data[FACING_HORIZONTAL] ?: return null
                val half = data[HALF] ?: return null
                if (data[STAIRS_SHAPE] == null) return null
                return StairOrientation(facing, half)
            }
            if (connectToVanilla && data is BukkitStairs) {
                return StairOrientation(data.facing, data.half)
            }
            return null
        }

    }

}
