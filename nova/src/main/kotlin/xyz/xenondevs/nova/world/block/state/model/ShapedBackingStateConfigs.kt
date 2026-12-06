package xyz.xenondevs.nova.world.block.state.model

import net.minecraft.core.Direction
import net.minecraft.world.level.block.CrossCollisionBlock
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.FenceGateBlock
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.LanternBlock
import net.minecraft.world.level.block.LightningRodBlock
import net.minecraft.world.level.block.RodBlock
import net.minecraft.world.level.block.SlabBlock
import net.minecraft.world.level.block.StairBlock
import net.minecraft.world.level.block.TrapDoorBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.DoorHingeSide
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf
import net.minecraft.world.level.block.state.properties.Half
import net.minecraft.world.level.block.state.properties.SlabType
import net.minecraft.world.level.block.state.properties.StairsShape
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Door as BukkitDoor
import org.bukkit.block.data.type.Slab as BukkitSlab
import org.bukkit.block.data.type.Stairs as BukkitStairs
import xyz.xenondevs.nova.registry.ProtoBlockState
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.util.intValue
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOOR_HINGE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HANGING
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.IN_WALL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SLAB_TYPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.STAIRS_SHAPE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST

private val HORIZONTAL_DIRECTIONS = arrayOf(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST)
private val ALL_DIRECTIONS = arrayOf(Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)

private fun BlockFace.toHorizontalNms(): Direction = when (this) {
    BlockFace.EAST -> Direction.EAST
    BlockFace.SOUTH -> Direction.SOUTH
    BlockFace.WEST -> Direction.WEST
    else -> Direction.NORTH
}

private fun BlockFace.toCartesianNms(): Direction = when (this) {
    BlockFace.DOWN -> Direction.DOWN
    BlockFace.UP -> Direction.UP
    BlockFace.NORTH -> Direction.NORTH
    BlockFace.SOUTH -> Direction.SOUTH
    BlockFace.WEST -> Direction.WEST
    BlockFace.EAST -> Direction.EAST
    else -> Direction.UP
}

internal abstract class ShapedBackingStateConfigType<T : BackingStateConfig>(
    maxId: Int,
    fileName: String
) : BackingStateConfigType<T>(maxId, fileName) {
    
    override val blockedIds: Set<Int> = emptySet()
    
    /**
     * Maps a custom [ProtoBlockState]'s shape properties onto the corresponding vanilla backing state
     * within this slot.
     */
    abstract fun fromProtoState(state: ProtoBlockState): T
    
}

// =============================================================================
// SLABS (5 full real slab slots: petrified_oak_slab + 4 unwaxed cut copper slabs)
// =============================================================================

internal abstract class SlabBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val slabType: SlabType,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = slabType.ordinal
    override val variantMap = mapOf(
        "type" to slabType.serializedName,
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(SlabBlock.TYPE, slabType)
            .setValue(SlabBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(SlabBlock.TYPE, slabType)
            .setValue(SlabBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class SlabBackingStateConfigType<T : SlabBackingStateConfig>(
    private val ctor: (SlabType, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(2, fileName) {
    
    override val properties = hashSetOf("type", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T =
        ctor(SlabType.entries[id.coerceIn(0, 2)], waterlogged)
    
    override fun of(properties: Map<String, String>): T {
        val type = when (properties["type"]) {
            "top" -> SlabType.TOP
            "double" -> SlabType.DOUBLE
            else -> SlabType.BOTTOM
        }
        return ctor(type, properties["waterlogged"]?.toBoolean() == true)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val type = when (state[SLAB_TYPE]) {
            BukkitSlab.Type.TOP -> SlabType.TOP
            BukkitSlab.Type.DOUBLE -> SlabType.DOUBLE
            else -> SlabType.BOTTOM
        }
        return ctor(type, state[WATERLOGGED] == true)
    }
    
}

internal class PetrifiedOakSlabBackingState(slabType: SlabType, waterlogged: Boolean) :
    SlabBackingStateConfig(BlockTypeEntries.PETRIFIED_OAK_SLAB, BlockTypeEntries.OAK_SLAB, slabType, waterlogged) {
    override val type = PetrifiedOakSlabBackingState
    companion object : SlabBackingStateConfigType<PetrifiedOakSlabBackingState>(::PetrifiedOakSlabBackingState, "petrified_oak_slab")
}

internal class CutCopperSlabBackingState(slabType: SlabType, waterlogged: Boolean) :
    SlabBackingStateConfig(BlockTypeEntries.CUT_COPPER_SLAB, BlockTypeEntries.WAXED_CUT_COPPER_SLAB, slabType, waterlogged) {
    override val type = CutCopperSlabBackingState
    companion object : SlabBackingStateConfigType<CutCopperSlabBackingState>(::CutCopperSlabBackingState, "cut_copper_slab")
}

internal class ExposedCutCopperSlabBackingState(slabType: SlabType, waterlogged: Boolean) :
    SlabBackingStateConfig(BlockTypeEntries.EXPOSED_CUT_COPPER_SLAB, BlockTypeEntries.WAXED_EXPOSED_CUT_COPPER_SLAB, slabType, waterlogged) {
    override val type = ExposedCutCopperSlabBackingState
    companion object : SlabBackingStateConfigType<ExposedCutCopperSlabBackingState>(::ExposedCutCopperSlabBackingState, "exposed_cut_copper_slab")
}

internal class WeatheredCutCopperSlabBackingState(slabType: SlabType, waterlogged: Boolean) :
    SlabBackingStateConfig(BlockTypeEntries.WEATHERED_CUT_COPPER_SLAB, BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_SLAB, slabType, waterlogged) {
    override val type = WeatheredCutCopperSlabBackingState
    companion object : SlabBackingStateConfigType<WeatheredCutCopperSlabBackingState>(::WeatheredCutCopperSlabBackingState, "weathered_cut_copper_slab")
}

internal class OxidizedCutCopperSlabBackingState(slabType: SlabType, waterlogged: Boolean) :
    SlabBackingStateConfig(BlockTypeEntries.OXIDIZED_CUT_COPPER_SLAB, BlockTypeEntries.WAXED_OXIDIZED_CUT_COPPER_SLAB, slabType, waterlogged) {
    override val type = OxidizedCutCopperSlabBackingState
    companion object : SlabBackingStateConfigType<OxidizedCutCopperSlabBackingState>(::OxidizedCutCopperSlabBackingState, "oxidized_cut_copper_slab")
}

// =============================================================================
// STAIRS (4 full real stairs slots: 4 unwaxed cut copper stairs masked to waxed)
// =============================================================================

internal abstract class StairsBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val facing: Direction,
    val half: Half,
    val shape: StairsShape,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = (HORIZONTAL_DIRECTIONS.indexOf(facing).coerceAtLeast(0) * 10) +
        (half.ordinal * 5) +
        shape.ordinal
    
    override val variantMap = mapOf(
        "facing" to facing.serializedName,
        "half" to half.serializedName,
        "shape" to shape.serializedName,
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(StairBlock.FACING, facing)
            .setValue(StairBlock.HALF, half)
            .setValue(StairBlock.SHAPE, shape)
            .setValue(StairBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(StairBlock.FACING, facing)
            .setValue(StairBlock.HALF, half)
            .setValue(StairBlock.SHAPE, shape)
            .setValue(StairBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class StairsBackingStateConfigType<T : StairsBackingStateConfig>(
    private val ctor: (Direction, Half, StairsShape, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(39, fileName) {
    
    override val properties = hashSetOf("facing", "half", "shape", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T {
        val clamped = id.coerceIn(0, 39)
        val facing = HORIZONTAL_DIRECTIONS[clamped / 10]
        val rem = clamped % 10
        val half = Half.entries[rem / 5]
        val shape = StairsShape.entries[rem % 5]
        return ctor(facing, half, shape, waterlogged)
    }
    
    override fun of(properties: Map<String, String>): T {
        val facing = HORIZONTAL_DIRECTIONS.firstOrNull { it.serializedName == properties["facing"] } ?: Direction.NORTH
        val half = if (properties["half"] == "top") Half.TOP else Half.BOTTOM
        val shape = StairsShape.entries.firstOrNull { it.serializedName == properties["shape"] } ?: StairsShape.STRAIGHT
        return ctor(facing, half, shape, properties["waterlogged"]?.toBoolean() == true)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val facing = (state[FACING_HORIZONTAL] ?: BlockFace.NORTH).toHorizontalNms()
        val half = if (state[HALF] == Bisected.Half.TOP) Half.TOP else Half.BOTTOM
        val shape = when (state[STAIRS_SHAPE]) {
            BukkitStairs.Shape.INNER_LEFT -> StairsShape.INNER_LEFT
            BukkitStairs.Shape.INNER_RIGHT -> StairsShape.INNER_RIGHT
            BukkitStairs.Shape.OUTER_LEFT -> StairsShape.OUTER_LEFT
            BukkitStairs.Shape.OUTER_RIGHT -> StairsShape.OUTER_RIGHT
            else -> StairsShape.STRAIGHT
        }
        return ctor(facing, half, shape, state[WATERLOGGED] == true)
    }
    
}

internal class CutCopperStairsBackingState(facing: Direction, half: Half, shape: StairsShape, waterlogged: Boolean) :
    StairsBackingStateConfig(BlockTypeEntries.CUT_COPPER_STAIRS, BlockTypeEntries.WAXED_CUT_COPPER_STAIRS, facing, half, shape, waterlogged) {
    override val type = CutCopperStairsBackingState
    companion object : StairsBackingStateConfigType<CutCopperStairsBackingState>(::CutCopperStairsBackingState, "cut_copper_stairs")
}

internal class ExposedCutCopperStairsBackingState(facing: Direction, half: Half, shape: StairsShape, waterlogged: Boolean) :
    StairsBackingStateConfig(BlockTypeEntries.EXPOSED_CUT_COPPER_STAIRS, BlockTypeEntries.WAXED_EXPOSED_CUT_COPPER_STAIRS, facing, half, shape, waterlogged) {
    override val type = ExposedCutCopperStairsBackingState
    companion object : StairsBackingStateConfigType<ExposedCutCopperStairsBackingState>(::ExposedCutCopperStairsBackingState, "exposed_cut_copper_stairs")
}

internal class WeatheredCutCopperStairsBackingState(facing: Direction, half: Half, shape: StairsShape, waterlogged: Boolean) :
    StairsBackingStateConfig(BlockTypeEntries.WEATHERED_CUT_COPPER_STAIRS, BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_STAIRS, facing, half, shape, waterlogged) {
    override val type = WeatheredCutCopperStairsBackingState
    companion object : StairsBackingStateConfigType<WeatheredCutCopperStairsBackingState>(::WeatheredCutCopperStairsBackingState, "weathered_cut_copper_stairs")
}

internal class OxidizedCutCopperStairsBackingState(facing: Direction, half: Half, shape: StairsShape, waterlogged: Boolean) :
    StairsBackingStateConfig(BlockTypeEntries.OXIDIZED_CUT_COPPER_STAIRS, BlockTypeEntries.WAXED_OXIDIZED_CUT_COPPER_STAIRS, facing, half, shape, waterlogged) {
    override val type = OxidizedCutCopperStairsBackingState
    companion object : StairsBackingStateConfigType<OxidizedCutCopperStairsBackingState>(::OxidizedCutCopperStairsBackingState, "oxidized_cut_copper_stairs")
}

// =============================================================================
// DOORS (20 real door slots using powered=true + unwaxed copper doors)
// =============================================================================

internal abstract class DoorBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val facing: Direction,
    val half: DoubleBlockHalf,
    val hinge: DoorHingeSide,
    val open: Boolean,
    val powered: Boolean
) : BackingStateConfig() {
    
    override val waterlogged = false
    override val id = (HORIZONTAL_DIRECTIONS.indexOf(facing).coerceAtLeast(0) shl 3) or
        ((if (half == DoubleBlockHalf.UPPER) 1 else 0) shl 2) or
        ((if (hinge == DoorHingeSide.RIGHT) 1 else 0) shl 1) or
        open.intValue
    
    override val variantMap = mapOf(
        "facing" to facing.serializedName,
        "half" to half.serializedName,
        "hinge" to hinge.serializedName,
        "open" to "$open",
        "powered" to "$powered"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(DoorBlock.FACING, facing)
            .setValue(DoorBlock.HALF, half)
            .setValue(DoorBlock.HINGE, hinge)
            .setValue(DoorBlock.OPEN, open)
            .setValue(DoorBlock.POWERED, powered)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(DoorBlock.FACING, facing)
            .setValue(DoorBlock.HALF, half)
            .setValue(DoorBlock.HINGE, hinge)
            .setValue(DoorBlock.OPEN, open)
            .setValue(DoorBlock.POWERED, false)
    }
    
}

internal abstract class DoorBackingStateConfigType<T : DoorBackingStateConfig>(
    private val ctor: (Direction, DoubleBlockHalf, DoorHingeSide, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(31, fileName) {
    
    override val properties = hashSetOf("facing", "half", "hinge", "open", "powered")
    override val isWaterloggable = false
    
    override fun of(id: Int, waterlogged: Boolean): T {
        val clamped = id.coerceIn(0, 31)
        val facing = HORIZONTAL_DIRECTIONS[(clamped shr 3) and 3]
        val half = if (((clamped shr 2) and 1) == 1) DoubleBlockHalf.UPPER else DoubleBlockHalf.LOWER
        val hinge = if (((clamped shr 1) and 1) == 1) DoorHingeSide.RIGHT else DoorHingeSide.LEFT
        val open = (clamped and 1) == 1
        return ctor(facing, half, hinge, open)
    }
    
    override fun of(properties: Map<String, String>): T {
        val facing = HORIZONTAL_DIRECTIONS.firstOrNull { it.serializedName == properties["facing"] } ?: Direction.NORTH
        val half = if (properties["half"] == "upper") DoubleBlockHalf.UPPER else DoubleBlockHalf.LOWER
        val hinge = if (properties["hinge"] == "right") DoorHingeSide.RIGHT else DoorHingeSide.LEFT
        val open = properties["open"]?.toBoolean() == true
        return ctor(facing, half, hinge, open)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val facing = (state[FACING_HORIZONTAL] ?: BlockFace.NORTH).toHorizontalNms()
        val half = if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) DoubleBlockHalf.UPPER else DoubleBlockHalf.LOWER
        val hinge = if (state[DOOR_HINGE] == BukkitDoor.Hinge.RIGHT) DoorHingeSide.RIGHT else DoorHingeSide.LEFT
        val open = state[OPEN] == true
        return ctor(facing, half, hinge, open)
    }
    
}

internal class IronDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.IRON_DOOR, BlockTypeEntries.IRON_DOOR, f, h, g, o, true) {
    override val type = IronDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<IronDoorPoweredBackingState>(::IronDoorPoweredBackingState, "iron_door")
}

internal class CopperDoorUnpoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.COPPER_DOOR, BlockTypeEntries.WAXED_COPPER_DOOR, f, h, g, o, false) {
    override val type = CopperDoorUnpoweredBackingState
    companion object : DoorBackingStateConfigType<CopperDoorUnpoweredBackingState>(::CopperDoorUnpoweredBackingState, "copper_door")
}

internal class CopperDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.COPPER_DOOR, BlockTypeEntries.WAXED_COPPER_DOOR, f, h, g, o, true) {
    override val type = CopperDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<CopperDoorPoweredBackingState>(::CopperDoorPoweredBackingState, "copper_door")
}

internal class ExposedCopperDoorUnpoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_DOOR, BlockTypeEntries.WAXED_EXPOSED_COPPER_DOOR, f, h, g, o, false) {
    override val type = ExposedCopperDoorUnpoweredBackingState
    companion object : DoorBackingStateConfigType<ExposedCopperDoorUnpoweredBackingState>(::ExposedCopperDoorUnpoweredBackingState, "exposed_copper_door")
}

internal class ExposedCopperDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_DOOR, BlockTypeEntries.WAXED_EXPOSED_COPPER_DOOR, f, h, g, o, true) {
    override val type = ExposedCopperDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<ExposedCopperDoorPoweredBackingState>(::ExposedCopperDoorPoweredBackingState, "exposed_copper_door")
}

internal class WeatheredCopperDoorUnpoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_DOOR, BlockTypeEntries.WAXED_WEATHERED_COPPER_DOOR, f, h, g, o, false) {
    override val type = WeatheredCopperDoorUnpoweredBackingState
    companion object : DoorBackingStateConfigType<WeatheredCopperDoorUnpoweredBackingState>(::WeatheredCopperDoorUnpoweredBackingState, "weathered_copper_door")
}

internal class WeatheredCopperDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_DOOR, BlockTypeEntries.WAXED_WEATHERED_COPPER_DOOR, f, h, g, o, true) {
    override val type = WeatheredCopperDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<WeatheredCopperDoorPoweredBackingState>(::WeatheredCopperDoorPoweredBackingState, "weathered_copper_door")
}

internal class OxidizedCopperDoorUnpoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_DOOR, BlockTypeEntries.WAXED_OXIDIZED_COPPER_DOOR, f, h, g, o, false) {
    override val type = OxidizedCopperDoorUnpoweredBackingState
    companion object : DoorBackingStateConfigType<OxidizedCopperDoorUnpoweredBackingState>(::OxidizedCopperDoorUnpoweredBackingState, "oxidized_copper_door")
}

internal class OxidizedCopperDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_DOOR, BlockTypeEntries.WAXED_OXIDIZED_COPPER_DOOR, f, h, g, o, true) {
    override val type = OxidizedCopperDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<OxidizedCopperDoorPoweredBackingState>(::OxidizedCopperDoorPoweredBackingState, "oxidized_copper_door")
}

internal class PaleOakDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.PALE_OAK_DOOR, BlockTypeEntries.PALE_OAK_DOOR, f, h, g, o, true) {
    override val type = PaleOakDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<PaleOakDoorPoweredBackingState>(::PaleOakDoorPoweredBackingState, "pale_oak_door")
}

internal class MangroveDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.MANGROVE_DOOR, BlockTypeEntries.MANGROVE_DOOR, f, h, g, o, true) {
    override val type = MangroveDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<MangroveDoorPoweredBackingState>(::MangroveDoorPoweredBackingState, "mangrove_door")
}

internal class CherryDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.CHERRY_DOOR, BlockTypeEntries.CHERRY_DOOR, f, h, g, o, true) {
    override val type = CherryDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<CherryDoorPoweredBackingState>(::CherryDoorPoweredBackingState, "cherry_door")
}

internal class BambooDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.BAMBOO_DOOR, BlockTypeEntries.BAMBOO_DOOR, f, h, g, o, true) {
    override val type = BambooDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<BambooDoorPoweredBackingState>(::BambooDoorPoweredBackingState, "bamboo_door")
}

internal class WarpedDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.WARPED_DOOR, BlockTypeEntries.WARPED_DOOR, f, h, g, o, true) {
    override val type = WarpedDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<WarpedDoorPoweredBackingState>(::WarpedDoorPoweredBackingState, "warped_door")
}

internal class CrimsonDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.CRIMSON_DOOR, BlockTypeEntries.CRIMSON_DOOR, f, h, g, o, true) {
    override val type = CrimsonDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<CrimsonDoorPoweredBackingState>(::CrimsonDoorPoweredBackingState, "crimson_door")
}

internal class AcaciaDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.ACACIA_DOOR, BlockTypeEntries.ACACIA_DOOR, f, h, g, o, true) {
    override val type = AcaciaDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<AcaciaDoorPoweredBackingState>(::AcaciaDoorPoweredBackingState, "acacia_door")
}

internal class DarkOakDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.DARK_OAK_DOOR, BlockTypeEntries.DARK_OAK_DOOR, f, h, g, o, true) {
    override val type = DarkOakDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<DarkOakDoorPoweredBackingState>(::DarkOakDoorPoweredBackingState, "dark_oak_door")
}

internal class JungleDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.JUNGLE_DOOR, BlockTypeEntries.JUNGLE_DOOR, f, h, g, o, true) {
    override val type = JungleDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<JungleDoorPoweredBackingState>(::JungleDoorPoweredBackingState, "jungle_door")
}

internal class BirchDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.BIRCH_DOOR, BlockTypeEntries.BIRCH_DOOR, f, h, g, o, true) {
    override val type = BirchDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<BirchDoorPoweredBackingState>(::BirchDoorPoweredBackingState, "birch_door")
}

internal class SpruceDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.SPRUCE_DOOR, BlockTypeEntries.SPRUCE_DOOR, f, h, g, o, true) {
    override val type = SpruceDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<SpruceDoorPoweredBackingState>(::SpruceDoorPoweredBackingState, "spruce_door")
}

internal class OakDoorPoweredBackingState(f: Direction, h: DoubleBlockHalf, g: DoorHingeSide, o: Boolean) :
    DoorBackingStateConfig(BlockTypeEntries.OAK_DOOR, BlockTypeEntries.OAK_DOOR, f, h, g, o, true) {
    override val type = OakDoorPoweredBackingState
    companion object : DoorBackingStateConfigType<OakDoorPoweredBackingState>(::OakDoorPoweredBackingState, "oak_door")
}

// =============================================================================
// TRAPDOORS (21 real trapdoor slots using powered=true + unwaxed copper trapdoors)
// =============================================================================

internal abstract class TrapdoorBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val facing: Direction,
    val half: Half,
    val open: Boolean,
    val powered: Boolean,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = (HORIZONTAL_DIRECTIONS.indexOf(facing).coerceAtLeast(0) shl 2) or
        ((if (half == Half.TOP) 1 else 0) shl 1) or
        open.intValue
    
    override val variantMap = mapOf(
        "facing" to facing.serializedName,
        "half" to half.serializedName,
        "open" to "$open",
        "powered" to "$powered",
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(HorizontalDirectionalBlock.FACING, facing)
            .setValue(TrapDoorBlock.HALF, half)
            .setValue(TrapDoorBlock.OPEN, open)
            .setValue(TrapDoorBlock.POWERED, powered)
            .setValue(TrapDoorBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(HorizontalDirectionalBlock.FACING, facing)
            .setValue(TrapDoorBlock.HALF, half)
            .setValue(TrapDoorBlock.OPEN, open)
            .setValue(TrapDoorBlock.POWERED, false)
            .setValue(TrapDoorBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class TrapdoorBackingStateConfigType<T : TrapdoorBackingStateConfig>(
    private val ctor: (Direction, Half, Boolean, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(15, fileName) {
    
    override val properties = hashSetOf("facing", "half", "open", "powered", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T {
        val clamped = id.coerceIn(0, 15)
        val facing = HORIZONTAL_DIRECTIONS[(clamped shr 2) and 3]
        val half = if (((clamped shr 1) and 1) == 1) Half.TOP else Half.BOTTOM
        val open = (clamped and 1) == 1
        return ctor(facing, half, open, waterlogged)
    }
    
    override fun of(properties: Map<String, String>): T {
        val facing = HORIZONTAL_DIRECTIONS.firstOrNull { it.serializedName == properties["facing"] } ?: Direction.NORTH
        val half = if (properties["half"] == "top") Half.TOP else Half.BOTTOM
        val open = properties["open"]?.toBoolean() == true
        return ctor(facing, half, open, properties["waterlogged"]?.toBoolean() == true)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val facing = (state[FACING_HORIZONTAL] ?: BlockFace.NORTH).toHorizontalNms()
        val half = if (state[HALF] == Bisected.Half.TOP) Half.TOP else Half.BOTTOM
        val open = state[OPEN] == true
        return ctor(facing, half, open, state[WATERLOGGED] == true)
    }
    
}

internal class IronTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.IRON_TRAPDOOR, BlockTypeEntries.IRON_TRAPDOOR, f, h, o, true, w) {
    override val type = IronTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<IronTrapdoorPoweredBackingState>(::IronTrapdoorPoweredBackingState, "iron_trapdoor")
}

internal class CopperTrapdoorUnpoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.COPPER_TRAPDOOR, BlockTypeEntries.WAXED_COPPER_TRAPDOOR, f, h, o, false, w) {
    override val type = CopperTrapdoorUnpoweredBackingState
    companion object : TrapdoorBackingStateConfigType<CopperTrapdoorUnpoweredBackingState>(::CopperTrapdoorUnpoweredBackingState, "copper_trapdoor")
}

internal class CopperTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.COPPER_TRAPDOOR, BlockTypeEntries.WAXED_COPPER_TRAPDOOR, f, h, o, true, w) {
    override val type = CopperTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<CopperTrapdoorPoweredBackingState>(::CopperTrapdoorPoweredBackingState, "copper_trapdoor")
}

internal class ExposedCopperTrapdoorUnpoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_EXPOSED_COPPER_TRAPDOOR, f, h, o, false, w) {
    override val type = ExposedCopperTrapdoorUnpoweredBackingState
    companion object : TrapdoorBackingStateConfigType<ExposedCopperTrapdoorUnpoweredBackingState>(::ExposedCopperTrapdoorUnpoweredBackingState, "exposed_copper_trapdoor")
}

internal class ExposedCopperTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_EXPOSED_COPPER_TRAPDOOR, f, h, o, true, w) {
    override val type = ExposedCopperTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<ExposedCopperTrapdoorPoweredBackingState>(::ExposedCopperTrapdoorPoweredBackingState, "exposed_copper_trapdoor")
}

internal class WeatheredCopperTrapdoorUnpoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_WEATHERED_COPPER_TRAPDOOR, f, h, o, false, w) {
    override val type = WeatheredCopperTrapdoorUnpoweredBackingState
    companion object : TrapdoorBackingStateConfigType<WeatheredCopperTrapdoorUnpoweredBackingState>(::WeatheredCopperTrapdoorUnpoweredBackingState, "weathered_copper_trapdoor")
}

internal class WeatheredCopperTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_WEATHERED_COPPER_TRAPDOOR, f, h, o, true, w) {
    override val type = WeatheredCopperTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<WeatheredCopperTrapdoorPoweredBackingState>(::WeatheredCopperTrapdoorPoweredBackingState, "weathered_copper_trapdoor")
}

internal class OxidizedCopperTrapdoorUnpoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_OXIDIZED_COPPER_TRAPDOOR, f, h, o, false, w) {
    override val type = OxidizedCopperTrapdoorUnpoweredBackingState
    companion object : TrapdoorBackingStateConfigType<OxidizedCopperTrapdoorUnpoweredBackingState>(::OxidizedCopperTrapdoorUnpoweredBackingState, "oxidized_copper_trapdoor")
}

internal class OxidizedCopperTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_TRAPDOOR, BlockTypeEntries.WAXED_OXIDIZED_COPPER_TRAPDOOR, f, h, o, true, w) {
    override val type = OxidizedCopperTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<OxidizedCopperTrapdoorPoweredBackingState>(::OxidizedCopperTrapdoorPoweredBackingState, "oxidized_copper_trapdoor")
}

internal class PaleOakTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.PALE_OAK_TRAPDOOR, BlockTypeEntries.PALE_OAK_TRAPDOOR, f, h, o, true, w) {
    override val type = PaleOakTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<PaleOakTrapdoorPoweredBackingState>(::PaleOakTrapdoorPoweredBackingState, "pale_oak_trapdoor")
}

internal class MangroveTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.MANGROVE_TRAPDOOR, BlockTypeEntries.MANGROVE_TRAPDOOR, f, h, o, true, w) {
    override val type = MangroveTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<MangroveTrapdoorPoweredBackingState>(::MangroveTrapdoorPoweredBackingState, "mangrove_trapdoor")
}

internal class CherryTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.CHERRY_TRAPDOOR, BlockTypeEntries.CHERRY_TRAPDOOR, f, h, o, true, w) {
    override val type = CherryTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<CherryTrapdoorPoweredBackingState>(::CherryTrapdoorPoweredBackingState, "cherry_trapdoor")
}

internal class BambooTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.BAMBOO_TRAPDOOR, BlockTypeEntries.BAMBOO_TRAPDOOR, f, h, o, true, w) {
    override val type = BambooTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<BambooTrapdoorPoweredBackingState>(::BambooTrapdoorPoweredBackingState, "bamboo_trapdoor")
}

internal class WarpedTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.WARPED_TRAPDOOR, BlockTypeEntries.WARPED_TRAPDOOR, f, h, o, true, w) {
    override val type = WarpedTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<WarpedTrapdoorPoweredBackingState>(::WarpedTrapdoorPoweredBackingState, "warped_trapdoor")
}

internal class CrimsonTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.CRIMSON_TRAPDOOR, BlockTypeEntries.CRIMSON_TRAPDOOR, f, h, o, true, w) {
    override val type = CrimsonTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<CrimsonTrapdoorPoweredBackingState>(::CrimsonTrapdoorPoweredBackingState, "crimson_trapdoor")
}

internal class AcaciaTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.ACACIA_TRAPDOOR, BlockTypeEntries.ACACIA_TRAPDOOR, f, h, o, true, w) {
    override val type = AcaciaTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<AcaciaTrapdoorPoweredBackingState>(::AcaciaTrapdoorPoweredBackingState, "acacia_trapdoor")
}

internal class DarkOakTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.DARK_OAK_TRAPDOOR, BlockTypeEntries.DARK_OAK_TRAPDOOR, f, h, o, true, w) {
    override val type = DarkOakTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<DarkOakTrapdoorPoweredBackingState>(::DarkOakTrapdoorPoweredBackingState, "dark_oak_trapdoor")
}

internal class JungleTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.JUNGLE_TRAPDOOR, BlockTypeEntries.JUNGLE_TRAPDOOR, f, h, o, true, w) {
    override val type = JungleTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<JungleTrapdoorPoweredBackingState>(::JungleTrapdoorPoweredBackingState, "jungle_trapdoor")
}

internal class BirchTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.BIRCH_TRAPDOOR, BlockTypeEntries.BIRCH_TRAPDOOR, f, h, o, true, w) {
    override val type = BirchTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<BirchTrapdoorPoweredBackingState>(::BirchTrapdoorPoweredBackingState, "birch_trapdoor")
}

internal class SpruceTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.SPRUCE_TRAPDOOR, BlockTypeEntries.SPRUCE_TRAPDOOR, f, h, o, true, w) {
    override val type = SpruceTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<SpruceTrapdoorPoweredBackingState>(::SpruceTrapdoorPoweredBackingState, "spruce_trapdoor")
}

internal class OakTrapdoorPoweredBackingState(f: Direction, h: Half, o: Boolean, w: Boolean) :
    TrapdoorBackingStateConfig(BlockTypeEntries.OAK_TRAPDOOR, BlockTypeEntries.OAK_TRAPDOOR, f, h, o, true, w) {
    override val type = OakTrapdoorPoweredBackingState
    companion object : TrapdoorBackingStateConfigType<OakTrapdoorPoweredBackingState>(::OakTrapdoorPoweredBackingState, "oak_trapdoor")
}

// =============================================================================
// FENCE GATES (12 real fence gate slots using powered=true masked to powered=false)
// =============================================================================

internal abstract class FenceGateBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    val facing: Direction,
    val open: Boolean,
    val inWall: Boolean
) : BackingStateConfig() {
    
    override val waterlogged = false
    override val id = (HORIZONTAL_DIRECTIONS.indexOf(facing).coerceAtLeast(0) shl 2) or
        (open.intValue shl 1) or
        inWall.intValue
    
    override val variantMap = mapOf(
        "facing" to facing.serializedName,
        "in_wall" to "$inWall",
        "open" to "$open",
        "powered" to "true"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(HorizontalDirectionalBlock.FACING, facing)
            .setValue(FenceGateBlock.OPEN, open)
            .setValue(FenceGateBlock.IN_WALL, inWall)
            .setValue(FenceGateBlock.POWERED, true)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(HorizontalDirectionalBlock.FACING, facing)
            .setValue(FenceGateBlock.OPEN, open)
            .setValue(FenceGateBlock.IN_WALL, inWall)
            .setValue(FenceGateBlock.POWERED, false)
    }
    
}

internal abstract class FenceGateBackingStateConfigType<T : FenceGateBackingStateConfig>(
    private val ctor: (Direction, Boolean, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(15, fileName) {
    
    override val properties = hashSetOf("facing", "in_wall", "open", "powered")
    override val isWaterloggable = false
    
    override fun of(id: Int, waterlogged: Boolean): T {
        val clamped = id.coerceIn(0, 15)
        val facing = HORIZONTAL_DIRECTIONS[(clamped shr 2) and 3]
        val open = ((clamped shr 1) and 1) == 1
        val inWall = (clamped and 1) == 1
        return ctor(facing, open, inWall)
    }
    
    override fun of(properties: Map<String, String>): T {
        val facing = HORIZONTAL_DIRECTIONS.firstOrNull { it.serializedName == properties["facing"] } ?: Direction.NORTH
        val open = properties["open"]?.toBoolean() == true
        val inWall = properties["in_wall"]?.toBoolean() == true
        return ctor(facing, open, inWall)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val facing = (state[FACING_HORIZONTAL] ?: BlockFace.NORTH).toHorizontalNms()
        return ctor(facing, state[OPEN] == true, state[IN_WALL] == true)
    }
    
}

internal class PaleOakFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.PALE_OAK_FENCE_GATE, f, o, w) {
    override val type = PaleOakFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<PaleOakFenceGatePoweredBackingState>(::PaleOakFenceGatePoweredBackingState, "pale_oak_fence_gate")
}

internal class MangroveFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.MANGROVE_FENCE_GATE, f, o, w) {
    override val type = MangroveFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<MangroveFenceGatePoweredBackingState>(::MangroveFenceGatePoweredBackingState, "mangrove_fence_gate")
}

internal class CherryFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.CHERRY_FENCE_GATE, f, o, w) {
    override val type = CherryFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<CherryFenceGatePoweredBackingState>(::CherryFenceGatePoweredBackingState, "cherry_fence_gate")
}

internal class BambooFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.BAMBOO_FENCE_GATE, f, o, w) {
    override val type = BambooFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<BambooFenceGatePoweredBackingState>(::BambooFenceGatePoweredBackingState, "bamboo_fence_gate")
}

internal class WarpedFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.WARPED_FENCE_GATE, f, o, w) {
    override val type = WarpedFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<WarpedFenceGatePoweredBackingState>(::WarpedFenceGatePoweredBackingState, "warped_fence_gate")
}

internal class CrimsonFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.CRIMSON_FENCE_GATE, f, o, w) {
    override val type = CrimsonFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<CrimsonFenceGatePoweredBackingState>(::CrimsonFenceGatePoweredBackingState, "crimson_fence_gate")
}

internal class AcaciaFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.ACACIA_FENCE_GATE, f, o, w) {
    override val type = AcaciaFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<AcaciaFenceGatePoweredBackingState>(::AcaciaFenceGatePoweredBackingState, "acacia_fence_gate")
}

internal class DarkOakFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.DARK_OAK_FENCE_GATE, f, o, w) {
    override val type = DarkOakFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<DarkOakFenceGatePoweredBackingState>(::DarkOakFenceGatePoweredBackingState, "dark_oak_fence_gate")
}

internal class JungleFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.JUNGLE_FENCE_GATE, f, o, w) {
    override val type = JungleFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<JungleFenceGatePoweredBackingState>(::JungleFenceGatePoweredBackingState, "jungle_fence_gate")
}

internal class BirchFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.BIRCH_FENCE_GATE, f, o, w) {
    override val type = BirchFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<BirchFenceGatePoweredBackingState>(::BirchFenceGatePoweredBackingState, "birch_fence_gate")
}

internal class SpruceFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.SPRUCE_FENCE_GATE, f, o, w) {
    override val type = SpruceFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<SpruceFenceGatePoweredBackingState>(::SpruceFenceGatePoweredBackingState, "spruce_fence_gate")
}

internal class OakFenceGatePoweredBackingState(f: Direction, o: Boolean, w: Boolean) :
    FenceGateBackingStateConfig(BlockTypeEntries.OAK_FENCE_GATE, f, o, w) {
    override val type = OakFenceGatePoweredBackingState
    companion object : FenceGateBackingStateConfigType<OakFenceGatePoweredBackingState>(::OakFenceGatePoweredBackingState, "oak_fence_gate")
}

// =============================================================================
// LANTERNS (4 real copper lantern slots masked to waxed)
// =============================================================================

internal abstract class LanternBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val hanging: Boolean,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = hanging.intValue
    override val variantMap = mapOf(
        "hanging" to "$hanging",
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(LanternBlock.HANGING, hanging)
            .setValue(LanternBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(LanternBlock.HANGING, hanging)
            .setValue(LanternBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class LanternBackingStateConfigType<T : LanternBackingStateConfig>(
    private val ctor: (Boolean, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(1, fileName) {
    
    override val properties = hashSetOf("hanging", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T = ctor((id and 1) == 1, waterlogged)
    
    override fun of(properties: Map<String, String>): T =
        ctor(properties["hanging"]?.toBoolean() == true, properties["waterlogged"]?.toBoolean() == true)
    
    override fun fromProtoState(state: ProtoBlockState): T =
        ctor(state[HANGING] == true, state[WATERLOGGED] == true)
    
}

internal class CopperLanternBackingState(h: Boolean, w: Boolean) :
    LanternBackingStateConfig(BlockTypeEntries.COPPER_LANTERN, BlockTypeEntries.WAXED_COPPER_LANTERN, h, w) {
    override val type = CopperLanternBackingState
    companion object : LanternBackingStateConfigType<CopperLanternBackingState>(::CopperLanternBackingState, "copper_lantern")
}

internal class ExposedCopperLanternBackingState(h: Boolean, w: Boolean) :
    LanternBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_LANTERN, BlockTypeEntries.WAXED_EXPOSED_COPPER_LANTERN, h, w) {
    override val type = ExposedCopperLanternBackingState
    companion object : LanternBackingStateConfigType<ExposedCopperLanternBackingState>(::ExposedCopperLanternBackingState, "exposed_copper_lantern")
}

internal class WeatheredCopperLanternBackingState(h: Boolean, w: Boolean) :
    LanternBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_LANTERN, BlockTypeEntries.WAXED_WEATHERED_COPPER_LANTERN, h, w) {
    override val type = WeatheredCopperLanternBackingState
    companion object : LanternBackingStateConfigType<WeatheredCopperLanternBackingState>(::WeatheredCopperLanternBackingState, "weathered_copper_lantern")
}

internal class OxidizedCopperLanternBackingState(h: Boolean, w: Boolean) :
    LanternBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_LANTERN, BlockTypeEntries.WAXED_OXIDIZED_COPPER_LANTERN, h, w) {
    override val type = OxidizedCopperLanternBackingState
    companion object : LanternBackingStateConfigType<OxidizedCopperLanternBackingState>(::OxidizedCopperLanternBackingState, "oxidized_copper_lantern")
}

// =============================================================================
// PANES / BARS (4 real copper bars slots masked to waxed)
// =============================================================================

internal abstract class PaneBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val north: Boolean,
    val east: Boolean,
    val south: Boolean,
    val west: Boolean,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = north.intValue or (east.intValue shl 1) or (south.intValue shl 2) or (west.intValue shl 3)
    override val variantMap = mapOf(
        "north" to "$north",
        "east" to "$east",
        "south" to "$south",
        "west" to "$west",
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(CrossCollisionBlock.NORTH, north)
            .setValue(CrossCollisionBlock.EAST, east)
            .setValue(CrossCollisionBlock.SOUTH, south)
            .setValue(CrossCollisionBlock.WEST, west)
            .setValue(CrossCollisionBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(CrossCollisionBlock.NORTH, north)
            .setValue(CrossCollisionBlock.EAST, east)
            .setValue(CrossCollisionBlock.SOUTH, south)
            .setValue(CrossCollisionBlock.WEST, west)
            .setValue(CrossCollisionBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class PaneBackingStateConfigType<T : PaneBackingStateConfig>(
    private val ctor: (Boolean, Boolean, Boolean, Boolean, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(15, fileName) {
    
    override val properties = hashSetOf("north", "east", "south", "west", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T =
        ctor((id and 1) == 1, (id and 2) == 2, (id and 4) == 4, (id and 8) == 8, waterlogged)
    
    override fun of(properties: Map<String, String>): T = ctor(
        properties["north"]?.toBoolean() == true,
        properties["east"]?.toBoolean() == true,
        properties["south"]?.toBoolean() == true,
        properties["west"]?.toBoolean() == true,
        properties["waterlogged"]?.toBoolean() == true
    )
    
    override fun fromProtoState(state: ProtoBlockState): T = ctor(
        state[NORTH] == true,
        state[EAST] == true,
        state[SOUTH] == true,
        state[WEST] == true,
        state[WATERLOGGED] == true
    )
    
}

internal class CopperBarsBackingState(n: Boolean, e: Boolean, s: Boolean, w: Boolean, wl: Boolean) :
    PaneBackingStateConfig(BlockTypeEntries.COPPER_BARS, BlockTypeEntries.WAXED_COPPER_BARS, n, e, s, w, wl) {
    override val type = CopperBarsBackingState
    companion object : PaneBackingStateConfigType<CopperBarsBackingState>(::CopperBarsBackingState, "copper_bars")
}

internal class ExposedCopperBarsBackingState(n: Boolean, e: Boolean, s: Boolean, w: Boolean, wl: Boolean) :
    PaneBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_BARS, BlockTypeEntries.WAXED_EXPOSED_COPPER_BARS, n, e, s, w, wl) {
    override val type = ExposedCopperBarsBackingState
    companion object : PaneBackingStateConfigType<ExposedCopperBarsBackingState>(::ExposedCopperBarsBackingState, "exposed_copper_bars")
}

internal class WeatheredCopperBarsBackingState(n: Boolean, e: Boolean, s: Boolean, w: Boolean, wl: Boolean) :
    PaneBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_BARS, BlockTypeEntries.WAXED_WEATHERED_COPPER_BARS, n, e, s, w, wl) {
    override val type = WeatheredCopperBarsBackingState
    companion object : PaneBackingStateConfigType<WeatheredCopperBarsBackingState>(::WeatheredCopperBarsBackingState, "weathered_copper_bars")
}

internal class OxidizedCopperBarsBackingState(n: Boolean, e: Boolean, s: Boolean, w: Boolean, wl: Boolean) :
    PaneBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_BARS, BlockTypeEntries.WAXED_OXIDIZED_COPPER_BARS, n, e, s, w, wl) {
    override val type = OxidizedCopperBarsBackingState
    companion object : PaneBackingStateConfigType<OxidizedCopperBarsBackingState>(::OxidizedCopperBarsBackingState, "oxidized_copper_bars")
}

// =============================================================================
// 6-WAY DIRECTIONAL RODS (4 real lightning rod slots masked to waxed)
// =============================================================================

internal abstract class DirectionalRodBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    val facing: Direction,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = ALL_DIRECTIONS.indexOf(facing).coerceAtLeast(0)
    override val variantMap = mapOf(
        "facing" to facing.serializedName,
        "powered" to "false",
        "waterlogged" to "$waterlogged"
    )
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(RodBlock.FACING, facing)
            .setValue(LightningRodBlock.POWERED, false)
            .setValue(LightningRodBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(RodBlock.FACING, facing)
            .setValue(LightningRodBlock.POWERED, false)
            .setValue(LightningRodBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class DirectionalRodBackingStateConfigType<T : DirectionalRodBackingStateConfig>(
    private val ctor: (Direction, Boolean) -> T,
    fileName: String
) : ShapedBackingStateConfigType<T>(5, fileName) {
    
    override val properties = hashSetOf("facing", "powered", "waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T =
        ctor(ALL_DIRECTIONS[id.coerceIn(0, 5)], waterlogged)
    
    override fun of(properties: Map<String, String>): T {
        val facing = ALL_DIRECTIONS.firstOrNull { it.serializedName == properties["facing"] } ?: Direction.UP
        return ctor(facing, properties["waterlogged"]?.toBoolean() == true)
    }
    
    override fun fromProtoState(state: ProtoBlockState): T {
        val facing = (state[FACING_CARTESIAN] ?: state[FACING_HORIZONTAL] ?: BlockFace.UP).toCartesianNms()
        return ctor(facing, state[WATERLOGGED] == true)
    }
    
}

internal class LightningRodBackingState(f: Direction, w: Boolean) :
    DirectionalRodBackingStateConfig(BlockTypeEntries.LIGHTNING_ROD, BlockTypeEntries.WAXED_LIGHTNING_ROD, f, w) {
    override val type = LightningRodBackingState
    companion object : DirectionalRodBackingStateConfigType<LightningRodBackingState>(::LightningRodBackingState, "lightning_rod")
}

internal class ExposedLightningRodBackingState(f: Direction, w: Boolean) :
    DirectionalRodBackingStateConfig(BlockTypeEntries.EXPOSED_LIGHTNING_ROD, BlockTypeEntries.WAXED_EXPOSED_LIGHTNING_ROD, f, w) {
    override val type = ExposedLightningRodBackingState
    companion object : DirectionalRodBackingStateConfigType<ExposedLightningRodBackingState>(::ExposedLightningRodBackingState, "exposed_lightning_rod")
}

internal class WeatheredLightningRodBackingState(f: Direction, w: Boolean) :
    DirectionalRodBackingStateConfig(BlockTypeEntries.WEATHERED_LIGHTNING_ROD, BlockTypeEntries.WAXED_WEATHERED_LIGHTNING_ROD, f, w) {
    override val type = WeatheredLightningRodBackingState
    companion object : DirectionalRodBackingStateConfigType<WeatheredLightningRodBackingState>(::WeatheredLightningRodBackingState, "weathered_lightning_rod")
}

internal class OxidizedLightningRodBackingState(f: Direction, w: Boolean) :
    DirectionalRodBackingStateConfig(BlockTypeEntries.OXIDIZED_LIGHTNING_ROD, BlockTypeEntries.WAXED_OXIDIZED_LIGHTNING_ROD, f, w) {
    override val type = OxidizedLightningRodBackingState
    companion object : DirectionalRodBackingStateConfigType<OxidizedLightningRodBackingState>(::OxidizedLightningRodBackingState, "oxidized_lightning_rod")
}
