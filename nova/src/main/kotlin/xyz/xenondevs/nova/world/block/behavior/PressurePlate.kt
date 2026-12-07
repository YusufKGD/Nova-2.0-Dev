/*
 * Ported and adapted from CraftEngine's PressurePlateBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS entity detection, redstone signal hooks,
 * scheduled tick release, sound/game-event emission, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.world.entity.Entity as NmsEntity
import net.minecraft.world.entity.EntitySelector
import net.minecraft.world.entity.LivingEntity as NmsLivingEntity
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.phys.AABB
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.AnaloguePowerable
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Powerable
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import org.bukkit.entity.Entity
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.scheduleTick
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Implements vanilla-accurate redstone pressure plate behavior:
 * - Requires a rigid or center-supporting block beneath (`canPlace` / `canSurvive` / neighbor break)
 * - Detects entities inside `TOUCH_AABB` according to [sensitivity] (`EVERYTHING` or `MOBS`)
 * - Holds signal for [pressedTicks] (default 20 ticks) and re-checks via scheduled ticks
 * - Emits weak signal (15) to neighbors and direct strong signal (15) downwards (`BlockFace.UP` query)
 *
 * Automatically adds the [POWERED] state property and `minecraft:pressure_plates` tag.
 */
open class PressurePlate(
    private val sensitivity: Sensitivity = Sensitivity.EVERYTHING,
    private val pressedTicks: Int = 20,
    private val onSound: Key = Key.key("minecraft", "block.wooden_pressure_plate.click_on"),
    private val offSound: Key = Key.key("minecraft", "block.wooden_pressure_plate.click_off")
) : BlockBehavior {

    /**
     * Controls which entities trigger this pressure plate.
     */
    enum class Sensitivity {
        /** Any non-spectator entity (wooden pressure plate behavior). */
        EVERYTHING,

        /** Only non-spectator living entities (stone pressure plate behavior). */
        MOBS
    }

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(POWERED)

    override val tags = provider { setOf(BlockTypeTags.PRESSURE_PLATES) }

    override fun isSignalSource(state: NovaBlockState): Boolean = true

    override fun getSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        computeSignal(state[POWERED] == true)

    override fun getDirectSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        computeDirectSignal(state[POWERED] == true, direction)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val level = block.world.serverLevel
        val belowPos = block.getRelative(BlockFace.DOWN).nmsPos
        return NmsBlock.canSupportRigidBlock(level, belowPos) ||
                NmsBlock.canSupportCenter(level, belowPos, Direction.UP)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (state[POWERED] != true) {
            checkPressed(block, state, entity)
        }
    }

    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        if (state[POWERED] == true) {
            checkPressed(block, state, null)
        }
    }

    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        if (!movedByPiston && state[POWERED] == true) {
            updateNeighbors(block, state)
        }
    }

    private fun checkPressed(block: Block, state: NovaBlockState, triggerEntity: Entity?) {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val entityClass: Class<out NmsEntity> = when (sensitivity) {
            Sensitivity.EVERYTHING -> NmsEntity::class.java
            Sensitivity.MOBS -> NmsLivingEntity::class.java
        }
        val box = TOUCH_AABB.move(pos)
        val hasEntity = level.getEntitiesOfClass(
            entityClass,
            box,
            EntitySelector.NO_SPECTATORS.and { !it.isIgnoringBlockTriggers }
        ).isNotEmpty()

        val wasActive = state[POWERED] == true
        if (hasEntity != wasActive) {
            val updated = state.clone().apply { this[POWERED] = hasEntity }
            block.setBlockData(updated, false)
            updateNeighbors(block, updated)

            val sound = if (hasEntity) onSound else offSound
            block.world.playSound(
                block.location.add(0.5, 0.1, 0.5),
                sound.asString(),
                SoundCategory.BLOCKS,
                0.3f,
                if (hasEntity) 0.8f else 0.7f
            )
            block.world.sendGameEvent(
                triggerEntity,
                if (hasEntity) GameEvent.BLOCK_ACTIVATE else GameEvent.BLOCK_DEACTIVATE,
                Vector(block.x, block.y, block.z)
            )
        }
        if (hasEntity) {
            block.scheduleTick(pressedTicks)
        }
    }

    private fun updateNeighbors(block: Block, state: NovaBlockState) {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        val nmsBlock = state.nmsBlockState.block
        level.updateNeighborsAt(pos, nmsBlock)
        level.updateNeighborsAt(pos.below(), nmsBlock)
    }

    companion object : PressurePlate() {

        private val TOUCH_AABB = AABB(0.125, 0.0, 0.125, 0.875, 0.25, 0.875)

        /**
         * Stone pressure plate preset (`Sensitivity.MOBS`, stone click sounds).
         */
        val STONE: PressurePlate = PressurePlate(
            sensitivity = Sensitivity.MOBS,
            pressedTicks = 20,
            onSound = Key.key("minecraft", "block.stone_pressure_plate.click_on"),
            offSound = Key.key("minecraft", "block.stone_pressure_plate.click_off")
        )

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this pressure plate's
         * `powered` property onto the configured vanilla pressure plate backing block
         * (`resource_pack.generation.backing_blocks.pressure_plate`, defaulting to
         * `minecraft:crimson_pressure_plate`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyPlateProperties(BackingBlockConfig.pressurePlate())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this pressure plate's
         * `powered` property onto an explicit vanilla pressure plate [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyPlateProperties(baseBlock.get().createBlockData() as Powerable)
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` using the configured weighted
         * pressure plate backing block (`resource_pack.generation.backing_blocks.weighted_pressure_plate`,
         * defaulting to `minecraft:heavy_weighted_pressure_plate`).
         */
        fun weightedCollider(): BlockSelectorScope.() -> BlockData = {
            applyWeightedPlateProperties(BackingBlockConfig.weightedPressurePlate())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` using an explicit weighted
         * pressure plate [baseBlock].
         */
        fun weightedCollider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyWeightedPlateProperties(baseBlock.get().createBlockData() as AnaloguePowerable)
        }

        private fun BlockSelectorScope.applyPlateProperties(data: Powerable): Powerable {
            data.isPowered = getPropertyValueOrNull(POWERED) ?: false
            return data
        }

        private fun BlockSelectorScope.applyWeightedPlateProperties(data: AnaloguePowerable): AnaloguePowerable {
            data.power = if (getPropertyValueOrNull(POWERED) == true) data.maximumPower else 0
            return data
        }

        internal fun computeSignal(powered: Boolean): Int = if (powered) 15 else 0

        internal fun computeDirectSignal(powered: Boolean, queryDirection: BlockFace): Int =
            if (powered && queryDirection == BlockFace.UP) 15 else 0

    }

}
