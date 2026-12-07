package com.delightaddons.brewinandchewin.behavior

import net.kyori.adventure.key.Key
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockSupport
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Autofiller
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.behavior.BlockBehavior
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.BooleanProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_1
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

object BcProperties {
    val KEG_VERTICAL: BooleanProperty = BooleanProperty(Key.key("brewinandchewin", "vertical"), false)
    val FONDUE_LEVEL: IntProperty = IntProperty(Key.key("brewinandchewin", "level"), 1..3, 3, Autofiller.from { 3 })
    val CHEESE_SERVINGS: IntProperty = IntProperty(Key.key("brewinandchewin", "servings"), 0..3, 3, Autofiller.from { 3 })
    val PIZZA_SERVINGS: IntProperty = IntProperty(Key.key("brewinandchewin", "pizza_servings"), 0..3, 3, Autofiller.from { 3 })
    val QUICHE_BITES: IntProperty = IntProperty(Key.key("brewinandchewin", "bites"), 0..3, 0, Autofiller.from { 0 })
}

internal fun hasSturdyFloor(block: Block): Boolean {
    val below = block.getRelative(BlockFace.DOWN)
    if (below.isEmpty || below.isLiquid) return false
    return below.blockData.isFaceSturdy(BlockFace.UP, BlockSupport.CENTER)
}

/**
 * Requires a sturdy supporting face beneath the block; breaks cleanly if support is removed.
 */
open class FloorSupportedBehavior : BlockBehavior {

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        hasSturdyFloor(block)

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.DOWN && !canSurvive(block, state)) {
            return BlockType.AIR.createBlockData()
        }
        return state
    }

}

/**
 * Keg placement: upright (`vertical=true`) when placed while sneaking, horizontal (`vertical=false`) otherwise.
 */
object KegBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, BcProperties.KEG_VERTICAL)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val sneaking = ctx.resolve(BlockPlace.SOURCE_PLAYER)?.isSneaking == true
        return state.clone().apply {
            this[BcProperties.KEG_VERTICAL] = sneaking
        }
    }

}

/**
 * Decreasing-servings food/pot block (fondue pot, cheese wheels, pizza).
 * Right-clicking steps servings down until the last serving removes the block.
 */
class DecreasingServingsBehavior(
    private val property: IntProperty,
    private val minValue: Int,
    private val withHorizontalFacing: Boolean,
    private val sound: String = "minecraft:entity.generic.eat",
    private val restoreFood: Int = 2
) : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        if (withHorizontalFacing) setOf(FACING_HORIZONTAL, property) else setOf(property)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[property] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.4, 0.5)
        block.world.playSound(loc, sound, SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
        if (player != null && player.foodLevel < 20) {
            player.foodLevel = (player.foodLevel + restoreFood).coerceAtMost(20)
            player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
        }
        if (current > minValue) {
            val next = state.clone().apply { this[property] = current - 1 }
            block.setBlockData(next, true)
        } else {
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.EAT, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * Increasing-bites sliceable pie/quiche block (`0 -> 1 -> 2 -> 3 -> break`).
 */
class IncreasingBitesBehavior(
    private val property: IntProperty,
    private val maxBites: Int = 3
) : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, property)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[property] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.35, 0.5)
        block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
        if (player != null && player.foodLevel < 20) {
            player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
            player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
        }
        if (current < maxBites) {
            val next = state.clone().apply { this[property] = current + 1 }
            block.setBlockData(next, true)
        } else {
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.EAT, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * Unripe cheese wheel: ripens from `age=0` (unripe) to `age=1` (semiripe) on random ticks or bone meal.
 */
object UnripeCheeseWheelBehavior : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> = setOf(AGE_1)

    override fun ticksRandomly(state: NovaBlockState): Boolean =
        (state[AGE_1] ?: 0) < 1

    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val age = state[AGE_1] ?: return
        if (age < 1 && Random.nextInt(12) == 0) {
            val next = state.clone().apply { this[AGE_1] = 1 }
            block.setBlockData(next, true)
        }
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (ctx[BlockInteract.HELD_ITEM_TYPE] != ItemType.BONE_MEAL)
            return InteractionResult.Pass
        val age = state[AGE_1] ?: return InteractionResult.Pass
        if (age >= 1)
            return InteractionResult.Pass

        val next = state.clone().apply { this[AGE_1] = 1 }
        block.setBlockData(next, true)
        val loc = block.location.add(0.5, 0.35, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 8, 0.3, 0.2, 0.3, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

}
