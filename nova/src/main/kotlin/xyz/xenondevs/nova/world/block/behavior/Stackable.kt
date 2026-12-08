/*
 * Implemented for Nova 2.0 following vanilla CandleBlock / SeaPickleBlock / TurtleEggBlock /
 * PinkPetalsBlock semantics: placing the same item into an existing block increments its stack
 * count up to maxCount and drops all stacked items on break.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.world.level.block.SupportType
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FLOWER_AMOUNT
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.itemType

/**
 * Implements multi-count stackable ground blocks (Pebbles 1–3, Mushrooms 1–3, Candles 1–4,
 * Sea Pickles 1–4, Pink Petals 1–4, Turtle Eggs 1–4):
 * - Right-clicking an existing block with the same item (while not sneaking) increments
 *   [countProperty] up to its maximum value via `canBeReplaced` + `chooseBlockState`
 * - Drops extra stacked items (`count - 1`, or all `count` when [includeBaseDrop] is `true`)
 *   when broken (compatible with `BlockDrops` without duplicating the first item!)
 * - Optionally requires a sturdy floor beneath ([requireSturdyFloor])
 *
 * @param countPropertyProvider Lazy supplier for the count [IntProperty] (defaults to [FLOWER_AMOUNT], `1..4`).
 * @param requireSturdyFloor Whether the block below must have a sturdy top face (defaults to `true`).
 * @param includeBaseDrop If `false` (default), drops `count - 1` extra items assuming `BlockDrops` is
 * also attached; if `true`, drops all `count` items directly without needing `BlockDrops`.
 * @param directional If `true`, adds [FACING_HORIZONTAL] and orients initial placement to the placing
 * player's facing direction (matching vanilla `leaf_litter` / `pink_petals`), preserving facing when stacked.
 */
open class Stackable(
    private val countPropertyProvider: () -> IntProperty = { FLOWER_AMOUNT },
    private val requireSturdyFloor: Boolean = true,
    private val includeBaseDrop: Boolean = false,
    private val directional: Boolean = false
) : BlockBehavior {
    
    val countProperty: IntProperty by lazy(countPropertyProvider)
    val minCount: Int by lazy { countProperty.values.min() }
    val maxCount: Int by lazy { countProperty.values.max() }
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(countProperty)
            if (directional) add(FACING_HORIZONTAL)
        }
    
    override fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean {
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        if (player != null && player.isSneaking)
            return false
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val expectedItem = state.blockType.itemTypeOrNull ?: return false
        if (heldItem.isEmpty || heldItem.itemType != expectedItem)
            return false
        val current = state[countProperty] ?: minCount
        return current < maxCount
    }
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        if (!requireSturdyFloor)
            return true
        val below = block.getRelative(BlockFace.DOWN)
        return below.blockData.nmsBlockState.isFaceSturdy(
            below.world.serverLevel,
            below.nmsPos,
            Direction.UP,
            SupportType.FULL
        )
    }
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val existing = block.blockData as? NovaBlockState
        if (existing != null && existing.blockType == state.blockType) {
            val current = existing[countProperty] ?: minCount
            return existing.clone().apply {
                this[countProperty] = (current + 1).coerceAtMost(maxCount)
            }
        }
        return state.clone().apply {
            this[countProperty] = minCount
            if (directional) {
                val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
                    ?.calculateYaw()
                    ?.let(BlockFaceUtils::toCartesianFace)
                    ?: BlockFace.NORTH
                this[FACING_HORIZONTAL] = playerFacing.oppositeFace
            }
        }
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        if (!requireSturdyFloor)
            return state
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    override fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> {
        val count = (state[countProperty] ?: minCount).coerceAtLeast(1)
        val amount = computeDropAmount(count, includeBaseDrop)
        if (amount <= 0)
            return emptyList()
        val itemType = state.blockType.itemTypeOrNull ?: return emptyList()
        return listOf(itemType.createItemStack(amount))
    }
    
    companion object : Stackable() {
        
        internal fun computeDropAmount(count: Int, includeBaseDrop: Boolean): Int =
            if (includeBaseDrop) count.coerceAtLeast(0) else (count - 1).coerceAtLeast(0)
        
        /**
         * Creates a bootstrap-safe low-profile `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `torchflower_crop[age=0]` collider (never steals vanilla pink petals).
         *
         * Prefer `stateBacked(BackingStateCategory.TRIPWIRE_ATTACHED)` first for zero-entity rendering.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.torchflowerCropYoung()
        }
        
        /**
         * Creates a bootstrap-safe low-profile `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}
