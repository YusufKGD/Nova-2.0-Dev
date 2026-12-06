/*
 * Implemented for Nova 2.0 following vanilla LadderBlock semantics with native NMS BlockState
 * integration, climbable block tag, sturdy-wall attachment, waterlogging, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.SupportType
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Ladder as BukkitLadder
import org.bukkit.craftbukkit.block.CraftBlock
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate climbable ladder behavior:
 * - Attaches horizontally to sturdy full block faces (`canPlace`, `canSurvive`, breaks to air when support breaks)
 * - Registers the `minecraft:climbable` tag so players and mobs can climb the block natively
 * - Supports waterlogging and pixel-accurate ladder collision via [Ladder.collider]
 *
 * Automatically adds [FACING_HORIZONTAL] and [WATERLOGGED] state properties.
 */
open class Ladder : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL, WATERLOGGED)
    
    override val tags = provider { setOf(BlockTypeTags.CLIMBABLE) }
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val facing = state[FACING_HORIZONTAL] ?: return false
        return canAttachToWall(block, facing)
    }
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        
        val candidates = candidateFacings(clickedFace, playerFacing)
        val chosenFacing = candidates.firstOrNull { canAttachToWall(block, it) } ?: candidates.first()
        
        return state.clone().apply {
            this[FACING_HORIZONTAL] = chosenFacing
            this[WATERLOGGED] = waterlogged
        }
    }
    
    override fun updateStateOnNeighborChange(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val facing = state[FACING_HORIZONTAL] ?: return state
        if (direction == facing.oppositeFace && !canSurvive(block, state)) {
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    private fun canAttachToWall(block: Block, ladderFacing: BlockFace): Boolean {
        val supportDir = ladderFacing.oppositeFace
        val anchor = block.getRelative(supportDir)
        val level = block.world.serverLevel
        val nmsFacing = CraftBlock.blockFaceToNotch(ladderFacing) ?: return false
        return anchor.blockData.nmsBlockState.isFaceSturdy(level, anchor.nmsPos, nmsFacing, SupportType.FULL)
    }
    
    companion object : Ladder() {
        
        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this ladder's
         * `facing` and `waterlogged` properties onto [baseBlock] (defaulting to [BlockTypeEntries.LADDER]).
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.LADDER): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData() as BukkitLadder
            data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            data
        }
        
        internal fun candidateFacings(clickedFace: BlockFace?, playerFacing: BlockFace): List<BlockFace> = buildList {
            if (clickedFace != null && (clickedFace.axis == Axis.X || clickedFace.axis == Axis.Z)) {
                add(clickedFace)
            }
            add(playerFacing.oppositeFace)
            add(BlockFace.NORTH)
            add(BlockFace.EAST)
            add(BlockFace.SOUTH)
            add(BlockFace.WEST)
        }.distinct()
        
    }
    
}
