/*
 * Implemented for Nova 2.0 following vanilla SaplingBlock semantics with 2-stage random-tick growth,
 * bone meal advancement, BlockGrowEvent & StructureGrowEvent integration, pluggable custom tree
 * builders or vanilla TreeType fallback, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.TreeType
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockState
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.event.world.StructureGrowEvent
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DISTANCE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.PERSISTENT
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.STAGE
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem
import kotlin.random.Random

/**
 * Implements vanilla-accurate sapling behavior:
 * - Soil survival inherited from [Bush] (`minecraft:dirt` and farmland by default)
 * - 2-stage growth (`STAGE` `0 -> 1 -> tree`) via random ticks (1-in-7 chance at light >= [minLightLevel])
 * - Bone meal support (`ItemType.BONE_MEAL`) with vanilla 45% advancement probability per use
 * - Fires [BlockGrowEvent] on stage advancement (`0 -> 1`) and [StructureGrowEvent] before tree
 *   placement when [fireGrowEvent] is `true`, so protection and logging plugins observe custom growth
 * - Pluggable [TreeBuilder] via [Sapling.ofCustomTree] (populating every placed [BlockState] in
 *   [StructureGrowEvent]), vanilla [TreeType] via [Sapling.ofTreeType], or custom [treeGenerator]
 * - Automatically registers [STAGE] and the `minecraft:saplings` tag
 *
 * @param minLightLevel Minimum light level required for natural growth (vanilla default: `9`).
 * @param naturalGrowthChanceDenominator Reciprocal chance per random tick to advance (vanilla default: `7`).
 * @param bonemealSuccessChance Probability that bone meal advances the sapling (vanilla default: `0.45`).
 * @param eventTreeType The [TreeType] reported to [StructureGrowEvent] (defaults to [TreeType.TREE]).
 * @param fireGrowEvent Whether to fire [BlockGrowEvent] and [StructureGrowEvent] (defaults to `true`).
 * @param treeGenerator Generates the tree at `block` and returns `true` if generation succeeded.
 */
open class Sapling(
    private val minLightLevel: Int = 9,
    private val naturalGrowthChanceDenominator: Int = 7,
    private val bonemealSuccessChance: Double = 0.45,
    private val eventTreeType: TreeType = TreeType.TREE,
    private val fireGrowEvent: Boolean = true,
    private val handlesStructureGrowEventInternally: Boolean = false,
    private val treeGenerator: (block: Block, state: NovaBlockState, random: Random, fromBonemeal: Boolean, player: Player?) -> Boolean
) : Bush() {
    
    /**
     * Convenience constructor accepting a simple 3-argument [treeGenerator].
     * When [fireGrowEvent] is `true`, a [StructureGrowEvent] is fired before invoking [treeGenerator].
     */
    constructor(
        minLightLevel: Int = 9,
        naturalGrowthChanceDenominator: Int = 7,
        bonemealSuccessChance: Double = 0.45,
        eventTreeType: TreeType = TreeType.TREE,
        fireGrowEvent: Boolean = true,
        treeGenerator: (block: Block, state: NovaBlockState, random: Random) -> Boolean
    ) : this(
        minLightLevel = minLightLevel,
        naturalGrowthChanceDenominator = naturalGrowthChanceDenominator,
        bonemealSuccessChance = bonemealSuccessChance,
        eventTreeType = eventTreeType,
        fireGrowEvent = fireGrowEvent,
        handlesStructureGrowEventInternally = false,
        treeGenerator = { block, state, random, _, _ -> treeGenerator(block, state, random) }
    )
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(STAGE)
    
    override val tags = provider { setOf(BlockTypeTags.SAPLINGS) }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (block.lightLevel < minLightLevel)
            return
        if (Random.nextInt(naturalGrowthChanceDenominator.coerceAtLeast(1)) == 0) {
            advanceTree(block, state, fromBonemeal = false, player = null)
        }
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val isBonemeal = heldItem.type.asItemType() == ItemType.BONE_MEAL ||
            heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == false
        if (!isBonemeal)
            return InteractionResult.Pass
        
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        
        if (Random.nextDouble() < bonemealSuccessChance) {
            advanceTree(block, state, fromBonemeal = true, player = player)
        }
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }
    
    /**
     * Advances this sapling by one stage (`0 -> 1`) or triggers [treeGenerator] when already at stage `1`.
     */
    fun advanceTree(
        block: Block,
        state: NovaBlockState,
        fromBonemeal: Boolean = false,
        player: Player? = null
    ): Boolean {
        val stage = state[STAGE] ?: 0
        if (stage == 0) {
            val next = state.clone().apply { this[STAGE] = 1 }
            if (fireGrowEvent) {
                val targetState = block.state.apply { blockData = next }
                val event = BlockGrowEvent(block, targetState)
                Bukkit.getPluginManager().callEvent(event)
                if (event.isCancelled)
                    return false
                block.setBlockData(event.newState.blockData, false)
            } else {
                block.setBlockData(next, false)
            }
            return true
        }
        
        if (fireGrowEvent && !handlesStructureGrowEventInternally) {
            val event = StructureGrowEvent(
                block.location,
                eventTreeType,
                fromBonemeal,
                player,
                mutableListOf(block.state)
            )
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return false
        }
        
        return treeGenerator(block, state, Random.Default, fromBonemeal, player)
    }
    
    /**
     * Collects planned block placements for a custom tree so all resulting [BlockState]s can be
     * submitted to [StructureGrowEvent] before modifying the world.
     */
    class TreeBuilder(
        val origin: Block,
        val saplingState: NovaBlockState,
        val random: Random
    ) {
        
        private val planned = LinkedHashMap<Block, BlockData>()
        
        /**
         * Plans placing [data] at the offset `(dx, dy, dz)` relative to [origin].
         * If [onlyIfReplaceable] is `true`, the block is only scheduled when the existing target
         * block is empty, replaceable, or the sapling itself.
         */
        fun set(dx: Int, dy: Int, dz: Int, data: BlockData, onlyIfReplaceable: Boolean = true): Boolean {
            val target = origin.getRelative(dx, dy, dz)
            if (onlyIfReplaceable && target != origin && !isTreeReplaceable(target))
                return false
            planned[target] = data
            return true
        }
        
        /**
         * Checks whether the block at `(dx, dy, dz)` relative to [origin] can be replaced by tree parts.
         */
        fun canReplace(dx: Int, dy: Int, dz: Int): Boolean {
            val target = origin.getRelative(dx, dy, dz)
            return target == origin || isTreeReplaceable(target)
        }

        private fun isTreeReplaceable(target: Block): Boolean {
            if (target.isEmpty) return true
            val data = target.blockData
            return data.isReplaceable || data.nmsBlockState.`is`(BlockTags.LEAVES)
        }
        
        internal fun buildBlockStates(): MutableList<BlockState> =
            planned.entries.mapTo(ArrayList(planned.size)) { [block, data] ->
                block.state.apply { blockData = data }
            }
        
    }
    
    companion object {
        
        /**
         * Creates a [Sapling] behavior for a custom tree using [TreeBuilder].
         * All planned trunk/leaf blocks are collected into a [StructureGrowEvent] before committing
         * to the world so protection and logging plugins can inspect, filter, or cancel growth.
         */
        fun ofCustomTree(
            eventTreeType: TreeType = TreeType.TREE,
            minLightLevel: Int = 9,
            naturalGrowthChanceDenominator: Int = 7,
            bonemealSuccessChance: Double = 0.45,
            fireGrowEvent: Boolean = true,
            buildTree: TreeBuilder.() -> Boolean
        ): Sapling = Sapling(
            minLightLevel = minLightLevel,
            naturalGrowthChanceDenominator = naturalGrowthChanceDenominator,
            bonemealSuccessChance = bonemealSuccessChance,
            eventTreeType = eventTreeType,
            fireGrowEvent = fireGrowEvent,
            handlesStructureGrowEventInternally = true
        ) { block, state, random, fromBonemeal, player ->
            val builder = TreeBuilder(block, state, random)
            if (!builder.buildTree())
                return@Sapling false
            
            val blockStates = builder.buildBlockStates()
            if (blockStates.isEmpty())
                return@Sapling false
            
            val finalStates = if (fireGrowEvent) {
                val event = StructureGrowEvent(
                    block.location,
                    eventTreeType,
                    fromBonemeal,
                    player,
                    blockStates
                )
                Bukkit.getPluginManager().callEvent(event)
                if (event.isCancelled)
                    return@Sapling false
                for (placedState in event.blocks) {
                    placedState.update(true, false)
                }
                event.blocks
            } else {
                for (placedState in blockStates) {
                    placedState.update(true, false)
                }
                blockStates
            }
            recalculateTreeLeafDistances(finalStates)
            true
        }

        private val CARDINAL_FACES = arrayOf(
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
        )

        private fun recalculateTreeLeafDistances(placedStates: List<BlockState>) {
            val leafBlocks = ArrayList<Block>()
            val distances = HashMap<Block, Int>()
            val queue = ArrayDeque<Block>()

            for (placed in placedStates) {
                val b = placed.block
                val nms = b.blockData.nmsBlockState
                if (nms.`is`(BlockTags.LOGS)) {
                    distances[b] = 0
                    queue.add(b)
                } else if (nms.getOptionalValue(BlockStateProperties.DISTANCE).isPresent) {
                    leafBlocks.add(b)
                }
            }
            if (leafBlocks.isEmpty())
                return

            val leafSet = leafBlocks.toHashSet()
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                val nextDist = (distances[current] ?: continue) + 1
                if (nextDist >= 7)
                    continue
                for (face in CARDINAL_FACES) {
                    val neighbor = current.getRelative(face)
                    if (neighbor in leafSet && nextDist < (distances[neighbor] ?: 7)) {
                        distances[neighbor] = nextDist
                        queue.add(neighbor)
                    }
                }
            }

            for (leaf in leafBlocks) {
                val dist = distances[leaf] ?: continue
                val data = leaf.blockData
                if (data is NovaBlockState && data[PERSISTENT] != true && data[DISTANCE] != dist) {
                    val updated = data.clone().apply { this[DISTANCE] = dist }
                    leaf.setBlockData(updated, false)
                }
            }
        }
        
        /**
         * Creates a [Sapling] behavior that generates a vanilla [TreeType] when fully grown.
         */
        fun ofTreeType(
            treeType: TreeType,
            minLightLevel: Int = 9,
            naturalGrowthChanceDenominator: Int = 7,
            bonemealSuccessChance: Double = 0.45,
            fireGrowEvent: Boolean = true
        ): Sapling = Sapling(
            minLightLevel = minLightLevel,
            naturalGrowthChanceDenominator = naturalGrowthChanceDenominator,
            bonemealSuccessChance = bonemealSuccessChance,
            eventTreeType = treeType,
            fireGrowEvent = fireGrowEvent,
            handlesStructureGrowEventInternally = false
        ) { block, state, _, _, _ ->
            block.setBlockData(BlockType.AIR.createBlockData(), false)
            val generated = block.world.generateTree(block.location, treeType)
            if (!generated) {
                block.setBlockData(state, false)
            }
            generated
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `pitcher_crop[half=upper, age=4]` collider (never steals vanilla saplings).
         *
         * Prefer `stateBacked(BackingStateCategory.SAPLING)` first, which allocates real sapling
         * states and automatically falls back to this shared collider only if all real slots run out.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.pitcherCropTop()
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}
