/*
 * Implemented for Nova 2.0 following vanilla SpreadingSnowyDirtBlock (GrassBlock / MyceliumBlock)
 * semantics with random-tick spreading to target base blocks, suffocation decay, optional SNOWY
 * tracking, and BlockSpreadEvent / BlockFadeEvent firing.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SnowLayerBlock
import net.minecraft.world.level.material.Fluids
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.BlockSpreadEvent
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SNOWY
import kotlin.random.Random

/**
 * Implements grass/mycelium/nylium-style spreading soil behavior:
 * - Spreads on random ticks to nearby [baseBlock] blocks within a 3×5×3 volume when light above is
 *   within [minLightLevel]..[maxLightLevel] and uncovered (firing [BlockSpreadEvent])
 * - Decays back to [baseBlock] when suffocated by opaque blocks or full water above if
 *   [decayWhenCovered] is `true` (firing [BlockFadeEvent])
 * - Optionally tracks [SNOWY] when snow sits on top ([supportSnowy])
 */
open class SpreadingSoil(
    private val baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.DIRT,
    private val minLightLevel: Int = 9,
    private val maxLightLevel: Int = 15,
    private val attemptsPerTick: Int = 4,
    private val decayWhenCovered: Boolean = true,
    private val supportSnowy: Boolean = true,
    private val fireEvents: Boolean = true
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = if (supportSnowy) setOf(SNOWY) else emptySet()
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        if (!supportSnowy)
            return state
        val aboveIsSnow = block.getRelative(BlockFace.UP).blockData.nmsBlockState.`is`(BlockTags.SNOW)
        return state.clone().apply { this[SNOWY] = aboveIsSnow }
    }
    
    override fun updateShape(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): NovaBlockState {
        if (!supportSnowy)
            return state
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.UP) {
            val snowy = neighborState.nmsBlockState.`is`(BlockTags.SNOW)
            if (state[SNOWY] != snowy) {
                return state.clone().apply { this[SNOWY] = snowy }
            }
        }
        return state
    }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (decayWhenCovered && !canRemainLiving(block)) {
            val decayed = baseBlock.get().createBlockData()
            if (fireEvents) {
                val event = BlockFadeEvent(block, block.state.apply { blockData = decayed })
                Bukkit.getPluginManager().callEvent(event)
                if (event.isCancelled) return
                block.setBlockData(event.newState.blockData, true)
            } else {
                block.setBlockData(decayed, true)
            }
            return
        }
        
        val above = block.getRelative(BlockFace.UP)
        val light = above.lightLevel.toInt()
        if (light < minLightLevel || light > maxLightLevel)
            return
        
        val targetNmsBlock = baseBlock.get().nmsBlock
        repeat(attemptsPerTick.coerceAtLeast(1)) {
            val dx = Random.nextInt(-1, 2)
            val dy = Random.nextInt(-3, 2)
            val dz = Random.nextInt(-1, 2)
            val target = block.getRelative(dx, dy, dz)
            if (target.y < target.world.minHeight || target.y >= target.world.maxHeight)
                return@repeat
            if (!target.blockData.nmsBlockState.`is`(targetNmsBlock))
                return@repeat
            if (!canPropagateTo(target))
                return@repeat
            
            val spreadState = state.clone().apply {
                if (supportSnowy) {
                    this[SNOWY] = target.getRelative(BlockFace.UP).blockData.nmsBlockState.`is`(BlockTags.SNOW)
                }
            }
            if (fireEvents) {
                val event = BlockSpreadEvent(target, block, target.state.apply { blockData = spreadState })
                Bukkit.getPluginManager().callEvent(event)
                if (event.isCancelled) return@repeat
                target.setBlockData(event.newState.blockData, true)
            } else {
                target.setBlockData(spreadState, true)
            }
        }
    }
    
    private fun canRemainLiving(block: Block): Boolean {
        val above = block.getRelative(BlockFace.UP)
        val aboveNms = above.blockData.nmsBlockState
        if (aboveNms.`is`(Blocks.SNOW) && aboveNms.getValue(SnowLayerBlock.LAYERS) == 1)
            return true
        val fluid = above.world.serverLevel.getFluidState(above.nmsPos)
        if (fluid.amount == 8)
            return false
        return aboveNms.lightDampening < 15
    }
    
    private fun canPropagateTo(target: Block): Boolean {
        if (!canRemainLiving(target))
            return false
        val above = target.getRelative(BlockFace.UP)
        val fluidType = above.world.serverLevel.getFluidState(above.nmsPos).type
        return fluidType != Fluids.WATER && fluidType != Fluids.FLOWING_WATER
    }
    
}
