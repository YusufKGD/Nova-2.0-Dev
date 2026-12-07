package xyz.xenondevs.nova.resources.builder.task

import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.data.BlockStateDefinition
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlockModelTaskBlockStateMergeTest {

    private fun model(name: String) = BlockStateDefinition.Model(
        ResourcePath(ResourceType.Model, "minecraft", name)
    )

    private fun customModel(name: String) = BlockStateDefinition.Model(
        ResourcePath(ResourceType.Model, "nova", name)
    )

    private fun assertNoOverlappingVariants(variants: Set<BlockStateDefinition.Variant>) {
        val list = variants.toList()
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                val a = list[i].properties
                val b = list[j].properties
                val overlaps = a.all { [k, v] -> b[k] == null || b[k] == v }
                assertFalse(overlaps, "Overlapping variants detected: $a and $b")
            }
        }
    }

    @Test
    fun `expands catch-all empty variant across all states and overlays custom models without overlap`() {
        val vanilla = model("block/oak_sapling")
        val custom = customModel("block/palm_sapling")
        val baseDef = BlockStateDefinition(
            variants = mapOf(BlockStateDefinition.Variant(emptyMap()) to listOf(vanilla))
        )
        val allStates = listOf(
            mapOf("stage" to "0"),
            mapOf("stage" to "1")
        )
        val assigned = mapOf(
            BlockStateDefinition.Variant(mapOf("stage" to "1")) to custom
        )

        val merged = BlockModelTask.mergeBlockStateDefinition(baseDef, allStates, assigned)

        assertNoOverlappingVariants(merged.variants.keys)
        assertEquals(2, merged.variants.size)
        assertEquals(listOf(vanilla), merged.variants[BlockStateDefinition.Variant(mapOf("stage" to "0"))])
        assertEquals(listOf(custom), merged.variants[BlockStateDefinition.Variant(mapOf("stage" to "1"))])
    }

    @Test
    fun `expands partial vanilla selectors like cave_vines while preserving berries=true and age=0`() {
        val unlit = model("block/cave_vines")
        val lit = model("block/cave_vines_lit")
        val custom = customModel("block/spanish_moss")
        val baseDef = BlockStateDefinition(
            variants = mapOf(
                BlockStateDefinition.Variant(mapOf("berries" to "false")) to listOf(unlit),
                BlockStateDefinition.Variant(mapOf("berries" to "true")) to listOf(lit)
            )
        )
        val allStates = (0..25).flatMap { age ->
            listOf(
                mapOf("age" to "$age", "berries" to "false"),
                mapOf("age" to "$age", "berries" to "true")
            )
        }
        val assigned = mapOf(
            BlockStateDefinition.Variant(mapOf("age" to "1", "berries" to "false")) to custom
        )

        val merged = BlockModelTask.mergeBlockStateDefinition(baseDef, allStates, assigned)

        assertNoOverlappingVariants(merged.variants.keys)
        assertEquals(52, merged.variants.size)
        assertEquals(
            listOf(unlit),
            merged.variants[BlockStateDefinition.Variant(mapOf("age" to "0", "berries" to "false"))]
        )
        assertEquals(
            listOf(custom),
            merged.variants[BlockStateDefinition.Variant(mapOf("age" to "1", "berries" to "false"))]
        )
        assertEquals(
            listOf(unlit),
            merged.variants[BlockStateDefinition.Variant(mapOf("age" to "25", "berries" to "false"))]
        )
        assertEquals(
            listOf(lit),
            merged.variants[BlockStateDefinition.Variant(mapOf("age" to "1", "berries" to "true"))]
        )
    }

    @Test
    fun `preserves multipart definitions and only writes assigned variants`() {
        val mpCase = BlockStateDefinition.MultipartCase(
            condition = BlockStateDefinition.MultipartCase.Condition.State(mapOf("north" to setOf("true"))),
            apply = listOf(model("block/red_mushroom_block"))
        )
        val baseDef = BlockStateDefinition(multipart = listOf(mpCase))
        val custom = customModel("block/custom_solid")
        val assignedVariant = BlockStateDefinition.Variant(
            mapOf(
                "down" to "false",
                "east" to "false",
                "north" to "false",
                "south" to "false",
                "up" to "false",
                "west" to "false"
            )
        )

        val merged = BlockModelTask.mergeBlockStateDefinition(baseDef, emptyList(), mapOf(assignedVariant to custom))

        assertEquals(listOf(mpCase), merged.multipart)
        assertEquals(mapOf(assignedVariant to listOf(custom)), merged.variants)
    }

    @Test
    fun `drops overlapping partial vanilla selectors when possibleStates are unavailable`() {
        val vanilla = model("block/note_block")
        val custom = customModel("block/custom_cube")
        val baseDef = BlockStateDefinition(
            variants = mapOf(BlockStateDefinition.Variant(emptyMap()) to listOf(vanilla))
        )
        val assignedVariant = BlockStateDefinition.Variant(
            mapOf("instrument" to "harp", "note" to "1", "powered" to "false")
        )

        val merged = BlockModelTask.mergeBlockStateDefinition(baseDef, emptyList(), mapOf(assignedVariant to custom))

        assertNoOverlappingVariants(merged.variants.keys)
        assertEquals(mapOf(assignedVariant to listOf(custom)), merged.variants)
    }

    @Test
    fun `handles null base definition cleanly`() {
        val custom = customModel("block/custom_cane")
        val assignedVariant = BlockStateDefinition.Variant(mapOf("age" to "1"))

        val merged = BlockModelTask.mergeBlockStateDefinition(null, emptyList(), mapOf(assignedVariant to custom))

        assertTrue(merged.multipart.isEmpty())
        assertEquals(mapOf(assignedVariant to listOf(custom)), merged.variants)
    }

    @Test
    fun `applyHiddenVariants clears multipart when every possible state is covered`() {
        val mpCase = BlockStateDefinition.MultipartCase(
            condition = BlockStateDefinition.MultipartCase.Condition.State(mapOf("north" to setOf("true"))),
            apply = listOf(model("block/glow_lichen"))
        )
        val def = BlockStateDefinition(multipart = listOf(mpCase))
        val hidden = customModel("block/empty_hidden")
        val allStates = listOf(
            mapOf("north" to "false"),
            mapOf("north" to "true")
        )
        val hiddenModels = allStates.associate { BlockStateDefinition.Variant(it) to hidden }

        val updated = VanillaBlockModelOverrideTask.applyHiddenVariants(def, hiddenModels, allStates)

        assertTrue(updated.multipart.isEmpty())
        assertEquals(2, updated.variants.size)
        assertEquals(listOf(hidden), updated.variants[BlockStateDefinition.Variant(mapOf("north" to "false"))])
        assertEquals(listOf(hidden), updated.variants[BlockStateDefinition.Variant(mapOf("north" to "true"))])
    }

    @Test
    fun `applyHiddenVariants preserves multipart when only a subset of states is hidden`() {
        val mpCase = BlockStateDefinition.MultipartCase(
            condition = BlockStateDefinition.MultipartCase.Condition.State(mapOf("north" to setOf("true"))),
            apply = listOf(model("block/crimson_fence_side"))
        )
        val def = BlockStateDefinition(multipart = listOf(mpCase))
        val hidden = customModel("block/empty_hidden")
        val allStates = listOf(
            mapOf("north" to "false"),
            mapOf("north" to "true")
        )
        val hiddenModels = mapOf(
            BlockStateDefinition.Variant(mapOf("north" to "true")) to hidden
        )

        val updated = VanillaBlockModelOverrideTask.applyHiddenVariants(def, hiddenModels, allStates)

        assertEquals(listOf(mpCase), updated.multipart)
        assertEquals(1, updated.variants.size)
        assertEquals(listOf(hidden), updated.variants[BlockStateDefinition.Variant(mapOf("north" to "true"))])
    }

}
