/*
 * Implemented for Nova 2.0 following vanilla IronBarsBlock / StainedGlassPaneBlock semantics
 * with horizontal 4-way connectivity, waterlogging, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.IronBarsBlock
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.block.state.BlockState as NmsBlockState
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.Waterlogged
import org.bukkit.craftbukkit.block.CraftBlock
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST

/**
 * Implements vanilla-accurate glass pane / iron bars connectivity:
 * - Connects horizontally to sturdy full faces, walls, vanilla panes/bars (`IronBarsBlock`),
 *   and other custom Nova panes
 * - Bidirectionally recognized by vanilla `IronBarsBlock` and `WallBlock` via Mixins
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`)
 * - Automatically adds [NORTH], [EAST], [SOUTH], [WEST], and [WATERLOGGED] state properties
 *
 * @param connectToVanillaPanes Whether this pane connects to vanilla `IronBarsBlock` panes/bars (defaults to `true`).
 * @param connectToWalls Whether this pane connects to `#minecraft:walls` (defaults to `true`).
 * @param connectToCustomPanes Whether this pane connects to other Nova [Pane] blocks (defaults to `true`).
 */
open class Pane(
    private val connectToVanillaPanes: Boolean = true,
    private val connectToWalls: Boolean = true,
    private val connectToCustomPanes: Boolean = true
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(NORTH, EAST, SOUTH, WEST, WATERLOGGED)

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = false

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
        val connected = connectsTo(nmsNeighbor, sturdy)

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
        val sturdy = nmsState.isFaceSturdy(
            level,
            neighbor.nmsPos,
            CraftBlock.blockFaceToNotch(faceTowardsSelf)!!,
            SupportType.FULL
        )
        return connectsTo(nmsState, sturdy)
    }

    private fun connectsTo(nmsState: NmsBlockState, isSideSolid: Boolean): Boolean {
        return (!NmsBlock.isExceptionForConnection(nmsState) && isSideSolid) ||
                (connectToVanillaPanes && nmsState.block is IronBarsBlock) ||
                (connectToWalls && nmsState.`is`(BlockTags.WALLS)) ||
                (connectToCustomPanes && isConnectablePane(nmsState))
    }

    companion object : Pane() {

        /**
         * Returns `true` if [state] is a custom Nova block with a [Pane] behavior.
         * Called by `IronBarsBlockMixin` and `WallBlockMixin` so vanilla panes/bars and walls
         * connect to Nova panes bidirectionally.
         */
        @JvmStatic
        fun isConnectablePane(state: NmsBlockState): Boolean {
            val block = state.block as? NovaBlock ?: return false
            return block.behaviors.any { it is Pane }
        }

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * directional connection flags and `waterlogged` onto the configured pane/bars backing
         * block (`resource_pack.generation.backing_blocks.pane`, defaulting to
         * `minecraft:waxed_weathered_copper_bars`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyPaneProperties(BackingBlockConfig.pane())
        }

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * directional connection flags and `waterlogged` onto an explicit vanilla pane/bars [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyPaneProperties(baseBlock.get().createBlockData() as MultipleFacing)
        }

        private fun BlockSelectorScope.applyPaneProperties(data: MultipleFacing): BlockData {
            data.setFace(BlockFace.NORTH, getPropertyValueOrNull(NORTH) ?: false)
            data.setFace(BlockFace.EAST, getPropertyValueOrNull(EAST) ?: false)
            data.setFace(BlockFace.SOUTH, getPropertyValueOrNull(SOUTH) ?: false)
            data.setFace(BlockFace.WEST, getPropertyValueOrNull(WEST) ?: false)
            (data as? Waterlogged)?.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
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
