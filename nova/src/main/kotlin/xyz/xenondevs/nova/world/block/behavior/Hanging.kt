/*
 * Implemented for Nova 2.0 following vanilla HangingRootsBlock / SporeBlossomBlock semantics:
 * ceiling-anchored hanging plants/blocks with optional stacking and sturdy-ceiling validation.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.SupportType
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType

/**
 * Implements ceiling-anchored hanging plant/block behavior (Hanging Roots, Spore Blossom,
 * Pale Hanging Moss, hanging foliage):
 * - Survives beneath a sturdy ceiling face (or matching [allowedCeilingTags]/[allowedCeilingBlocks])
 * - Optionally [stackable] downwards up to [maxStackHeight] blocks
 * - Breaks cleanly to air when the ceiling block above is removed
 */
open class Hanging(
    private val requireSturdyCeiling: Boolean = true,
    private val allowedCeilingTags: Set<TagKey<NmsBlock>> = emptySet(),
    private val allowedCeilingBlocks: Set<RegistryEntry.Paper<BlockType>> = emptySet(),
    private val blacklistMode: Boolean = false,
    private val stackable: Boolean = false,
    private val maxStackHeight: Int = 1
) : BlockBehavior {
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.BREAK }
    
    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.AIR
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val above = block.getRelative(BlockFace.UP)
        if (stackable) {
            val aboveNova = above.blockData as? NovaBlockState
            if (aboveNova != null && aboveNova.blockType == state.blockType) {
                if (maxStackHeight <= 0)
                    return true
                var count = 1
                var cursor = above
                while (count < maxStackHeight) {
                    cursor = cursor.getRelative(BlockFace.UP)
                    val cursorNova = cursor.blockData as? NovaBlockState
                    if (cursorNova != null && cursorNova.blockType == state.blockType) {
                        count++
                    } else {
                        break
                    }
                }
                return count < maxStackHeight
            }
        }
        return isValidCeiling(above)
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.UP) {
            val stackedOnSelf = stackable && (neighborState as? NovaBlockState)?.blockType == state.blockType
            if (!stackedOnSelf && !isValidCeiling(neighbor)) {
                BlockUtils.playBreakEffects(state, block, null)
                return BlockType.AIR.createBlockData()
            }
        }
        return state
    }
    
    private fun isValidCeiling(ceiling: Block): Boolean {
        val nmsState = ceiling.blockData.nmsBlockState
        if (nmsState.isAir)
            return false
        if (requireSturdyCeiling && !nmsState.isFaceSturdy(ceiling.world.serverLevel, ceiling.nmsPos, Direction.DOWN, SupportType.FULL))
            return false
        if (allowedCeilingTags.isEmpty() && allowedCeilingBlocks.isEmpty())
            return true
        val matched = allowedCeilingTags.any { nmsState.`is`(it) } ||
            allowedCeilingBlocks.any { nmsState.`is`(it.get().nmsBlock) }
        return if (blacklistMode) !matched else matched
    }
    
    companion object : Hanging() {
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `pitcher_crop[half=upper, age=4]` collider.
         *
         * Prefer `stateBacked(BackingStateCategory.WEEPING_VINES, BackingStateCategory.CAVE_VINES)`
         * first for zero-entity real hanging plant states.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.pitcherCropTop()
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}
