/*
 * Implemented for Nova 2.0 following vanilla SeagrassBlock semantics: strictly underwater short
 * aquatic plants with fixed water fluid state (zero air pockets), sturdy riverbed survival,
 * optional bone-meal upgrade to a tall aquatic plant, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.material.Fluids
import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem

/**
 * Implements vanilla-accurate short underwater plant behavior (`SeagrassBlock`):
 * - Always reports [Fluid.WATER] as its fixed fluid state (`getFixedFluid`) so no air pocket forms underwater
 * - Can only be placed inside a full water source block (`level == 8`) on top of a sturdy non-magma floor
 * - Breaks back into water if its supporting floor is removed
 * - Optionally upgrades into a 2-block-tall [bonemealGrowInto] aquatic plant (e.g. a [DoubleWaterPlant])
 *   when right-clicked with bone meal (firing [BlockGrowEvent] when [fireGrowEvent] is `true`)
 *
 * @param bonemealGrowInto Optional 2-block-tall [BlockType] to grow into on bone meal use.
 * @param forbidMagma Whether to forbid survival on magma blocks (vanilla seagrass default: `true`).
 * @param fireGrowEvent Whether to fire [BlockGrowEvent] when growing via bone meal (defaults to `true`).
 * @param customFloorCheck Optional predicate overriding the default sturdy floor check.
 */
open class WaterPlant(
    private val bonemealGrowInto: RegistryEntry.Paper<BlockType>? = null,
    private val forbidMagma: Boolean = true,
    private val fireGrowEvent: Boolean = true,
    private val customFloorCheck: ((Block) -> Boolean)? = null
) : BlockBehavior {

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.BLOCK }

    override fun getFixedFluid(state: NovaBlockState): Fluid = Fluid.WATER

    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean = false

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.WATER

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (!isFullWaterSource(block))
            return false
        return canSurvive(block, data)
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val below = block.getRelative(BlockFace.DOWN)
        return isValidFloor(below)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val level = block.world.serverLevel
        level.scheduleTick(block.nmsPos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == BlockFace.DOWN && !isValidFloor(neighbor)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val tallEntry = bonemealGrowInto ?: return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val isBonemeal = heldItem.type.asItemType() == ItemType.BONE_MEAL ||
            heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == false
        if (!isBonemeal)
            return InteractionResult.Pass

        val above = block.getRelative(BlockFace.UP)
        if (above.y >= block.world.maxHeight || !isFullWaterSource(above) || above.blockData.nmsBlockState.block != Blocks.WATER)
            return InteractionResult.Pass

        val tallDefault = tallEntry.get().createBlockData()
        val lowerData: BlockData = if (tallDefault is NovaBlockState && tallDefault[DOUBLE_BLOCK_HALF] != null) {
            tallDefault.clone().apply { this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM }
        } else {
            tallDefault
        }
        val upperData: BlockData = if (tallDefault is NovaBlockState && tallDefault[DOUBLE_BLOCK_HALF] != null) {
            tallDefault.clone().apply { this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP }
        } else {
            tallDefault
        }

        if (fireGrowEvent) {
            val lowerEvent = BlockGrowEvent(block, block.state.apply { blockData = lowerData })
            Bukkit.getPluginManager().callEvent(lowerEvent)
            if (lowerEvent.isCancelled)
                return InteractionResult.Pass
            val upperEvent = BlockGrowEvent(above, above.state.apply { blockData = upperData })
            Bukkit.getPluginManager().callEvent(upperEvent)
            if (upperEvent.isCancelled)
                return InteractionResult.Pass
            block.setBlockData(lowerEvent.newState.blockData, false)
            above.setBlockData(upperEvent.newState.blockData, true)
        } else {
            block.setBlockData(lowerData, false)
            above.setBlockData(upperData, true)
        }

        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

    protected open fun isValidFloor(floor: Block): Boolean {
        if (customFloorCheck != null)
            return customFloorCheck.invoke(floor)
        val nmsState = floor.blockData.nmsBlockState
        if (forbidMagma && nmsState.`is`(Blocks.MAGMA_BLOCK))
            return false
        return nmsState.isFaceSturdy(floor.world.serverLevel, floor.nmsPos, Direction.UP, SupportType.FULL)
    }

    companion object : WaterPlant() {

        internal fun isFullWaterSource(block: Block): Boolean {
            val fluidState = block.world.serverLevel.getFluidState(block.nmsPos)
            return fluidState.type == Fluids.WATER && fluidState.amount == 8
        }

        /**
         * Creates a bootstrap-safe underwater non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `dead_tube_coral[waterlogged=true]` collider (never steals ocean seagrass).
         *
         * Prefer `stateBacked(BackingStateCategory.KELP)` first for
         * zero-entity real underwater plant states.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.deadCoralWaterlogged()
        }

        /**
         * Creates a bootstrap-safe underwater non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }

    }

}
