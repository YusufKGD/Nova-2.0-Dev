package xyz.xenondevs.nova.resources.builder.task

import com.google.gson.JsonParser
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.resources.builder.model.Model
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoundOverridesContentTest {

    @Test
    fun `mergeSoundJsons does not duplicate base vanilla entries`() {
        val vanilla = JsonParser.parseString(
            """
            {
              "block.wood.break": {
                "subtitle": "subtitles.block.generic.break",
                "sounds": ["dig/wood1", "dig/wood2"]
              },
              "block.stone.step": {
                "sounds": ["step/stone1"]
              }
            }
            """.trimIndent()
        ).asJsonObject
        val basePack = JsonParser.parseString(
            """
            {
              "block.wood.break": {
                "sounds": ["dig/custom_wood"]
              },
              "custom.sound": {
                "sounds": ["custom/one"]
              }
            }
            """.trimIndent()
        ).asJsonObject

        val merged = SoundOverridesContent.mergeSoundJsons(listOf(vanilla, basePack))

        val woodSounds = merged.getAsJsonObject("block.wood.break").getAsJsonArray("sounds").map { it.asString }
        assertEquals(listOf("dig/wood1", "dig/wood2", "dig/custom_wood"), woodSounds)

        val stoneSounds = merged.getAsJsonObject("block.stone.step").getAsJsonArray("sounds").map { it.asString }
        assertEquals(listOf("step/stone1"), stoneSounds)

        val customSounds = merged.getAsJsonObject("custom.sound").getAsJsonArray("sounds").map { it.asString }
        assertEquals(listOf("custom/one"), customSounds)
    }

    @Test
    fun `mergeSoundJsons replaces sounds when replace is true and tolerates subtitle-only overrides`() {
        val vanilla = JsonParser.parseString(
            """
            {
              "block.wood.hit": {
                "subtitle": "subtitles.old",
                "sounds": ["dig/wood1", "dig/wood2"]
              },
              "block.stone.hit": {
                "subtitle": "subtitles.stone",
                "sounds": ["step/stone1"]
              }
            }
            """.trimIndent()
        ).asJsonObject
        val basePack = JsonParser.parseString(
            """
            {
              "block.wood.hit": {
                "replace": true,
                "subtitle": "subtitles.new",
                "sounds": ["custom/hit"]
              },
              "block.stone.hit": {
                "subtitle": "subtitles.stone.override"
              }
            }
            """.trimIndent()
        ).asJsonObject

        val merged = SoundOverridesContent.mergeSoundJsons(listOf(vanilla, basePack))

        val woodHit = merged.getAsJsonObject("block.wood.hit")
        assertTrue(woodHit.get("replace").asBoolean)
        assertEquals("subtitles.new", woodHit.get("subtitle").asString)
        assertEquals(listOf("custom/hit"), woodHit.getAsJsonArray("sounds").map { it.asString })

        val stoneHit = merged.getAsJsonObject("block.stone.hit")
        assertEquals("subtitles.stone.override", stoneHit.get("subtitle").asString)
        assertEquals(listOf("step/stone1"), stoneHit.getAsJsonArray("sounds").map { it.asString })
    }

    @Test
    fun `hidden vanilla block model uses invisible empty particle texture with no parent`() {
        val hiddenModel = VanillaBlockModelOverrideTask.createHiddenModel()
        assertNull(hiddenModel.parent)
        assertEquals(emptyList(), hiddenModel.elements)
        assertEquals(mapOf("particle" to Model.Texture("nova:block/empty")), hiddenModel.textures)

        val resource = javaClass.classLoader.getResourceAsStream("assets/nova/textures/block/empty.png")
        assertNotNull(resource, "assets/nova/textures/block/empty.png must exist in resources")
        val image = resource.use { ImageIO.read(it) }
        assertEquals(16, image.width)
        assertEquals(16, image.height)
        for (x in 0..<image.width) for (y in 0..<image.height) {
            val alpha = (image.getRGB(x, y) ushr 24) and 0xFF
            assertEquals(0, alpha, "block/empty.png pixel ($x, $y) must be fully transparent (alpha = 0)")
        }
    }

}
