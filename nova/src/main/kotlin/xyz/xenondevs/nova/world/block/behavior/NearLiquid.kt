/*
 * Implemented for Nova 2.0 following vanilla SugarCaneBlock / NearLiquid semantics: requires a
 * nearby liquid (water, lava, or ice) at configurable relative offsets (defaulting to the 4
 * cardinal neighbors of the supporting block beneath) and optionally valid soil underneath.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.material.Fluids
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType

private val DEFAULT_NEAR_LIQUID_OFFSETS: List<Triple<Int, Int, Int>> = listOf(
    Triple(1, -1, 0),
    Triple(-1, -1, 0),
    Triple(0, -1, 1),
    Triple(0, -1, -1)
)

/**
 * Requires this block to sit on valid soil adjacent to a liquid (like vanilla Sugar Cane next to
 * water/frosted ice, or Nether Flame Cane next to lava).
 *
 * Composes cleanly with [VerticalCrop] so tall reed/cane stalks only need the bottom block to sit
 * next to liquid while upper stalks stack on top of each other (`stackable = true`).
 *
 * @param onWater Accept water (`WATER` / `FLOWING_WATER`, including waterlogged blocks) as the required liquid.
 * @param onLava Accept lava (`LAVA` / `FLOWING_LAVA`) as the required liquid.
 * @param allowIce Accept ice / frosted ice blocks when [onWater] is `true` (matches vanilla Sugar Cane).
 * @param stackable Allow placing/surviving on top of another block of the same type without checking liquid again.
 * @param allowedSoilTags Optional supporting soil tags beneath the base block (empty = accept any non-air block).
 * @param allowedSoilBlocks Optional additional supporting soil [BlockType]s beneath the base block.
 * @param offsets Relative `(dx, dy, dz)` positions checked for the required liquid (defaults to the 4 horizontal
 * neighbors of the supporting soil block beneath: `(±1, -1, 0)` and `(0, -1, ±1)`).
 */
open class NearLiquid(
    private val onWater: Boolean = true,
    private val onLava: Boolean = false,
    private val allowIce: Boolean = true,
    private val stackable: Boolean = true,
    private val allowedSoilTags: Set<TagKey<NmsBlock>> = setOf(BlockTags.DIRT, BlockTags.SAND),
    private val allowedSoilBlocks: Set<RegistryEntry.Paper<BlockType>> = emptySet(),
    private val offsets: List<Triple<Int, Int, Int>> = DEFAULT_NEAR_LIQUID_OFFSETS
) : BlockBehavior {
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val below = block.getRelative(BlockFace.DOWN)
        if (stackable && (below.blockData as? NovaBlockState)?.blockType == state.blockType)
            return true
        
        if (!isValidSoil(below))
            return false
        
        val level = block.world.serverLevel
        for ([dx, dy, dz] in offsets) {
            val checkBlock = block.getRelative(dx, dy, dz)
            val fluid = level.getFluidState(checkBlock.nmsPos).type
            val nmsBlock = checkBlock.blockData.nmsBlockState
            val hasWater = fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER ||
                (allowIce && (nmsBlock.`is`(Blocks.FROSTED_ICE) || nmsBlock.`is`(Blocks.ICE)))
            val hasLava = fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA
            if ((onWater && hasWater) || (onLava && hasLava))
                return true
        }
        return false
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        if (!canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    private fun isValidSoil(soil: Block): Boolean {
        val nmsState = soil.blockData.nmsBlockState
        if (nmsState.isAir)
            return false
        if (allowedSoilTags.isEmpty() && allowedSoilBlocks.isEmpty())
            return true
        if (allowedSoilTags.any { nmsState.`is`(it) })
            return true
        return allowedSoilBlocks.any { nmsState.`is`(it.get().nmsBlock) }
    }
    
    companion object : NearLiquid() {
        
        val DEFAULT_OFFSETS: List<Triple<Int, Int, Int>>
            get() = DEFAULT_NEAR_LIQUID_OFFSETS
        
    }
    
}
