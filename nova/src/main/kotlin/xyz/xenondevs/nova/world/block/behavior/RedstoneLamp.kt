/*
 * Implemented for Nova 2.0 following vanilla RedstoneLampBlock semantics with immediate turn-on
 * and 4-tick delayed turn-off via scheduled ticks.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.Block
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.scheduleTick
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.LIT

/**
 * Implements vanilla-accurate redstone lamp behavior:
 * - Automatically adds the [LIT] state property
 * - Initializes [LIT] on placement based on indirect redstone power
 * - Turns on immediately when powered, and schedules a [turnOffDelayTicks]-tick delay
 *   (vanilla default: `4`) before turning off when power is removed
 *
 * Pair with `lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 0 }` on the block builder.
 */
open class RedstoneLamp(
    private val turnOffDelayTicks: Int = 4
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(LIT)
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        return state.clone().apply {
            this[LIT] = block.isBlockIndirectlyPowered
        }
    }
    
    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val isLit = state[LIT] == true
        val powered = block.isBlockIndirectlyPowered
        if (isLit != powered) {
            if (isLit) {
                block.scheduleTick(turnOffDelayTicks.coerceAtLeast(1))
            } else {
                val updated = state.clone().apply { this[LIT] = true }
                block.setBlockData(updated, false)
            }
        }
    }
    
    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        if (state[LIT] == true && !block.isBlockIndirectlyPowered) {
            val updated = state.clone().apply { this[LIT] = false }
            block.setBlockData(updated, false)
        }
    }
    
    companion object : RedstoneLamp(turnOffDelayTicks = 4)
    
}
