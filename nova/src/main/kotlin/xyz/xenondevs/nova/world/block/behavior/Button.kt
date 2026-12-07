/*
 * Ported and adapted from CraftEngine's ButtonBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS redstone signal hooks,
 * arrow activation, scheduled tick release, sound/game-event emission, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.EntitySelector
import net.minecraft.world.entity.projectile.arrow.AbstractArrow
import net.minecraft.world.level.redstone.ExperimentalRedstoneUtils
import net.minecraft.world.phys.shapes.CollisionContext
import org.bukkit.Axis
import org.bukkit.GameEvent
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Switch as BukkitSwitch
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.scheduleTick
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Implements vanilla-accurate redstone button behavior (wooden or stone style):
 * - Attaches to sturdy floor, wall, or ceiling faces via [FaceAttached]
 * - Right-click press with configurable [ticksToStayPressed] (30 for wood, 20 for stone)
 * - Optional arrow activation via [canBeActivatedByArrows]
 * - Emits full weak redstone signal (15) and directional strong signal (15) into the anchor block
 * - Updates redstone neighbors on press, release, and removal
 *
 * Automatically adds [ATTACH_FACE], [FACING_HORIZONTAL], and [POWERED] state properties,
 * plus the `minecraft:buttons` tag.
 */
open class Button(
    private val ticksToStayPressed: Int = 30,
    private val canBeActivatedByArrows: Boolean = true,
    private val clickOnSound: Key = Key.key("minecraft", "block.wooden_button.click_on"),
    private val clickOffSound: Key = Key.key("minecraft", "block.wooden_button.click_off")
) : FaceAttached() {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ATTACH_FACE, FACING_HORIZONTAL, POWERED)

    override val tags = provider { setOf(BlockTypeTags.BUTTONS) }

    override fun isSignalSource(state: NovaBlockState): Boolean = true

    override fun getSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        computeSignal(state[POWERED] == true)

    override fun getDirectSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int {
        val connected = getConnectedDirection(state) ?: return 0
        return computeDirectSignal(state[POWERED] == true, connected, direction)
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (state[POWERED] != true) {
            press(block, state, ctx[BlockInteract.SOURCE_PLAYER])
        }
        return InteractionResult.Success(swing = true)
    }

    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        if (state[POWERED] == true) {
            checkPressed(block, state)
        }
    }

    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (canBeActivatedByArrows && state[POWERED] != true) {
            checkPressed(block, state)
        }
    }

    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        if (!movedByPiston && state[POWERED] == true) {
            updateNeighbors(block, state)
        }
    }

    private fun press(block: Block, state: NovaBlockState, source: Entity?) {
        val poweredState = state.clone().apply { this[POWERED] = true }
        block.setBlockData(poweredState, true)
        updateNeighbors(block, poweredState)
        block.scheduleTick(ticksToStayPressed)
        playSound(block, poweredState, true, source)
        block.world.sendGameEvent(source, GameEvent.BLOCK_ACTIVATE, Vector(block.x, block.y, block.z))
    }

    private fun checkPressed(block: Block, state: NovaBlockState) {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val nmsState = state.nmsBlockState
        val arrow = if (canBeActivatedByArrows) {
            val shape = nmsState.getShape(level, pos, CollisionContext.empty())
            if (shape.isEmpty) null
            else level.getEntitiesOfClass(
                AbstractArrow::class.java,
                shape.bounds().move(pos),
                EntitySelector.NO_SPECTATORS
            ).firstOrNull()
        } else null

        val shouldBeOn = arrow != null
        val wasOn = state[POWERED] == true
        if (shouldBeOn != wasOn) {
            val updated = state.clone().apply { this[POWERED] = shouldBeOn }
            block.setBlockData(updated, true)
            updateNeighbors(block, updated)
            playSound(block, updated, shouldBeOn)
            block.world.sendGameEvent(
                arrow?.bukkitEntity,
                if (shouldBeOn) GameEvent.BLOCK_ACTIVATE else GameEvent.BLOCK_DEACTIVATE,
                Vector(block.x, block.y, block.z)
            )
        }
        if (shouldBeOn) {
            block.scheduleTick(ticksToStayPressed)
        }
    }

    private fun updateNeighbors(block: Block, state: NovaBlockState) {
        val connected = getConnectedDirection(state) ?: return
        val opposite = connected.oppositeFace
        val nmsOpposite = CraftBlock.blockFaceToNotch(opposite) ?: return
        val facing = state[FACING_HORIZONTAL] ?: BlockFace.NORTH
        val nmsUp = if (opposite.axis == Axis.X || opposite.axis == Axis.Z) {
            Direction.UP
        } else {
            CraftBlock.blockFaceToNotch(facing) ?: Direction.NORTH
        }
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val nmsBlock = state.nmsBlockState.block
        val orientation = ExperimentalRedstoneUtils.initialOrientation(level, nmsOpposite, nmsUp)
        level.updateNeighborsAt(pos, nmsBlock, orientation)
        level.updateNeighborsAt(pos.relative(nmsOpposite), nmsBlock, orientation)
    }

    private fun playSound(block: Block, state: NovaBlockState, on: Boolean, source: Entity? = null) {
        val sound = if (on) clickOnSound else clickOffSound
        val except = if (SoundEngine.shouldExcludeInteractingPlayer(state, on)) {
            (source as? Player)?.nmsEntity
        } else {
            null
        }
        block.world.serverLevel.playSound(
            except,
            block.nmsPos,
            SoundEvent.createVariableRangeEvent(Identifier.parse(sound.asString())),
            SoundSource.BLOCKS,
            0.3f,
            if (on) 0.6f else 0.5f
        )
    }

    companion object : Button() {

        /**
         * Stone-button preset (20-tick press duration, not activatable by arrows, stone click sounds).
         */
        val STONE: Button = Button(
            ticksToStayPressed = 20,
            canBeActivatedByArrows = false,
            clickOnSound = Key.key("minecraft", "block.stone_button.click_on"),
            clickOffSound = Key.key("minecraft", "block.stone_button.click_off")
        )

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this button's
         * `face`, `facing`, and `powered` properties onto the configured vanilla button backing
         * block (`resource_pack.generation.backing_blocks.button`, defaulting to
         * `minecraft:crimson_button`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyButtonProperties(BackingBlockConfig.button())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this button's
         * `face`, `facing`, and `powered` properties onto an explicit vanilla button [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyButtonProperties(baseBlock.get().createBlockData() as BukkitSwitch)
        }

        private fun BlockSelectorScope.applyButtonProperties(data: BukkitSwitch): BukkitSwitch {
            data.attachedFace = getPropertyValueOrNull(ATTACH_FACE) ?: FaceAttachable.AttachedFace.WALL
            data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            data.isPowered = getPropertyValueOrNull(POWERED) ?: false
            return data
        }

        internal fun computeSignal(powered: Boolean): Int = if (powered) 15 else 0

        internal fun computeDirectSignal(
            powered: Boolean,
            connectedDirection: BlockFace,
            queryDirection: BlockFace
        ): Int =
            if (powered && connectedDirection == queryDirection) 15 else 0

    }

}
