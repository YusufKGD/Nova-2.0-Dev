package xyz.xenondevs.nova.world.block

import net.minecraft.world.level.pathfinder.PathComputationType as NmsPathComputationType
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import org.bukkit.block.data.BlockData
import org.joml.primitives.AABBdc
import xyz.xenondevs.nova.util.nmsBlockState

/**
 * Represents a navigation medium for entity pathfinding queries.
 */
enum class PathComputationType {
    LAND,
    WATER,
    AIR;
    
    internal companion object {
        
        fun fromNms(type: NmsPathComputationType): PathComputationType = when (type) {
            NmsPathComputationType.LAND -> LAND
            NmsPathComputationType.WATER -> WATER
            NmsPathComputationType.AIR -> AIR
        }
        
    }
}

/**
 * Defines physical block shapes (outline, collision, occlusion) independently of a block's visual model provider.
 */
sealed interface BlockShapeProvider {
    
    /**
     * A shape composed of one or more block-local axis-aligned bounding boxes (coordinates in `[0.0, 1.0]` for a full block).
     */
    data class Boxes(
        val outline: List<AABBdc>,
        val collision: List<AABBdc> = outline,
        val occlusion: List<AABBdc>? = null
    ) : BlockShapeProvider {
        
        internal val outlineShape: VoxelShape by lazy { buildVoxelShape(outline) }
        internal val collisionShape: VoxelShape by lazy {
            if (collision === outline) outlineShape else buildVoxelShape(collision)
        }
        internal val occlusionShape: VoxelShape? by lazy { occlusion?.let(::buildVoxelShape) }
        
    }
    
    /**
     * Delegates outline, collision, and occlusion shapes to a reference vanilla [BlockData].
     */
    data class FromBlockData(val blockData: BlockData) : BlockShapeProvider {
        internal val nmsState get() = blockData.nmsBlockState
    }
    
    companion object {
        
        /**
         * An empty shape with no outline, collision, or occlusion.
         */
        val EMPTY: BlockShapeProvider = Boxes(emptyList(), emptyList(), emptyList())
        
        /**
         * Creates a [BlockShapeProvider] from block-local [HitboxCuboid] definitions.
         */
        fun cuboids(
            outline: List<HitboxCuboid>,
            collision: List<HitboxCuboid> = outline,
            occlusion: List<HitboxCuboid>? = null
        ): BlockShapeProvider = Boxes(
            outline = outline.map { org.joml.primitives.AABBd(it.minX, it.minY, it.minZ, it.maxX, it.maxY, it.maxZ) },
            collision = if (collision === outline) emptyList() else collision.map { org.joml.primitives.AABBd(it.minX, it.minY, it.minZ, it.maxX, it.maxY, it.maxZ) },
            occlusion = occlusion?.map { org.joml.primitives.AABBd(it.minX, it.minY, it.minZ, it.maxX, it.maxY, it.maxZ) }
        ).let { boxes ->
            if (collision === outline) Boxes(boxes.outline, boxes.outline, boxes.occlusion) else boxes
        }
        
        private fun buildVoxelShape(boxes: List<AABBdc>): VoxelShape {
            if (boxes.isEmpty())
                return Shapes.empty()
            val shapes = boxes.map { Shapes.box(it.minX(), it.minY(), it.minZ(), it.maxX(), it.maxY(), it.maxZ()) }
            return Shapes.or(Shapes.empty(), *shapes.toTypedArray())
        }
        
    }
    
}
