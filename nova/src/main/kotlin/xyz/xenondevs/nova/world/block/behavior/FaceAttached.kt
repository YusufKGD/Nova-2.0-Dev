/*
 * Ported and adapted from CraftEngine's FaceAttachedHorizontalDirectionalBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS sturdy-face checks and reusable placement.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.SupportType
import org.bukkit.Axis
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.FaceAttachable
import org.bukkit.craftbukkit.block.CraftBlock
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL

/**
 * Reusable behavior for blocks that attach to a sturdy floor, wall, or ceiling face while also
 * preserving a horizontal orientation (such as buttons, levers, and wall/floor switches).
 *
 * Automatically adds [ATTACH_FACE] and [FACING_HORIZONTAL] state properties.
 */
open class FaceAttached : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ATTACH_FACE, FACING_HORIZONTAL)
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val connected = getConnectedDirection(state) ?: return false
        return canAttach(block, connected.oppositeFace)
    }
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH
        
        val candidates = buildList {
            if (clickedFace != null) add(clickedFace)
            add(BlockFace.UP)
            add(BlockFace.DOWN)
            add(playerFacing.oppositeFace)
            add(BlockFace.NORTH)
            add(BlockFace.EAST)
            add(BlockFace.SOUTH)
            add(BlockFace.WEST)
        }.distinct()
        
        for (face in candidates) {
            val [attachFace, facing] = stateForClickedFace(face, playerFacing)
            val candidate = state.clone().apply {
                this[ATTACH_FACE] = attachFace
                this[FACING_HORIZONTAL] = facing
            }
            if (canSurvive(block, candidate)) {
                return candidate
            }
        }
        
        val [attachFace, facing] = stateForClickedFace(clickedFace ?: BlockFace.UP, playerFacing)
        return state.clone().apply {
            this[ATTACH_FACE] = attachFace
            this[FACING_HORIZONTAL] = facing
        }
    }
    
    override fun updateStateOnNeighborChange(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val connected = getConnectedDirection(state) ?: return BlockType.AIR.createBlockData()
        if (connected.oppositeFace == direction && !canSurvive(block, state)) {
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    companion object : FaceAttached() {
        
        /**
         * Returns the outward direction this face-attached block points away from its anchor block
         * (`UP` on floor, `DOWN` on ceiling, or its horizontal `facing` on a wall).
         */
        fun getConnectedDirection(state: NovaBlockState): BlockFace? {
            val attachFace = state[ATTACH_FACE] ?: return null
            val facing = state[FACING_HORIZONTAL] ?: BlockFace.NORTH
            return getConnectedDirection(attachFace, facing)
        }
        
        internal fun getConnectedDirection(attachFace: FaceAttachable.AttachedFace, facing: BlockFace): BlockFace =
            when (attachFace) {
                FaceAttachable.AttachedFace.CEILING -> BlockFace.DOWN
                FaceAttachable.AttachedFace.FLOOR -> BlockFace.UP
                FaceAttachable.AttachedFace.WALL -> facing
            }
        
        internal fun stateForClickedFace(
            clickedFace: BlockFace,
            playerFacing: BlockFace
        ): Pair<FaceAttachable.AttachedFace, BlockFace> = when (clickedFace) {
            BlockFace.UP -> FaceAttachable.AttachedFace.FLOOR to playerFacing
            BlockFace.DOWN -> FaceAttachable.AttachedFace.CEILING to playerFacing
            else -> if (clickedFace.axis == Axis.X || clickedFace.axis == Axis.Z) {
                FaceAttachable.AttachedFace.WALL to clickedFace
            } else {
                FaceAttachable.AttachedFace.FLOOR to playerFacing
            }
        }
        
        internal fun canAttach(block: Block, towardsAnchor: BlockFace): Boolean {
            val anchor = block.getRelative(towardsAnchor)
            val level = block.world.serverLevel
            val supportFace = CraftBlock.blockFaceToNotch(towardsAnchor.oppositeFace) ?: return false
            return anchor.blockData.nmsBlockState.isFaceSturdy(level, anchor.nmsPos, supportFace, SupportType.FULL)
        }
        
    }
    
}
