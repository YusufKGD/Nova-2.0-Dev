package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.data.type.Wall.Height
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.world.entity.boat.BoatGeometry
import xyz.xenondevs.nova.world.entity.boat.BoatModelKind
import xyz.xenondevs.nova.world.entity.boat.BoatPose

class WallAndBoatLogicTest {
    
    @Test
    fun `stacked straight wall stays flush without protruding center post`() {
        // 3x2 wall center-bottom block: east=TALL, west=TALL, wall above has up=false, aboveCoversPost=true
        assertFalse(
            Wall.shouldRaisePost(
                north = Height.NONE,
                east = Height.TALL,
                south = Height.NONE,
                west = Height.TALL,
                aboveIsWallWithPost = false,
                aboveCoversPost = true,
                aboveIsWallPostOverride = false
            )
        )
        assertFalse(
            Wall.shouldRaisePost(
                north = Height.TALL,
                east = Height.NONE,
                south = Height.TALL,
                west = Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = true,
                aboveIsWallPostOverride = false
            )
        )
    }
    
    @Test
    fun `straight low wall raises center post under narrow post block or wall with post`() {
        // Fence or narrow block sitting centered on top of a LOW straight wall raises the post
        assertTrue(
            Wall.shouldRaisePost(
                north = Height.NONE,
                east = Height.LOW,
                south = Height.NONE,
                west = Height.LOW,
                aboveIsWallWithPost = false,
                aboveCoversPost = true,
                aboveIsWallPostOverride = false
            )
        )
        // Wall above with UP=true propagates post downward
        assertTrue(
            Wall.shouldRaisePost(
                north = Height.NONE,
                east = Height.TALL,
                south = Height.NONE,
                west = Height.TALL,
                aboveIsWallWithPost = true,
                aboveCoversPost = true,
                aboveIsWallPostOverride = false
            )
        )
        // Straight low wall with air above has no center post
        assertFalse(
            Wall.shouldRaisePost(
                north = Height.NONE,
                east = Height.LOW,
                south = Height.NONE,
                west = Height.LOW,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
    }
    
    @Test
    fun `boat geometry builds valid hull, chest, and paddle models for all 4 kinds`() {
        for (kind in BoatModelKind.entries) {
            val body = BoatGeometry.buildBodyModel(kind, "nova:item/boat/test")
            val left = BoatGeometry.buildPaddleModel(kind, 0, "nova:item/boat/test")
            val right = BoatGeometry.buildPaddleModel(kind, 1, "nova:item/boat/test")
            val expectedBodyElements = when (kind) {
                BoatModelKind.BOAT -> 5
                BoatModelKind.CHEST_BOAT -> 8
                BoatModelKind.RAFT -> 2
                BoatModelKind.CHEST_RAFT -> 5
            }
            assertEquals(expectedBodyElements, body.elements?.size)
            assertEquals(2, left.elements?.size)
            assertEquals(2, right.elements?.size)
            for (el in (body.elements!! + left.elements!! + right.elements!!)) {
                assertEquals(6, el.faces.size)
            }
            val bodyM = BoatGeometry.bodyTransform(BoatPose.REST)
            val leftM = BoatGeometry.paddleTransform(kind, 0, 1.5f, BoatPose.REST)
            val rightM = BoatGeometry.paddleTransform(kind, 1, 1.5f, BoatPose.REST)
            assertTrue(bodyM.isFinite)
            assertTrue(leftM.isFinite)
            assertTrue(rightM.isFinite)
        }
    }
    
}
