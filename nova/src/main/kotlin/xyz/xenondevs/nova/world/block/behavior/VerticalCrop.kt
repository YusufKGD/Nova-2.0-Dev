/*
 * Implemented for Nova 2.0 following vanilla SugarCaneBlock / CactusBlock vertical column growth
 * semantics with configurable direction (up/down), max height, growth speed, optional bonemeal,
 * optional contact damage, BlockGrowEvent support, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_15
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

/**
 * Implements block-by-block vertical growing plant columns (such as Sugar Cane, Cactus, Reeds,
 * Flame Cane, or Hanging Columns):
 * - Counts existing consecutive segments in the opposite direction up to [maxHeight]
 * - Advances [ageProperty] on random ticks at [growSpeed] and places a new segment when reaching
 *   `maxAge`, firing [BlockGrowEvent] when [fireGrowEvent] is `true`
 * - Supports both upward ([BlockFace.UP]) and downward ([BlockFace.DOWN]) growth
 * - Optional [bonemealGrow] right-click acceleration and optional Cactus-like [contactDamage]
 * - Composes cleanly with [NearLiquid], [Bush], or [Hanging] for soil/liquid survival rules
 *
 * @param agePropertyProvider Lazy supplier for the age property (defaults to [AGE_15], `0..15`).
 * @param maxHeight Maximum column height in blocks (vanilla sugar cane / cactus default: `3`).
 * @param growSpeed Age increment per random tick (`1.0` = vanilla sugar cane/cactus; fractional values
 * add an extra `+1` probabilistically).
 * @param direction Growth direction: [BlockFace.UP] or [BlockFace.DOWN].
 * @param bonemealGrow Whether right-clicking with bone meal forces immediate upward/downward growth.
 * @param contactDamage Optional damage dealt to living entities touching this block (`0.0` = disabled; `1.0` = vanilla cactus).
 * @param fireGrowEvent Whether to fire [BlockGrowEvent] when growing a new segment (defaults to `true`).
 * @param growIntoFluid Optional fluid that segments can grow into (e.g. [Fluid.WATER]); `null` means air only.
 */
open class VerticalCrop(
    private val agePropertyProvider: () -> IntProperty = { AGE_15 },
    private val maxHeight: Int = 3,
    private val growSpeed: Double = 1.0,
    private val direction: BlockFace = BlockFace.UP,
    private val bonemealGrow: Boolean = false,
    private val contactDamage: Double = 0.0,
    private val fireGrowEvent: Boolean = true,
    private val growIntoFluid: Fluid? = null
) : BlockBehavior {
    
    init {
        require(direction == BlockFace.UP || direction == BlockFace.DOWN) {
            "VerticalCrop direction must be UP or DOWN (got $direction)"
        }
    }
    
    val ageProperty: IntProperty by lazy(agePropertyProvider)
    val minAge: Int by lazy { ageProperty.values.min() }
    val maxAge: Int by lazy { ageProperty.values.max() }
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ageProperty)
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (growIntoFluid != null) FluidFlowMode.BLOCK else FluidFlowMode.BREAK }
    
    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.AIR
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val nextBlock = block.getRelative(direction)
        if (!canGrowInto(nextBlock))
            return
        
        val currentHeight = measureColumnHeight(block, state.blockType)
        if (currentHeight >= maxHeight)
            return
        
        val currentAge = state[ageProperty] ?: minAge
        val nextAge = computeNextAge(currentAge, growSpeed, maxAge, Random.Default)
        if (nextAge >= maxAge) {
            if (tryPlaceNewSegment(nextBlock, state)) {
                val reset = state.clone().apply { this[ageProperty] = minAge }
                block.setBlockData(reset, false)
            }
        } else {
            val aged = state.clone().apply { this[ageProperty] = nextAge }
            block.setBlockData(aged, false)
        }
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!bonemealGrow)
            return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.type.asItemType() != ItemType.BONE_MEAL)
            return InteractionResult.Pass
        
        // Walk to the growing tip of the column
        var tip = block
        while (true) {
            val ahead = tip.getRelative(direction)
            val aheadNova = ahead.blockData as? NovaBlockState
            if (aheadNova != null && aheadNova.blockType == state.blockType) {
                tip = ahead
            } else {
                break
            }
        }
        
        val target = tip.getRelative(direction)
        if (!canGrowInto(target))
            return InteractionResult.Pass
        if (measureColumnHeight(tip, state.blockType) >= maxHeight)
            return InteractionResult.Pass
        
        val tipState = tip.blockData as? NovaBlockState ?: state
        if (!tryPlaceNewSegment(target, tipState))
            return InteractionResult.Pass
        
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = target.location.add(0.5, 0.5, 0.5)
        target.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        target.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        target.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(target.x, target.y, target.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }
    
    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (contactDamage > 0.0 && entity is LivingEntity) {
            entity.damage(contactDamage)
        }
    }
    
    private fun canGrowInto(target: Block): Boolean {
        if (target.y < target.world.minHeight || target.y >= target.world.maxHeight)
            return false
        if (growIntoFluid != null) {
            return target.world.getFluidData(target.x, target.y, target.z).fluidType == growIntoFluid &&
                (target.isLiquid || target.isEmpty)
        }
        return target.isEmpty
    }
    
    private fun measureColumnHeight(block: Block, type: BlockType): Int {
        var height = 1
        val opposite = direction.oppositeFace
        var cursor = block.getRelative(opposite)
        while (height < maxHeight) {
            val cursorNova = cursor.blockData as? NovaBlockState
            if (cursorNova != null && cursorNova.blockType == type) {
                height++
                cursor = cursor.getRelative(opposite)
            } else {
                break
            }
        }
        return height
    }
    
    private fun tryPlaceNewSegment(target: Block, templateState: NovaBlockState): Boolean {
        val freshSegment = templateState.clone().apply { this[ageProperty] = minAge }
        if (fireGrowEvent) {
            val event = BlockGrowEvent(target, target.state.apply { blockData = freshSegment })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return false
            target.setBlockData(event.newState.blockData, true)
        } else {
            target.setBlockData(freshSegment, true)
        }
        return true
    }
    
    companion object : VerticalCrop() {
        
        internal fun computeNextAge(currentAge: Int, growSpeed: Double, maxAge: Int, random: Random): Int {
            val base = growSpeed.toInt().coerceAtLeast(0)
            val frac = (growSpeed - base).coerceIn(0.0, 1.0)
            var next = currentAge + base
            if (next < maxAge && frac > 0.0 && random.nextDouble() < frac) {
                next++
            }
            return next
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `pitcher_crop[half=upper, age=4]` collider (never steals vanilla sugar cane).
         *
         * Prefer `stateBacked(BackingStateCategory.SUGAR_CANE)` or `stateBacked(BackingStateCategory.CACTUS)`
         * first for zero-entity real vertical crop states.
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
