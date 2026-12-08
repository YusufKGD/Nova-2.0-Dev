/*
 * Implemented for Nova 2.0 following vanilla ButtonBlock semantics with face attachment,
 * timed redstone pulses, optional arrow activation, SoundEngine-aware click audio, and
 * bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.world.entity.projectile.arrow.AbstractArrow
import net.minecraft.world.level.redstone.ExperimentalRedstoneUtils
import net.minecraft.world.phys.AABB
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Switch as BukkitSwitch
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.center
import xyz.xenondevs.nova.util.nmsBlockState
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
 * Implements vanilla-accurate button behavior:
 * - Attaches to floors, ceilings, and walls via [FaceAttached]
 * - Emits a full-strength (`15`) redstone pulse for [ticksToStayPressed] ticks when pressed
 * - Optionally stays pressed while an arrow is embedded inside its bounds ([canBeActivatedByArrows])
 * - Plays [clickOnSound] / [clickOffSound] while avoiding double-play when a client predicts sounds
 * - Automatically adds [ATTACH_FACE], [FACING_HORIZONTAL], and [POWERED] plus `#minecraft:buttons`
 *
 * @param ticksToStayPressed Number of game ticks the button stays powered after activation (`30` wood, `20` stone).
 * @param canBeActivatedByArrows Whether projectiles (`AbstractArrow`) can trigger and hold the button pressed.
 * @param clickOnSound Sound key played when pressed.
 * @param clickOffSound Sound key played when released.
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
        if (state[POWERED] == true)
            return InteractionResult.Success(swing = false)

        val player = ctx[BlockInteract.SOURCE_PLAYER]
        pressButton(block, state, player)
        return InteractionResult.Success(swing = true)
    }

    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (!canBeActivatedByArrows || state[POWERED] == true)
            return
        checkArrowActivation(block, state)
    }

    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        if (state[POWERED] != true)
            return

        if (canBeActivatedByArrows) {
            checkArrowActivation(block, state)
        } else {
            val released = state.clone().apply { this[POWERED] = false }
            block.setBlockData(released, false)
            notifyRedstoneNeighbors(block, released)
            playButtonSound(block, released, pressed = false, actor = null)
            block.world.sendGameEvent(null, GameEvent.BLOCK_DEACTIVATE, Vector(block.x, block.y, block.z))
        }
    }

    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        if (!movedByPiston && state[POWERED] == true) {
            notifyRedstoneNeighbors(block, state)
        }
    }

    private fun pressButton(block: Block, state: NovaBlockState, actor: Player?) {
        val pressedState = state.clone().apply { this[POWERED] = true }
        block.setBlockData(pressedState, false)
        notifyRedstoneNeighbors(block, pressedState)
        block.scheduleTick(ticksToStayPressed.coerceAtLeast(1))
        playButtonSound(block, pressedState, pressed = true, actor = actor)
        block.world.sendGameEvent(actor, GameEvent.BLOCK_ACTIVATE, Vector(block.x, block.y, block.z))
    }

    private fun checkArrowActivation(block: Block, state: NovaBlockState) {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val detectionBox = AABB(pos)
        val arrows = level.getEntitiesOfClass(AbstractArrow::class.java, detectionBox)
        val hasArrow = arrows.isNotEmpty()
        val wasPowered = state[POWERED] == true

        if (hasArrow != wasPowered) {
            val updated = state.clone().apply { this[POWERED] = hasArrow }
            block.setBlockData(updated, false)
            notifyRedstoneNeighbors(block, updated)
            playButtonSound(block, updated, pressed = hasArrow, actor = null)
            val event = if (hasArrow) GameEvent.BLOCK_ACTIVATE else GameEvent.BLOCK_DEACTIVATE
            val source = arrows.firstOrNull()?.bukkitEntity
            block.world.sendGameEvent(source, event, Vector(block.x, block.y, block.z))
        }

        if (hasArrow) {
            block.scheduleTick(ticksToStayPressed.coerceAtLeast(1))
        }
    }

    private fun notifyRedstoneNeighbors(block: Block, state: NovaBlockState) {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val nmsBlock = state.nmsBlockState.block
        val connected = getConnectedDirection(state)?.toNmsDirection() ?: Direction.UP
        val facing = (state[FACING_HORIZONTAL] ?: BlockFace.NORTH).toNmsDirection()
        val anchorDir = connected.opposite
        val orientation = ExperimentalRedstoneUtils.initialOrientation(
            level,
            anchorDir,
            if (anchorDir.axis.isHorizontal) Direction.UP else facing
        )
        level.updateNeighborsAt(pos, nmsBlock, orientation)
        level.updateNeighborsAt(pos.relative(anchorDir), nmsBlock, orientation)
    }

    private fun playButtonSound(block: Block, state: NovaBlockState, pressed: Boolean, actor: Player?) {
        val soundKey = (if (pressed) clickOnSound else clickOffSound).asString()
        // Vanilla ButtonBlock.playSound uses default volume=1.0f, pitch=1.0f because sounds.json
        // already encodes volume=0.3 and pitch=0.6 (on) / 0.5 (off) on block.*_button.click_on/off.
        val excludeActor = pressed && actor != null && SoundEngine.shouldExcludeInteractingPlayer(state, true)
        val loc = block.center
        if (excludeActor) {
            for (viewer in block.world.players) {
                if (viewer != actor && viewer.location.distanceSquared(loc) <= 256.0) {
                    viewer.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, 1.0f)
                }
            }
        } else {
            block.world.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, 1.0f)
        }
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

        private fun BlockSelectorScope.applyButtonProperties(data: BukkitSwitch): BlockData {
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
        ): Int = if (powered && connectedDirection == queryDirection) 15 else 0

    }

}
