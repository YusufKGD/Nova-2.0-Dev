@file:OptIn(InternalResourcePackDTO::class)

package xyz.xenondevs.nova.resources.builder.model

import net.kyori.adventure.key.Key
import org.joml.Matrix4f
import org.joml.Vector3d
import org.joml.Vector4d
import xyz.xenondevs.commons.collections.enumMap
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.data.InternalResourcePackDTO
import xyz.xenondevs.nova.resources.builder.data.ItemModel
import xyz.xenondevs.nova.resources.builder.data.ItemModelDefinition
import xyz.xenondevs.nova.resources.builder.model.Model.Direction
import xyz.xenondevs.nova.resources.builder.model.Model.Element
import xyz.xenondevs.nova.resources.builder.model.Model.Element.Face
import xyz.xenondevs.nova.resources.builder.model.transform.ScaleTransform
import xyz.xenondevs.nova.resources.builder.task.ItemModelContent
import xyz.xenondevs.nova.resources.builder.task.ModelContent
import java.util.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Generated geometry template for a model-shaped block break overlay.
 *
 * @param model The inflated geometry-only template model whose faces reference `#overlay`.
 * @param compensationScale Uniform scale factor to right-multiply onto the display entity's transform
 * if [model] had to be scaled down around `(8, 8, 8)` to stay within Minecraft's `[-16, 32]` coordinate limit.
 */
internal data class BreakOverlayTemplate(
    val model: Model,
    val compensationScale: Float
)

/**
 * Registered item model definition and compensation scale for a model-shaped break overlay.
 */
internal data class BreakOverlayItemModel(
    val itemModel: Key,
    val compensationScale: Float
)

/**
 * Generates model-shaped block breaking overlay models from display-entity block models.
 *
 * Each element is inflated slightly outward in model space so cracks wrap the actual 3D geometry
 * (including oversized, undersized, rotated, and multi-element models) without Z-fighting.
 */
internal object BreakOverlayModelGenerator {

    internal const val ELEMENT_INFLATE = 0.05
    internal const val OVERLAY_TEXTURE_KEY = "overlay"
    private const val OVERLAY_TEXTURE_REF = "#$OVERLAY_TEXTURE_KEY"
    private const val MIN_ELEMENT_COORD = -16.0
    private const val MAX_ELEMENT_COORD = 32.0
    private const val PIVOT_COORD = 8.0
    private const val GEOM_EPS = 1e-5

    private val STAGE_TEXTURES = (0..9).map { stage ->
        Model.Texture("nova:block/break_stage/$stage")
    }

    /**
     * Generates and registers the 10-stage break overlay models and a `range_dispatch` item model
     * definition for [model], or returns `null` if [model] has no renderable elements.
     */
    fun createBreakOverlay(
        model: Model,
        modelContent: ModelContent,
        itemModelContent: ItemModelContent
    ): BreakOverlayItemModel? {
        val template = createOverlayTemplate(model, modelContent) ?: return null
        val rangeDispatch = registerRangeDispatch(template.model, modelContent)
        val itemId = itemModelContent.getOrPutGenerated(ItemModelDefinition(rangeDispatch))
        return BreakOverlayItemModel(itemId, template.compensationScale)
    }

    /**
     * Generates and registers a break overlay item model definition mirroring [itemDefinition]
     * (supporting `Default`, `Composite`, `Condition`, `Select`, and `RangeDispatch` trees),
     * or returns `null` if no leaf model has renderable elements.
     */
    fun createBreakOverlay(
        itemDefinition: ItemModelDefinition,
        modelContent: ModelContent,
        itemModelContent: ItemModelContent
    ): BreakOverlayItemModel? {
        val root = itemDefinition.model
        if (root is ItemModel.Default && root.transformation == Matrix4f()) {
            val resolved = modelContent[root.model] ?: return null
            return createBreakOverlay(resolved, modelContent, itemModelContent)
        }

        val overlayRoot = transformItemModel(root, modelContent) ?: return null
        val itemId = itemModelContent.getOrPutGenerated(ItemModelDefinition(overlayRoot))
        return BreakOverlayItemModel(itemId, 1f)
    }

    /**
     * Builds the inflated geometry-only template model for [model], resolving parents via [modelContent].
     */
    fun createOverlayTemplate(model: Model, modelContent: ModelContent): BreakOverlayTemplate? =
        createOverlayTemplate(model, modelContent::get)

    /**
     * Builds the inflated geometry-only template model for [model], resolving parents via [resolveParent].
     */
    fun createOverlayTemplate(
        model: Model,
        resolveParent: ((ResourcePath<ResourceType.Model>) -> Model?)? = null
    ): BreakOverlayTemplate? {
        val [elements, display] = resolveElementsAndDisplay(model, resolveParent)
        if (elements.isNullOrEmpty())
            return null

        val validElements = ArrayList<Pair<Element, List<Direction>>>(elements.size)
        var boundsMinX = Double.POSITIVE_INFINITY
        var boundsMinY = Double.POSITIVE_INFINITY
        var boundsMinZ = Double.POSITIVE_INFINITY
        var boundsMaxX = Double.NEGATIVE_INFINITY
        var boundsMaxY = Double.NEGATIVE_INFINITY
        var boundsMaxZ = Double.NEGATIVE_INFINITY

        for (element in elements) {
            val minX = min(element.from.x(), element.to.x())
            val maxX = max(element.from.x(), element.to.x())
            val minY = min(element.from.y(), element.to.y())
            val maxY = max(element.from.y(), element.to.y())
            val minZ = min(element.from.z(), element.to.z())
            val maxZ = max(element.from.z(), element.to.z())

            val visibleFaces = element.faces.keys.filter { dir ->
                hasNonZeroArea(dir, minX, maxX, minY, maxY, minZ, maxZ)
            }
            if (visibleFaces.isEmpty())
                continue

            validElements += element to visibleFaces
            if (minX < boundsMinX) boundsMinX = minX
            if (minY < boundsMinY) boundsMinY = minY
            if (minZ < boundsMinZ) boundsMinZ = minZ
            if (maxX > boundsMaxX) boundsMaxX = maxX
            if (maxY > boundsMaxY) boundsMaxY = maxY
            if (maxZ > boundsMaxZ) boundsMaxZ = maxZ
        }

        if (validElements.isEmpty())
            return null

        val centerX = (boundsMinX + boundsMaxX) * 0.5
        val centerY = (boundsMinY + boundsMaxY) * 0.5
        val centerZ = (boundsMinZ + boundsMaxZ) * 0.5
        val spanX = (boundsMaxX - boundsMinX).coerceAtLeast(0.0)
        val spanY = (boundsMaxY - boundsMinY).coerceAtLeast(0.0)
        val spanZ = (boundsMaxZ - boundsMinZ).coerceAtLeast(0.0)
        val uvScaleX = if (spanX > 16.0) 16.0 / spanX else 1.0
        val uvScaleY = if (spanY > 16.0) 16.0 / spanY else 1.0
        val uvScaleZ = if (spanZ > 16.0) 16.0 / spanZ else 1.0

        var inflatedMinX = Double.POSITIVE_INFINITY
        var inflatedMinY = Double.POSITIVE_INFINITY
        var inflatedMinZ = Double.POSITIVE_INFINITY
        var inflatedMaxX = Double.NEGATIVE_INFINITY
        var inflatedMaxY = Double.NEGATIVE_INFINITY
        var inflatedMaxZ = Double.NEGATIVE_INFINITY

        val overlayElements = validElements.map { [element, visibleFaces] ->
            val minX = min(element.from.x(), element.to.x())
            val maxX = max(element.from.x(), element.to.x())
            val minY = min(element.from.y(), element.to.y())
            val maxY = max(element.from.y(), element.to.y())
            val minZ = min(element.from.z(), element.to.z())
            val maxZ = max(element.from.z(), element.to.z())

            val fromX = minX - ELEMENT_INFLATE
            val fromY = minY - ELEMENT_INFLATE
            val fromZ = minZ - ELEMENT_INFLATE
            val toX = maxX + ELEMENT_INFLATE
            val toY = maxY + ELEMENT_INFLATE
            val toZ = maxZ + ELEMENT_INFLATE

            if (fromX < inflatedMinX) inflatedMinX = fromX
            if (fromY < inflatedMinY) inflatedMinY = fromY
            if (fromZ < inflatedMinZ) inflatedMinZ = fromZ
            if (toX > inflatedMaxX) inflatedMaxX = toX
            if (toY > inflatedMaxY) inflatedMaxY = toY
            if (toZ > inflatedMaxZ) inflatedMaxZ = toZ

            val faces: MutableMap<Direction, Face> = enumMap()
            for (dir in visibleFaces) {
                val uv = computeFaceUv(
                    dir,
                    minX, maxX, minY, maxY, minZ, maxZ,
                    centerX, centerY, centerZ,
                    uvScaleX, uvScaleY, uvScaleZ
                )
                faces[dir] = Face(
                    uv = uv,
                    texture = OVERLAY_TEXTURE_REF,
                    cullface = null,
                    rotation = 0,
                    tintIndex = -1
                )
            }

            Element(
                from = Vector3d(fromX, fromY, fromZ),
                to = Vector3d(toX, toY, toZ),
                rotation = element.rotation,
                faces = faces
            )
        }

        var overlayModel = Model(
            elements = overlayElements,
            display = display
        )

        var scale = 1.0
        if (inflatedMaxX > MAX_ELEMENT_COORD)
            scale = min(scale, (MAX_ELEMENT_COORD - PIVOT_COORD) / (inflatedMaxX - PIVOT_COORD))
        if (inflatedMaxY > MAX_ELEMENT_COORD)
            scale = min(scale, (MAX_ELEMENT_COORD - PIVOT_COORD) / (inflatedMaxY - PIVOT_COORD))
        if (inflatedMaxZ > MAX_ELEMENT_COORD)
            scale = min(scale, (MAX_ELEMENT_COORD - PIVOT_COORD) / (inflatedMaxZ - PIVOT_COORD))
        if (inflatedMinX < MIN_ELEMENT_COORD)
            scale = min(scale, (PIVOT_COORD - MIN_ELEMENT_COORD) / (PIVOT_COORD - inflatedMinX))
        if (inflatedMinY < MIN_ELEMENT_COORD)
            scale = min(scale, (PIVOT_COORD - MIN_ELEMENT_COORD) / (PIVOT_COORD - inflatedMinY))
        if (inflatedMinZ < MIN_ELEMENT_COORD)
            scale = min(scale, (PIVOT_COORD - MIN_ELEMENT_COORD) / (PIVOT_COORD - inflatedMinZ))

        if (scale < 1.0) {
            val pivot = Vector3d(PIVOT_COORD, PIVOT_COORD, PIVOT_COORD)
            overlayModel = ScaleTransform(pivot, Vector3d(scale, scale, scale)).apply(overlayModel)
        }

        return BreakOverlayTemplate(overlayModel, (1.0 / scale).toFloat())
    }

    private fun registerRangeDispatch(
        templateModel: Model,
        modelContent: ModelContent,
        transformation: Matrix4f = Matrix4f()
    ): ItemModel.RangeDispatch {
        val templateId = modelContent.getOrPutGenerated(templateModel)
        modelContent.rememberUsage(templateId)

        val entries = STAGE_TEXTURES.mapIndexed { stage, texture ->
            val stageModel = Model(
                parent = templateId,
                textures = mapOf(OVERLAY_TEXTURE_KEY to texture)
            )
            val stageModelId = modelContent.getOrPutGenerated(stageModel)
            modelContent.rememberUsage(stageModelId)
            ItemModel.RangeDispatch.Entry(
                threshold = stage.toDouble(),
                model = ItemModel.Default(stageModelId)
            )
        }

        return ItemModel.RangeDispatch(
            property = ItemModel.RangeDispatch.Property.CUSTOM_MODEL_DATA,
            entries = entries,
            transformation = transformation
        )
    }

    private fun transformItemModel(itemModel: ItemModel, modelContent: ModelContent): ItemModel? = when (itemModel) {
        is ItemModel.Default -> {
            val resolved = modelContent[itemModel.model] ?: return null
            val template = createOverlayTemplate(resolved, modelContent) ?: return null
            val transform = Matrix4f(itemModel.transformation)
            if (template.compensationScale != 1f)
                transform.scale(template.compensationScale)
            registerRangeDispatch(template.model, modelContent, transform)
        }

        is ItemModel.Composite -> {
            val children = itemModel.models.mapNotNull { transformItemModel(it, modelContent) }
            if (children.isEmpty()) null else itemModel.copy(models = children)
        }

        is ItemModel.Condition -> {
            val onTrue = transformItemModel(itemModel.onTrue, modelContent)
            val onFalse = transformItemModel(itemModel.onFalse, modelContent)
            if (onTrue == null && onFalse == null) null
            else itemModel.copy(
                onTrue = onTrue ?: ItemModel.Empty,
                onFalse = onFalse ?: ItemModel.Empty
            )
        }

        is ItemModel.Select -> {
            val cases = itemModel.cases.mapNotNull { case ->
                val transformed = transformItemModel(case.model, modelContent) ?: return@mapNotNull null
                case.copy(model = transformed)
            }
            val fallback = itemModel.fallback?.let { transformItemModel(it, modelContent) }
            if (cases.isEmpty() && fallback == null) null
            else itemModel.copy(cases = cases, fallback = fallback)
        }

        is ItemModel.RangeDispatch -> {
            val entries = itemModel.entries.mapNotNull { entry ->
                val transformed = transformItemModel(entry.model, modelContent) ?: return@mapNotNull null
                entry.copy(model = transformed)
            }
            val fallback = itemModel.fallback?.let { transformItemModel(it, modelContent) }
            if (entries.isEmpty() && fallback == null) null
            else itemModel.copy(entries = entries, fallback = fallback)
        }

        is ItemModel.Special, ItemModel.BundleSelectedItem, ItemModel.Empty -> null
    }

    private fun resolveElementsAndDisplay(
        model: Model,
        resolveParent: ((ResourcePath<ResourceType.Model>) -> Model?)?
    ): Pair<List<Element>?, Model.Display> {
        if (model.parent == null || resolveParent == null)
            return model.elements to model.display

        val hierarchy = LinkedList<Model>()
        val visited = HashSet<ResourcePath<ResourceType.Model>>()
        var current: Model? = model
        while (current != null) {
            hierarchy.addFirst(current)
            val parentPath = current.parent
            current = if (parentPath != null && visited.add(parentPath)) resolveParent(parentPath) else null
        }

        var elements: List<Element>? = null
        var display = Model.Display()
        while (hierarchy.isNotEmpty()) {
            val node = hierarchy.removeFirst()
            display = display.withOverrides(node.display)
            if (node.elements != null)
                elements = node.elements
        }

        return elements to display
    }

    private fun hasNonZeroArea(
        direction: Direction,
        minX: Double, maxX: Double,
        minY: Double, maxY: Double,
        minZ: Double, maxZ: Double
    ): Boolean = when (direction) {
        Direction.NORTH, Direction.SOUTH -> abs(maxX - minX) > GEOM_EPS && abs(maxY - minY) > GEOM_EPS
        Direction.EAST, Direction.WEST -> abs(maxZ - minZ) > GEOM_EPS && abs(maxY - minY) > GEOM_EPS
        Direction.UP, Direction.DOWN -> abs(maxX - minX) > GEOM_EPS && abs(maxZ - minZ) > GEOM_EPS
    }

    private fun computeFaceUv(
        direction: Direction,
        minX: Double, maxX: Double,
        minY: Double, maxY: Double,
        minZ: Double, maxZ: Double,
        centerX: Double, centerY: Double, centerZ: Double,
        uvScaleX: Double, uvScaleY: Double, uvScaleZ: Double
    ): Vector4d = when (direction) {
        Direction.NORTH, Direction.SOUTH -> Vector4d(
            mapUvCoord(minX, centerX, uvScaleX),
            16.0 - mapUvCoord(maxY, centerY, uvScaleY),
            mapUvCoord(maxX, centerX, uvScaleX),
            16.0 - mapUvCoord(minY, centerY, uvScaleY)
        )

        Direction.EAST, Direction.WEST -> Vector4d(
            mapUvCoord(minZ, centerZ, uvScaleZ),
            16.0 - mapUvCoord(maxY, centerY, uvScaleY),
            mapUvCoord(maxZ, centerZ, uvScaleZ),
            16.0 - mapUvCoord(minY, centerY, uvScaleY)
        )

        Direction.UP, Direction.DOWN -> Vector4d(
            mapUvCoord(minX, centerX, uvScaleX),
            mapUvCoord(minZ, centerZ, uvScaleZ),
            mapUvCoord(maxX, centerX, uvScaleX),
            mapUvCoord(maxZ, centerZ, uvScaleZ)
        )
    }

    private fun mapUvCoord(value: Double, center: Double, scale: Double): Double =
        ((value - center) * scale + 8.0).coerceIn(0.0, 16.0)

}
