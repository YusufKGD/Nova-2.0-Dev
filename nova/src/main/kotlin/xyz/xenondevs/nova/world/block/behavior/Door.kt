/*
 * Implemented for Nova 2.0 following vanilla DoorBlock semantics with 2-block placement,
 * automatic hinge selection, hand and redstone toggling, synchronized upper/lower half
 * breaking and break-overlay linking, SoundEngine-aware audio, and impossible-state
 * iron_door collider support.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.world.level.block.Blocks
import org.bukkit.Axis
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Door as BukkitDoor
import org.bukkit.entity.Player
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
import xyz.xenondevs.nova.util.above
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.below
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.center
import xyz.xenondevs.nova.util.nextCartesianClockwise
import xyz.xenondevs.nova.util.nextCartesianCounterclockwise
import xyz.xenondevs.nova.util.nmsBlockState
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
 * - Validates world height, replaceable headroom above, and sturdy support below
 * - Automatically places and synchronizes the upper half (`DOUBLE_BLOCK_HALF = TOP`)
 * - Computes `LEFT` / `RIGHT` hinge based on neighboring walls, adjacent doors, and click quadrant
 * - Supports hand toggling (when [canOpenWithHand] is `true`) and redstone power on either half
 * - Links lower and upper halves via [getLinkedBlocks] for synchronized block-breaking overlays
 * - Uses `minecraft:iron_door` impossible states (`powered = !open`) in [collider] by default
 *   to eliminate client-side hand-toggle prediction and state-stealing collisions
 * - Automatically adds [FACING_HORIZONTAL], [DOUBLE_BLOCK_HALF], [DOOR_HINGE], [OPEN], and [POWERED]
 *   plus `#minecraft:doors`
 *
 * @param canOpenWithHand Whether players can toggle the door by right-clicking (`false` for iron-style doors).
 * @param openSound Sound key played when opened.
 * @param closeSound Sound key played when closed.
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
        val above = block.above
        if (!above.isEmpty && !above.blockData.isReplaceable)
            return false
        return canSurvive(block, data)
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val half = state[DOUBLE_BLOCK_HALF] ?: Bisected.Half.BOTTOM
        return if (half == Bisected.Half.BOTTOM) {
            val level = block.world.serverLevel
            val belowPos = block.nmsPos.below()
            level.getBlockState(belowPos).isFaceSturdy(level, belowPos, Direction.UP)
        } else {
            val belowState = block.below.blockData as? NovaBlockState ?: return false
            belowState.blockType == state.blockType && belowState[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM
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

        val clickedLoc = ctx.resolve(BlockPlace.CLICKED_LOCATION)
        val localX = clickedLoc?.let { it.x - block.x } ?: 0.5
        val localZ = clickedLoc?.let { it.z - block.z } ?: 0.5
        val hinge = resolveHinge(block, state, facing, localX, localZ)

        val powered = block.isBlockIndirectlyPowered || block.above.isBlockIndirectlyPowered
        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
            this[DOOR_HINGE] = hinge
            this[POWERED] = powered
            this[OPEN] = powered
        }
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM)
            return
        val upperState = state.clone().apply {
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
        }
        block.above.setBlockData(upperState, true)
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val partner = if (half == Bisected.Half.BOTTOM) block.above else block.below
        val partnerState = partner.blockData as? NovaBlockState ?: return
        if (partnerState.blockType == state.blockType && partnerState[DOUBLE_BLOCK_HALF] != half) {
            val level = block.world.serverLevel
            level.setBlock(partner.nmsPos, Blocks.AIR.defaultBlockState(), 35)
        }
    }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> {
        val half = state[DOUBLE_BLOCK_HALF] ?: return emptyList()
        val partner = if (half == Bisected.Half.BOTTOM) block.above else block.below
        val partnerState = partner.blockData as? NovaBlockState
        return if (partnerState != null && partnerState.blockType == state.blockType && partnerState[DOUBLE_BLOCK_HALF] != half) {
            listOf(block, partner)
        } else {
            listOf(block)
        }
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass

        val newOpen = state[OPEN] != true
        val updated = state.clone().apply { this[OPEN] = newOpen }
        block.setBlockData(updated, false)
        syncPartnerHalf(block, updated)

        val player = ctx[BlockInteract.SOURCE_PLAYER]
        playDoorSound(block, updated, opened = newOpen, actor = player)
        val event = if (newOpen) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
        block.world.sendGameEvent(player, event, Vector(block.x, block.y, block.z))

        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val partner = if (half == Bisected.Half.BOTTOM) block.above else block.below
        val powered = block.isBlockIndirectlyPowered || partner.isBlockIndirectlyPowered
        val wasPowered = state[POWERED] == true
        if (powered == wasPowered)
            return

        val wasOpen = state[OPEN] == true
        val updated = state.clone().apply {
            this[POWERED] = powered
            this[OPEN] = powered
        }
        block.setBlockData(updated, false)
        syncPartnerHalf(block, updated)

        if (wasOpen != powered) {
            playDoorSound(block, updated, opened = powered, actor = null)
            val event = if (powered) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
            block.world.sendGameEvent(null, event, Vector(block.x, block.y, block.z))
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val half = state[DOUBLE_BLOCK_HALF] ?: return state

        if (changedDir.axis == Axis.Y && (half == Bisected.Half.BOTTOM) == (changedDir == BlockFace.UP)) {
            val partner = neighborState as? NovaBlockState
            if (partner != null && partner.blockType == state.blockType && partner[DOUBLE_BLOCK_HALF] != half) {
                return partner.clone().apply {
                    this[DOUBLE_BLOCK_HALF] = half
                }
            }
            return BlockType.AIR.createBlockData()
        }

        if (half == Bisected.Half.BOTTOM && changedDir == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }

        return state
    }

    private fun syncPartnerHalf(block: Block, updatedState: NovaBlockState) {
        val half = updatedState[DOUBLE_BLOCK_HALF] ?: return
        val partner = if (half == Bisected.Half.BOTTOM) block.above else block.below
        val partnerState = partner.blockData as? NovaBlockState ?: return
        if (partnerState.blockType != updatedState.blockType || partnerState[DOUBLE_BLOCK_HALF] == half)
            return

        val newPartner = updatedState.clone().apply {
            this[DOUBLE_BLOCK_HALF] = if (half == Bisected.Half.BOTTOM) Bisected.Half.TOP else Bisected.Half.BOTTOM
        }
        partner.setBlockData(newPartner, false)
    }

    private fun resolveHinge(
        block: Block,
        state: NovaBlockState,
        facing: BlockFace,
        localClickX: Double,
        localClickZ: Double
    ): BukkitDoor.Hinge {
        val level = block.world.serverLevel
        val leftFace = facing.nextCartesianCounterclockwise
        val rightFace = facing.nextCartesianClockwise

        val leftLower = block.getRelative(leftFace)
        val leftUpper = leftLower.above
        val rightLower = block.getRelative(rightFace)
        val rightUpper = rightLower.above

        var solidBias = 0
        if (leftLower.nmsBlockState.isCollisionShapeFullBlock(level, leftLower.nmsPos)) solidBias--
        if (leftUpper.nmsBlockState.isCollisionShapeFullBlock(level, leftUpper.nmsPos)) solidBias--
        if (rightLower.nmsBlockState.isCollisionShapeFullBlock(level, rightLower.nmsPos)) solidBias++
        if (rightUpper.nmsBlockState.isCollisionShapeFullBlock(level, rightUpper.nmsPos)) solidBias++

        val leftIsDoor = isMatchingLowerDoor(leftLower.blockData, state)
        val rightIsDoor = isMatchingLowerDoor(rightLower.blockData, state)

        return computeHinge(facing, solidBias, leftIsDoor, rightIsDoor, localClickX, localClickZ)
    }

    private fun isMatchingLowerDoor(data: BlockData, self: NovaBlockState): Boolean {
        if (data is NovaBlockState) {
            return data.blockType == self.blockType && data[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM
        }
        return data is BukkitDoor && data.half == Bisected.Half.BOTTOM
    }

    private fun playDoorSound(block: Block, state: NovaBlockState, opened: Boolean, actor: Player?) {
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

    companion object : Door() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping door properties
         * onto [baseBlock] (defaulting to [BlockTypeEntries.IRON_DOOR]).
         *
         * When using [BlockTypeEntries.IRON_DOOR], sets `isPowered = !open` to map onto the
         * 32 impossible states never produced by survival vanilla iron doors, preventing both
         * vanilla state collisions and client-side hand-toggle prediction.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.IRON_DOOR): BlockSelectorScope.() -> BlockData =
            {
                val data = baseBlock.get().createBlockData() as BukkitDoor
                val isOpen = getPropertyValueOrNull(OPEN) ?: false
                data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
                data.half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
                data.hinge = getPropertyValueOrNull(DOOR_HINGE) ?: BukkitDoor.Hinge.LEFT
                data.isOpen = isOpen
                data.isPowered = if (baseBlock == BlockTypeEntries.IRON_DOOR) {
                    !isOpen
                } else {
                    getPropertyValueOrNull(POWERED) ?: false
                }
                data
            }

        internal fun computeHinge(
            facing: BlockFace,
            solidBias: Int,
            leftIsDoor: Boolean,
            rightIsDoor: Boolean,
            localClickX: Double,
            localClickZ: Double
        ): BukkitDoor.Hinge {
            if ((!leftIsDoor || rightIsDoor) && solidBias <= 0) {
                if ((!rightIsDoor || leftIsDoor) && solidBias >= 0) {
                    val stepX = facing.modX
                    val stepZ = facing.modZ
                    val clickOnRight = (stepX < 0 && localClickZ < 0.5) ||
                            (stepX > 0 && localClickZ > 0.5) ||
                            (stepZ < 0 && localClickX > 0.5) ||
                            (stepZ > 0 && localClickX < 0.5)
                    return if (clickOnRight) BukkitDoor.Hinge.RIGHT else BukkitDoor.Hinge.LEFT
                }
                return BukkitDoor.Hinge.LEFT
            }
            return BukkitDoor.Hinge.RIGHT
        }

    }

}
