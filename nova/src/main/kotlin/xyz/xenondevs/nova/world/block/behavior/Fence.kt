/*
 * Ported and adapted from CraftEngine's FenceBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS tag/connection checks,
 * leashing support, and vanilla fence/fence-gate interoperability.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.InteractionResult as NmsInteractionResult
import net.minecraft.world.item.LeadItem
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.FenceGateBlock
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.block.state.BlockState as NmsBlockState
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Fence as BukkitFence
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.craftbukkit.entity.CraftPlayer
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.RegistryEntrySet
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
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
 * Implements vanilla-accurate fence connectivity (connecting to matching fences, fence gates,
 * and sturdy full faces while excluding leaves, pumpkins, melons, barriers, and shulker boxes),
 * waterlogging, leashing mobs to the post, and pathfinding blocking.
 *
 * Automatically adds [NORTH], [EAST], [SOUTH], [WEST], and [WATERLOGGED] state properties,
 * plus `minecraft:fences` (and `minecraft:wooden_fences` when [wooden] is `true`).
 *
 * @param wooden Whether this fence counts as a wooden fence (connects to wooden fences rather than nether brick fences).
 * @param canLeash Whether players can bind leashed mobs to this fence by right-clicking.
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

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canLeash)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER] as? CraftPlayer ?: return InteractionResult.Pass
        val result = LeadItem.bindPlayerMobs(player.handle, block.world.serverLevel, block.nmsPos)
        return if (result is NmsInteractionResult.Success) {
            InteractionResult.Success(swing = true)
        } else {
            InteractionResult.Pass
        }
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val level = block.world.serverLevel
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        return state.clone().apply {
            this[WATERLOGGED] = waterlogged
            this[NORTH] = connectsToNeighbor(level, block.getRelative(BlockFace.NORTH), BlockFace.SOUTH)
            this[EAST] = connectsToNeighbor(level, block.getRelative(BlockFace.EAST), BlockFace.WEST)
            this[SOUTH] = connectsToNeighbor(level, block.getRelative(BlockFace.SOUTH), BlockFace.NORTH)
            this[WEST] = connectsToNeighbor(level, block.getRelative(BlockFace.WEST), BlockFace.EAST)
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == null || direction.axis == Axis.Y)
            return state

        val prop = propertyForDirection(direction) ?: return state
        val level = block.world.serverLevel
        val nmsNeighbor = neighborState.nmsBlockState
        val sturdy = nmsNeighbor.isFaceSturdy(
            level,
            neighbor.nmsPos,
            CraftBlock.blockFaceToNotch(direction.oppositeFace)!!,
            SupportType.FULL
        )
        val connected = connectsTo(nmsNeighbor, neighborState, sturdy, direction.oppositeFace)

        if (state[prop] == connected)
            return state

        return state.clone().apply {
            this[prop] = connected
        }
    }

    private fun connectsToNeighbor(
        level: net.minecraft.server.level.ServerLevel,
        neighbor: Block,
        faceTowardsSelf: BlockFace
    ): Boolean {
        val data = neighbor.blockData
        val nmsState = data.nmsBlockState
        val nmsDir = CraftBlock.blockFaceToNotch(faceTowardsSelf)!!
        val sturdy = nmsState.isFaceSturdy(level, neighbor.nmsPos, nmsDir, SupportType.FULL)
        return connectsTo(nmsState, data, sturdy, faceTowardsSelf)
    }

    private fun connectsTo(
        nmsState: NmsBlockState,
        bukkitData: BlockData,
        isSideSolid: Boolean,
        directionTowardsSelf: BlockFace
    ): Boolean {
        val sameFence = nmsState.`is`(BlockTags.FENCES) && (nmsState.`is`(BlockTags.WOODEN_FENCES) == wooden)
        val nmsDir = CraftBlock.blockFaceToNotch(directionTowardsSelf)!!
        val fenceGate = (nmsState.block is FenceGateBlock && FenceGateBlock.connectsToDirection(nmsState, nmsDir)) ||
                FenceGate.connectsToDirection(bukkitData, directionTowardsSelf)
        return (!NmsBlock.isExceptionForConnection(nmsState) && isSideSolid) || sameFence || fenceGate
    }

    companion object : Fence(wooden = true, canLeash = true) {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this fence's
         * directional connection flags and `waterlogged` property onto the configured vanilla fence
         * backing block (`resource_pack.generation.backing_blocks.fence`, defaulting to
         * `minecraft:crimson_fence`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyFenceProperties(BackingBlockConfig.fence())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this fence's
         * directional connection flags and `waterlogged` property onto an explicit vanilla fence [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyFenceProperties(baseBlock.get().createBlockData() as BukkitFence)
        }

        private fun BlockSelectorScope.applyFenceProperties(data: BukkitFence): BukkitFence {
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
