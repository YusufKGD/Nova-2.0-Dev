/*
 * Implemented for Nova 2.0 following vanilla BuddingAmethystBlock semantics: grows ordered
 * directional crystal/bud stages on all 6 faces during random ticks with BlockSpreadEvent /
 * BlockGrowEvent support and automatic waterlogging in water sources.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.Blocks
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.Waterlogged
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.block.BlockSpreadEvent
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import kotlin.random.Random

/**
 * Implements budding crystal/geode block behavior (`BuddingAmethystBlock`):
 * - On each random tick, with probability [growthChance], picks a random face out of all 6 directions
 * - If the adjacent block is air or a full water source, spawns `stages[0]` facing outward
 *   (waterlogged if in water), firing [BlockSpreadEvent]
 * - If the adjacent block is already `stages[i]` facing outward and `i < stages.lastIndex`,
 *   advances it to `stages[i + 1]`, firing [BlockGrowEvent]
 */
open class Budding(
    private val stages: List<RegistryEntry.Paper<BlockType>>,
    private val growthChance: Double = 0.2,
    private val fireEvents: Boolean = true
) : BlockBehavior {
    
    init {
        require(stages.isNotEmpty()) { "Budding stages list must not be empty" }
    }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (Random.nextDouble() >= growthChance)
            return
        
        val face = ALL_FACES[Random.nextInt(ALL_FACES.size)]
        val target = block.getRelative(face)
        if (target.y < target.world.minHeight || target.y >= target.world.maxHeight)
            return
        
        val targetNms = target.blockData.nmsBlockState
        val isWater = targetNms.`is`(Blocks.WATER) && WaterPlant.isFullWaterSource(target)
        
        if (targetNms.isAir || isWater) {
            val nextData = buildStageData(stages.first().get(), face, isWater)
            if (fireEvents) {
                val event = BlockSpreadEvent(target, block, target.state.apply { blockData = nextData })
                Bukkit.getPluginManager().callEvent(event)
                if (event.isCancelled) return
                target.setBlockData(event.newState.blockData, true)
            } else {
                target.setBlockData(nextData, true)
            }
            return
        }
        
        val currentType = target.blockData.blockType
        val idx = stages.indexOfFirst { it.get() == currentType }
        if (idx < 0 || idx >= stages.lastIndex)
            return
        
        val currentFacing = readFacing(target.blockData)
        if (currentFacing != null && currentFacing != face)
            return
        
        val currentWaterlogged = readWaterlogged(target.blockData)
        val nextData = buildStageData(stages[idx + 1].get(), face, currentWaterlogged)
        if (fireEvents) {
            val event = BlockGrowEvent(target, target.state.apply { blockData = nextData })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled) return
            target.setBlockData(event.newState.blockData, true)
        } else {
            target.setBlockData(nextData, true)
        }
    }
    
    private fun readFacing(data: BlockData): BlockFace? = when (data) {
        is NovaBlockState -> data[FACING_CARTESIAN]
        is Directional -> data.facing
        else -> null
    }
    
    private fun readWaterlogged(data: BlockData): Boolean = when (data) {
        is NovaBlockState -> data[WATERLOGGED] == true
        is Waterlogged -> data.isWaterlogged
        else -> false
    }
    
    private fun buildStageData(type: BlockType, face: BlockFace, waterlogged: Boolean): BlockData {
        val data = type.createBlockData()
        if (data is NovaBlockState) {
            return data.clone().apply {
                if (this[FACING_CARTESIAN] != null) this[FACING_CARTESIAN] = face
                if (this[WATERLOGGED] != null) this[WATERLOGGED] = waterlogged
            }
        }
        if (data is Directional && face in data.faces) data.facing = face
        if (data is Waterlogged) data.isWaterlogged = waterlogged
        return data
    }
    
    companion object {
        private val ALL_FACES = arrayOf(
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST
        )
    }
    
}
