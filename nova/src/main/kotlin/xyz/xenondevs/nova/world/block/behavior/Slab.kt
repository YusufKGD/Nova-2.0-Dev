/*
 * Ported and adapted from CraftEngine's SlabBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS BlockState integration,
 * waterlogging bridge hooks, double-slab drops, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Slab as BukkitSlab
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.world.item.novaItem
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SLAB_TYPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate slab placement (bottom/top based on exact click Y), in-place
 * merging into double slabs, waterlogging prevention on double slabs, pathfinding, and
 * extra item dropping when breaking a double slab.
 *
 * Automatically adds [SLAB_TYPE] and [WATERLOGGED] state properties and the `minecraft:slabs` tag.
 *
 * @param extraDropOnDouble When `true`, adds one extra block item to [getDrops] when breaking a
 * `DOUBLE` slab (combining with [BlockDrops] to drop 2 slabs total).
 */
open class Slab(
    private val extraDropOnDouble: Boolean = true
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(SLAB_TYPE, WATERLOGGED)
    
    override val tags = provider { setOf(BlockTypeTags.SLABS) }
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = {
            if (getPropertyValueOrNull(SLAB_TYPE) == BukkitSlab.Type.DOUBLE) FluidFlowMode.BLOCK
            else FluidFlowMode.WATERLOG_OUT
        }
    
    override fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean {
        val type = state[SLAB_TYPE] ?: return false
        if (type == BukkitSlab.Type.DOUBLE)
            return false
        
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val heldBlock = heldItem.novaItem?.block ?: return false
        if (heldBlock != state.blockType)
            return false
        
        // Placing against a neighboring block into this single slab always merges into a double slab
        if (block != ctx[BlockInteract.BLOCK])
            return true
        
        val clickedFace = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: return false
        val clickedLocation = ctx[BlockInteract.CLICKED_LOCATION]
        return canMergeIntoDouble(type, clickedFace, clickedLocation?.y, block.y)
    }
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val existing = block.blockData as? NovaBlockState
        if (existing != null && existing.blockType == state.blockType) {
            return existing.clone().apply {
                this[SLAB_TYPE] = BukkitSlab.Type.DOUBLE
                this[WATERLOGGED] = false
            }
        }
        
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val clickedLocation = ctx.resolve(BlockPlace.CLICKED_LOCATION)
        val slabType = computePlacementType(clickedFace, clickedLocation?.y, block.y)
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        
        return state.clone().apply {
            this[SLAB_TYPE] = slabType
            this[WATERLOGGED] = waterlogged
        }
    }
    
    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean =
        state[SLAB_TYPE] != BukkitSlab.Type.DOUBLE
    
    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.WATER &&
            state[SLAB_TYPE] != BukkitSlab.Type.DOUBLE &&
            state[WATERLOGGED] == true
    
    override fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> {
        if (!extraDropOnDouble || state[SLAB_TYPE] != BukkitSlab.Type.DOUBLE)
            return emptyList()
        return state.blockType.itemTypeOrNull?.createItemStack()?.let(::listOf) ?: emptyList()
    }
    
    companion object : Slab(extraDropOnDouble = true) {
        
        /**
         * Selector predicate for `NovaBlockBuilder.hybridBacked` matching double slabs (`type = double`),
         * allowing double slabs to use a native full-cube backing state (`BackingStateCategory.NOTE_BLOCK`)
         * for full smooth lighting and ambient occlusion while single slabs stay entity-backed.
         */
        val isDouble: BlockSelectorScope.() -> Boolean = {
            getPropertyValueOrNull(SLAB_TYPE) == BukkitSlab.Type.DOUBLE &&
                getPropertyValueOrNull(WATERLOGGED) != true
        }
        
        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` or `hybridBacked` mapping
         * this slab's `type` and `waterlogged` properties onto the given vanilla slab [baseBlock]
         * (defaulting to [BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_SLAB]) for single slabs,
         * and [BlockTypeEntries.BARRIER] for double slabs to avoid full-cube face culling flashes.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_SLAB): BlockSelectorScope.() -> BlockData = {
            val slabType = getPropertyValueOrNull(SLAB_TYPE) ?: BukkitSlab.Type.BOTTOM
            if (slabType == BukkitSlab.Type.DOUBLE) {
                BlockTypeEntries.BARRIER.get().createBlockData()
            } else {
                val data = baseBlock.get().createBlockData() as BukkitSlab
                data.type = slabType
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
                data
            }
        }
        
        /**
         * Determines whether clicking [clickedFace] at world Y [clickedY] on a single slab of
         * [currentType] at [blockY] should merge it into a double slab.
         */
        internal fun canMergeIntoDouble(
            currentType: BukkitSlab.Type,
            clickedFace: BlockFace,
            clickedY: Double?,
            blockY: Int
        ): Boolean {
            if (currentType == BukkitSlab.Type.DOUBLE)
                return false
            val upper = clickedY != null && (clickedY - blockY) > 0.5
            val horizontal = clickedFace.axis == Axis.X || clickedFace.axis == Axis.Z
            return when (currentType) {
                BukkitSlab.Type.BOTTOM -> clickedFace == BlockFace.UP || (upper && horizontal)
                BukkitSlab.Type.TOP -> clickedFace == BlockFace.DOWN || (!upper && horizontal)
                BukkitSlab.Type.DOUBLE -> false
            }
        }
        
        /**
         * Determines initial single slab placement type (`BOTTOM` or `TOP`) from [clickedFace]
         * and world-space [clickedY].
         */
        internal fun computePlacementType(clickedFace: BlockFace?, clickedY: Double?, blockY: Int): BukkitSlab.Type {
            return if (clickedFace == BlockFace.DOWN || (clickedFace != BlockFace.UP && clickedY != null && (clickedY - blockY) > 0.5)) {
                BukkitSlab.Type.TOP
            } else {
                BukkitSlab.Type.BOTTOM
            }
        }
        
    }
    
}
