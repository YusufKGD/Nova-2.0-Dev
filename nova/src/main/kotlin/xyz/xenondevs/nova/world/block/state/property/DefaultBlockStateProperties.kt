package xyz.xenondevs.nova.world.block.state.property

import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.DoorHingeSide
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf
import net.minecraft.world.level.block.state.properties.Half
import net.minecraft.world.level.block.state.properties.SideChainPart
import net.minecraft.world.level.block.state.properties.SlabType
import net.minecraft.world.level.block.state.properties.StairsShape
import net.minecraft.world.level.block.state.properties.WallSide
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Door
import org.bukkit.block.data.type.Slab
import org.bukkit.block.data.type.Stairs
import org.bukkit.block.data.type.Wall
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.craftbukkit.block.data.CraftBlockData
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.calculateYawPitch

object DefaultBlockStateProperties {
    
    /**
     * A property for the waterlogged state of a block.
     */
    val WATERLOGGED: BooleanProperty = BooleanProperty(
        BlockStateProperties.WATERLOGGED
    ) { ctx ->
        val pos = requireNotNull(ctx.resolve(BlockPlace.BLOCK))
        pos.world.getFluidData(pos.x, pos.y, pos.z).fluidType == Fluid.WATER
    }
    
    /**
     * A property for the redstone powered state of a block.
     */
    val POWERED: BooleanProperty = BooleanProperty(BlockStateProperties.POWERED) { ctx ->
        requireNotNull(ctx.resolve(BlockPlace.BLOCK)).isBlockIndirectlyPowered
    }
    
    /**
     * A property for the open/closed state of a block (such as doors, trapdoors, and fence gates).
     */
    val OPEN: BooleanProperty = BooleanProperty(BlockStateProperties.OPEN, false)
    
    /**
     * A boolean property indicating whether a ceiling hanging sign uses V-shaped chains (`attached=true`)
     * or parallel chains (`attached=false`).
     */
    val ATTACHED: BooleanProperty = BooleanProperty(BlockStateProperties.ATTACHED, false)
    
    /**
     * A property representing the horizontal chain connection of a shelf (`unconnected`, `right`, `center`, `left`).
     */
    val SIDE_CHAIN_PART: BlockStateProperty<SideChainPart> =
        MappedProperty(
            BlockStateProperties.SIDE_CHAIN_PART,
            SideChainPart.UNCONNECTED,
            { it },
            { it }
        ) { SideChainPart.UNCONNECTED }
    
    /**
     * A property indicating whether a fence gate is lowered to connect with an adjacent wall.
     */
    val IN_WALL: BooleanProperty = BooleanProperty(BlockStateProperties.IN_WALL, false)
    
    /**
     * A boolean connection property for the north side of a block (e.g., fences, panes, bars).
     */
    val NORTH: BooleanProperty = BooleanProperty(BlockStateProperties.NORTH, false)
    
    /**
     * A boolean connection property for the east side of a block (e.g., fences, panes, bars).
     */
    val EAST: BooleanProperty = BooleanProperty(BlockStateProperties.EAST, false)
    
    /**
     * A boolean connection property for the south side of a block (e.g., fences, panes, bars).
     */
    val SOUTH: BooleanProperty = BooleanProperty(BlockStateProperties.SOUTH, false)
    
    /**
     * A boolean connection property for the west side of a block (e.g., fences, panes, bars).
     */
    val WEST: BooleanProperty = BooleanProperty(BlockStateProperties.WEST, false)
    
    /**
     * A boolean connection/post property for the top side of a block (e.g., walls, multiface plants).
     */
    val UP: BooleanProperty = BooleanProperty(BlockStateProperties.UP, true)
    
    /**
     * A boolean connection property for the bottom side of a block (e.g., multiface plants).
     */
    val DOWN: BooleanProperty = BooleanProperty(BlockStateProperties.DOWN, false)
    
    /**
     * A boolean property indicating whether a cave vine or berry vine currently bears fruit.
     */
    val BERRIES: BooleanProperty = BooleanProperty(BlockStateProperties.BERRIES, false)
    
    /**
     * A boolean property indicating whether snow sits on top of this block (e.g., grass/mycelium).
     */
    val SNOWY: BooleanProperty = BooleanProperty(BlockStateProperties.SNOWY, false)
    
    /**
     * A boolean property indicating whether a block is hanging from a ceiling (e.g., lanterns).
     */
    val HANGING: BooleanProperty = BooleanProperty(BlockStateProperties.HANGING, false)
    
    /**
     * A boolean property indicating whether a block is currently lit (e.g., lamps, campfires).
     */
    val LIT: BooleanProperty = BooleanProperty(BlockStateProperties.LIT, false)
    
    /**
     * A boolean property indicating whether leaves were placed by a player and should not decay.
     */
    val PERSISTENT: BooleanProperty = BooleanProperty(BlockStateProperties.PERSISTENT, false) { true }
    
    /**
     * An integer distance property (`1..7`) measuring how far leaves are from the nearest log.
     */
    val DISTANCE: IntProperty = IntProperty(BlockStateProperties.DISTANCE, 7)
    
    /**
     * An integer growth stage property (`0..1`) used by saplings.
     */
    val STAGE: IntProperty = IntProperty(BlockStateProperties.STAGE, 0)
    
    /**
     * An integer age property (`0..1`) for 2-stage crops and plants.
     */
    val AGE_1: IntProperty = IntProperty(BlockStateProperties.AGE_1, 0)
    
    /**
     * An integer age property (`0..2`) for 3-stage crops and plants (e.g., cocoa, custom flowers).
     */
    val AGE_2: IntProperty = IntProperty(BlockStateProperties.AGE_2, 0)
    
    /**
     * An integer age property (`0..3`) for 4-stage crops and plants (e.g., beetroots, sweet berries).
     */
    val AGE_3: IntProperty = IntProperty(BlockStateProperties.AGE_3, 0)
    
    /**
     * An integer age property (`0..4`) for 5-stage crops and plants.
     */
    val AGE_4: IntProperty = IntProperty(BlockStateProperties.AGE_4, 0)
    
    /**
     * An integer age property (`0..5`) for 6-stage crops and plants.
     */
    val AGE_5: IntProperty = IntProperty(BlockStateProperties.AGE_5, 0)
    
    /**
     * An integer age property (`0..7`) for standard 8-stage crops (such as wheat, carrots, and potatoes).
     */
    val AGE_7: IntProperty = IntProperty(BlockStateProperties.AGE_7, 0)
    
    /**
     * An integer age property (`0..15`) used by vertical growing plants (sugar cane, cactus, fire).
     */
    val AGE_15: IntProperty = IntProperty(BlockStateProperties.AGE_15, 0)
    
    /**
     * An integer age property (`0..25`) used by growing vine heads (kelp, cave vines, weeping/twisting vines).
     */
    val AGE_25: IntProperty = IntProperty(BlockStateProperties.AGE_25, 0)
    
    /**
     * An integer stack count property (`1..4`) used by sea pickles and stackable ground blocks.
     */
    val PICKLES: IntProperty = IntProperty(BlockStateProperties.PICKLES, 1)
    
    /**
     * An integer stack count property (`1..4`) used by candles.
     */
    val CANDLES: IntProperty = IntProperty(BlockStateProperties.CANDLES, 1)
    
    /**
     * An integer stack count property (`1..4`) used by turtle eggs and clustered blocks.
     */
    val EGGS: IntProperty = IntProperty(BlockStateProperties.EGGS, 1)
    
    /**
     * An integer count property (`1..4`) used by pink petals / leaf litter / ground clusters.
     */
    val FLOWER_AMOUNT: IntProperty = IntProperty(BlockStateProperties.FLOWER_AMOUNT, 1)
    
    /**
     * An integer layer count property (`1..8`) used by snow layers and layered blocks.
     */
    val LAYERS: IntProperty = IntProperty(BlockStateProperties.LAYERS, 1)
    
    /**
     * An integer bite count property (`0..6`) used by cakes and multi-serving food blocks.
     */
    val BITES: IntProperty = IntProperty(BlockStateProperties.BITES, 0)
    
    /**
     * A property for top/bottom half placement (such as stairs and trapdoors).
     */
    val HALF: BlockStateProperty<Bisected.Half> =
        MappedProperty(
            BlockStateProperties.HALF,
            Bisected.Half.BOTTOM,
            { if (it == Half.TOP) Bisected.Half.TOP else Bisected.Half.BOTTOM },
            { if (it == Bisected.Half.TOP) Half.TOP else Half.BOTTOM }
        ) { ctx ->
            val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
            val block = ctx.resolve(BlockPlace.BLOCK)
            val clickedLocation = ctx.resolve(BlockPlace.CLICKED_LOCATION)
            when {
                clickedFace == BlockFace.DOWN -> Bisected.Half.TOP
                clickedFace == BlockFace.UP -> Bisected.Half.BOTTOM
                clickedLocation != null && block != null && (clickedLocation.y - block.y) > 0.5 -> Bisected.Half.TOP
                else -> Bisected.Half.BOTTOM
            }
        }
    
    /**
     * A property for stair corner shapes (`straight`, `inner_left`, `inner_right`, `outer_left`, `outer_right`).
     */
    val STAIRS_SHAPE: BlockStateProperty<Stairs.Shape> =
        MappedProperty(
            BlockStateProperties.STAIRS_SHAPE,
            Stairs.Shape.STRAIGHT,
            {
                when (it) {
                    StairsShape.STRAIGHT -> Stairs.Shape.STRAIGHT
                    StairsShape.INNER_LEFT -> Stairs.Shape.INNER_LEFT
                    StairsShape.INNER_RIGHT -> Stairs.Shape.INNER_RIGHT
                    StairsShape.OUTER_LEFT -> Stairs.Shape.OUTER_LEFT
                    StairsShape.OUTER_RIGHT -> Stairs.Shape.OUTER_RIGHT
                }
            },
            {
                when (it) {
                    Stairs.Shape.STRAIGHT -> StairsShape.STRAIGHT
                    Stairs.Shape.INNER_LEFT -> StairsShape.INNER_LEFT
                    Stairs.Shape.INNER_RIGHT -> StairsShape.INNER_RIGHT
                    Stairs.Shape.OUTER_LEFT -> StairsShape.OUTER_LEFT
                    Stairs.Shape.OUTER_RIGHT -> StairsShape.OUTER_RIGHT
                }
            }
        ) { Stairs.Shape.STRAIGHT }
    
    /**
     * A property for slab types (`bottom`, `top`, `double`).
     */
    val SLAB_TYPE: BlockStateProperty<Slab.Type> =
        MappedProperty(
            BlockStateProperties.SLAB_TYPE,
            Slab.Type.BOTTOM,
            {
                when (it) {
                    SlabType.TOP -> Slab.Type.TOP
                    SlabType.BOTTOM -> Slab.Type.BOTTOM
                    SlabType.DOUBLE -> Slab.Type.DOUBLE
                }
            },
            {
                when (it) {
                    Slab.Type.TOP -> SlabType.TOP
                    Slab.Type.BOTTOM -> SlabType.BOTTOM
                    Slab.Type.DOUBLE -> SlabType.DOUBLE
                }
            }
        ) { ctx ->
            val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
            val block = ctx.resolve(BlockPlace.BLOCK)
            val clickedLocation = ctx.resolve(BlockPlace.CLICKED_LOCATION)
            when {
                clickedFace == BlockFace.DOWN -> Slab.Type.TOP
                clickedFace == BlockFace.UP -> Slab.Type.BOTTOM
                clickedLocation != null && block != null && (clickedLocation.y - block.y) > 0.5 -> Slab.Type.TOP
                else -> Slab.Type.BOTTOM
            }
        }
    
    /**
     * A property for the lower/upper half of a two-block-tall block (such as doors).
     */
    val DOUBLE_BLOCK_HALF: BlockStateProperty<Bisected.Half> =
        MappedProperty(
            BlockStateProperties.DOUBLE_BLOCK_HALF,
            Bisected.Half.BOTTOM,
            { if (it == DoubleBlockHalf.UPPER) Bisected.Half.TOP else Bisected.Half.BOTTOM },
            { if (it == Bisected.Half.TOP) DoubleBlockHalf.UPPER else DoubleBlockHalf.LOWER }
        ) { Bisected.Half.BOTTOM }
    
    /**
     * A property for the hinge side of a door (`left` or `right`).
     */
    val DOOR_HINGE: BlockStateProperty<Door.Hinge> =
        MappedProperty(
            BlockStateProperties.DOOR_HINGE,
            Door.Hinge.LEFT,
            { if (it == DoorHingeSide.RIGHT) Door.Hinge.RIGHT else Door.Hinge.LEFT },
            { if (it == Door.Hinge.RIGHT) DoorHingeSide.RIGHT else DoorHingeSide.LEFT }
        ) { Door.Hinge.LEFT }
    
    /**
     * A property for face-attached blocks (`floor`, `wall`, `ceiling`), such as buttons and levers.
     */
    val ATTACH_FACE: BlockStateProperty<FaceAttachable.AttachedFace> =
        MappedProperty(
            BlockStateProperties.ATTACH_FACE,
            FaceAttachable.AttachedFace.WALL,
            {
                when (it) {
                    AttachFace.FLOOR -> FaceAttachable.AttachedFace.FLOOR
                    AttachFace.WALL -> FaceAttachable.AttachedFace.WALL
                    AttachFace.CEILING -> FaceAttachable.AttachedFace.CEILING
                }
            },
            {
                when (it) {
                    FaceAttachable.AttachedFace.FLOOR -> AttachFace.FLOOR
                    FaceAttachable.AttachedFace.WALL -> AttachFace.WALL
                    FaceAttachable.AttachedFace.CEILING -> AttachFace.CEILING
                }
            }
        ) { FaceAttachable.AttachedFace.WALL }
    
    /**
     * A property for wall connection height on the north side (`none`, `low`, `tall`).
     */
    val WALL_NORTH: BlockStateProperty<Wall.Height> = createWallSideProperty(BlockStateProperties.NORTH_WALL)
    
    /**
     * A property for wall connection height on the east side (`none`, `low`, `tall`).
     */
    val WALL_EAST: BlockStateProperty<Wall.Height> = createWallSideProperty(BlockStateProperties.EAST_WALL)
    
    /**
     * A property for wall connection height on the south side (`none`, `low`, `tall`).
     */
    val WALL_SOUTH: BlockStateProperty<Wall.Height> = createWallSideProperty(BlockStateProperties.SOUTH_WALL)
    
    /**
     * A property for wall connection height on the west side (`none`, `low`, `tall`).
     */
    val WALL_WEST: BlockStateProperty<Wall.Height> = createWallSideProperty(BlockStateProperties.WEST_WALL)
    
    private fun createWallSideProperty(
        nmsProperty: net.minecraft.world.level.block.state.properties.EnumProperty<WallSide>
    ): BlockStateProperty<Wall.Height> = MappedProperty(
        nmsProperty,
        Wall.Height.NONE,
        {
            when (it) {
                WallSide.NONE -> Wall.Height.NONE
                WallSide.LOW -> Wall.Height.LOW
                WallSide.TALL -> Wall.Height.TALL
            }
        },
        {
            when (it) {
                Wall.Height.NONE -> WallSide.NONE
                Wall.Height.LOW -> WallSide.LOW
                Wall.Height.TALL -> WallSide.TALL
            }
        }
    ) { Wall.Height.NONE }
    
    /**
     * A property for facing limited to the four horizontal directions
     * [BlockFace.NORTH], [BlockFace.EAST], [BlockFace.SOUTH] and [BlockFace.WEST].
     */
    val FACING_HORIZONTAL: BlockStateProperty<BlockFace> =
        MappedProperty(
            BlockStateProperties.HORIZONTAL_FACING,
            BlockFace.NORTH,
            CraftBlock::notchToBlockFace,
            { CraftBlock.blockFaceToNotch(it) ?: throw IllegalArgumentException("Invalid block face: $it") }
        ) { ctx ->
            ctx.resolve(BlockPlace.SOURCE_DIRECTION)
                ?.calculateYaw()
                ?.let { BlockFaceUtils.toCartesianFace(it) }
                ?.oppositeFace
                ?: BlockFace.NORTH
        }
    
    /**
     * A property for facing limited to the two vertical directions [BlockFace.UP] and [BlockFace.DOWN].
     */
    val FACING_VERTICAL: BlockStateProperty<BlockFace> =
        EnumProperty(Key.key("nova", "facing"), BlockFace.UP, BlockFace.DOWN) { ctx ->
            ctx.resolve(BlockPlace.SOURCE_DIRECTION)?.calculateYawPitch()
                ?.let { [_, pitch] -> if (pitch < 0) BlockFace.UP else BlockFace.DOWN }
                ?: BlockFace.UP
        }
    
    /**
     * A property for facing limited to the six cartesian directions
     * [BlockFace.NORTH], [BlockFace.EAST], [BlockFace.SOUTH], [BlockFace.WEST], [BlockFace.UP] and [BlockFace.DOWN].
     */
    val FACING_CARTESIAN: BlockStateProperty<BlockFace> =
        MappedProperty(
            BlockStateProperties.FACING,
            BlockFace.NORTH,
            CraftBlock::notchToBlockFace,
            { CraftBlock.blockFaceToNotch(it) ?: throw IllegalArgumentException("Invalid block face: $it") }
        ) { ctx ->
            ctx.resolve(BlockPlace.SOURCE_DIRECTION)
                ?.calculateYawPitch()
                ?.let { [yaw, pitch] -> BlockFaceUtils.toCartesianFace(yaw, pitch) }
                ?.oppositeFace
                ?: BlockFace.NORTH
        }
    
    /**
     * A property for facing limited to the sixteen cardinal directions
     * [BlockFace.NORTH], [BlockFace.NORTH_NORTH_EAST], [BlockFace.NORTH_EAST], [BlockFace.EAST_NORTH_EAST],
     * [BlockFace.EAST], [BlockFace.EAST_SOUTH_EAST], [BlockFace.SOUTH_EAST], [BlockFace.SOUTH_SOUTH_EAST],
     * [BlockFace.SOUTH], [BlockFace.SOUTH_SOUTH_WEST], [BlockFace.SOUTH_WEST], [BlockFace.WEST_SOUTH_WEST],
     * [BlockFace.WEST], [BlockFace.WEST_NORTH_WEST], [BlockFace.NORTH_WEST] and [BlockFace.NORTH_NORTH_WEST].
     */
    val FACING_ROTATION: BlockStateProperty<BlockFace> =
        MappedProperty(
            BlockStateProperties.ROTATION_16,
            BlockFace.NORTH,
            { CraftBlockData.ROTATION_CYCLE[it] },
            { CraftBlockData.ROTATION_CYCLE.indexOf(it).also { index -> require(index >= 0) } }
        ) { ctx ->
            ctx.resolve(BlockPlace.SOURCE_DIRECTION)
                ?.calculateYaw()
                ?.let { BlockFaceUtils.toFace(it) }
                ?.oppositeFace
                ?: BlockFace.NORTH
        }
    
    /**
     * A property for all three axes [Axis.X], [Axis.Y] and [Axis.Z].
     */
    val AXIS: BlockStateProperty<Axis> =
        MappedProperty(
            BlockStateProperties.AXIS,
            Axis.Y,
            { Axis.valueOf(it.name) },
            { Direction.Axis.valueOf(it.name) }
        ) { ctx ->
            ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)?.axis ?: Axis.Y
        }
    
    /**
     * A property for the two horizontal axes [Axis.X] and [Axis.Z].
     */
    val AXIS_HORIZONTAL: BlockStateProperty<Axis> =
        MappedProperty(
            BlockStateProperties.HORIZONTAL_AXIS,
            Axis.X,
            { Axis.valueOf(it.name) },
            { Direction.Axis.valueOf(it.name) }
        ) { ctx ->
            ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)?.axis ?: Axis.X
        }
    
    val FACING_PROPERTIES = listOf(
        FACING_HORIZONTAL,
        FACING_VERTICAL,
        FACING_CARTESIAN,
        FACING_ROTATION
    )
    
    val AXIS_PROPERTIES = listOf(
        AXIS,
        AXIS_HORIZONTAL
    )
    
}