/*
 * Implemented for Nova 2.0 following vanilla FaceAttachedHorizontalDirectionalBlock semantics
 * for floor, ceiling, and wall attachment, placement orientation resolution, and support checks.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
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
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL

/**
 * Base [BlockBehavior] for blocks that attach to a floor, ceiling, or horizontal wall face
 * (such as buttons and levers), matching vanilla `FaceAttachedHorizontalDirectionalBlock`.
 *
 * Automatically adds [ATTACH_FACE] and [FACING_HORIZONTAL] state properties.
 */
open class FaceAttached : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ATTACH_FACE, FACING_HORIZONTAL)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH

        // Try the clicked face first, then fall back to candidate attachment faces in look order
        val candidates = buildList {
            if (clickedFace != null) add(clickedFace)
            add(BlockFace.UP)
            add(playerFacing.oppositeFace)
            add(BlockFace.DOWN)
            for (face in HORIZONTAL_FACES) {
                if (face != playerFacing.oppositeFace) add(face)
            }
        }

        for (candidate in candidates) {
            val [attachFace, facing] = stateForClickedFace(candidate, playerFacing)
            val anchorDir = getConnectedDirection(attachFace, facing).oppositeFace
            if (canAttach(block, anchorDir)) {
                return state.clone().apply {
                    this[ATTACH_FACE] = attachFace
                    this[FACING_HORIZONTAL] = facing
                }
            }
        }

        val [defaultAttach, defaultFacing] = stateForClickedFace(clickedFace ?: BlockFace.UP, playerFacing)
        return state.clone().apply {
            this[ATTACH_FACE] = defaultAttach
            this[FACING_HORIZONTAL] = defaultFacing
        }
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val connected = getConnectedDirection(state) ?: return false
        return canAttach(block, connected.oppositeFace)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val anchorDir = getConnectedDirection(state)?.oppositeFace ?: return state
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (changedDir == anchorDir && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    companion object : FaceAttached() {

        private val HORIZONTAL_FACES = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)

        /**
         * Returns the outward direction this attached block points away from its supporting block,
         * or `null` if [state] lacks [ATTACH_FACE] or [FACING_HORIZONTAL].
         */
        fun getConnectedDirection(state: NovaBlockState): BlockFace? {
            val attachFace = state[ATTACH_FACE] ?: return null
            val facing = state[FACING_HORIZONTAL] ?: return null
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
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST ->
                FaceAttachable.AttachedFace.WALL to clickedFace

            else -> FaceAttachable.AttachedFace.FLOOR to playerFacing
        }

        internal fun canAttach(block: Block, towardsAnchor: BlockFace): Boolean {
            val nmsDir = CraftBlock.blockFaceToNotch(towardsAnchor) ?: return false
            val level = block.world.serverLevel
            val anchorPos = block.nmsPos.relative(nmsDir)
            val anchorState = level.getBlockState(anchorPos)
            return anchorState.isFaceSturdy(level, anchorPos, nmsDir.opposite)
        }

        internal fun BlockFace.toNmsDirection(): Direction =
            CraftBlock.blockFaceToNotch(this)
                ?: throw IllegalArgumentException("Unsupported block face: $this")

    }

}
