package xyz.xenondevs.nova.resources.builder.layout.block

import org.bukkit.Axis
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Slab as BukkitSlab
import org.bukkit.block.data.type.Stairs as BukkitStairs
import xyz.xenondevs.nova.registry.ProtoBlockState
import xyz.xenondevs.nova.registry.RegistryElementBuilderDsl
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.resources.builder.layout.ModelSelectorScope
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.resources.builder.task.ModelContent
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties

@RegistryElementBuilderDsl
open class BlockSelectorScope internal constructor(
    private val blockState: ProtoBlockState
) {

    /**
     * Checks whether the current block state has the given [property].
     */
    fun hasProperty(property: BlockStateProperty<*>): Boolean =
        property.name in blockState.properties

    /**
     * Gets the value of the given [property] of the current block state or
     * null if the current block state does not have the given [property].
     */
    fun <T : Comparable<T>> getPropertyValueOrNull(property: BlockStateProperty<T>): T? =
        blockState[property]

    /**
     * Gets the value of the given [property] of the current block state or
     * throws an exception if the current block state does not have the given [property].
     */
    fun <T : Comparable<T>> getPropertyValueOrThrow(property: BlockStateProperty<T>): T =
        getPropertyValueOrNull(property)
            ?: throw IllegalArgumentException("$blockState does not have property $property")

}

class BlockModelSelectorScope internal constructor(
    blockState: ProtoBlockState,
    val resourcePackBuilder: ResourcePackBuilder,
    val modelContent: ModelContent
) : BlockSelectorScope(blockState), ModelSelectorScope {

    /**
     * The ID of the block.
     */
    val id = blockState.entry.key

    /**
     * The default model for this block under `namespace:block/name` or a new model
     * with parent `minecraft:block/cube_all` and `"all": "namespace:block/name"`.
     */
    override val defaultModel: ModelBuilder by lazy {
        modelContent[ResourcePath(ResourceType.Model, id.key().namespace(), "block/${id.key().value()}")]
            ?.let(::ModelBuilder)
            ?: createCubeModel(ResourcePath(ResourceType.Texture, id.key().namespace(), "block/${id.key().value()}"))
    }

    /**
     * Gets the model under the given [path] or throws an exception if it does not exist.
     */
    override fun getModel(path: ResourcePath<ResourceType.Model>): ModelBuilder =
        modelContent[path]
            ?.let(::ModelBuilder)
            ?: throw IllegalArgumentException("Model ${path.asString()} does not exist")

    /**
     * Gets the model under the given [path] after or throws an exception if it does not exist.
     */
    override fun getModel(path: String): ModelBuilder =
        getModel(ResourcePath.of(ResourceType.Model, path, id.key().namespace()))

    /**
     * Rotates the builder based on the built-in facing and axis [BlockStateProperties][BlockStateProperty].
     */
    fun ModelBuilder.rotated(uvLock: Boolean = false): ModelBuilder =
        when (DefaultBlockStateProperties.FACING_PROPERTIES.firstNotNullOfOrNull { getPropertyValueOrNull(it) }
            ?: DefaultBlockStateProperties.AXIS_PROPERTIES.firstNotNullOfOrNull { getPropertyValueOrNull(it) }
        ) {
            BlockFace.NORTH -> this
            BlockFace.NORTH_NORTH_WEST -> rotateY(22.5, uvLock)
            BlockFace.NORTH_WEST -> rotateY(45.0, uvLock)
            BlockFace.WEST_NORTH_WEST -> rotateY(67.5, uvLock)
            BlockFace.WEST -> rotateY(90.0, uvLock)
            BlockFace.WEST_SOUTH_WEST -> rotateY(112.5, uvLock)
            BlockFace.SOUTH_WEST -> rotateY(135.0, uvLock)
            BlockFace.SOUTH_SOUTH_WEST -> rotateY(157.5, uvLock)
            BlockFace.SOUTH -> rotateY(180.0, uvLock)
            BlockFace.SOUTH_SOUTH_EAST -> rotateY(202.5, uvLock)
            BlockFace.SOUTH_EAST -> rotateY(225.0, uvLock)
            BlockFace.EAST_SOUTH_EAST -> rotateY(247.5, uvLock)
            BlockFace.EAST -> rotateY(270.0, uvLock)
            BlockFace.EAST_NORTH_EAST -> rotateY(292.5, uvLock)
            BlockFace.NORTH_EAST -> rotateY(315.0, uvLock)
            BlockFace.NORTH_NORTH_EAST -> rotateY(337.5, uvLock)
            BlockFace.UP -> rotateX(-90.0, uvLock)
            BlockFace.DOWN -> rotateX(90.0, uvLock)
            Axis.Y -> this
            Axis.X -> rotateX(90.0, uvLock).rotateY(270.0, uvLock)
            Axis.Z -> rotateX(90.0, uvLock)
            else -> this
        }

    // TODO: utility methods to generate cube models from textures

    /**
     * Creates an empty model with no elements.
     *
     * Useful for invisible filler parts of single-model-origin [xyz.xenondevs.nova.world.block.behavior.MultiBlock]
     * entity-backed structures so filler blocks spawn zero display entities while still delegating
     * block-breaking overlays to the origin model.
     */
    fun emptyModel(): ModelBuilder = ModelBuilder(Model(elements = emptyList()))

    fun createCubeModel(all: String): ModelBuilder =
        createCubeModel(ResourcePath.of(ResourceType.Texture, all, id.key().namespace()))

    fun createCubeModel(all: ResourcePath<ResourceType.Texture>): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_all"),
            textures = mapOf("all" to Model.Texture(all.asString()))
        )
    )

    /**
     * Rotates a vanilla-oriented stair model (facing east, bottom half by default) according to
     * [DefaultBlockStateProperties.FACING_HORIZONTAL], [DefaultBlockStateProperties.HALF], and
     * [DefaultBlockStateProperties.STAIRS_SHAPE].
     */
    fun ModelBuilder.rotatedStairs(uvLock: Boolean = true): ModelBuilder {
        val facing = getPropertyValueOrNull(DefaultBlockStateProperties.FACING_HORIZONTAL) ?: BlockFace.EAST
        val half = getPropertyValueOrNull(DefaultBlockStateProperties.HALF) ?: Bisected.Half.BOTTOM
        val shape = getPropertyValueOrNull(DefaultBlockStateProperties.STAIRS_SHAPE) ?: BukkitStairs.Shape.STRAIGHT

        val x = if (half == Bisected.Half.TOP) 180.0 else 0.0
        val baseY = when (facing) {
            BlockFace.EAST -> 0
            BlockFace.SOUTH -> 90
            BlockFace.WEST -> 180
            BlockFace.NORTH -> 270
            else -> 0
        }
        val yOffset = when {
            half == Bisected.Half.BOTTOM && (shape == BukkitStairs.Shape.INNER_LEFT || shape == BukkitStairs.Shape.OUTER_LEFT) -> 270
            half == Bisected.Half.TOP && (shape == BukkitStairs.Shape.INNER_RIGHT || shape == BukkitStairs.Shape.OUTER_RIGHT) -> 90
            else -> 0
        }
        val mcY = (baseY + yOffset) % 360

        if (x != 0.0) rotateX(x, uvLock)
        if (mcY != 0) rotateY(-mcY.toDouble(), uvLock)
        return this
    }

    /**
     * Builds the appropriate straight, inner, or outer stair model using [all] as the texture
     * for top, bottom, and side faces, and rotates it for the current block state.
     */
    fun createStairsModel(all: String, uvLock: Boolean = true): ModelBuilder =
        createStairsModel(all, all, all, uvLock)

    /**
     * Builds the appropriate straight, inner, or outer stair model using [top], [bottom], and [side]
     * textures (inheriting from `minecraft:block/stairs`, `minecraft:block/inner_stairs`, and
     * `minecraft:block/outer_stairs`) and rotates it for the current block state.
     */
    fun createStairsModel(top: String, bottom: String, side: String, uvLock: Boolean = true): ModelBuilder =
        createStairsModel(
            ResourcePath.of(ResourceType.Texture, top, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, bottom, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, side, id.key().namespace()),
            uvLock
        )

    /**
     * Builds the appropriate straight, inner, or outer stair model using [top], [bottom], and [side]
     * texture paths and rotates it for the current block state.
     */
    fun createStairsModel(
        top: ResourcePath<ResourceType.Texture>,
        bottom: ResourcePath<ResourceType.Texture>,
        side: ResourcePath<ResourceType.Texture>,
        uvLock: Boolean = true
    ): ModelBuilder {
        val shape = getPropertyValueOrNull(DefaultBlockStateProperties.STAIRS_SHAPE) ?: BukkitStairs.Shape.STRAIGHT
        val parentPath = when (shape) {
            BukkitStairs.Shape.STRAIGHT -> "block/stairs"
            BukkitStairs.Shape.INNER_LEFT, BukkitStairs.Shape.INNER_RIGHT -> "block/inner_stairs"
            BukkitStairs.Shape.OUTER_LEFT, BukkitStairs.Shape.OUTER_RIGHT -> "block/outer_stairs"
        }
        return ModelBuilder(
            Model(
                parent = ResourcePath(ResourceType.Model, "minecraft", parentPath),
                textures = mapOf(
                    "top" to Model.Texture(top.asString()),
                    "bottom" to Model.Texture(bottom.asString()),
                    "side" to Model.Texture(side.asString())
                )
            )
        ).rotatedStairs(uvLock)
    }

    /**
     * Builds an unrotated straight stair model (`minecraft:block/stairs`, facing east) suitable for
     * item/GUI display matching vanilla stair items.
     */
    fun createStairsInventoryModel(all: String): ModelBuilder =
        createStairsInventoryModel(all, all, all)

    /**
     * Builds an unrotated straight stair model (`minecraft:block/stairs`, facing east) using
     * [top], [bottom], and [side] textures, suitable for item/GUI display matching vanilla stair items.
     */
    fun createStairsInventoryModel(top: String, bottom: String, side: String): ModelBuilder =
        createStairsInventoryModel(
            ResourcePath.of(ResourceType.Texture, top, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, bottom, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, side, id.key().namespace())
        )

    /**
     * Builds an unrotated straight stair model (`minecraft:block/stairs`, facing east) using
     * [top], [bottom], and [side] texture paths, suitable for item/GUI display matching vanilla stair items.
     */
    fun createStairsInventoryModel(
        top: ResourcePath<ResourceType.Texture>,
        bottom: ResourcePath<ResourceType.Texture>,
        side: ResourcePath<ResourceType.Texture>
    ): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/stairs"),
            textures = mapOf(
                "top" to Model.Texture(top.asString()),
                "bottom" to Model.Texture(bottom.asString()),
                "side" to Model.Texture(side.asString())
            )
        )
    )

    /**
     * Selects between custom [straight], [inner], and [outer] stair models based on
     * [DefaultBlockStateProperties.STAIRS_SHAPE] and rotates the result for the current stair state.
     */
    fun selectStairsModel(
        straight: String,
        inner: String,
        outer: String,
        uvLock: Boolean = true
    ): ModelBuilder {
        val shape = getPropertyValueOrNull(DefaultBlockStateProperties.STAIRS_SHAPE) ?: BukkitStairs.Shape.STRAIGHT
        val path = when (shape) {
            BukkitStairs.Shape.STRAIGHT -> straight
            BukkitStairs.Shape.INNER_LEFT, BukkitStairs.Shape.INNER_RIGHT -> inner
            BukkitStairs.Shape.OUTER_LEFT, BukkitStairs.Shape.OUTER_RIGHT -> outer
        }
        return getModel(path).rotatedStairs(uvLock)
    }

    /**
     * Builds the appropriate bottom, top, or double slab model using [all] as the texture for all faces.
     */
    fun createSlabModel(all: String): ModelBuilder =
        createSlabModel(all, all, all)

    /**
     * Builds the appropriate bottom (`minecraft:block/slab`), top (`minecraft:block/slab_top`), or
     * double (`minecraft:block/cube_bottom_top`) slab model based on [DefaultBlockStateProperties.SLAB_TYPE].
     */
    fun createSlabModel(top: String, bottom: String, side: String): ModelBuilder =
        createSlabModel(
            ResourcePath.of(ResourceType.Texture, top, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, bottom, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, side, id.key().namespace())
        )

    /**
     * Builds the appropriate bottom, top, or double slab model using [top], [bottom], and [side]
     * texture paths based on [DefaultBlockStateProperties.SLAB_TYPE].
     */
    fun createSlabModel(
        top: ResourcePath<ResourceType.Texture>,
        bottom: ResourcePath<ResourceType.Texture>,
        side: ResourcePath<ResourceType.Texture>
    ): ModelBuilder {
        val type = getPropertyValueOrNull(DefaultBlockStateProperties.SLAB_TYPE) ?: BukkitSlab.Type.BOTTOM
        val parentPath = when (type) {
            BukkitSlab.Type.BOTTOM -> "block/slab"
            BukkitSlab.Type.TOP -> "block/slab_top"
            BukkitSlab.Type.DOUBLE -> "block/cube_bottom_top"
        }
        return ModelBuilder(
            Model(
                parent = ResourcePath(ResourceType.Model, "minecraft", parentPath),
                textures = mapOf(
                    "top" to Model.Texture(top.asString()),
                    "bottom" to Model.Texture(bottom.asString()),
                    "side" to Model.Texture(side.asString())
                )
            )
        )
    }

    /**
     * Builds a rotated pillar model (`minecraft:block/cube_column`) with [end] and [side] textures,
     * rotated according to [DefaultBlockStateProperties.AXIS].
     */
    fun createPillarModel(end: String, side: String, uvLock: Boolean = false): ModelBuilder =
        createPillarModel(
            ResourcePath.of(ResourceType.Texture, end, id.key().namespace()),
            ResourcePath.of(ResourceType.Texture, side, id.key().namespace()),
            uvLock
        )

    /**
     * Builds a rotated pillar model (`minecraft:block/cube_column`) with [end] and [side] texture paths,
     * rotated according to [DefaultBlockStateProperties.AXIS].
     */
    fun createPillarModel(
        end: ResourcePath<ResourceType.Texture>,
        side: ResourcePath<ResourceType.Texture>,
        uvLock: Boolean = false
    ): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_column"),
            textures = mapOf(
                "end" to Model.Texture(end.asString()),
                "side" to Model.Texture(side.asString())
            )
        )
    ).rotated(uvLock)

    /**
     * Builds a crossed-plane plant/sapling model (`minecraft:block/cross`) using [texture].
     */
    fun createCrossModel(texture: String): ModelBuilder =
        createCrossModel(ResourcePath.of(ResourceType.Texture, texture, id.key().namespace()))

    /**
     * Builds a crossed-plane plant/sapling model (`minecraft:block/cross`) using [texture].
     */
    fun createCrossModel(texture: ResourcePath<ResourceType.Texture>): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/cross"),
            textures = mapOf("cross" to Model.Texture(texture.asString()))
        )
    )

    /**
     * Builds a vanilla grid crop model (`minecraft:block/crop`) using [texture].
     */
    fun createCropModel(texture: String): ModelBuilder =
        createCropModel(ResourcePath.of(ResourceType.Texture, texture, id.key().namespace()))

    /**
     * Builds a vanilla grid crop model (`minecraft:block/crop`) using [texture].
     */
    fun createCropModel(texture: ResourcePath<ResourceType.Texture>): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/crop"),
            textures = mapOf("crop" to Model.Texture(texture.asString()))
        )
    )

    /**
     * Builds a biome-tinted leaves cube model (`minecraft:block/leaves`, `tintindex = 0`) using [texture].
     */
    fun createLeavesModel(texture: String): ModelBuilder =
        createLeavesModel(ResourcePath.of(ResourceType.Texture, texture, id.key().namespace()))

    /**
     * Builds a biome-tinted leaves cube model (`minecraft:block/leaves`, `tintindex = 0`) using [texture].
     */
    fun createLeavesModel(texture: ResourcePath<ResourceType.Texture>): ModelBuilder = ModelBuilder(
        Model(
            parent = ResourcePath(ResourceType.Model, "minecraft", "block/leaves"),
            textures = mapOf("all" to Model.Texture(texture.asString()))
        )
    )

}
