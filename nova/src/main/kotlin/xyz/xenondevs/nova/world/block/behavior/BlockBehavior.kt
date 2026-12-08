package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Entity
import org.bukkit.entity.FallingBlock
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.combinedProvider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.integration.protection.ProtectionManager
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.RegistryEntrySet
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.BlockShapeProvider
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty

/**
 * Supertype for everything that is or can provide a [BlockBehavior].
 */
sealed interface BlockBehaviorHolder

/**
 * For handling block logic.
 */
interface BlockBehavior : BlockBehaviorHolder {

    /**
     * The [BlockStateProperties][BlockStateProperty] that are required by this behavior
     * and will be automatically added to all blocks that implement this behavior.
     */
    val stateProperties: Set<BlockStateProperty<*>>
        get() = emptySet()

    /**
     * The tags that every block with this [BlockBehavior] is in.
     */
    val tags: Provider<Set<RegistryEntrySet.Paper.Tag<BlockType>>>
        get() = provider(emptySet())

    /**
     * Optional default [FluidFlowMode] selector for blocks using this behavior when the block
     * builder does not specify an explicit `fluidFlowMode(...)`.
     */
    val defaultFluidFlowMode: (BlockSelectorScope.() -> FluidFlowMode)?
        get() = null

    /**
     * Checks whether a block of [data] can be placed at [block] using the given [ctx].
     *
     * Should only suspend for [ProtectionManager] checks, and it is assumed that this function does not suspend
     * when the source is online.
     */
    suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean = true

    /**
     * Customizes the [NovaBlockState] chosen when placing this block at [block] with [ctx].
     * Called after individual [BlockStateProperty] initializers have been applied.
     */
    fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState =
        state

    /**
     * Checks whether this block of [state] at [block] can be replaced in-place by the block interaction [ctx]
     * (for example, merging a second slab into an existing single slab).
     */
    fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean = false

    /**
     * Checks whether this block of [state] can survive at [block].
     */
    fun canSurvive(block: Block, state: NovaBlockState): Boolean = true

    /**
     * Checks whether a waterlogging fluid can be placed into this block of [state] at [block].
     * Only applies when the block has the `waterlogged` property.
     */
    fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean = true

    /**
     * Optionally returns a fixed [Fluid] always contained by this block [state] even without a
     * `waterlogged` property (for example, [Fluid.WATER] for strictly underwater plants such as
     * seagrass and kelp). Returning `null` falls back to standard `waterlogged` handling.
     */
    fun getFixedFluid(state: NovaBlockState): Fluid? = null

    /**
     * Uses the block of [state] at [block] by itself, without using an item.
     *
     * This function is only called if all [useItemOn] calls return [InteractionResult.Pass].
     *
     * Returning a result with [InteractionResult.Success.wasItemInteraction] not allowed.
     * For that, use [useItemOn] instead.
     */
    fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult =
        InteractionResult.Pass

    /**
     * Uses an item on the block of [state] at [block].
     *
     * If all behaviors return [InteractionResult.Pass], [use] will be called.
     */
    fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult =
        InteractionResult.Pass

    /**
     * Handles attack (left-click) on a block of [state] at [block] with the given [ctx].
     */
    fun handleAttack(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) = Unit

    /**
     * Handles the placement of a block of [state] at [block] with the given [ctx].
     */
    fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) = Unit

    /**
     * Handles the destruction of a block of [state] at [block] with the given [ctx].
     */
    fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) = Unit

    /**
     * Called when a redstone update happened that may affect this [state] at [block].
     */
    fun handleNeighborChanged(block: Block, state: NovaBlockState) = Unit

    /**
     * Called when a block at [neighbor] changed to update the [NovaBlockState] of this [state] at [block].
     */
    fun updateShape(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): NovaBlockState =
        state

    /**
     * Called when a block at [neighbor] changed to update the state of this [state] at [block].
     * Unlike [updateShape], this may return any [BlockData] (such as air) when the block should break
     * because it can no longer survive.
     *
     * By default, delegates to [updateShape].
     */
    fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData =
        updateShape(block, state, neighbor, neighborState)

    /**
     * Whether this block of [state] is a redstone signal source.
     */
    fun isSignalSource(state: NovaBlockState): Boolean = false

    /**
     * Returns the weak redstone signal (0-15) emitted by this block of [state] at [block] in [direction].
     */
    fun getSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int = 0

    /**
     * Returns the strong (direct) redstone signal (0-15) emitted by this block of [state] at [block] in [direction].
     */
    fun getDirectSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int = 0

    /**
     * Called after this block of [state] was removed at [block] (for example, to notify redstone neighbors).
     */
    fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) = Unit

    /**
     * Determines whether entities can pathfind through this block of [state] for the given [type],
     * or `null` to defer to other behaviors or default Minecraft behavior.
     */
    fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean? = null

    /**
     * Optionally provides physical shapes (outline, collision, occlusion) for [state] at [block]
     * decoupled from the block's visual model provider. Returning `null` uses the model provider's backing state.
     */
    fun getShapeProvider(block: Block, state: NovaBlockState): BlockShapeProvider? = null

    /**
     * Returns whether this block provides an analog redstone comparator signal.
     */
    fun hasAnalogOutputSignal(state: NovaBlockState): Boolean = false

    /**
     * Returns the analog redstone comparator signal (`0..15`) emitted from [direction] for [block] in [state].
     */
    fun getAnalogOutputSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int = 0

    /**
     * Called when an [entity] is inside a block of [state] at [block].
     */
    fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) = Unit

    /**
     * Called when an [entity] falls onto a block of [state] at [block] from [fallDistance].
     * Return `true` to suppress vanilla default fall damage (the behavior may apply its own
     * scaled fall damage or bounce velocity).
     */
    fun handleFallOn(block: Block, state: NovaBlockState, entity: Entity, fallDistance: Double): Boolean = false

    /**
     * Called when an [entity] steps on a block of [state] at [block].
     */
    fun handleStepOn(block: Block, state: NovaBlockState, entity: Entity) = Unit

    /**
     * Whether this behavior implements random-tick logic for the given [state].
     * Note that the result of this method will be cached on startup.
     */
    fun ticksRandomly(state: NovaBlockState): Boolean = false

    /**
     * Handles a random tick for a block of [state] at [block].
     */
    fun handleRandomTick(block: Block, state: NovaBlockState) = Unit

    /**
     * Handles a scheduled tick for a block of [state] at [block].
     */
    fun handleScheduledTick(block: Block, state: NovaBlockState) = Unit

    /**
     * Handles a falling block of [state] successfully landing at [block].
     * [replacedState] is the block state of the previous block at that position.
     */
    fun handleFallingBlockLand(block: Block, state: NovaBlockState, replacedState: BlockData, entity: FallingBlock) =
        Unit

    /**
     * Handles a falling block of [state] being destroyed at [block] instead of being placed.
     */
    fun handleFallingBlockDestroy(block: Block, state: NovaBlockState, entity: FallingBlock) = Unit

    /**
     * Retrieves the amount of experience that would be dropped when breaking a block of [state] at [block] with the given [ctx].
     */
    fun getExp(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): Int = 0

    /**
     * Retrieves the items that would be dropped when breaking a block of [state] at [block] with the given [ctx].
     */
    fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> = emptyList()

    /**
     * Chooses the [ItemStack] that should be given to the player when mid-clicking a block of [state] at [block] with the given [ctx] in creative mode.
     * @see BlockInteract.INCLUDE_DATA
     */
    fun pickBlockCreative(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): ItemStack? = null

    /**
     * Returns all blocks that belong to the same multi-block structure as [block] (in [state]),
     * or an empty list if this behavior does not link multiple blocks together.
     *
     * Used by systems such as synchronized block-breaking animations so mining any part of a
     * multi-block structure shows crack progress across the whole structure.
     */
    fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> = emptyList()

}

/**
 * Factory for creating [BlockBehavior] instances of [T] based on a [NovaBlock].
 */
fun interface BlockBehaviorFactory<T : BlockBehavior> : BlockBehaviorHolder {

    /**
     * Creates a new [BlockBehavior] for [entry] configured by [config].
     */
    fun create(entry: RegistryEntry.Paper<BlockType>, config: ConfigProvider): T

}

/**
 * Composes multiple [BlockBehavior] instances into a single reusable [BlockBehavior].
 *
 * Nova already composes behaviors passed to `NovaBlockBuilder.behaviors(...)`; this class allows
 * bundling reusable behavior sets (such as directional + waterlogged + redstone presets) as a single unit.
 */
class CompositeBlockBehavior(val behaviors: List<BlockBehavior>) : BlockBehavior {

    constructor(vararg behaviors: BlockBehavior) : this(behaviors.toList())

    override val stateProperties: Set<BlockStateProperty<*>> =
        behaviors.flatMapTo(LinkedHashSet(), BlockBehavior::stateProperties)

    override val tags: Provider<Set<RegistryEntrySet.Paper.Tag<BlockType>>> =
        combinedProvider(behaviors.map(BlockBehavior::tags)) { sets -> sets.flatMapTo(HashSet()) { it } }

    override val defaultFluidFlowMode: (BlockSelectorScope.() -> FluidFlowMode)? =
        behaviors.firstNotNullOfOrNull(BlockBehavior::defaultFluidFlowMode)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        behaviors.all { it.canPlace(block, data, ctx) }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState =
        behaviors.fold(state) { acc, b -> b.chooseBlockState(block, acc, ctx) }

    override fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean =
        behaviors.any { it.canBeReplaced(block, state, ctx) }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        behaviors.all { it.canSurvive(block, state) }

    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean =
        behaviors.all { it.canPlaceLiquid(block, state) }

    override fun getFixedFluid(state: NovaBlockState): Fluid? =
        behaviors.firstNotNullOfOrNull { it.getFixedFluid(state) }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        for (behavior in behaviors) {
            val result = behavior.use(block, state, ctx)
            if (result !is InteractionResult.Pass) return result
        }
        return InteractionResult.Pass
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        for (behavior in behaviors) {
            val result = behavior.useItemOn(block, state, ctx)
            if (result !is InteractionResult.Pass) return result
        }
        return InteractionResult.Pass
    }

    override fun handleAttack(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) =
        behaviors.forEach { it.handleAttack(block, state, ctx) }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) =
        behaviors.forEach { it.handlePlace(block, state, ctx) }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) =
        behaviors.forEach { it.handleBreak(block, state, ctx) }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) =
        behaviors.forEach { it.handleNeighborChanged(block, state) }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState =
        behaviors.fold(state) { acc, b -> b.updateShape(block, acc, neighbor, neighborState) }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        var current: BlockData = state
        for (behavior in behaviors) {
            val novaState = current as? NovaBlockState ?: return current
            current = behavior.updateStateOnNeighborChange(block, novaState, neighbor, neighborState)
        }
        return current
    }

    override fun isSignalSource(state: NovaBlockState): Boolean =
        behaviors.any { it.isSignalSource(state) }

    override fun getSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        behaviors.maxOfOrNull { it.getSignal(block, state, direction) } ?: 0

    override fun getDirectSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int =
        behaviors.maxOfOrNull { it.getDirectSignal(block, state, direction) } ?: 0

    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) =
        behaviors.forEach { it.handlePostRemove(block, state, movedByPiston) }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean? =
        behaviors.firstNotNullOfOrNull { it.isPathFindable(state, type) }

    override fun getShapeProvider(block: Block, state: NovaBlockState): BlockShapeProvider? =
        behaviors.firstNotNullOfOrNull { it.getShapeProvider(block, state) }

    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) =
        behaviors.forEach { it.handleEntityInside(block, state, entity) }

    override fun handleFallOn(block: Block, state: NovaBlockState, entity: Entity, fallDistance: Double): Boolean =
        behaviors.any { it.handleFallOn(block, state, entity, fallDistance) }

    override fun handleStepOn(block: Block, state: NovaBlockState, entity: Entity) =
        behaviors.forEach { it.handleStepOn(block, state, entity) }

    override fun ticksRandomly(state: NovaBlockState): Boolean =
        behaviors.any { it.ticksRandomly(state) }

    override fun handleRandomTick(block: Block, state: NovaBlockState) =
        behaviors.forEach { it.handleRandomTick(block, state) }

    override fun handleScheduledTick(block: Block, state: NovaBlockState) =
        behaviors.forEach { it.handleScheduledTick(block, state) }

    override fun handleFallingBlockLand(
        block: Block,
        state: NovaBlockState,
        replacedState: BlockData,
        entity: FallingBlock
    ) =
        behaviors.forEach { it.handleFallingBlockLand(block, state, replacedState, entity) }

    override fun handleFallingBlockDestroy(block: Block, state: NovaBlockState, entity: FallingBlock) =
        behaviors.forEach { it.handleFallingBlockDestroy(block, state, entity) }

    override fun getExp(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): Int =
        behaviors.sumOf { it.getExp(block, state, ctx) }

    override fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> =
        behaviors.flatMap { it.getDrops(block, state, ctx) }

    override fun pickBlockCreative(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): ItemStack? =
        behaviors.firstNotNullOfOrNull { it.pickBlockCreative(block, state, ctx) }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> =
        behaviors.flatMap { it.getLinkedBlocks(block, state) }

}
