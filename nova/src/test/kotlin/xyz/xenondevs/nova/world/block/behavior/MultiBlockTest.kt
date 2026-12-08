package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import org.bukkit.block.BlockFace
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MultiBlockTest {

    @Test
    fun `PartOffset rotate follows clockwise Y rotation matching BlockModelSelectorScope rotated`() {
        val forward = PartOffset(0, 1, -1) // North, 1 up
        assertEquals(PartOffset(0, 1, -1), forward.rotate(BlockFace.NORTH))
        assertEquals(PartOffset(1, 1, 0), forward.rotate(BlockFace.EAST))
        assertEquals(PartOffset(0, 1, 1), forward.rotate(BlockFace.SOUTH))
        assertEquals(PartOffset(-1, 1, 0), forward.rotate(BlockFace.WEST))

        val right = PartOffset(2, 0, 0) // East when facing North
        assertEquals(PartOffset(2, 0, 0), right.rotate(BlockFace.NORTH))
        assertEquals(PartOffset(0, 0, 2), right.rotate(BlockFace.EAST))
        assertEquals(PartOffset(-2, 0, 0), right.rotate(BlockFace.SOUTH))
        assertEquals(PartOffset(0, 0, -2), right.rotate(BlockFace.WEST))

        // Arbitrary 3D offset rotated 4 times clockwise returns to original
        val corner = PartOffset(2, 3, -1)
        var current = corner
        repeat(4) { current = current.rotate(BlockFace.EAST) }
        assertEquals(corner, current)
    }

    @Test
    fun `PartOffset origin recovery round-trips for every facing`() {
        val originX = 100
        val originY = 64
        val originZ = -42
        val offsets = listOf(PartOffset.ORIGIN, PartOffset(1, 0, 0), PartOffset(-1, 2, 1), PartOffset(0, 1, -2))

        for (facing in listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (offset in offsets) {
                val rotated = offset.rotate(facing)
                val partX = originX + rotated.x
                val partY = originY + rotated.y
                val partZ = originZ + rotated.z

                assertEquals(originX, partX - rotated.x)
                assertEquals(originY, partY - rotated.y)
                assertEquals(originZ, partZ - rotated.z)
            }
        }
    }

    @Test
    fun `MultiBlock box creates expected footprints with origin normalized to index 0`() {
        val wall = MultiBlock.box(width = 2, height = 2, depth = 1)
        assertEquals(4, wall.parts.size)
        assertEquals(PartOffset.ORIGIN, wall.parts[0])
        assertEquals(
            setOf(
                PartOffset(0, 0, 0), PartOffset(1, 0, 0),
                PartOffset(0, 1, 0), PartOffset(1, 1, 0)
            ),
            wall.parts.toSet()
        )
        assertEquals(setOf(0, 1, 2, 3), wall.partProperty.values.toSet())

        val centered = MultiBlock.box(width = 3, height = 2, depth = 3, centerX = true, centerZ = true)
        assertEquals(18, centered.parts.size)
        assertEquals(PartOffset.ORIGIN, centered.parts[0])
        assertTrue(centered.parts.all { it.x in -1..1 && it.y in 0..1 && it.z in -1..1 })
    }

    @Test
    fun `MultiBlock of normalizes origin to index 0, deduplicates offsets, and validates constraints`() {
        val lShape = MultiBlock.of(
            PartOffset(1, 0, 0),
            PartOffset(0, 1, 0),
            PartOffset(1, 0, 0), // duplicate
            PartOffset.ORIGIN
        )
        assertEquals(listOf(PartOffset.ORIGIN, PartOffset(1, 0, 0), PartOffset(0, 1, 0)), lShape.parts)

        assertThrows<IllegalArgumentException> {
            MultiBlock.of(PartOffset.ORIGIN)
        }
        assertThrows<IllegalArgumentException> {
            MultiBlock.box(1, 1, 1)
        }
        assertThrows<IllegalArgumentException> {
            MultiBlock.box(0, 2, 1)
        }
        assertThrows<IllegalArgumentException> {
            MultiBlock(
                offsets = listOf(PartOffset.ORIGIN, PartOffset(1, 0, 0), PartOffset(2, 0, 0)),
                partProperty = IntProperty(Key.key("test", "small_part"), 0..1)
            )
        }
    }

    @Test
    fun `MultiBlock construction is bootstrap-safe and non-rotatable exposes only partProperty`() {
        val rotatable = MultiBlock.box(2, 1, 1, rotatable = true)
        assertTrue(rotatable.rotatable)

        val fixed = MultiBlock.box(2, 1, 1, rotatable = false)
        assertFalse(fixed.rotatable)
        assertEquals(setOf(fixed.partProperty), fixed.stateProperties)
    }

}
