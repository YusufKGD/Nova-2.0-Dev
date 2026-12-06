/*
 * Implemented for Nova 2.0 following vanilla ConcretePowderBlock semantics: solidifies into a
 * target block when placed next to, touched by, or falling into water/lava, firing BlockFormEvent.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.material.Fluids
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.FallingBlock
import org.bukkit.event.block.BlockFormEvent
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType

/**
 * Hardens this block into [solidifiedBlock] upon touching water and/or lava (matching vanilla
 * Concrete Powder -> Concrete, or Gunpowder Block -> Solid Gunpowder Block).
 *
 * Composes seamlessly with [Gravity] so falling into water/lava also hardens on landing!
 *
 * @param solidifiedBlock Bootstrap-safe target block to transform into on liquid contact.
 * @param onWater Solidify when touching water (defaults to `true`).
 * @param onLava Solidify when touching lava (defaults to `false`).
 * @param fireFormEvent Whether to fire [BlockFormEvent] before solidifying (defaults to `true`).
 */
open class LiquidSolidifiable(
    private val solidifiedBlock: RegistryEntry.Paper<BlockType>,
    private val onWater: Boolean = true,
    private val onLava: Boolean = false,
    private val fireFormEvent: Boolean = true
) : BlockBehavior {
    
    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (isTouchingTriggerLiquid(block)) {
            trySolidify(block)
        }
    }
    
    override fun handleFallingBlockLand(block: Block, state: NovaBlockState, replacedState: BlockData, entity: FallingBlock) {
        if (isTouchingTriggerLiquid(block) || isFluidBlock(replacedState)) {
            trySolidify(block)
        }
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        if (isTouchingTriggerLiquid(block)) {
            val target = solidifiedBlock.get().createBlockData()
            if (fireFormEvent) {
                val event = BlockFormEvent(block, block.state.apply { blockData = target })
                Bukkit.getPluginManager().callEvent(event)
                if (!event.isCancelled)
                    return event.newState.blockData
            } else {
                return target
            }
        }
        return state
    }
    
    private fun trySolidify(block: Block) {
        val target = solidifiedBlock.get().createBlockData()
        if (fireFormEvent) {
            val event = BlockFormEvent(block, block.state.apply { blockData = target })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled) return
            block.setBlockData(event.newState.blockData, true)
        } else {
            block.setBlockData(target, true)
        }
    }
    
    private fun isTouchingTriggerLiquid(block: Block): Boolean {
        val level = block.world.serverLevel
        for (face in CHECK_FACES) {
            val adjacent = block.getRelative(face)
            val fluid = level.getFluidState(adjacent.nmsPos).type
            val matchWater = onWater && (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER)
            val matchLava = onLava && (fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA)
            if (matchWater || matchLava)
                return true
        }
        return false
    }
    
    private fun isFluidBlock(data: BlockData): Boolean {
        val type = data.blockType
        return (onWater && type == BlockType.WATER) || (onLava && type == BlockType.LAVA)
    }
    
    companion object {
        private val CHECK_FACES = arrayOf(
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP
        )
    }
    
}
