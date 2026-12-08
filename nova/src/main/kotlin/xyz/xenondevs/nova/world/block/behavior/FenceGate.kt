/*
 * Implemented for Nova 2.0 following vanilla FenceGateBlock semantics with directional opening
 * away from the interacting player, redstone toggling, wall lowering (in_wall), SoundEngine-aware
 * audio, bidirectional fence/wall interoperability, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.tags.BlockTags
import org.bukkit.Axis
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Gate as BukkitGate
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.center
import xyz.xenondevs.nova.util.nextCartesianClockwise
import xyz.xenondevs.nova.util.nextCartesianCounterclockwise
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.IN_WALL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Implements vanilla-accurate fence gate behavior:
 * - Orients perpendicular to adjacent fences and walls; lowers (`in_wall = true`) when flanked by walls
 * - Swings away from the interacting player when opened by hand (when [canOpenWithHand] is `true`)
 * - Responds to indirect redstone power changes
 * - Bidirectionally recognized by vanilla `WallBlock` (via `WallBlockMixin`) and Nova [Fence]/[Wall]
 * - Automatically adds [FACING_HORIZONTAL], [IN_WALL], [OPEN], and [POWERED] plus `#minecraft:fence_gates`
 *
 * @param canOpenWithHand Whether players can toggle the fence gate by right-clicking.
 * @param openSound Sound key played when opened.
 * @param closeSound Sound key played when closed.
 */
open class FenceGate(
    private val canOpenWithHand: Boolean = true,
    private val openSound: Key = Key.key("minecraft", "block.fence_gate.open"),
    private val closeSound: Key = Key.key("minecraft", "block.fence_gate.close")
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL, IN_WALL, OPEN, POWERED)

    override val tags = provider { setOf(BlockTypeTags.FENCE_GATES) }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        (type == PathComputationType.LAND || type == PathComputationType.AIR) && state[OPEN] == true

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val facing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: state[FACING_HORIZONTAL]
            ?: BlockFace.NORTH
        val powered = block.isBlockIndirectlyPowered
        val inWall = hasAdjacentWall(block, facing)

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[POWERED] = powered
            this[OPEN] = powered
            this[IN_WALL] = inWall
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (changedDir.axis == Axis.Y)
            return state
        val facing = state[FACING_HORIZONTAL] ?: return state
        if (!connectsToDirection(facing, changedDir))
            return state

        val inWall = isWall(neighborState) || isWall(block.getRelative(changedDir.oppositeFace).blockData)
        if (state[IN_WALL] == inWall)
            return state

        return state.clone().apply {
            this[IN_WALL] = inWall
        }
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass

        val currentlyOpen = state[OPEN] == true
        val newOpen = !currentlyOpen
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val updated = state.clone().apply {
            this[OPEN] = newOpen
            if (newOpen && player != null) {
                val playerFacing = BlockFaceUtils.toCartesianFace(player.location.yaw)
                if (this[FACING_HORIZONTAL] == playerFacing.oppositeFace) {
                    this[FACING_HORIZONTAL] = playerFacing
                }
            }
        }
        block.setBlockData(updated, false)

        playGateSound(block, updated, opened = newOpen, actor = player)
        val event = if (newOpen) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
        block.world.sendGameEvent(player, event, Vector(block.x, block.y, block.z))

        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val powered = block.isBlockIndirectlyPowered
        val wasPowered = state[POWERED] == true
        if (powered == wasPowered)
            return

        val wasOpen = state[OPEN] == true
        val updated = state.clone().apply {
            this[POWERED] = powered
            this[OPEN] = powered
        }
        block.setBlockData(updated, false)

        if (wasOpen != powered) {
            playGateSound(block, updated, opened = powered, actor = null)
            val event = if (powered) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
            block.world.sendGameEvent(null, event, Vector(block.x, block.y, block.z))
        }
    }

    private fun hasAdjacentWall(block: Block, facing: BlockFace): Boolean {
        val sideA = block.getRelative(facing.nextCartesianClockwise).blockData
        val sideB = block.getRelative(facing.nextCartesianCounterclockwise).blockData
        return isWall(sideA) || isWall(sideB)
    }

    private fun isWall(data: BlockData): Boolean =
        data.nmsBlockState.`is`(BlockTags.WALLS)

    private fun playGateSound(block: Block, state: NovaBlockState, opened: Boolean, actor: Player?) {
        val soundKey = (if (opened) openSound else closeSound).asString()
        val pitch = 0.9f + (Math.random().toFloat() * 0.1f)
        val excludeActor = actor != null && SoundEngine.shouldExcludeInteractingPlayer(state, opened)
        val loc = block.center
        if (excludeActor) {
            for (viewer in block.world.players) {
                if (viewer != actor && viewer.location.distanceSquared(loc) <= 256.0) {
                    viewer.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, pitch)
                }
            }
        } else {
            block.world.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, pitch)
        }
    }

    companion object : FenceGate() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping fence gate properties
         * onto the configured vanilla fence gate backing block (`resource_pack.generation.backing_blocks.fence_gate`,
         * defaulting to `minecraft:crimson_fence_gate` with `isPowered = false`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyGateProperties(BackingBlockConfig.fenceGate())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping fence gate properties
         * onto an explicit vanilla fence gate [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyGateProperties(baseBlock.get().createBlockData() as BukkitGate)
        }

        private fun BlockSelectorScope.applyGateProperties(data: BukkitGate): BlockData {
            data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            data.isInWall = getPropertyValueOrNull(IN_WALL) ?: false
            data.isOpen = getPropertyValueOrNull(OPEN) ?: false
            data.isPowered = false
            return data
        }

        /**
         * Returns `true` if [data] is a custom Nova fence gate oriented perpendicular to [direction]
         * so adjacent fences and walls can connect to its side posts.
         */
        fun connectsToDirection(data: BlockData, direction: BlockFace): Boolean {
            val novaState = data as? NovaBlockState ?: return false
            if (novaState[IN_WALL] == null || novaState[OPEN] == null)
                return false
            val facing = novaState[FACING_HORIZONTAL] ?: return false
            return connectsToDirection(facing, direction)
        }

        internal fun connectsToDirection(gateFacing: BlockFace, direction: BlockFace): Boolean =
            gateFacing.axis == direction.nextCartesianClockwise.axis

    }

}
