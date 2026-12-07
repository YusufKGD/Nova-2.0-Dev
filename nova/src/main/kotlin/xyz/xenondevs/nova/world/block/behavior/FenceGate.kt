/*
 * Ported and adapted from CraftEngine's FenceGateBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS BlockState integration,
 * redstone event handling, wall-lowering detection, and bidirectional vanilla interop.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.BlockTags
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Gate as BukkitGate
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockRedstoneEvent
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
import xyz.xenondevs.nova.util.nextCartesianClockwise
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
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
 * Implements vanilla-accurate fence gate placement, wall-lowering (`in_wall`), hand interaction
 * (opening away from the player), redstone toggling with [BlockRedstoneEvent], sound/game-event
 * emission, and pathfinding.
 *
 * Automatically adds [FACING_HORIZONTAL], [IN_WALL], [OPEN], and [POWERED] state properties,
 * plus the `minecraft:fence_gates` tag.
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
        val inWall = isInWall(block, facing)

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[OPEN] = powered
            this[POWERED] = powered
            this[IN_WALL] = inWall
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val facing = state[FACING_HORIZONTAL] ?: return state
        if (facing.nextCartesianClockwise.axis != direction.axis)
            return state

        val neighborIsWall = isWall(neighborState)
        val oppositeIsWall = isWall(block.getRelative(direction.oppositeFace).blockData)
        val inWall = neighborIsWall || oppositeIsWall
        if (state[IN_WALL] == inWall)
            return state

        return state.clone().apply {
            this[IN_WALL] = inWall
        }
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass

        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val wasOpen = state[OPEN] == true
        val newState = state.clone().apply {
            if (wasOpen) {
                this[OPEN] = false
            } else {
                if (player != null) {
                    val playerDir = BlockFaceUtils.toCartesianFace(player.location.yaw)
                    if (this[FACING_HORIZONTAL] == playerDir.oppositeFace) {
                        this[FACING_HORIZONTAL] = playerDir
                    }
                }
                this[OPEN] = true
            }
        }
        block.setBlockData(newState, true)

        val nowOpen = !wasOpen
        emitToggleEffects(block, newState, nowOpen, player)
        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val hasSignal = block.isBlockIndirectlyPowered
        if (hasSignal == (state[POWERED] == true))
            return

        val oldPower = if (state[OPEN] == true) 15 else 0
        val newPower = block.blockPower
        val event = BlockRedstoneEvent(block, oldPower, newPower)
        Bukkit.getPluginManager().callEvent(event)
        val effectiveSignal = event.newCurrent > 0

        val changed = (state[OPEN] == true) != effectiveSignal
        val newState = state.clone().apply {
            this[POWERED] = effectiveSignal
            if (changed) {
                this[OPEN] = effectiveSignal
            }
        }
        block.setBlockData(newState, false)
        if (changed) {
            emitToggleEffects(block, newState, effectiveSignal, null)
        }
    }

    private fun emitToggleEffects(
        block: Block,
        state: NovaBlockState,
        open: Boolean,
        source: org.bukkit.entity.Entity?
    ) {
        val sound = if (open) openSound else closeSound
        val level = block.world.serverLevel
        val except = if (SoundEngine.shouldExcludeInteractingPlayer(state, open)) {
            (source as? Player)?.nmsEntity
        } else {
            null
        }
        level.playSound(
            except,
            block.nmsPos,
            SoundEvent.createVariableRangeEvent(Identifier.parse(sound.asString())),
            SoundSource.BLOCKS,
            1.0f,
            0.9f + Math.random().toFloat() * 0.1f
        )
        block.world.sendGameEvent(
            source,
            if (open) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE,
            Vector(block.x, block.y, block.z)
        )
    }

    private fun isInWall(block: Block, facing: BlockFace): Boolean {
        return when (facing.axis) {
            Axis.Z -> isWall(block.getRelative(BlockFace.WEST).blockData) || isWall(block.getRelative(BlockFace.EAST).blockData)
            Axis.X -> isWall(block.getRelative(BlockFace.NORTH).blockData) || isWall(block.getRelative(BlockFace.SOUTH).blockData)
            else -> false
        }
    }

    private fun isWall(data: BlockData): Boolean =
        data.nmsBlockState.`is`(BlockTags.WALLS)

    companion object : FenceGate() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this fence gate's
         * `facing`, `in_wall`, and `open` properties (always `powered=false`) onto the configured
         * vanilla fence gate backing block (`resource_pack.generation.backing_blocks.fence_gate`,
         * defaulting to `minecraft:crimson_fence_gate`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyFenceGateProperties(BackingBlockConfig.fenceGate())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this fence gate's
         * `facing`, `in_wall`, and `open` properties (always `powered=false`) onto an explicit
         * vanilla fence gate [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyFenceGateProperties(baseBlock.get().createBlockData() as BukkitGate)
        }

        private fun BlockSelectorScope.applyFenceGateProperties(data: BukkitGate): BukkitGate {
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
