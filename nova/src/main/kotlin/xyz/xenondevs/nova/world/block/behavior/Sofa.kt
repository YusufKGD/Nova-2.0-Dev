/*
 * Implemented for Nova 2.0 as a real block-based modular sofa/corner seating behavior: joins
 * perpendicular sofa blocks into inner-left / inner-right corners (pair with Sittable and
 * BlockDrops on a real NovaBlock).
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Stairs as BukkitStairs
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nextCartesianClockwise
import xyz.xenondevs.nova.util.nextCartesianCounterclockwise
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.EnumProperty

/**
 * Corner connection shapes for modular [Sofa] blocks.
 */
enum class SofaShape {
    STRAIGHT,
    INNER_LEFT,
    INNER_RIGHT
}

/**
 * Modular auto-corner sofa block behavior:
 * - Tracks [FACING_HORIZONTAL], [Sofa.SHAPE] (`STRAIGHT`, `INNER_LEFT`, `INNER_RIGHT`), and
 *   optional [WATERLOGGED]
 * - Automatically forms inner corners when placed next to a perpendicular [Sofa] block
 * - Pair with [Sittable] and [BlockDrops] on a real [NovaBlock] so sofas are real mineable blocks
 */
open class Sofa(
    private val waterloggable: Boolean = true
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(FACING_HORIZONTAL)
            add(SHAPE)
            if (waterloggable) add(WATERLOGGED)
        }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (waterloggable) FluidFlowMode.WATERLOG_OUT else FluidFlowMode.BLOCK }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val facing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?.oppositeFace
            ?: state[FACING_HORIZONTAL]
            ?: BlockFace.NORTH
        val shape = computeShape(block, facing)
        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[SHAPE] = shape
            if (waterloggable) {
                this[WATERLOGGED] = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
            }
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir.axis == Axis.Y)
            return state
        val facing = state[FACING_HORIZONTAL] ?: return state
        val newShape = computeShape(block, facing)
        if (state[SHAPE] == newShape)
            return state
        return state.clone().apply { this[SHAPE] = newShape }
    }

    private fun computeShape(block: Block, facing: BlockFace): SofaShape {
        val behind = block.getRelative(facing.oppositeFace).blockData as? NovaBlockState
        val behindFacing = if (behind != null && behind[SHAPE] != null) behind[FACING_HORIZONTAL] else null
        if (behindFacing == null || behindFacing.axis == facing.axis)
            return SofaShape.STRAIGHT

        val side = block.getRelative(behindFacing).blockData as? NovaBlockState
        val sideFacing = if (side != null && side[SHAPE] != null) side[FACING_HORIZONTAL] else null
        if (sideFacing == facing)
            return SofaShape.STRAIGHT

        return resolveCornerShape(facing, behindFacing)
    }

    companion object : Sofa() {

        /**
         * Block-state property holding the modular sofa shape (`straight`, `inner_left`, `inner_right`).
         */
        val SHAPE: EnumProperty<SofaShape> = EnumProperty(
            Key.key("nova", "sofa_shape"),
            SofaShape.STRAIGHT,
            SofaShape.INNER_LEFT,
            SofaShape.INNER_RIGHT
        )

        internal fun resolveCornerShape(facing: BlockFace, behindFacing: BlockFace): SofaShape =
            when (behindFacing) {
                facing.nextCartesianCounterclockwise -> SofaShape.INNER_LEFT
                facing.nextCartesianClockwise -> SofaShape.INNER_RIGHT
                else -> SofaShape.STRAIGHT
            }

        /**
         * Creates a bootstrap-safe non-occluding collider `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using `minecraft:waxed_weathered_copper_grate` (zero worldgen, waterloggable, `noOcclusion` so the
         * floor block beneath furniture with legs is never face-culled into an X-ray hole).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            BlockTypeEntries.WAXED_WEATHERED_COPPER_GRATE.get().createBlockData().also { data ->
                if (data is Waterlogged) {
                    data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
                }
            }
        }

        /**
         * Creates a bootstrap-safe collider `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData()
            if (data is BukkitStairs) {
                applySofaProperties(data)
            } else {
                if (data is Waterlogged) {
                    data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
                }
                data
            }
        }

        private fun BlockSelectorScope.applySofaProperties(data: BukkitStairs): BukkitStairs {
            data.facing = (getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH).oppositeFace
            data.half = org.bukkit.block.data.Bisected.Half.BOTTOM
            data.shape = when (getPropertyValueOrNull(SHAPE)) {
                SofaShape.INNER_LEFT -> BukkitStairs.Shape.INNER_LEFT
                SofaShape.INNER_RIGHT -> BukkitStairs.Shape.INNER_RIGHT
                else -> BukkitStairs.Shape.STRAIGHT
            }
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            return data
        }

    }

}
