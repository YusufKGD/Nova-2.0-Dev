/*
 * Implemented for Nova 2.0 following vanilla TallSeagrassBlock semantics: strictly underwater
 * 2-block-tall aquatic plants with fixed water fluid state on both halves, synchronized cleanup
 * restoring water, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.material.Fluids
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF

/**
 * Implements vanilla-accurate two-block-tall underwater plant behavior (`TallSeagrassBlock`):
 * - Both halves always report [Fluid.WATER] as their fixed fluid state (`getFixedFluid`)
 * - Placement requires full water source blocks at both `block` and `block.up` plus a sturdy riverbed
 * - Breaking either half cleanly removes the paired half and restores water (no air pockets or duplicate drops)
 * - Automatically adds [DOUBLE_BLOCK_HALF]
 */
open class DoubleWaterPlant(
    private val forbidMagma: Boolean = true,
    private val customFloorCheck: ((Block) -> Boolean)? = null
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(DOUBLE_BLOCK_HALF)

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.BLOCK }

    override fun getFixedFluid(state: NovaBlockState): Fluid = Fluid.WATER

    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean = false

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.WATER

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (block.y >= block.world.maxHeight - 1)
            return false
        if (!WaterPlant.isFullWaterSource(block))
            return false
        val above = block.getRelative(BlockFace.UP)
        if (!WaterPlant.isFullWaterSource(above) || above.blockData.nmsBlockState.block != Blocks.WATER)
            return false
        return isValidFloor(block.getRelative(BlockFace.DOWN))
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState =
        state.clone().apply { this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        return if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
            val below = block.getRelative(BlockFace.DOWN).blockData as? NovaBlockState ?: return false
            below.blockType == state.blockType && below[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM
        } else {
            isValidFloor(block.getRelative(BlockFace.DOWN))
        }
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM)
            return
        val upper = state.clone().apply { this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP }
        block.getRelative(BlockFace.UP).setBlockData(upper, true)
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val partner = block.getRelative(if (half == Bisected.Half.TOP) BlockFace.DOWN else BlockFace.UP)
        val partnerData = partner.blockData as? NovaBlockState
        if (partnerData != null && partnerData.blockType == state.blockType && partnerData[DOUBLE_BLOCK_HALF] != half) {
            block.world.serverLevel.setBlock(partner.nmsPos, Blocks.WATER.defaultBlockState(), 35)
        }
    }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> {
        val half = state[DOUBLE_BLOCK_HALF] ?: return emptyList()
        val other = block.getRelative(if (half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN)
        val otherState = other.blockData as? NovaBlockState
        return if (otherState != null && otherState.blockType == state.blockType && otherState[DOUBLE_BLOCK_HALF] != half) {
            listOf(block, other)
        } else {
            listOf(block)
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val level = block.world.serverLevel
        level.scheduleTick(block.nmsPos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val half = state[DOUBLE_BLOCK_HALF] ?: return state
        if (direction.axis == Axis.Y && (half == Bisected.Half.BOTTOM) == (direction == BlockFace.UP)) {
            val other = neighborState as? NovaBlockState
            if (other == null || other.blockType != state.blockType || other[DOUBLE_BLOCK_HALF] == half) {
                if (half == Bisected.Half.TOP) {
                    // Bottom half was removed (and already handled drops): silently restore water without duplicate drops
                    level.setBlock(block.nmsPos, Blocks.WATER.defaultBlockState(), 35)
                    return state
                }
                return BlockType.WATER.createBlockData()
            }
        }
        if (half == Bisected.Half.BOTTOM && direction == BlockFace.DOWN && !isValidFloor(neighbor)) {
            val above = block.getRelative(BlockFace.UP)
            val aboveData = above.blockData as? NovaBlockState
            if (aboveData != null && aboveData.blockType == state.blockType && aboveData[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                level.setBlock(above.nmsPos, Blocks.WATER.defaultBlockState(), 35)
            }
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.WATER.createBlockData()
        }
        return state
    }

    protected open fun isValidFloor(floor: Block): Boolean {
        if (customFloorCheck != null)
            return customFloorCheck.invoke(floor)
        val nmsState = floor.blockData.nmsBlockState
        if (forbidMagma && nmsState.`is`(Blocks.MAGMA_BLOCK))
            return false
        return nmsState.isFaceSturdy(floor.world.serverLevel, floor.nmsPos, Direction.UP, SupportType.FULL)
    }

    companion object : DoubleWaterPlant() {

        /**
         * Creates a bootstrap-safe underwater `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `dead_tube_coral[waterlogged=true]` collider (never steals ocean tall seagrass).
         *
         * Prefer `stateBacked(BackingStateCategory.KELP)` first for
         * zero-entity real underwater plant states.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.deadCoralWaterlogged()
        }

        /**
         * Creates a bootstrap-safe underwater `stateSelector` for `NovaBlockBuilder.entityBacked`
         * mapping [DOUBLE_BLOCK_HALF] onto an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData()
            if (data is Bisected) {
                data.half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            }
            data
        }

    }

}
