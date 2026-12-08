package xyz.xenondevs.nova.world.block.logic.breaking

import net.kyori.adventure.key.Key
import org.joml.Matrix4f
import org.joml.Vector3d
import org.joml.Vector3f
import org.joml.Vector4d
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.model.BreakOverlayModelGenerator
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.Model.Direction
import xyz.xenondevs.nova.resources.builder.model.Model.Element
import xyz.xenondevs.nova.resources.builder.model.Model.Element.Face
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelData
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockBreakingOverlayTest {

    @Test
    fun `full unit cube overlay is centered and slightly inflated to prevent z-fighting`() {
        val [translation, scale] = BlockBreaking.computeOverlayTransform(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
        assertEquals(0f, translation.x, 1e-5f)
        assertEquals(0f, translation.y, 1e-5f)
        assertEquals(0f, translation.z, 1e-5f)
        assertEquals(1f + BlockBreaking.OVERLAY_INFLATE, scale.x, 1e-5f)
        assertEquals(1f + BlockBreaking.OVERLAY_INFLATE, scale.y, 1e-5f)
        assertEquals(1f + BlockBreaking.OVERLAY_INFLATE, scale.z, 1e-5f)
    }

    @Test
    fun `bottom and top slabs receive snug half-height overlays`() {
        val [bottomTrans, bottomScale] = BlockBreaking.computeOverlayTransform(0.0, 0.0, 0.0, 1.0, 0.5, 1.0)
        assertEquals(0f, bottomTrans.x, 1e-5f)
        assertEquals(-0.25f, bottomTrans.y, 1e-5f)
        assertEquals(0f, bottomTrans.z, 1e-5f)
        assertEquals(1f + BlockBreaking.OVERLAY_INFLATE, bottomScale.x, 1e-5f)
        assertEquals(0.5f + BlockBreaking.OVERLAY_INFLATE, bottomScale.y, 1e-5f)
        assertEquals(1f + BlockBreaking.OVERLAY_INFLATE, bottomScale.z, 1e-5f)

        val [topTrans, topScale] = BlockBreaking.computeOverlayTransform(0.0, 0.5, 0.0, 1.0, 1.0, 1.0)
        assertEquals(0f, topTrans.x, 1e-5f)
        assertEquals(0.25f, topTrans.y, 1e-5f)
        assertEquals(0f, topTrans.z, 1e-5f)
        assertEquals(0.5f + BlockBreaking.OVERLAY_INFLATE, topScale.y, 1e-5f)
    }

    @Test
    fun `floor pressure plate overlay hugs thin plate bounds`() {
        val [translation, scale] = BlockBreaking.computeOverlayTransform(
            1.0 / 16.0, 0.0, 1.0 / 16.0,
            15.0 / 16.0, 1.0 / 16.0, 15.0 / 16.0
        )
        assertEquals(0f, translation.x, 1e-5f)
        assertEquals(1f / 32f - 0.5f, translation.y, 1e-5f)
        assertEquals(0f, translation.z, 1e-5f)
        assertEquals(14f / 16f + BlockBreaking.OVERLAY_INFLATE, scale.x, 1e-5f)
        assertEquals(1f / 16f + BlockBreaking.OVERLAY_INFLATE, scale.y, 1e-5f)
        assertEquals(14f / 16f + BlockBreaking.OVERLAY_INFLATE, scale.z, 1e-5f)
    }

    @Test
    fun `selectOverlayBoxes preserves multi-box shapes up to limit and collapses complex shapes`() {
        val stairsBoxes = listOf("base", "step")
        assertEquals(stairsBoxes, BlockBreaking.selectOverlayBoxes(stairsBoxes, "bounds"))

        val fourBoxes = listOf("a", "b", "c", "d")
        assertEquals(fourBoxes, BlockBreaking.selectOverlayBoxes(fourBoxes, "bounds"))

        val fiveBoxes = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("bounds"), BlockBreaking.selectOverlayBoxes(fiveBoxes, "bounds"))

        assertEquals(listOf("bounds"), BlockBreaking.selectOverlayBoxes(emptyList(), "bounds"))
    }

    @Test
    fun `model overlay inflates small model elements and centers UVs without floating`() {
        val smallCrystal = Model(
            elements = listOf(
                Element(
                    from = Vector3d(6.0, 0.0, 6.0),
                    to = Vector3d(10.0, 6.0, 10.0),
                    faces = Direction.entries.associateWith {
                        Face(uv = Vector4d(0.0, 0.0, 2.0, 2.0), texture = "#0", tintIndex = 0)
                    }
                )
            )
        )

        val template = assertNotNull(BreakOverlayModelGenerator.createOverlayTemplate(smallCrystal))
        assertEquals(1f, template.compensationScale, 1e-5f)
        val elem = assertNotNull(template.model.elements).single()
        val inflate = BreakOverlayModelGenerator.ELEMENT_INFLATE

        assertEquals(6.0 - inflate, elem.from.x(), 1e-5)
        assertEquals(0.0 - inflate, elem.from.y(), 1e-5)
        assertEquals(6.0 - inflate, elem.from.z(), 1e-5)
        assertEquals(10.0 + inflate, elem.to.x(), 1e-5)
        assertEquals(6.0 + inflate, elem.to.y(), 1e-5)
        assertEquals(10.0 + inflate, elem.to.z(), 1e-5)

        for (face in elem.faces.values) {
            assertEquals("#${BreakOverlayModelGenerator.OVERLAY_TEXTURE_KEY}", face.texture)
            assertEquals(-1, face.tintIndex)
            assertNull(face.cullface)
            val uv = assertNotNull(face.uv)
            assertTrue(uv.x() in 0.0..16.0 && uv.z() in 0.0..16.0)
            assertTrue(uv.y() in 0.0..16.0 && uv.w() in 0.0..16.0)
            assertTrue(uv.x() < uv.z() && uv.y() < uv.w())
        }
        // North face (width 4, height 6) should be centered around (8, 8) in UV space
        val northUv = assertNotNull(elem.faces[Direction.NORTH]?.uv)
        assertEquals(6.0, northUv.x(), 1e-5)
        assertEquals(5.0, northUv.y(), 1e-5)
        assertEquals(10.0, northUv.z(), 1e-5)
        assertEquals(11.0, northUv.w(), 1e-5)
    }

    @Test
    fun `oversized model touching 32 boundary rescales overlay into valid range with compensation scale`() {
        val oversized = Model(
            elements = listOf(
                Element(
                    from = Vector3d(-16.0, 0.0, -8.0),
                    to = Vector3d(24.0, 32.0, 24.0),
                    faces = mapOf(
                        Direction.NORTH to Face(texture = "#0"),
                        Direction.UP to Face(texture = "#0")
                    )
                )
            )
        )

        val template = assertNotNull(BreakOverlayModelGenerator.createOverlayTemplate(oversized))
        assertTrue(template.compensationScale > 1f)
        val elem = assertNotNull(template.model.elements).single()

        // Scaled overlay must stay strictly inside Minecraft's [-16, 32] element coordinate bounds
        assertTrue(elem.from.x() >= -16.0 - 1e-5 && elem.to.x() <= 32.0 + 1e-5)
        assertTrue(elem.from.y() >= -16.0 - 1e-5 && elem.to.y() <= 32.0 + 1e-5)
        assertTrue(elem.from.z() >= -16.0 - 1e-5 && elem.to.z() <= 32.0 + 1e-5)

        // Applying compensationScale around (8, 8, 8) restores exact inflated bounds
        val restoredMaxY = 8.0 + (elem.to.y() - 8.0) * template.compensationScale
        val restoredMinX = 8.0 + (elem.from.x() - 8.0) * template.compensationScale
        assertEquals(32.0 + BreakOverlayModelGenerator.ELEMENT_INFLATE, restoredMaxY, 1e-3)
        assertEquals(-16.0 - BreakOverlayModelGenerator.ELEMENT_INFLATE, restoredMinX, 1e-3)

        // UVs for oversized spans (> 16) stay strictly within [0, 16] without border clamping
        val northUv = assertNotNull(elem.faces[Direction.NORTH]?.uv)
        assertEquals(0.0, northUv.x(), 1e-5)
        assertEquals(0.0, northUv.y(), 1e-5)
        assertEquals(16.0, northUv.z(), 1e-5)
        assertEquals(16.0, northUv.w(), 1e-5)
    }

    @Test
    fun `zero-thickness cross plane keeps only non-zero-area faces and preserves rotation`() {
        val rotation = Element.Rotation(y = 45.0, origin = Vector3d(8.0, 8.0, 8.0), rescale = true)
        val crossPlane = Model(
            elements = listOf(
                Element(
                    from = Vector3d(0.8, 0.0, 8.0),
                    to = Vector3d(15.2, 16.0, 8.0),
                    rotation = rotation,
                    faces = Direction.entries.associateWith { Face(texture = "#cross") }
                )
            )
        )

        val template = assertNotNull(BreakOverlayModelGenerator.createOverlayTemplate(crossPlane))
        val elem = assertNotNull(template.model.elements).single()
        assertEquals(setOf(Direction.NORTH, Direction.SOUTH), elem.faces.keys)
        assertEquals(rotation, elem.rotation)
        assertTrue(elem.from.z() < 8.0 && elem.to.z() > 8.0)
    }

    @Test
    fun `model overlay resolves inherited parent elements and returns null for empty models`() {
        val parentPath = ResourcePath(ResourceType.Model, "test", "block/parent_box")
        val parentModel = Model(
            elements = listOf(
                Element(
                    from = Vector3d(0.0, 0.0, 0.0),
                    to = Vector3d(16.0, 16.0, 16.0),
                    faces = mapOf(Direction.UP to Face(texture = "#top"))
                )
            )
        )
        val childModel = Model(parent = parentPath)

        val template = assertNotNull(
            BreakOverlayModelGenerator.createOverlayTemplate(childModel) { path ->
                if (path == parentPath) parentModel else null
            }
        )
        assertEquals(1, template.model.elements?.size)
        assertEquals(setOf(Direction.UP), template.model.elements?.single()?.faces?.keys)

        assertNull(BreakOverlayModelGenerator.createOverlayTemplate(Model(elements = emptyList())))
        assertNull(BreakOverlayModelGenerator.createOverlayTemplate(Model()))
    }

    @Test
    fun `display model breakOverlayTransform right-multiplies compensation scale after model transform`() {
        val baseTransform = Matrix4f().translate(0f, 0.25f, 0f).rotateY(Math.PI.toFloat()).scale(1.5f)
        val model = DisplayEntityBlockModelData.Model(
            model = Key.key("test", "block"),
            transform = baseTransform,
            breakOverlayModel = Key.key("test", "block_overlay"),
            breakOverlayScale = 1.01f
        )

        val overlayTransform = model.breakOverlayTransform()
        val point = Vector3f(0.5f, 0.5f, 0.5f)
        val expected = Vector3f(point).mul(1.01f).let { baseTransform.transformPosition(it) }
        val actual = overlayTransform.transformPosition(Vector3f(point))
        assertEquals(expected.x, actual.x, 1e-5f)
        assertEquals(expected.y, actual.y, 1e-5f)
        assertEquals(expected.z, actual.z, 1e-5f)
    }

    @Test
    fun `syntheticBreakId never collides with real entity ids, self-break ids, other players, or sibling parts`() {
        val seen = HashSet<Int>()
        val playerIds = listOf(1, 2, 42, 1337, 65535)
        for (playerId in playerIds) {
            val selfId = playerId.inv()
            for (partIndex in 0 until BlockBreaking.MAX_LINKED_STATE_OVERLAYS) {
                val synthetic = BlockBreaking.syntheticBreakId(playerId, partIndex)
                assertTrue(synthetic < 0, "synthetic id must be negative to avoid real entity ids")
                assertTrue(synthetic != selfId, "synthetic id must not collide with sendSelfBreakStage id.inv()")
                assertTrue(seen.add(synthetic), "duplicate synthetic id for player=$playerId part=$partIndex")
            }
        }
    }

    @Test
    fun `multiblock display mode prefers model overlays and suppresses fallback cubes on empty fillers`() {
        // Single-model origin + 3 empty invisible filler parts: only origin model overlay should be used
        val [singleModels, singleBoxes] = BlockBreaking.selectMultiblockDisplayMode(
            partModels = listOf(listOf("origin_model"), emptyList(), emptyList(), emptyList()),
            partBoxes = listOf(
                listOf("origin_box"),
                listOf("filler_1_box"),
                listOf("filler_2_box"),
                listOf("filler_3_box")
            )
        )
        assertEquals(listOf("origin_model"), singleModels)
        assertTrue(singleBoxes.isEmpty())

        // Multi-part models (e.g. entity-backed Door or MultiHighBlock): all part models crack together
        val [multiModels, multiBoxes] = BlockBreaking.selectMultiblockDisplayMode(
            partModels = listOf(listOf("lower_model"), listOf("upper_model")),
            partBoxes = listOf(listOf("lower_box"), listOf("upper_box"))
        )
        assertEquals(listOf("lower_model", "upper_model"), multiModels)
        assertTrue(multiBoxes.isEmpty())

        // Fallback to hitbox boxes only when no part has generated model overlays
        val [fallbackModels, fallbackBoxes] = BlockBreaking.selectMultiblockDisplayMode(
            partModels = listOf<List<String>>(emptyList(), emptyList()),
            partBoxes = listOf(listOf("box_a"), listOf("box_b"))
        )
        assertTrue(fallbackModels.isEmpty())
        assertEquals(listOf("box_a", "box_b"), fallbackBoxes)
    }

}
