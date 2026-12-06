/*
 * Implemented for Nova 2.0 following vanilla StemBlock / AttachedStemBlock semantics (Melon,
 * Pumpkin, Hami Melon): grows through crop stages, spawns a fruit block on an adjacent empty
 * block above valid soil, converts into an AttachedStem facing the fruit, and reverts to a
 * mature Stem when the fruit is harvested.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import org.bukkit.Bukkit
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockGrowEvent
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import kotlin.random.Random

/**
 * Implements vanilla Melon/Pumpkin stem behavior (`StemBlock`):
 * - Grows from `0` to `maxAge` using vanilla farmland moisture & crowding speed (plus bone meal)
 * - Once mature (`age == maxAge`), on subsequent random ticks picks a horizontal direction; if the
 *   adjacent block is empty and the block below it matches [fruitSoilTags]/[fruitSoilBlocks],
 *   places [fruitBlock] (firing [BlockGrowEvent] if [fireGrowEvent] is `true`) and converts this
 *   stem into [attachedStemBlock] facing the fruit
 */
open class Stem(
    private val fruitBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    private val attachedStemBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    agePropertyProvider: () -> IntProperty = { AGE_7 },
    private val minLightLevel: Int = 9,
    private val growthSpeedMultiplier: Double = 1.0,
    bonemealGrowthRange: IntRange = 2..5,
    requireFarmland: Boolean = true,
    private val fruitSoilTags: Set<TagKey<NmsBlock>> = setOf(BlockTags.DIRT),
    private val fruitSoilBlocks: Set<RegistryEntry.Paper<BlockType>> = setOf(BlockTypeEntries.FARMLAND),
    private val fireGrowEvent: Boolean = true
) : Crop(
    agePropertyProvider = agePropertyProvider,
    minLightLevel = minLightLevel,
    growthSpeedMultiplier = growthSpeedMultiplier,
    bonemealGrowthRange = bonemealGrowthRange,
    requireFarmland = requireFarmland,
    fireGrowEvent = fireGrowEvent
) {
    
    constructor(
        fruitBlock: RegistryEntry.Paper<BlockType>,
        attachedStemBlock: RegistryEntry.Paper<BlockType>,
        agePropertyProvider: () -> IntProperty = { AGE_7 },
        minLightLevel: Int = 9,
        growthSpeedMultiplier: Double = 1.0,
        bonemealGrowthRange: IntRange = 2..5,
        requireFarmland: Boolean = true,
        fruitSoilTags: Set<TagKey<NmsBlock>> = setOf(BlockTags.DIRT),
        fruitSoilBlocks: Set<RegistryEntry.Paper<BlockType>> = setOf(BlockTypeEntries.FARMLAND),
        fireGrowEvent: Boolean = true
    ) : this(
        fruitBlockProvider = { fruitBlock },
        attachedStemBlockProvider = { attachedStemBlock },
        agePropertyProvider = agePropertyProvider,
        minLightLevel = minLightLevel,
        growthSpeedMultiplier = growthSpeedMultiplier,
        bonemealGrowthRange = bonemealGrowthRange,
        requireFarmland = requireFarmland,
        fruitSoilTags = fruitSoilTags,
        fruitSoilBlocks = fruitSoilBlocks,
        fireGrowEvent = fireGrowEvent
    )
    
    private val fruitBlock: RegistryEntry.Paper<BlockType> by lazy(fruitBlockProvider)
    private val attachedStemBlock: RegistryEntry.Paper<BlockType> by lazy(attachedStemBlockProvider)
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val currentAge = state[ageProperty] ?: return
        if (currentAge < maxAge) {
            super.handleRandomTick(block, state)
            return
        }
        
        if (block.lightLevel < minLightLevel)
            return
        
        val speed = computeVanillaGrowthSpeed(block, state.blockType) * growthSpeedMultiplier
        if (speed <= 0.0)
            return
        val bound = (25.0 / speed).toInt().coerceAtLeast(1)
        if (Random.nextInt(bound) != 0)
            return
        
        val dir = HORIZONTAL_FACES[Random.nextInt(HORIZONTAL_FACES.size)]
        val fruitPos = block.getRelative(dir)
        if (!fruitPos.isEmpty)
            return
        
        val soilBelowFruit = fruitPos.getRelative(BlockFace.DOWN).blockData.nmsBlockState
        val validFruitSoil = fruitSoilTags.any { soilBelowFruit.`is`(it) } ||
            fruitSoilBlocks.any { soilBelowFruit.`is`(it.get().nmsBlock) }
        if (!validFruitSoil)
            return
        
        val fruitData = fruitBlock.get().createBlockData()
        val attachedDefault = attachedStemBlock.get().createBlockData()
        val attachedData: BlockData = if (attachedDefault is NovaBlockState && attachedDefault[FACING_HORIZONTAL] != null) {
            attachedDefault.clone().apply { this[FACING_HORIZONTAL] = dir }
        } else {
            attachedDefault
        }
        
        if (fireGrowEvent) {
            val event = BlockGrowEvent(fruitPos, fruitPos.state.apply { blockData = fruitData })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return
            fruitPos.setBlockData(event.newState.blockData, true)
        } else {
            fruitPos.setBlockData(fruitData, true)
        }
        block.setBlockData(attachedData, true)
    }
    
    companion object {
        
        private val HORIZONTAL_FACES = arrayOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
        
        /**
         * Creates a per-state `categorySelector` assigning young stem stages to
         * [BackingStateCategory.TRIPWIRE_ATTACHED] and mature stages to
         * [BackingStateCategory.TRIPWIRE_UNATTACHED].
         */
        fun backingCategories(
            ageProperty: () -> IntProperty = { AGE_7 },
            attachedMaxAge: Int? = null
        ): BlockSelectorScope.() -> List<BackingStateCategory> =
            Crop.backingCategories(ageProperty, attachedMaxAge)
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked`
         * (defaulting to shared [BlockTypeEntries.TORCHFLOWER_CROP]).
         */
        fun collider(
            ageProperty: () -> IntProperty = { AGE_7 },
            baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.TORCHFLOWER_CROP
        ): BlockSelectorScope.() -> BlockData = Crop.collider(ageProperty, baseBlock)
        
    }
    
}

/**
 * Paired attached stem behavior (`AttachedStemBlock`) for [Stem].
 *
 * - Automatically registers [FACING_HORIZONTAL]
 * - Watches the block in `facing`; if [fruitBlock] is broken or replaced, reverts back to a mature
 *   [stemBlock] (at its maximum age) so the stem can grow another fruit
 */
open class AttachedStem(
    private val fruitBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    private val stemBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    private val stemAgePropertyProvider: () -> IntProperty = { AGE_7 },
    requireFarmland: Boolean = true
) : Bush(requireFarmland = requireFarmland) {
    
    constructor(
        fruitBlock: RegistryEntry.Paper<BlockType>,
        stemBlock: RegistryEntry.Paper<BlockType>,
        stemAgePropertyProvider: () -> IntProperty = { AGE_7 },
        requireFarmland: Boolean = true
    ) : this(
        fruitBlockProvider = { fruitBlock },
        stemBlockProvider = { stemBlock },
        stemAgePropertyProvider = stemAgePropertyProvider,
        requireFarmland = requireFarmland
    )
    
    private val fruitBlock: RegistryEntry.Paper<BlockType> by lazy(fruitBlockProvider)
    private val stemBlock: RegistryEntry.Paper<BlockType> by lazy(stemBlockProvider)
    
    private val stemAgeProperty: IntProperty by lazy(stemAgePropertyProvider)
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL)
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        val facing = state[FACING_HORIZONTAL]
        if (dir != null && dir == facing) {
            val expectedFruit = fruitBlock.get()
            if (neighborState.blockType != expectedFruit) {
                val stemDefault = stemBlock.get().createBlockData()
                if (stemDefault is NovaBlockState && stemDefault[stemAgeProperty] != null) {
                    return stemDefault.clone().apply { this[stemAgeProperty] = stemAgeProperty.values.max() }
                }
                return stemDefault
            }
        }
        return super.updateStateOnNeighborChange(block, state, neighbor, neighborState)
    }
    
    companion object {
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared grown `torchflower_crop[age=1]` collider.
         *
         * Prefer `stateBacked(BackingStateCategory.TRIPWIRE_UNATTACHED)` first for zero-entity rendering.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.torchflowerCropGrown()
        }
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData()
            if (data is org.bukkit.block.data.Directional) {
                data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            }
            data
        }
        
    }
    
}
