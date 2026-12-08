/*
 * Implemented for Nova 2.0 to support N-block-tall plants and structural columns (2, 3, 4+ high)
 * with headroom validation, automatic multi-segment placement, and synchronized breaking without
 * duplicate drops.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.level.block.Blocks
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.IntProperty

/**
 * Supports multi-block-tall blocks and plants of arbitrary [height] (`>= 2`), using an integer
 * [partProperty] (`0..<height`, where `0` is the base and `height - 1` is the top segment).
 *
 * - Validates world height and replaceable headroom across all segments on placement
 * - Automatically places upper segments `1..<height`
 * - Breaks the entire column cleanly if any segment is broken or removed (suppressing duplicate
 *   drops from non-base segments)
 * - Optionally preserves water in underwater multi-high structures when [replaceWithWaterIfWet] is `true`
 *
 * @param height Total height in blocks (must be `>= 2`).
 * @param partProperty Integer property indexing each vertical segment from bottom to top.
 * @param replaceWithWaterIfWet If `true`, breaking underwater segments restores water instead of air.
 */
open class MultiHighBlock(
    val height: Int = 3,
    val partProperty: IntProperty = IntProperty(Key.key("nova", "part"), 0 until height),
    private val replaceWithWaterIfWet: Boolean = false
) : BlockBehavior {

    init {
        require(height >= 2) { "MultiHighBlock height must be at least 2 (got $height)" }
    }

    private val minPart: Int = partProperty.values.min()
    private val maxPart: Int = partProperty.values.max()

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(partProperty)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        val span = maxPart - minPart
        if (block.y + span >= block.world.maxHeight)
            return false
        for (offset in 1..span) {
            val above = block.getRelative(0, offset, 0)
            if (!above.isEmpty && !above.blockData.isReplaceable)
                return false
        }
        return true
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState =
        state.clone().apply { this[partProperty] = minPart }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val part = state[partProperty] ?: return false
        if (part > minPart) {
            val below = block.getRelative(BlockFace.DOWN).blockData as? NovaBlockState ?: return false
            if (below.blockType != state.blockType || below[partProperty] != part - 1)
                return false
        }
        return true
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[partProperty] != minPart)
            return
        for (part in (minPart + 1)..maxPart) {
            val offset = part - minPart
            val segmentState = state.clone().apply { this[partProperty] = part }
            block.getRelative(0, offset, 0).setBlockData(segmentState, true)
        }
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val part = state[partProperty] ?: return
        val baseY = block.y - (part - minPart)
        val level = block.world.serverLevel
        for (p in minPart..maxPart) {
            if (p == part) continue
            val target = block.world.getBlockAt(block.x, baseY + (p - minPart), block.z)
            val targetData = target.blockData as? NovaBlockState ?: continue
            if (targetData.blockType == state.blockType && targetData[partProperty] == p) {
                val replacement = if (replaceWithWaterIfWet && target.world.getFluidData(
                        target.x,
                        target.y,
                        target.z
                    ).fluidType == Fluid.WATER
                ) {
                    Blocks.WATER.defaultBlockState()
                } else {
                    Blocks.AIR.defaultBlockState()
                }
                level.setBlock(target.nmsPos, replacement, 35)
            }
        }
    }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> {
        val part = state[partProperty] ?: return emptyList()
        val baseY = block.y - (part - minPart)
        val linked = ArrayList<Block>(maxPart - minPart + 1)
        for (p in minPart..maxPart) {
            val y = baseY + (p - minPart)
            if (y < block.world.minHeight || y >= block.world.maxHeight)
                continue
            val target = block.world.getBlockAt(block.x, y, block.z)
            val targetData = target.blockData as? NovaBlockState ?: continue
            if (targetData.blockType == state.blockType && targetData[partProperty] == p) {
                linked += target
            }
        }
        return linked
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (direction.axis != Axis.Y)
            return state
        val part = state[partProperty] ?: return state
        val broken = when {
            direction == BlockFace.UP && part < maxPart -> {
                val above = neighborState as? NovaBlockState
                above == null || above.blockType != state.blockType || above[partProperty] != part + 1
            }

            direction == BlockFace.DOWN && part > minPart -> {
                val below = neighborState as? NovaBlockState
                below == null || below.blockType != state.blockType || below[partProperty] != part - 1
            }

            else -> false
        }
        if (broken) {
            BlockUtils.playBreakEffects(state, block, null)
            return if (replaceWithWaterIfWet && block.world.getFluidData(
                    block.x,
                    block.y,
                    block.z
                ).fluidType == Fluid.WATER
            ) {
                BlockType.WATER.createBlockData()
            } else {
                BlockType.AIR.createBlockData()
            }
        }
        return state
    }

    companion object {

        internal fun isValidPartIndex(part: Int, minPart: Int, maxPart: Int): Boolean =
            part in minPart..maxPart

    }

}
