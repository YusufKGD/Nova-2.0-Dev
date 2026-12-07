package com.delightaddons.farmersdelight.behavior

import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.behavior.BlockBehavior
import xyz.xenondevs.nova.world.block.behavior.Bush
import xyz.xenondevs.nova.world.block.behavior.Crop
import xyz.xenondevs.nova.world.block.behavior.DoublePlant
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

/**
 * Rich Soil Farmland hydration: turns moist when water is within 4 blocks horizontally.
 */
object RichSoilFarmlandBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> = setOf(FdProperties.MOIST)

    private fun hasNearbyWater(block: Block): Boolean {
        val world = block.world
        val bx = block.x
        val by = block.y
        val bz = block.z
        for (dx in -4..4) {
            for (dy in 0..1) {
                for (dz in -4..4) {
                    val b = world.getBlockAt(bx + dx, by + dy, bz + dz)
                    val data = b.blockData
                    if (data.blockType == BlockType.WATER || (data is Waterlogged && data.isWaterlogged)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState = state.clone().apply {
        this[FdProperties.MOIST] = hasNearbyWater(block)
    }

    override fun ticksRandomly(state: NovaBlockState): Boolean = true

    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val moist = hasNearbyWater(block)
        if (state[FdProperties.MOIST] != moist) {
            block.setBlockData(state.clone().apply { this[FdProperties.MOIST] = moist }, false)
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val moist = hasNearbyWater(block)
        if (state[FdProperties.MOIST] == moist) return state
        return state.clone().apply { this[FdProperties.MOIST] = moist }
    }

}

/**
 * Organic Compost maturation (`stage 0..3`) via random ticks or bone meal.
 */
object OrganicCompostBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> = setOf(FdProperties.COMPOST_STAGE)

    override fun ticksRandomly(state: NovaBlockState): Boolean =
        (state[FdProperties.COMPOST_STAGE] ?: 0) < 3

    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val stage = state[FdProperties.COMPOST_STAGE] ?: return
        if (stage < 3 && Random.nextInt(10) == 0) {
            block.setBlockData(state.clone().apply { this[FdProperties.COMPOST_STAGE] = stage + 1 }, false)
        }
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (ctx[BlockInteract.HELD_ITEM_TYPE] != ItemType.BONE_MEAL) return InteractionResult.Pass
        val stage = state[FdProperties.COMPOST_STAGE] ?: return InteractionResult.Pass
        if (stage >= 3) return InteractionResult.Pass
        block.setBlockData(state.clone().apply { this[FdProperties.COMPOST_STAGE] = stage + 1 }, true)
        val loc = block.location.add(0.5, 1.0, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 8, 0.35, 0.2, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

}

/**
 * Crop behavior accepting vanilla farmland, rich soil farmland, and optional extra soil types.
 */
open class DelightCropBehavior(
    agePropertyProvider: () -> IntProperty,
    private val extraSoilKeys: Set<String> = emptySet(),
    private val allowVanillaFarmland: Boolean = true
) : Crop(
    agePropertyProvider = agePropertyProvider,
    requireFarmland = false
) {

    override fun isValidSoil(soilBlock: Block): Boolean =
        isValidSoilData(soilBlock.blockData)

    override fun isValidSoilData(soilData: BlockData): Boolean {
        val key = blockKey(soilData)
        if (allowVanillaFarmland && (key == "minecraft:farmland" || key == "farmersdelight:rich_soil_farmland")) {
            return true
        }
        return key in extraSoilKeys
    }

}

/**
 * Rice crop behavior: also tracks `supporting=true` when `rice_panicles` grows directly above it.
 */
object RiceCropBehavior : DelightCropBehavior(
    agePropertyProvider = { AGE_3 },
    extraSoilKeys = setOf(
        "farmersdelight:rich_soil", "farmersdelight:rich_soil_farmland",
        "minecraft:dirt", "minecraft:grass_block", "minecraft:podzol", "minecraft:coarse_dirt",
        "minecraft:rooted_dirt", "minecraft:mud", "minecraft:clay", "minecraft:sand", "minecraft:red_sand"
    )
) {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = super.stateProperties + FdProperties.RICE_SUPPORTING

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val supporting = blockKey(block.getRelative(BlockFace.UP).blockData) == "farmersdelight:rice_panicles"
        return state.clone().apply { this[FdProperties.RICE_SUPPORTING] = supporting }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val base = super.updateStateOnNeighborChange(block, state, neighbor, neighborState)
        val nova = base as? NovaBlockState ?: return base
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.UP) {
            val supporting = blockKey(neighborState) == "farmersdelight:rice_panicles"
            if (nova[FdProperties.RICE_SUPPORTING] != supporting) {
                return nova.clone().apply { this[FdProperties.RICE_SUPPORTING] = supporting }
            }
        }
        return nova
    }

}

/**
 * Wild plant behavior supporting vanilla vegetation soils, rich soil, rich soil farmland, and optional sand.
 */
class DelightBushBehavior(
    private val allowSand: Boolean = false
) : Bush(requireFarmland = false) {

    override fun isValidSoil(soilBlock: Block): Boolean =
        isValidSoilData(soilBlock.blockData)

    override fun isValidSoilData(soilData: BlockData): Boolean {
        if (super.isValidSoilData(soilData)) return true
        if (allowSand && (soilData.blockType == BlockType.SAND || soilData.blockType == BlockType.RED_SAND || soilData.blockType == BlockType.SUSPICIOUS_SAND)) return true
        val key = blockKey(soilData)
        return key == "farmersdelight:rich_soil" || key == "farmersdelight:rich_soil_farmland"
    }

}

/**
 * 2-block-tall wild rice accepting vegetation soils, rich soil, sand, mud, clay, and gravel.
 */
object WildRiceBehavior : DoublePlant(requireFarmland = false) {

    private val extraSoilKeys = setOf(
        "minecraft:sand", "minecraft:red_sand", "minecraft:clay", "minecraft:mud", "minecraft:gravel",
        "farmersdelight:rich_soil", "farmersdelight:rich_soil_farmland"
    )

    override fun isValidSoil(soilBlock: Block): Boolean =
        isValidSoilData(soilBlock.blockData)

    override fun isValidSoilData(soilData: BlockData): Boolean {
        if (super.isValidSoilData(soilData)) return true
        return blockKey(soilData) in extraSoilKeys
    }

}

/**
 * Sliceable pie (`0 -> 1 -> 2 -> 3 -> break`).
 */
object SliceablePieBehavior : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, FdProperties.PIE_BITES)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[FdProperties.PIE_BITES] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.35, 0.5)
        block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
        if (player != null && player.foodLevel < 20) {
            player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
            player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
        }
        if (current < 3) {
            block.setBlockData(state.clone().apply { this[FdProperties.PIE_BITES] = current + 1 }, true)
        } else {
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.EAT, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * Multi-serving feast dish (`max -> ... -> 1 -> 0 (leftovers) -> break`).
 */
class FeastBlockBehavior(
    private val property: IntProperty,
    private val minBeforeBreak: Int = 0
) : FloorSupportedBehavior() {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, property)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val current = state[property] ?: return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.4, 0.5)
        if (current > minBeforeBreak) {
            block.world.playSound(loc, "minecraft:entity.generic.eat", SoundCategory.BLOCKS, 0.8f, 0.9f + Random.nextFloat() * 0.2f)
            if (player != null && player.foodLevel < 20) {
                player.foodLevel = (player.foodLevel + 2).coerceAtMost(20)
                player.saturation = (player.saturation + 1.0f).coerceAtMost(player.foodLevel.toFloat())
            }
            block.setBlockData(state.clone().apply { this[property] = current - 1 }, true)
        } else {
            block.world.playSound(loc, "minecraft:block.wood.break", SoundCategory.BLOCKS, 0.7f, 1.0f)
            block.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}
