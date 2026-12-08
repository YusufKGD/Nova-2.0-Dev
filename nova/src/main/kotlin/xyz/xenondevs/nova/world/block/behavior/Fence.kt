/*
 * Implemented for Nova 2.0 following vanilla FenceBlock semantics with horizontal 4-way
 * connectivity, wooden/non-wooden fence matching, fence-gate interoperability, waterlogging,
 * mob leashing, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.LeadItem
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.FenceGateBlock
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Fence as BukkitFence
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.RegistryEntrySet
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST

/**
 * Implements vanilla-accurate fence behavior:
 * - Connects horizontally to sturdy full-face blocks, matching fences (`#minecraft:wooden_fences`
 *   when [wooden] is `true`, non-wooden `#minecraft:fences` otherwise), and perpendicular fence gates
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`)
 * - Allows tying leashed mobs to the fence post when [canLeash] is `true`
 * - Automatically adds [NORTH], [EAST], [SOUTH], [WEST], and [WATERLOGGED] plus `#minecraft:fences`
 *   (and `#minecraft:wooden_fences` when [wooden] is `true`)
 *
 * @param wooden Whether this fence belongs to `#minecraft:wooden_fences` and connects to wooden fences.
 * @param canLeash Whether players can bind leashed mobs to this fence post.
 */
open class Fence(
    private val wooden: Boolean = true,
    private val canLeash: Boolean = true
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(NORTH, EAST, SOUTH, WEST, WATERLOGGED)

    override val tags: Provider<Set<RegistryEntrySet.Paper.Tag<BlockType>>> = provider {
        if (wooden) setOf(BlockTypeTags.FENCES, BlockTypeTags.WOODEN_FENCES)
        else setOf(BlockTypeTags.FENCES)
    }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = false

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val inWater = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        return state.clone().apply {
            this[NORTH] = connectsTo(block, BlockFace.NORTH, block.getRelative(BlockFace.NORTH).blockData)
            this[EAST] = connectsTo(block, BlockFace.EAST, block.getRelative(BlockFace.EAST).blockData)
            this[SOUTH] = connectsTo(block, BlockFace.SOUTH, block.getRelative(BlockFace.SOUTH).blockData)
            this[WEST] = connectsTo(block, BlockFace.WEST, block.getRelative(BlockFace.WEST).blockData)
            this[WATERLOGGED] = inWater
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val changedDir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (changedDir.axis == Axis.Y)
            return state
        val property = propertyForDirection(changedDir) ?: return state
        val shouldConnect = connectsTo(block, changedDir, neighborState)
        if (state[property] == shouldConnect)
            return state
        return state.clone().apply {
            this[property] = shouldConnect
        }
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canLeash)
            return InteractionResult.Pass
        if (ctx[BlockInteract.HELD_ITEM_TYPE] != ItemType.LEAD)
            return InteractionResult.Pass

        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = when (ctx[BlockInteract.HELD_HAND]) {
            EquipmentSlot.OFF_HAND -> InteractionHand.OFF_HAND
            else -> InteractionHand.MAIN_HAND
        }
        val result = LeadItem.bindPlayerMobs(player.serverPlayer, block.world.serverLevel, block.nmsPos, hand)
        return if (result.consumesAction()) InteractionResult.Success(swing = true) else InteractionResult.Pass
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canLeash)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val result = LeadItem.bindPlayerMobs(player.serverPlayer, block.world.serverLevel, block.nmsPos)
        return if (result.consumesAction()) InteractionResult.Success(swing = true) else InteractionResult.Pass
    }

    private fun connectsTo(block: Block, direction: BlockFace, neighborData: BlockData): Boolean {
        val nmsDir = CraftBlock.blockFaceToNotch(direction) ?: return false
        val level = block.world.serverLevel
        val neighborPos = block.nmsPos.relative(nmsDir)
        val neighborNms = neighborData.nmsBlockState

        val isSolidFace = neighborNms.isFaceSturdy(level, neighborPos, nmsDir.opposite)
        if (!NmsBlock.isExceptionForConnection(neighborNms) && isSolidFace)
            return true

        // Match vanilla FenceBlock.isSameFence: wooden fences connect to wooden fences; non-wooden to non-wooden
        if (neighborNms.`is`(BlockTags.FENCES) && neighborNms.`is`(BlockTags.WOODEN_FENCES) == wooden)
            return true

        if (neighborNms.block is FenceGateBlock && FenceGateBlock.connectsToDirection(neighborNms, nmsDir))
            return true

        return FenceGate.connectsToDirection(neighborData, direction)
    }

    companion object : Fence(wooden = true, canLeash = true) {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping fence connection
         * and `waterlogged` properties onto the configured vanilla fence backing block
         * (`resource_pack.generation.backing_blocks.fence`, defaulting to `minecraft:crimson_fence`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyFenceProperties(BackingBlockConfig.fence())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping fence connection
         * and `waterlogged` properties onto an explicit vanilla fence [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyFenceProperties(baseBlock.get().createBlockData() as BukkitFence)
        }

        private fun BlockSelectorScope.applyFenceProperties(data: BukkitFence): BlockData {
            data.setFace(BlockFace.NORTH, getPropertyValueOrNull(NORTH) ?: false)
            data.setFace(BlockFace.EAST, getPropertyValueOrNull(EAST) ?: false)
            data.setFace(BlockFace.SOUTH, getPropertyValueOrNull(SOUTH) ?: false)
            data.setFace(BlockFace.WEST, getPropertyValueOrNull(WEST) ?: false)
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            return data
        }

        internal fun propertyForDirection(face: BlockFace): BlockStateProperty<Boolean>? = when (face) {
            BlockFace.NORTH -> NORTH
            BlockFace.EAST -> EAST
            BlockFace.SOUTH -> SOUTH
            BlockFace.WEST -> WEST
            else -> null
        }

    }

}
