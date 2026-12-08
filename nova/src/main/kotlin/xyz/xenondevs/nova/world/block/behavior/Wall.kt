/*
 * Implemented for Nova 2.0 following vanilla WallBlock semantics with native NMS BlockState
 * integration, LOW/TALL side height calculation, center post logic, waterlogging, and
 * bidirectional vanilla wall/fence-gate interoperability.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.FenceGateBlock
import net.minecraft.world.level.block.IronBarsBlock
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.block.state.BlockState as NmsBlockState
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Wall as BukkitWall
import org.bukkit.craftbukkit.block.CraftBlock
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.UP
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_WEST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate wall connectivity with `NONE`, `LOW`, and `TALL` side heights,
 * automatic center post raising (`up`) based on connections and overhead support shapes,
 * waterlogging, and bidirectional interoperability with vanilla walls, iron bars, glass panes,
 * and fence gates.
 *
 * Automatically adds [WALL_NORTH], [WALL_EAST], [WALL_SOUTH], [WALL_WEST], [UP], and [WATERLOGGED]
 * state properties, plus the `minecraft:walls` tag.
 */
open class Wall : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(WALL_NORTH, WALL_EAST, WALL_SOUTH, WALL_WEST, UP, WATERLOGGED)

    override val tags = provider { setOf(BlockTypeTags.WALLS) }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = false

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        return recalculateWallState(block, state.clone().apply { this[WATERLOGGED] = waterlogged })
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        return recalculateWallState(block, state, neighborOverride = neighbor to neighborState)
    }

    private fun recalculateWallState(
        block: Block,
        state: NovaBlockState,
        neighborOverride: Pair<Block, BlockData>? = null
    ): NovaBlockState {
        val level = block.world.serverLevel

        fun getData(target: Block): BlockData =
            if (neighborOverride != null && neighborOverride.first == target) neighborOverride.second
            else target.blockData

        fun connects(dir: BlockFace): Boolean {
            val target = block.getRelative(dir)
            val data = getData(target)
            val nmsState = data.nmsBlockState
            val oppFace = dir.oppositeFace
            val nmsOpp = CraftBlock.blockFaceToNotch(oppFace)!!
            val sturdy = nmsState.isFaceSturdy(level, target.nmsPos, nmsOpp, SupportType.FULL)
            return connectsTo(nmsState, data, sturdy, oppFace)
        }

        val northConn = connects(BlockFace.NORTH)
        val eastConn = connects(BlockFace.EAST)
        val southConn = connects(BlockFace.SOUTH)
        val westConn = connects(BlockFace.WEST)

        val aboveBlock = block.getRelative(BlockFace.UP)
        val aboveData = getData(aboveBlock)
        val aboveNms = aboveData.nmsBlockState
        val aboveShape = aboveNms.getCollisionShape(level, aboveBlock.nmsPos).getFaceShape(Direction.DOWN)

        val northHeight = makeWallSide(northConn, aboveShape, TEST_SHAPE_NORTH)
        val eastHeight = makeWallSide(eastConn, aboveShape, TEST_SHAPE_EAST)
        val southHeight = makeWallSide(southConn, aboveShape, TEST_SHAPE_SOUTH)
        val westHeight = makeWallSide(westConn, aboveShape, TEST_SHAPE_WEST)

        val raisePost = shouldRaisePost(
            north = northHeight,
            east = eastHeight,
            south = southHeight,
            west = westHeight,
            aboveIsWallWithPost = isWallWithRaisedPost(aboveNms, aboveData),
            aboveCoversPost = isCovered(aboveShape, TEST_SHAPE_POST),
            aboveIsWallPostOverride = aboveNms.`is`(BlockTags.WALL_POST_OVERRIDE)
        )

        if (state[WALL_NORTH] == northHeight &&
            state[WALL_EAST] == eastHeight &&
            state[WALL_SOUTH] == southHeight &&
            state[WALL_WEST] == westHeight &&
            state[UP] == raisePost
        ) {
            return state
        }

        return state.clone().apply {
            this[WALL_NORTH] = northHeight
            this[WALL_EAST] = eastHeight
            this[WALL_SOUTH] = southHeight
            this[WALL_WEST] = westHeight
            this[UP] = raisePost
        }
    }

    private fun connectsTo(
        nmsState: NmsBlockState,
        bukkitData: BlockData,
        isSideSolid: Boolean,
        directionTowardsSelf: BlockFace
    ): Boolean {
        val nmsDir = CraftBlock.blockFaceToNotch(directionTowardsSelf)!!
        val fenceGate = (nmsState.block is FenceGateBlock && FenceGateBlock.connectsToDirection(nmsState, nmsDir)) ||
                FenceGate.connectsToDirection(bukkitData, directionTowardsSelf)
        return nmsState.`is`(BlockTags.WALLS) ||
                (!NmsBlock.isExceptionForConnection(nmsState) && isSideSolid) ||
                nmsState.block is IronBarsBlock ||
                Pane.isConnectablePane(nmsState) ||
                fenceGate
    }

    private fun isWallWithRaisedPost(aboveNms: NmsBlockState, aboveData: BlockData): Boolean {
        if (aboveData is NovaBlockState && aboveData[UP] == true && aboveData[WALL_NORTH] != null)
            return true
        if (aboveData is BukkitWall)
            return aboveData.isUp
        return false
    }

    companion object : Wall() {

        private val TEST_SHAPE_POST: VoxelShape by lazy { NmsBlock.box(7.0, 0.0, 7.0, 9.0, 16.0, 9.0) }
        private val TEST_SHAPE_NORTH: VoxelShape by lazy { NmsBlock.box(7.0, 0.0, 0.0, 9.0, 16.0, 9.0) }
        private val TEST_SHAPE_SOUTH: VoxelShape by lazy { NmsBlock.box(7.0, 0.0, 7.0, 9.0, 16.0, 16.0) }
        private val TEST_SHAPE_WEST: VoxelShape by lazy { NmsBlock.box(0.0, 0.0, 7.0, 9.0, 16.0, 9.0) }
        private val TEST_SHAPE_EAST: VoxelShape by lazy { NmsBlock.box(7.0, 0.0, 7.0, 16.0, 16.0, 9.0) }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this wall's
         * directional heights, `up` post flag, and `waterlogged` property onto the configured vanilla
         * wall backing block (`resource_pack.generation.backing_blocks.wall`, defaulting to
         * `minecraft:end_stone_brick_wall`).
         *
         * Degenerate `up=false, all=none` states are normalized to `up=true` so zero-hitbox wall
         * states are never stolen.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyWallProperties(BackingBlockConfig.wall())
        }

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this wall's
         * directional heights, `up` post flag, and `waterlogged` property onto an explicit vanilla
         * wall [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyWallProperties(baseBlock.get().createBlockData() as BukkitWall)
        }

        private fun BlockSelectorScope.applyWallProperties(data: BukkitWall): BukkitWall {
            val north = getPropertyValueOrNull(WALL_NORTH) ?: BukkitWall.Height.NONE
            val east = getPropertyValueOrNull(WALL_EAST) ?: BukkitWall.Height.NONE
            val south = getPropertyValueOrNull(WALL_SOUTH) ?: BukkitWall.Height.NONE
            val west = getPropertyValueOrNull(WALL_WEST) ?: BukkitWall.Height.NONE
            data.setHeight(BlockFace.NORTH, north)
            data.setHeight(BlockFace.EAST, east)
            data.setHeight(BlockFace.SOUTH, south)
            data.setHeight(BlockFace.WEST, west)
            data.isUp = sanitizeWallUp(north, east, south, west, getPropertyValueOrNull(UP) ?: true)
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            return data
        }

        internal fun sanitizeWallUp(
            north: BukkitWall.Height,
            east: BukkitWall.Height,
            south: BukkitWall.Height,
            west: BukkitWall.Height,
            up: Boolean
        ): Boolean {
            val allNone = north == BukkitWall.Height.NONE &&
                    east == BukkitWall.Height.NONE &&
                    south == BukkitWall.Height.NONE &&
                    west == BukkitWall.Height.NONE
            return if (allNone) true else up
        }

        private fun isCovered(shape: VoxelShape, testShape: VoxelShape): Boolean =
            !Shapes.joinIsNotEmpty(testShape, shape, BooleanOp.ONLY_FIRST)

        private fun makeWallSide(connects: Boolean, aboveShape: VoxelShape, testShape: VoxelShape): BukkitWall.Height {
            if (!connects) return BukkitWall.Height.NONE
            return if (isCovered(aboveShape, testShape)) BukkitWall.Height.TALL else BukkitWall.Height.LOW
        }

        /**
         * Pure center-post decision logic matching vanilla `WallBlock.shouldRaisePost`:
         * - Always raises a post if a wall directly above has `up = true`.
         * - Raises a post for isolated posts (0 connections), dead ends (1 connection),
         *   L-corners (2 perpendicular connections), and T-junctions (3 connections).
         * - Lowers the post for straight walls (N+S or E+W) AND 4-way `+` intersections (N+S+E+W),
         *   unless neither opposite pair is `TALL` and the block above overrides or covers the post.
         */
        internal fun shouldRaisePost(
            north: BukkitWall.Height,
            east: BukkitWall.Height,
            south: BukkitWall.Height,
            west: BukkitWall.Height,
            aboveIsWallWithPost: Boolean,
            aboveCoversPost: Boolean,
            aboveIsWallPostOverride: Boolean
        ): Boolean {
            if (aboveIsWallWithPost)
                return true

            val northNone = north == BukkitWall.Height.NONE
            val southNone = south == BukkitWall.Height.NONE
            val eastNone = east == BukkitWall.Height.NONE
            val westNone = west == BukkitWall.Height.NONE
            val hasCorner = (northNone && southNone && westNone && eastNone) ||
                    (northNone != southNone) ||
                    (westNone != eastNone)
            if (hasCorner)
                return true

            val hasHighWall = (north == BukkitWall.Height.TALL && south == BukkitWall.Height.TALL) ||
                    (east == BukkitWall.Height.TALL && west == BukkitWall.Height.TALL)
            return if (hasHighWall) false else (aboveIsWallPostOverride || aboveCoversPost)
        }

    }

}
