package com.delightaddons.rusticdelight.behavior

import net.kyori.adventure.key.Key
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockSupport
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Autofiller
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.behavior.BlockBehavior
import xyz.xenondevs.nova.world.block.behavior.Bush
import xyz.xenondevs.nova.world.block.behavior.Crop
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

object RdProperties {
    val PANCAKE_STACK: IntProperty = IntProperty(Key.key("rusticdelight", "stack"), 1..12, 6, Autofiller.from { 6 })
    val PIE_BITES: IntProperty = IntProperty(Key.key("rusticdelight", "bites"), 0..3, 0, Autofiller.from { 0 })
    val SERVINGS_3: IntProperty = IntProperty(Key.key("rusticdelight", "servings_3"), 0..3, 3, Autofiller.from { 3 })
    val SERVINGS_8: IntProperty = IntProperty(Key.key("rusticdelight", "servings_8"), 0..8, 8, Autofiller.from { 8 })
}

internal fun blockKey(data: BlockData): String =
    data.blockType.key().asString()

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
 * Crop behavior supporting both vanilla farmland and Farmer's Delight rich soil farmland.
 */
class DelightCropBehavior(
    agePropertyProvider: () -> IntProperty,
    private val extraSoilKeys: Set<String> = emptySet()
) : Crop(
    agePropertyProvider = agePropertyProvider,
    requireFarmland = false
) {

    override fun isValidSoil(soilBlock: Block): Boolean =
        isValidSoilData(soilBlock.blockData)

    override fun isValidSoilData(soilData: BlockData): Boolean {
        val key = blockKey(soilData)
        if (key == "minecraft:farmland" || key == "farmersdelight:rich_soil_farmland") return true
        return key in extraSoilKeys
    }

}

/**
 * Wild plant behavior supporting vanilla vegetation soils plus Farmer's Delight rich soil & rich soil farmland.
 */
object DelightBushBehavior : Bush(requireFarmland = false) {

    override fun isValidSoil(soilBlock: Block): Boolean =
        isValidSoilData(soilBlock.blockData)

    override fun isValidSoilData(soilData: BlockData): Boolean {
        if (super.isValidSoilData(soilData)) return true
        val key = blockKey(soilData)
        return key == "farmersdelight:rich_soil" || key == "farmersdelight:rich_soil_farmland"
    }

}

/**
 * Stackable pancake tower (`1..12`, placed at `6`).
 * - Right-click with the matching pancake item (single or stack) to add `+1` up to `12`.
 * - Right-click with an empty/other hand to eat `-1` pancake until the last one removes the block.
 */
class PancakeStackBehavior(
    private val singleItemKey: String,
    private val stackItemKey: String
) : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, RdProperties.PANCAKE_STACK)

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldKey = ctx[BlockInteract.HELD_ITEM_TYPE].key().asString()
        if (heldKey != singleItemKey && heldKey != stackItemKey)
            return InteractionResult.Pass

        val current = state[RdProperties.PANCAKE_STACK] ?: return InteractionResult.Pass
        if (current >= 12)
            return InteractionResult.Pass

        val next = state.clone().apply { this[RdProperties.PANCAKE_STACK] = current + 1 }
        block.setBlockData(next, true)
        val loc = block.location.add(0.5, 0.4, 0.5)
        block.world.playSound(loc, "minecraft:block.wool.place", SoundCategory.BLOCKS, 0.9f, 1.0f + Random.nextFloat() * 0.15f)
        block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[RdProperties.PANCAKE_STACK] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.4, 0.5)
        block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
        if (player != null && player.foodLevel < 20) {
            player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
            player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
        }
        if (current > 1) {
            val next = state.clone().apply { this[RdProperties.PANCAKE_STACK] = current - 1 }
            block.setBlockData(next, true)
        } else {
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.EAT, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * Increasing-bites sliceable cheesecake (`0 -> 1 -> 2 -> 3 -> break`).
 */
object SliceablePieBehavior : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, RdProperties.PIE_BITES)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[RdProperties.PIE_BITES] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.35, 0.5)
        block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
        if (player != null && player.foodLevel < 20) {
            player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
            player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
        }
        if (current < 3) {
            val next = state.clone().apply { this[RdProperties.PIE_BITES] = current + 1 }
            block.setBlockData(next, true)
        } else {
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.EAT, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * Multi-serving feast dish (`maxServings -> ... -> 1 -> 0 (leftovers) -> break`).
 */
class FeastBlockBehavior(
    private val property: IntProperty
) : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, property)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[property] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.4, 0.5)
        if (current > 0) {
            block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
            if (player != null && player.foodLevel < 20) {
                player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
                player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
            }
            val next = state.clone().apply { this[property] = current - 1 }
            block.setBlockData(next, true)
        } else {
            block.world.playSound(loc, "minecraft:block.wood.break", SoundCategory.BLOCKS, 0.7f, 1.0f)
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}
