package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Stairs as BukkitStairs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.world.block.behavior.Stairs.StairOrientation

class StairsTest {
    
    @Test
    fun `placement half matches vanilla rules for every face and click height`() {
        // Clicking UP always places bottom half
        assertEquals(Bisected.Half.BOTTOM, Stairs.computePlacementHalf(BlockFace.UP, 64.9, 64))
        // Clicking DOWN always places top half
        assertEquals(Bisected.Half.TOP, Stairs.computePlacementHalf(BlockFace.DOWN, 64.1, 64))
        // Clicking horizontal face at y <= 0.5 places bottom half
        assertEquals(Bisected.Half.BOTTOM, Stairs.computePlacementHalf(BlockFace.NORTH, 64.0, 64))
        assertEquals(Bisected.Half.BOTTOM, Stairs.computePlacementHalf(BlockFace.EAST, 64.5, 64))
        // Clicking horizontal face at y > 0.5 places top half
        assertEquals(Bisected.Half.TOP, Stairs.computePlacementHalf(BlockFace.SOUTH, 64.51, 64))
        assertEquals(Bisected.Half.TOP, Stairs.computePlacementHalf(BlockFace.WEST, 64.99, 64))
        // Null click Y falls back to bottom for non-DOWN faces
        assertEquals(Bisected.Half.BOTTOM, Stairs.computePlacementHalf(BlockFace.NORTH, null, 64))
    }
    
    @Test
    fun `straight stairs with no neighbors`() {
        for (facing in listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (half in Bisected.Half.entries) {
                assertEquals(
                    BukkitStairs.Shape.STRAIGHT,
                    Stairs.computeShape(facing, half) { null }
                )
            }
        }
    }
    
    @Test
    fun `outer left and outer right corners for all four facings and both halves`() {
        val ccw = mapOf(
            BlockFace.NORTH to BlockFace.WEST,
            BlockFace.WEST to BlockFace.SOUTH,
            BlockFace.SOUTH to BlockFace.EAST,
            BlockFace.EAST to BlockFace.NORTH
        )
        val cw = mapOf(
            BlockFace.NORTH to BlockFace.EAST,
            BlockFace.EAST to BlockFace.SOUTH,
            BlockFace.SOUTH to BlockFace.WEST,
            BlockFace.WEST to BlockFace.NORTH
        )
        
        for (facing in listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (half in Bisected.Half.entries) {
                // Neighbor in front facing CCW -> OUTER_LEFT
                assertEquals(
                    BukkitStairs.Shape.OUTER_LEFT,
                    Stairs.computeShape(facing, half) { dir ->
                        if (dir == facing) StairOrientation(ccw[facing]!!, half) else null
                    }
                )
                // Neighbor in front facing CW -> OUTER_RIGHT
                assertEquals(
                    BukkitStairs.Shape.OUTER_RIGHT,
                    Stairs.computeShape(facing, half) { dir ->
                        if (dir == facing) StairOrientation(cw[facing]!!, half) else null
                    }
                )
                // Different half in front must NOT form a corner
                val otherHalf = if (half == Bisected.Half.BOTTOM) Bisected.Half.TOP else Bisected.Half.BOTTOM
                assertEquals(
                    BukkitStairs.Shape.STRAIGHT,
                    Stairs.computeShape(facing, half) { dir ->
                        if (dir == facing) StairOrientation(ccw[facing]!!, otherHalf) else null
                    }
                )
            }
        }
    }
    
    @Test
    fun `inner left and inner right corners for all four facings and both halves`() {
        val ccw = mapOf(
            BlockFace.NORTH to BlockFace.WEST,
            BlockFace.WEST to BlockFace.SOUTH,
            BlockFace.SOUTH to BlockFace.EAST,
            BlockFace.EAST to BlockFace.NORTH
        )
        val cw = mapOf(
            BlockFace.NORTH to BlockFace.EAST,
            BlockFace.EAST to BlockFace.SOUTH,
            BlockFace.SOUTH to BlockFace.WEST,
            BlockFace.WEST to BlockFace.NORTH
        )
        
        for (facing in listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
            for (half in Bisected.Half.entries) {
                // Neighbor behind facing CCW -> INNER_LEFT
                assertEquals(
                    BukkitStairs.Shape.INNER_LEFT,
                    Stairs.computeShape(facing, half) { dir ->
                        if (dir == facing.oppositeFace) StairOrientation(ccw[facing]!!, half) else null
                    }
                )
                // Neighbor behind facing CW -> INNER_RIGHT
                assertEquals(
                    BukkitStairs.Shape.INNER_RIGHT,
                    Stairs.computeShape(facing, half) { dir ->
                        if (dir == facing.oppositeFace) StairOrientation(cw[facing]!!, half) else null
                    }
                )
            }
        }
    }
    
    @Test
    fun `canTakeShape prevents corner when side stair continues same line`() {
        // Facing NORTH, front neighbor (NORTH) faces WEST -> would be OUTER_LEFT,
        // EXCEPT east side (opposite of WEST) has a stair facing NORTH with same half -> must stay STRAIGHT!
        val shapeBlocked = Stairs.computeShape(BlockFace.NORTH, Bisected.Half.BOTTOM) { dir ->
            when (dir) {
                BlockFace.NORTH -> StairOrientation(BlockFace.WEST, Bisected.Half.BOTTOM)
                BlockFace.EAST -> StairOrientation(BlockFace.NORTH, Bisected.Half.BOTTOM)
                else -> null
            }
        }
        assertEquals(BukkitStairs.Shape.STRAIGHT, shapeBlocked)
        
        // Same setup, but east side stair has opposite half -> corner IS allowed!
        val shapeAllowed = Stairs.computeShape(BlockFace.NORTH, Bisected.Half.BOTTOM) { dir ->
            when (dir) {
                BlockFace.NORTH -> StairOrientation(BlockFace.WEST, Bisected.Half.BOTTOM)
                BlockFace.EAST -> StairOrientation(BlockFace.NORTH, Bisected.Half.TOP)
                else -> null
            }
        }
        assertEquals(BukkitStairs.Shape.OUTER_LEFT, shapeAllowed)
    }
    
}
