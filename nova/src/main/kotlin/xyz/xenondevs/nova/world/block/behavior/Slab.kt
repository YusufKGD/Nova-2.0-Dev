/*
 * Implemented for Nova 2.0 following vanilla SlabBlock semantics with top/bottom placement,
 * in-place double-slab merging, waterlogging restrictions on double slabs, double-slab drops,
 * and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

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
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.blockTypeOrNull
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SLAB_TYPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate slab behavior:
 * - Places `BOTTOM` or `TOP` based on clicked face and vertical hit offset
 * - Merges a second matching slab into a `DOUBLE` slab (clearing `waterlogged`)
 * - Blocks waterlogging on `DOUBLE` slabs (`FluidFlowMode.BLOCK`) while allowing waterlogging on single slabs
 * - Optionally drops a second item when breaking a `DOUBLE` slab ([extraDropOnDouble])
 * - Automatically adds [SLAB_TYPE] and [WATERLOGGED] state properties plus `#minecraft:slabs`
 *
 * @param extraDropOnDouble Whether breaking a `DOUBLE` slab adds a second block item to drops.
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

    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean =
        state[SLAB_TYPE] != BukkitSlab.Type.DOUBLE

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.WATER && state[WATERLOGGED] == true

    override fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean {
        val slabType = state[SLAB_TYPE] ?: return false
        if (slabType == BukkitSlab.Type.DOUBLE)
            return false

        val heldBlockType = ctx[BlockInteract.HELD_ITEM_TYPE].blockTypeOrNull ?: return false
        if (heldBlockType != state.blockType)
            return false

        return canMergeIntoDouble(
            currentType = slabType,
            clickedFace = ctx[BlockInteract.CLICKED_BLOCK_FACE],
            clickedY = ctx[BlockInteract.CLICKED_LOCATION]?.y,
            blockY = block.y
        )
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val existing = block.blockData as? NovaBlockState
        if (existing != null && existing.blockType == state.blockType) {
            return existing.clone().apply {
                this[SLAB_TYPE] = BukkitSlab.Type.DOUBLE
                this[WATERLOGGED] = false
            }
        }

        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val clickedY = ctx.resolve(BlockPlace.CLICKED_LOCATION)?.y
        val placementType = computePlacementType(clickedFace, clickedY, block.y)
        val inWater = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER

        return state.clone().apply {
            this[SLAB_TYPE] = placementType
            this[WATERLOGGED] = inWater
        }
    }

    override fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> {
        if (!extraDropOnDouble || !ctx[BlockBreak.BLOCK_DROPS])
            return emptyList()
        if (state[SLAB_TYPE] != BukkitSlab.Type.DOUBLE)
            return emptyList()
        val extraItem = state.blockType.itemTypeOrNull?.createItemStack() ?: return emptyList()
        return listOf(extraItem)
    }

    companion object : Slab(extraDropOnDouble = true) {

        /**
         * Predicate matching dry `DOUBLE` slabs, intended for `hybridBacked` / `ShapedBackingPool.SLAB`
         * so full-cube double slabs can use state-backed full-cube models while single slabs stay
         * entity-backed.
         */
        val isDouble: BlockSelectorScope.() -> Boolean = {
            getPropertyValueOrNull(SLAB_TYPE) == BukkitSlab.Type.DOUBLE &&
                    getPropertyValueOrNull(WATERLOGGED) != true
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` or `hybridBacked` mapping
         * this slab's `type` and `waterlogged` properties onto the given vanilla slab [baseBlock]
         * (defaulting to [BlockTypeEntries.PETRIFIED_OAK_SLAB], unobtainable in survival and zero worldgen)
         * for single slabs, and [BlockTypeEntries.BARRIER] for double slabs to avoid full-cube face culling flashes.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.PETRIFIED_OAK_SLAB): BlockSelectorScope.() -> BlockData =
            {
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

        internal fun canMergeIntoDouble(
            currentType: BukkitSlab.Type,
            clickedFace: BlockFace?,
            clickedY: Double?,
            blockY: Int
        ): Boolean {
            val upperHalfClick = clickedY != null && (clickedY - blockY) > 0.5
            return when (currentType) {
                BukkitSlab.Type.BOTTOM ->
                    clickedFace == BlockFace.UP || (clickedFace != BlockFace.DOWN && upperHalfClick)

                BukkitSlab.Type.TOP ->
                    clickedFace == BlockFace.DOWN || (clickedFace != BlockFace.UP && !upperHalfClick)

                BukkitSlab.Type.DOUBLE -> false
            }
        }

        internal fun computePlacementType(
            clickedFace: BlockFace?,
            clickedY: Double?,
            blockY: Int
        ): BukkitSlab.Type = when {
            clickedFace == BlockFace.DOWN -> BukkitSlab.Type.TOP
            clickedFace == BlockFace.UP -> BukkitSlab.Type.BOTTOM
            clickedY != null && (clickedY - blockY) > 0.5 -> BukkitSlab.Type.TOP
            else -> BukkitSlab.Type.BOTTOM
        }

    }

}
