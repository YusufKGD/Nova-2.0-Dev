/*
 * Implemented for Nova 2.0 to provide reusable axis-aligned pillar block behavior (logs, basalt,
 * quartz pillars) with automatic AXIS property registration and clicked-face orientation.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Axis
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS

/**
 * Implements vanilla rotated-pillar placement (logs, quartz pillars, basalt), orienting the block's
 * [AXIS] along the axis of the clicked face.
 *
 * Automatically adds the [AXIS] state property.
 */
open class Pillar : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(AXIS)
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val axis = computeAxis(ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE))
        return state.clone().apply {
            this[AXIS] = axis
        }
    }
    
    companion object : Pillar() {
        
        internal fun computeAxis(clickedFace: BlockFace?): Axis =
            clickedFace?.axis ?: Axis.Y
        
    }
    
}
