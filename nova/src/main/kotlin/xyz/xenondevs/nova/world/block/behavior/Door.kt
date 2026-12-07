/*
 * Ported and adapted from CraftEngine's DoorBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS BlockState integration,
 * two-block placement/synchronization, hinge calculation, redstone events, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SupportType
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Door as BukkitDoor
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockRedstoneEvent
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nextCartesianClockwise
import xyz.xenondevs.nova.util.nextCartesianCounterclockwise
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOOR_HINGE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Implements vanilla-accurate two-block-tall door behavior:
 * - Multi-block placement validation and automatic upper-half placement
 * - Vanilla left/right hinge selection based on neighboring blocks, adjacent doors, and exact click offset
 * - Synchronized upper/lower half state updates and clean destruction without duplicate drops
 * - Hand toggling (when [canOpenWithHand] is `true`) and redstone toggling across both halves
 * - Pathfinding support (`LAND`/`AIR` passable when open)
 *
 * Automatically adds [FACING_HORIZONTAL], [DOUBLE_BLOCK_HALF], [DOOR_HINGE], [OPEN], and [POWERED]
 * state properties, plus the `minecraft:doors` tag.
 */
open class Door(
    private val canOpenWithHand: Boolean = true,
    private val openSound: Key = Key.key("minecraft", "block.wooden_door.open"),
    private val closeSound: Key = Key.key("minecraft", "block.wooden_door.close")
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL, DOUBLE_BLOCK_HALF, DOOR_HINGE, OPEN, POWERED)

    override val tags = provider { setOf(BlockTypeTags.DOORS) }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        (type == PathComputationType.LAND || type == PathComputationType.AIR) && state[OPEN] == true

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (block.y >= block.world.maxHeight - 1)
            return false
        val above = block.getRelative(BlockFace.UP)
        if (!above.isEmpty && !above.blockData.isReplaceable)
            return false
        return canSurvive(block, data)
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val below = block.getRelative(BlockFace.DOWN)
        return if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
            val belowData = below.blockData as? NovaBlockState
            belowData != null && belowData.blockType == state.blockType
        } else {
            val level = block.world.serverLevel
            below.blockData.nmsBlockState.isFaceSturdy(level, below.nmsPos, Direction.UP, SupportType.FULL)
        }
    }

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
        val above = block.getRelative(BlockFace.UP)
        val hasSignal = block.isBlockIndirectlyPowered || above.isBlockIndirectlyPowered
        val clickedLoc = ctx.resolve(BlockPlace.CLICKED_LOCATION)
        val hinge = determineHinge(block, facing, clickedLoc?.x, clickedLoc?.z)

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
            this[DOOR_HINGE] = hinge
            this[OPEN] = hasSignal
            this[POWERED] = hasSignal
        }
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM)
            return
        val above = block.getRelative(BlockFace.UP)
        val upperState = state.clone().apply {
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
        }
        above.setBlockData(upperState, true)
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
            val below = block.getRelative(BlockFace.DOWN)
            val belowData = below.blockData as? NovaBlockState
            if (belowData != null && belowData.blockType == state.blockType && belowData[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM) {
                // Remove lower half without triggering extra drops
                block.world.serverLevel.setBlock(below.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val half = state[DOUBLE_BLOCK_HALF] ?: return state

        if (direction.axis == Axis.Y && (half == Bisected.Half.BOTTOM) == (direction == BlockFace.UP)) {
            val other = neighborState as? NovaBlockState
            if (other != null && other.blockType == state.blockType && other[DOUBLE_BLOCK_HALF] != half) {
                return other.clone().apply {
                    this[DOUBLE_BLOCK_HALF] = half
                }
            }
            return BlockType.AIR.createBlockData()
        }

        if (half == Bisected.Half.BOTTOM && direction == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }

        return state
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass
        val nowOpen = state[OPEN] != true
        setOpen(block, state, nowOpen, ctx[BlockInteract.SOURCE_PLAYER])
        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val otherBlock =
            if (half == Bisected.Half.BOTTOM) block.getRelative(BlockFace.UP) else block.getRelative(BlockFace.DOWN)
        val power = maxOf(block.blockPower, otherBlock.blockPower)
        val oldPower = if (state[POWERED] == true) 15 else 0
        if ((oldPower == 0) xor (power == 0)) {
            val event = BlockRedstoneEvent(block, oldPower, power)
            Bukkit.getPluginManager().callEvent(event)
            val powered = event.newCurrent > 0
            val wasOpen = state[OPEN] == true
            val updated = state.clone().apply {
                this[POWERED] = powered
                this[OPEN] = powered
            }
            block.setBlockData(updated, true)
            if (powered != wasOpen) {
                emitToggleEffects(block, updated, powered, null)
            }
        }
    }

    private fun setOpen(block: Block, state: NovaBlockState, open: Boolean, source: org.bukkit.entity.Entity?) {
        if ((state[OPEN] == true) == open)
            return
        val updated = state.clone().apply {
            this[OPEN] = open
        }
        block.setBlockData(updated, true)
        emitToggleEffects(block, updated, open, source)
    }

    private fun emitToggleEffects(
        block: Block,
        state: NovaBlockState,
        open: Boolean,
        source: org.bukkit.entity.Entity?
    ) {
        val sound = if (open) openSound else closeSound
        val except = if (SoundEngine.shouldExcludeInteractingPlayer(state, open)) {
            (source as? Player)?.nmsEntity
        } else {
            null
        }
        block.world.serverLevel.playSound(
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

    private fun determineHinge(
        block: Block,
        facing: BlockFace,
        clickedX: Double?,
        clickedZ: Double?
    ): BukkitDoor.Hinge {
        val level = block.world.serverLevel
        val above = block.getRelative(BlockFace.UP)
        val leftFace = facing.nextCartesianCounterclockwise
        val rightFace = facing.nextCartesianClockwise

        val leftLower = block.getRelative(leftFace)
        val leftUpper = above.getRelative(leftFace)
        val rightLower = block.getRelative(rightFace)
        val rightUpper = above.getRelative(rightFace)

        val solidBias =
            (if (leftLower.blockData.nmsBlockState.isCollisionShapeFullBlock(level, leftLower.nmsPos)) -1 else 0) +
                    (if (leftUpper.blockData.nmsBlockState.isCollisionShapeFullBlock(
                            level,
                            leftUpper.nmsPos
                        )
                    ) -1 else 0) +
                    (if (rightLower.blockData.nmsBlockState.isCollisionShapeFullBlock(
                            level,
                            rightLower.nmsPos
                        )
                    ) 1 else 0) +
                    (if (rightUpper.blockData.nmsBlockState.isCollisionShapeFullBlock(
                            level,
                            rightUpper.nmsPos
                        )
                    ) 1 else 0)

        val leftIsDoor = isLowerDoor(leftLower.blockData)
        val rightIsDoor = isLowerDoor(rightLower.blockData)
        val localX = if (clickedX != null) clickedX - block.x else 0.5
        val localZ = if (clickedZ != null) clickedZ - block.z else 0.5

        return computeHinge(facing, solidBias, leftIsDoor, rightIsDoor, localX, localZ)
    }

    private fun isLowerDoor(data: BlockData): Boolean {
        if (data is NovaBlockState) {
            return data[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM && data[DOOR_HINGE] != null
        }
        return data is BukkitDoor && data.half == Bisected.Half.BOTTOM
    }

    companion object : Door() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this door's
         * `facing`, `half`, `hinge`, `open`, and `powered` properties onto the given vanilla door
         * [baseBlock] (defaulting to [BlockTypeEntries.IRON_DOOR]).
         *
         * When using [BlockTypeEntries.IRON_DOOR], `powered` is set to `!open` so Nova only uses
         * the 32 impossible states (`open != powered`) that survival vanilla iron doors never enter,
         * leaving all vanilla iron doors untouched while disabling client-side hand-open prediction.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.IRON_DOOR): BlockSelectorScope.() -> BlockData =
            {
                val data = baseBlock.get().createBlockData() as BukkitDoor
                val open = getPropertyValueOrNull(OPEN) ?: false
                data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
                data.half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
                data.hinge = getPropertyValueOrNull(DOOR_HINGE) ?: BukkitDoor.Hinge.LEFT
                data.isOpen = open
                data.isPowered =
                    if (baseBlock == BlockTypeEntries.IRON_DOOR) !open else (getPropertyValueOrNull(POWERED) ?: false)
                data
            }

        /**
         * Pure vanilla door hinge selection algorithm matching `DoorBlock.getHinge`.
         */
        internal fun computeHinge(
            facing: BlockFace,
            solidBias: Int,
            leftIsDoor: Boolean,
            rightIsDoor: Boolean,
            localClickX: Double,
            localClickZ: Double
        ): BukkitDoor.Hinge {
            if ((!leftIsDoor || rightIsDoor) && solidBias <= 0) {
                if ((!rightIsDoor || leftIsDoor) && solidBias == 0) {
                    val stepX = facing.modX
                    val stepZ = facing.modZ
                    return if ((stepX < 0 && localClickZ < 0.5) ||
                        (stepX > 0 && localClickZ > 0.5) ||
                        (stepZ < 0 && localClickX > 0.5) ||
                        (stepZ > 0 && localClickX < 0.5)
                    ) {
                        BukkitDoor.Hinge.RIGHT
                    } else {
                        BukkitDoor.Hinge.LEFT
                    }
                }
                return BukkitDoor.Hinge.LEFT
            }
            return BukkitDoor.Hinge.RIGHT
        }

    }

}
