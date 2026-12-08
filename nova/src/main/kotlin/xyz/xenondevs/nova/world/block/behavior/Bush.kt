/*
 * Implemented for Nova 2.0 following vanilla BushBlock semantics with configurable soil tags/blocks,
 * survival checks, neighbor-change breaking, fluid breaking, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.Blocks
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
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType

/**
 * Reusable base behavior for ground-anchored plants, flowers, bushes, saplings, and crops:
 * - Restricts placement and survival to valid soil below (defaulting to `minecraft:supports_vegetation`)
 * - Breaks cleanly to air with break effects when the supporting soil is removed
 * - Washes away when flowing fluids enter (`FluidFlowMode.BREAK`)
 * - Allows entities to pathfind through when non-solid
 *
 * @param allowedSoilTags NMS block tags accepted as valid supporting soil beneath this block.
 * @param allowedSoilBlocks Additional [RegistryEntry.Paper] block types accepted as supporting soil.
 * @param requireFarmland If `true`, restricts supporting soil exclusively to farmland (`minecraft:farmland`).
 * @param stackable If `true`, this plant can also be placed on top of itself up to [maxStackHeight] blocks tall.
 * @param maxStackHeight Maximum stacked height when [stackable] is `true` (`<= 0` means unlimited).
 * @param blacklistMode If `true`, inverts [allowedSoilTags] and [allowedSoilBlocks] into a blacklist.
 * @param customSoilCheck Optional extra predicate tested against the supporting soil [Block].
 */
open class Bush(
    private val allowedSoilTags: Set<TagKey<NmsBlock>> = setOf(BlockTags.SUPPORTS_VEGETATION),
    private val allowedSoilBlocks: Set<RegistryEntry.Paper<BlockType>> = setOf(BlockTypeEntries.FARMLAND),
    private val requireFarmland: Boolean = false,
    private val stackable: Boolean = false,
    private val maxStackHeight: Int = 1,
    private val blacklistMode: Boolean = false,
    private val customSoilCheck: ((Block) -> Boolean)? = null
) : BlockBehavior {

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.BREAK }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.AIR

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val below = block.getRelative(BlockFace.DOWN)
        if (stackable) {
            val belowNova = below.blockData as? NovaBlockState
            if (belowNova != null && belowNova.blockType == state.blockType) {
                if (maxStackHeight <= 0)
                    return true
                var count = 1
                var cursor = below
                while (count < maxStackHeight) {
                    cursor = cursor.getRelative(BlockFace.DOWN)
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
        return isValidSoil(below)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == BlockFace.DOWN) {
            val stackedOnSelf = stackable &&
                    (neighborState as? NovaBlockState)?.blockType == state.blockType
            val validSoil = if (customSoilCheck != null) customSoilCheck.invoke(neighbor) else isValidSoilData(neighborState)
            if (!stackedOnSelf && !validSoil) {
                BlockUtils.playBreakEffects(state, block, null)
                return BlockType.AIR.createBlockData()
            }
        }
        return state
    }

    protected open fun isValidSoil(soilBlock: Block): Boolean {
        if (customSoilCheck != null)
            return customSoilCheck.invoke(soilBlock)
        return isValidSoilData(soilBlock.blockData)
    }

    protected open fun isValidSoilData(soilData: BlockData): Boolean {
        val nmsState = soilData.nmsBlockState
        if (requireFarmland)
            return nmsState.`is`(Blocks.FARMLAND)
        val matched = allowedSoilTags.any { nmsState.`is`(it) } ||
                allowedSoilBlocks.any { nmsState.`is`(it.get().nmsBlock) }
        return if (blacklistMode) !matched && !nmsState.isAir else matched
    }

    companion object : Bush() {

        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared grown `torchflower_crop[age=1]` collider (`6x10x6`, centered, zero XZ jitter).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.torchflowerCropGrown()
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
