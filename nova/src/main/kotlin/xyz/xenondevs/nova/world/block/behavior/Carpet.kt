/*
 * Implemented for Nova 2.0 following vanilla CarpetBlock semantics with non-air support checks,
 * neighbor-change breaking, wool_carpets tag, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.world.block.NovaBlockState

/**
 * Implements vanilla-accurate carpet / thin rug behavior:
 * - Requires any non-air block beneath to place and survive (`CarpetBlock.canSurvive`)
 * - Breaks cleanly to air with break effects when the block beneath is removed
 * - Automatically registers the `minecraft:wool_carpets` tag
 */
open class Carpet : BlockBehavior {
    
    override val tags = provider { setOf(BlockTypeTags.WOOL_CARPETS) }
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        !block.getRelative(BlockFace.DOWN).isEmpty
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    companion object : Carpet() {
        
        /**
         * Creates a bootstrap-safe 1-pixel carpet `stateSelector` for `NovaBlockBuilder.entityBacked`
         * (defaulting to [BlockTypeEntries.GRAY_CARPET]).
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.GRAY_CARPET): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}
