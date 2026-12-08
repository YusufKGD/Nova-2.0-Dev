/*
 * Implemented for Nova 2.0 following vanilla BasePressurePlateBlock and PressurePlateBlock
 * semantics with support validation, entity weight/type detection, timed release, redstone
 * neighbor updates, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.world.entity.Entity as NmsEntity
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
import org.bukkit.entity.Entity
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.center
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.scheduleTick
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Implements vanilla-accurate pressure plate behavior:
 * - Requires a rigid top surface or center-supporting block (such as a fence) underneath
 * - Activates when a matching entity enters the plate's touch box (`0.125..0.875` XZ, `0..0.25` Y)
 * - Emits full-strength (`15`) redstone power to adjacent blocks and strong power into the block below
 * - Remains depressed for [pressedTicks] ticks after the last triggering entity leaves
 * - Automatically adds [POWERED] and the `#minecraft:pressure_plates` tag
 *
 * @param sensitivity Controls whether all entities ([Sensitivity.EVERYTHING]) or only living mobs ([Sensitivity.MOBS]) trigger the plate.
 * @param pressedTicks Minimum number of game ticks the plate stays pressed once triggered.
 * @param onSound Sound key played when depressed.
 * @param offSound Sound key played when released.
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

    override val tags = provider {
        when (sensitivity) {
            Sensitivity.EVERYTHING -> setOf(BlockTypeTags.PRESSURE_PLATES, BlockTypeTags.WOODEN_PRESSURE_PLATES)
            Sensitivity.MOBS -> setOf(BlockTypeTags.PRESSURE_PLATES, BlockTypeTags.STONE_PRESSURE_PLATES)
        }
    }

    override fun isSignalSource(state: NovaBlockState): Boolean = true

    override fun getSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        computeSignal(state[POWERED] == true)

    override fun getDirectSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        computeDirectSignal(state[POWERED] == true, direction)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val level = block.world.serverLevel
        val belowPos = block.nmsPos.below()
        return NmsBlock.canSupportRigidBlock(level, belowPos) ||
                NmsBlock.canSupportCenter(level, belowPos, Direction.UP)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (changedDir == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (state[POWERED] == true)
            return
        refreshPressedState(block, state, triggerEntity = entity)
    }

    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        if (state[POWERED] != true)
            return
        refreshPressedState(block, state, triggerEntity = null)
    }

    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        if (!movedByPiston && state[POWERED] == true) {
            notifyRedstoneNeighbors(block, state)
        }
    }

    private fun refreshPressedState(block: Block, state: NovaBlockState, triggerEntity: Entity?) {
        val nowPowered = hasTriggeringEntity(block)
        val wasPowered = state[POWERED] == true

        if (nowPowered != wasPowered) {
            val updated = state.clone().apply { this[POWERED] = nowPowered }
            block.setBlockData(updated, false)
            notifyRedstoneNeighbors(block, updated)

            // Vanilla BasePressurePlateBlock.checkPressed uses default volume=1.0f, pitch=1.0f because
            // sounds.json already encodes volume=0.3 and pitch=0.8/0.7 (wood) or 0.6/0.5 (stone).
            val soundKey = (if (nowPowered) onSound else offSound).asString()
            block.world.playSound(block.center, soundKey, SoundCategory.BLOCKS, 1.0f, 1.0f)

            val gameEvent = if (nowPowered) GameEvent.BLOCK_ACTIVATE else GameEvent.BLOCK_DEACTIVATE
            block.world.sendGameEvent(triggerEntity, gameEvent, Vector(block.x, block.y, block.z))
        }

        if (nowPowered) {
            block.scheduleTick(pressedTicks.coerceAtLeast(1))
        }
    }

    private fun hasTriggeringEntity(block: Block): Boolean {
        val level = block.world.serverLevel
        val box = TOUCH_AABB.move(block.nmsPos)
        val targetClass: Class<out NmsEntity> = when (sensitivity) {
            Sensitivity.EVERYTHING -> NmsEntity::class.java
            Sensitivity.MOBS -> NmsLivingEntity::class.java
        }
        val matches = level.getEntitiesOfClass(targetClass, box) { entity ->
            !entity.isSpectator && !entity.isIgnoringBlockTriggers
        }
        return matches.isNotEmpty()
    }

    private fun notifyRedstoneNeighbors(block: Block, state: NovaBlockState) {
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
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this pressure plate's
         * `powered` property onto the configured weighted pressure plate backing block
         * (`resource_pack.generation.backing_blocks.weighted_pressure_plate`, defaulting to
         * `minecraft:heavy_weighted_pressure_plate`).
         */
        fun weightedCollider(): BlockSelectorScope.() -> BlockData = {
            applyWeightedPlateProperties(BackingBlockConfig.weightedPressurePlate())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this pressure plate's
         * `powered` property onto an explicit vanilla weighted pressure plate [baseBlock].
         */
        fun weightedCollider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyWeightedPlateProperties(baseBlock.get().createBlockData() as AnaloguePowerable)
        }

        private fun BlockSelectorScope.applyPlateProperties(data: Powerable): BlockData {
            data.isPowered = getPropertyValueOrNull(POWERED) ?: false
            return data
        }

        private fun BlockSelectorScope.applyWeightedPlateProperties(data: AnaloguePowerable): BlockData {
            data.power = if (getPropertyValueOrNull(POWERED) == true) data.maximumPower else 0
            return data
        }

        internal fun computeSignal(powered: Boolean): Int = if (powered) 15 else 0

        internal fun computeDirectSignal(powered: Boolean, queryDirection: BlockFace): Int =
            if (powered && queryDirection == BlockFace.UP) 15 else 0

    }

}
