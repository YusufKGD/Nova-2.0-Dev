/*
 * Implemented for Nova 2.0 following vanilla CropBlock semantics with native random ticks,
 * vanilla farmland moisture/neighbor growth speed calculation, bonemeal support, optional
 * right-click harvesting, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Ageable
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem
import kotlin.random.Random

/**
 * Implements vanilla-accurate multi-stage crop behavior:
 * - Farmland survival (or custom soil when [requireFarmland] is `false`)
 * - Vanilla random-tick growth using farmland moisture, neighboring crop density, and light level
 * - Bone meal fertilization via right-click (`ItemType.BONE_MEAL`) with particles, sound, and survival consumption
 * - Optional right-click harvest-and-replant ([harvestOnRightClick]) for berry/re-harvestable crops
 * - Automatically registers [ageProperty] and the `minecraft:crops` tag
 *
 * @param ageProperty The integer age property for this crop (defaults to [AGE_7], ages `0..7`).
 * @param minLightLevel Minimum raw light level required for natural growth (vanilla default: `9`).
 * @param growthSpeedMultiplier Multiplier applied to the vanilla growth speed formula (`1.0` = vanilla).
 * @param bonemealGrowthRange Inclusive range of ages added per bone meal use (vanilla default: `2..5`).
 * @param requireFarmland When `true` (vanilla default), requires farmland directly beneath the crop.
 * @param harvestOnRightClick Optional handler called when right-clicking a mature crop (`age == maxAge`).
 * Returning a non-empty list of [ItemStack] drops them at the block and resets the crop to [replantAge].
 * @param replantAge The age to reset the crop to after a right-click harvest (defaults to `0`).
 * @param fireGrowEvent Whether to fire [BlockGrowEvent] before advancing crop age (defaults to `true`).
 */
open class Crop(
    private val agePropertyProvider: () -> IntProperty = { AGE_7 },
    private val minLightLevel: Int = 9,
    private val growthSpeedMultiplier: Double = 1.0,
    private val bonemealGrowthRange: IntRange = 2..5,
    requireFarmland: Boolean = true,
    private val replantAge: Int = 0,
    private val fireGrowEvent: Boolean = true,
    private val harvestOnRightClick: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null
) : Bush(requireFarmland = requireFarmland) {
    
    val ageProperty: IntProperty by lazy(agePropertyProvider)
    
    val maxAge: Int by lazy { ageProperty.values.max() }
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ageProperty)
    
    override val tags = provider { setOf(BlockTypeTags.CROPS) }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean =
        (state[ageProperty] ?: 0) < maxAge
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val currentAge = state[ageProperty] ?: return
        if (currentAge >= maxAge)
            return
        if (block.lightLevel < minLightLevel)
            return
        
        val speed = computeVanillaGrowthSpeed(block, state.blockType) * growthSpeedMultiplier
        if (speed <= 0.0)
            return
        
        val bound = (25.0 / speed).toInt().coerceAtLeast(1)
        if (Random.nextInt(bound) == 0) {
            val next = state.clone().apply { this[ageProperty] = (currentAge + 1).coerceAtMost(maxAge) }
            tryGrow(block, next)
        }
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val isBonemeal = heldItem.type.asItemType() == ItemType.BONE_MEAL ||
            heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == false
        if (!isBonemeal)
            return InteractionResult.Pass
        
        val currentAge = state[ageProperty] ?: return InteractionResult.Pass
        if (currentAge >= maxAge)
            return InteractionResult.Pass
        
        val bonus = Random.nextInt(bonemealGrowthRange.first, bonemealGrowthRange.last + 1)
        val newAge = (currentAge + bonus).coerceAtMost(maxAge)
        val grown = state.clone().apply { this[ageProperty] = newAge }
        if (!tryGrow(block, grown))
            return InteractionResult.Pass
        
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.35, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.25, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }
    
    private fun tryGrow(block: Block, targetState: NovaBlockState): Boolean {
        if (fireGrowEvent) {
            val newState = block.state.apply { blockData = targetState }
            val event = BlockGrowEvent(block, newState)
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return false
            block.setBlockData(event.newState.blockData, false)
        } else {
            block.setBlockData(targetState, false)
        }
        return true
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val harvest = harvestOnRightClick ?: return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == true)
            return InteractionResult.Pass
        val currentAge = state[ageProperty] ?: return InteractionResult.Pass
        if (currentAge < maxAge)
            return InteractionResult.Pass
        
        val drops = harvest(block, state)
        if (drops.isEmpty())
            return InteractionResult.Pass
        
        val resetState = state.clone().apply { this[ageProperty] = replantAge.coerceIn(0, maxAge) }
        block.setBlockData(resetState, false)
        val dropLoc = block.location.add(0.5, 0.5, 0.5)
        drops.forEach { block.world.dropItemNaturally(dropLoc, it) }
        block.world.playSound(dropLoc, "minecraft:block.sweet_berry_bush.pick_berries", SoundCategory.BLOCKS, 1.0f, 0.9f + Random.nextFloat() * 0.2f)
        block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }
    
    /**
     * Checks whether this crop state is fully mature (`age == maxAge`).
     */
    fun isMature(state: NovaBlockState): Boolean =
        (state[ageProperty] ?: 0) >= maxAge
    
    companion object : Crop() {
        
        /**
         * Creates a per-state `categorySelector` for `NovaBlockBuilder.stateBacked(categorySelector = ...)`
         * that assigns newly planted / young crop stages (`age <= attachedMaxAge`) to
         * [BackingStateCategory.TRIPWIRE_ATTACHED] (1.5px low hitbox) and grown / near-grown stages
         * (`age > attachedMaxAge`) to [BackingStateCategory.TRIPWIRE_UNATTACHED] (8px tall hitbox).
         *
         * Uses zero display entities while real tripwire states remain available, and automatically
         * falls back to shared `torchflower_crop` state stealing only if all tripwire states run out.
         */
        fun backingCategories(
            ageProperty: () -> IntProperty = { AGE_7 },
            attachedMaxAge: Int? = null
        ): BlockSelectorScope.() -> List<BackingStateCategory> = {
            val prop = ageProperty()
            val age = getPropertyValueOrNull(prop) ?: 0
            val maxPropAge = prop.values.max().coerceAtLeast(1)
            val threshold = attachedMaxAge ?: ((maxPropAge - 1) / 2)
            if (age <= threshold) {
                listOf(BackingStateCategory.TRIPWIRE_ATTACHED, BackingStateCategory.TRIPWIRE_UNATTACHED)
            } else {
                listOf(BackingStateCategory.TRIPWIRE_UNATTACHED, BackingStateCategory.TRIPWIRE_ATTACHED)
            }
        }
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * [ageProperty] onto a shared vanilla ageable crop collider (defaulting to
         * [BlockTypeEntries.TORCHFLOWER_CROP], using `age=0` for seedlings and `age=1` for grown
         * stages without stealing wheat/potatoes).
         *
         * Prefer `stateBacked(categorySelector = Crop.backingCategories(...))` first for zero-entity
         * tripwire-backed crops.
         */
        fun collider(
            ageProperty: () -> IntProperty = { AGE_7 },
            baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.TORCHFLOWER_CROP
        ): BlockSelectorScope.() -> BlockData = {
            val prop = ageProperty()
            val data = baseBlock.get().createBlockData()
            if (data is Ageable) {
                val age = getPropertyValueOrNull(prop) ?: 0
                val maxPropAge = prop.values.max().coerceAtLeast(1)
                val scaled = ((age.toDouble() / maxPropAge.toDouble()) * data.maximumAge).toInt()
                data.age = scaled.coerceIn(0, data.maximumAge)
            }
            data
        }
        
        /**
         * Computes vanilla `CropBlock.getGrowthSpeed` from the 3x3 soil neighborhood and adjacent
         * same-crop rows/diagonals.
         */
        internal fun computeVanillaGrowthSpeed(block: Block, cropType: BlockType): Double {
            var speed = 1.0
            val below = block.getRelative(BlockFace.DOWN)
            
            for (dx in -1..1) {
                for (dz in -1..1) {
                    val soil = below.getRelative(dx, 0, dz).blockData.nmsBlockState
                    var bonus = 0.0
                    if (soil.`is`(Blocks.FARMLAND)) {
                        bonus = if (soil.getValue(BlockStateProperties.MOISTURE) > 0) 3.0 else 1.0
                    }
                    if (dx != 0 || dz != 0) {
                        bonus /= 4.0
                    }
                    speed += bonus
                }
            }
            
            val hasNorth = isSameCrop(block.getRelative(BlockFace.NORTH), cropType)
            val hasSouth = isSameCrop(block.getRelative(BlockFace.SOUTH), cropType)
            val hasWest = isSameCrop(block.getRelative(BlockFace.WEST), cropType)
            val hasEast = isSameCrop(block.getRelative(BlockFace.EAST), cropType)
            val hasX = hasWest || hasEast
            val hasZ = hasNorth || hasSouth
            
            val penalty = (hasX && hasZ) ||
                isSameCrop(block.getRelative(-1, 0, -1), cropType) ||
                isSameCrop(block.getRelative(1, 0, -1), cropType) ||
                isSameCrop(block.getRelative(1, 0, 1), cropType) ||
                isSameCrop(block.getRelative(-1, 0, 1), cropType)
            
            return if (penalty) speed / 2.0 else speed
        }
        
        private fun isSameCrop(block: Block, cropType: BlockType): Boolean {
            val nova = block.blockData as? NovaBlockState ?: return false
            return nova.blockType == cropType
        }
        
        /**
         * Pure growth-speed math helper for unit tests.
         */
        internal fun computeGrowthSpeedFromInputs(
            centerSoilWet: Boolean,
            centerSoilFarmland: Boolean,
            surroundingDryFarmland: Int,
            surroundingWetFarmland: Int,
            crowdedPenalty: Boolean
        ): Double {
            var speed = 1.0
            if (centerSoilFarmland) {
                speed += if (centerSoilWet) 3.0 else 1.0
            }
            speed += surroundingDryFarmland * 0.25
            speed += surroundingWetFarmland * 0.75
            return if (crowdedPenalty) speed / 2.0 else speed
        }
        
    }
    
}
