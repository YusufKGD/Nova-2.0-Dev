/*
 * Implemented for Nova 2.0 following vanilla SnowyDirtBlock semantics: tracks the SNOWY property
 * based on whether a `#minecraft:snow` block sits directly above.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SNOWY

/**
 * Automatically adds and updates the [SNOWY] state property whenever a `#minecraft:snow` block is
 * placed or removed directly above this block.
 */
object Snowy : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(SNOWY)
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val aboveIsSnow = block.getRelative(BlockFace.UP).blockData.nmsBlockState.`is`(BlockTags.SNOW)
        return state.clone().apply { this[SNOWY] = aboveIsSnow }
    }
    
    override fun updateShape(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): NovaBlockState {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.UP) {
            val snowy = neighborState.nmsBlockState.`is`(BlockTags.SNOW)
            if (state[SNOWY] != snowy) {
                return state.clone().apply { this[SNOWY] = snowy }
            }
        }
        return state
    }
    
}
