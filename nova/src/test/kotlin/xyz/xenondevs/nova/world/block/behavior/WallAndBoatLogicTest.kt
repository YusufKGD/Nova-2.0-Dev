package xyz.xenondevs.nova.world.block.behavior

import com.google.common.jimfs.Configuration
import com.google.common.jimfs.Jimfs
import org.bukkit.block.data.type.Wall.Height
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.world.entity.boat.BoatGeometry
import xyz.xenondevs.nova.world.entity.boat.BoatModelKind
import xyz.xenondevs.nova.world.entity.boat.BoatPose
import xyz.xenondevs.tessera.NioPack
import xyz.xenondevs.tessera.RenderRequest
import xyz.xenondevs.tessera.RenderResult
import xyz.xenondevs.tessera.TesseraRenderer
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.io.path.createParentDirectories
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.math.PI
import kotlin.math.sin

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
    fun `four-way wall intersection lowers center post like vanilla while corners and T-junctions raise it`() {
        // 4-way '+' intersection (all LOW, open air above): NO protruding center post
        assertFalse(
            Wall.shouldRaisePost(
                north = Height.LOW,
                east = Height.LOW,
                south = Height.LOW,
                west = Height.LOW,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // Stacked 4-way '+' intersection (all TALL, wall above without post): stays flush
        assertFalse(
            Wall.shouldRaisePost(
                north = Height.TALL,
                east = Height.TALL,
                south = Height.TALL,
                west = Height.TALL,
                aboveIsWallWithPost = false,
                aboveCoversPost = true,
                aboveIsWallPostOverride = false
            )
        )
        // 3-way T-junction raises center post
        assertTrue(
            Wall.shouldRaisePost(
                north = Height.LOW,
                east = Height.LOW,
                south = Height.LOW,
                west = Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // L-corner raises center post
        assertTrue(
            Wall.shouldRaisePost(
                north = Height.LOW,
                east = Height.LOW,
                south = Height.NONE,
                west = Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // Isolated wall pillar (0 connections) raises center post
        assertTrue(
            Wall.shouldRaisePost(
                north = Height.NONE,
                east = Height.NONE,
                south = Height.NONE,
                west = Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
    }
    
    @Test
    fun `Tessera renders Nova custom block item models from JimFS NioPack when models and textures are written`() {
        Jimfs.newFileSystem(Configuration.unix()).use { fs ->
            val root = fs.rootDirectories.first()
            // Write a 16x16 opaque PNG texture
            val img = BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until 16) for (x in 0 until 16) img.setRGB(x, y, 0xFFCC6633.toInt())
            val pngBytes = ByteArrayOutputStream().also { ImageIO.write(img, "png", it) }.toByteArray()
            root.resolve("assets/novashowcase/textures/block/test_planks.png").apply { createParentDirectories() }.writeBytes(pngBytes)
            // Write generated cube model + MC 26.3 shade_direction_override model + Nova item definitions
            root.resolve("assets/nova/models/gen_model/nova/core/0.json").apply { createParentDirectories() }.writeText(
                """{"textures":{"all":"novashowcase:block/test_planks"},"elements":[{"from":[0,0,0],"to":[16,16,16],"shade_direction_override":"up","faces":{"down":{"texture":"#all"},"up":{"texture":"#all"},"north":{"texture":"#all"},"south":{"texture":"#all"},"west":{"texture":"#all"},"east":{"texture":"#all"}}}]}"""
            )
            root.resolve("assets/novashowcase/items/test_planks.json").apply { createParentDirectories() }.writeText(
                """{"model":{"type":"minecraft:model","model":"nova:gen_model/nova/core/0"}}"""
            )
            
            val itemReq = RenderRequest.Item(
                "novashowcase:test_planks",
                96,
                RenderRequest.Format.PNG,
                RenderRequest.Framing.Gui(),
                RenderRequest.FlatResolution.NATIVE
            )
            val modelReq = RenderRequest.Model(
                "nova:gen_model/nova/core/0",
                96,
                RenderRequest.Format.PNG,
                RenderRequest.Framing.Fit(0.05f)
            )
            val results = TesseraRenderer(listOf(NioPack(root))).use { it.render(listOf(itemReq, modelReq)) }
            assertTrue(results[0] is RenderResult.Png && (results[0] as RenderResult.Png).png.isNotEmpty(), "Expected item PNG, got ${results[0]}")
            assertTrue(results[1] is RenderResult.Png && (results[1] as RenderResult.Png).png.isNotEmpty(), "Expected model PNG, got ${results[1]}")
        }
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
            val bodyTf = BoatGeometry.bodyPieceTransform(BoatPose.REST)
            val leftTf = BoatGeometry.paddlePieceTransform(kind, 0, 1.5f, BoatPose.REST)
            val rightTf = BoatGeometry.paddlePieceTransform(kind, 1, 1.5f, BoatPose.REST)
            assertTrue(bodyTf.translation.isFinite && bodyTf.leftRotation.isFinite)
            assertTrue(leftTf.translation.isFinite && leftTf.leftRotation.isFinite)
            assertTrue(rightTf.translation.isFinite && rightTf.leftRotation.isFinite)
            // Pure unit quaternions (no SVD scaling distortion)
            assertEquals(1.0f, bodyTf.leftRotation.lengthSquared(), 1e-5f)
            assertEquals(1.0f, leftTf.leftRotation.lengthSquared(), 1e-5f)
            assertEquals(1.0f, rightTf.leftRotation.lengthSquared(), 1e-5f)
        }
    }
    
    @Test
    fun `SVD-free boat piece transforms exactly match vanilla AbstractBoatRenderer + DisplayRenderer`() {
        val pose = BoatPose(hurtTime = 4.0f, hurtDir = -1, damage = 15.0f, bubbleAngle = 12.0f, underWater = false)
        val yaws = floatArrayOf(0f, 37.5f, 90f, 180f, -135f, 270f)
        val samplePoint = Vector3f(0.25f, -0.15f, 0.6f)
        
        for (yawDeg in yaws) {
            val yawRad = Math.toRadians(yawDeg.toDouble()).toFloat()
            // Exact vanilla AbstractBoatRenderer matrix for a body vertex (bodyModel already has scale(-1,-1,1)*rotY(90) baked)
            val hurtDeg = sin(pose.hurtTime.toDouble()).toFloat() * pose.hurtTime * pose.damage / 10f * pose.hurtDir
            val vanillaBase = Matrix4f()
                .translate(0f, 0.375f, 0f)
                .rotateY(PI.toFloat() - yawRad)
                .rotateX(Math.toRadians(hurtDeg.toDouble()).toFloat())
                .rotate(Quaternionf().setAngleAxis(pose.bubbleAngle * (PI.toFloat() / 180f), 1f, 0f, 1f).normalize())
            
            // Compare body: DisplayRenderer applies rotY(-entityYRot) * T(t) * R(leftRot) * ItemDisplayRenderer.rotY(PI)
            val bodyTf = BoatGeometry.bodyPieceTransform(pose)
            val displayBody = Matrix4f()
                .rotateY(-yawRad)
                .translate(bodyTf.translation)
                .rotate(bodyTf.leftRotation)
                .rotateY(PI.toFloat())
            val expectedBodyPt = vanillaBase.transformPosition(Vector3f(samplePoint))
            val actualBodyPt = displayBody.transformPosition(Vector3f(samplePoint))
            assertTrue(expectedBodyPt.distance(actualBodyPt) < 1e-3f, "Body mismatch at yaw=$yawDeg: $expectedBodyPt vs $actualBodyPt")
            
            // Compare mounted chest boat offset cancellation: display sits at player + (0, 1.8, 0), player at boat + rotY(-yaw)*(0, rideH, +0.15) - (0, 0.6, 0)
            val rideH = BoatModelKind.CHEST_BOAT.rideHeight(0.5625)
            val seatZ = 0.15f
            val riderPos = Vector3f(0f, rideH.toFloat(), seatZ).rotateY(-yawRad).sub(0f, 0.6f, 0f)
            val displayOrigin = Vector3f(riderPos).add(0f, 1.8f, 0f)
            val localOffset = Vector3f(0f, (0.6 - 1.8 - rideH).toFloat(), -seatZ)
            val mountedBodyTf = BoatGeometry.bodyPieceTransform(pose, localOffset)
            val mountedWorldPt = Matrix4f()
                .translate(displayOrigin)
                .rotateY(-yawRad)
                .translate(mountedBodyTf.translation)
                .rotate(mountedBodyTf.leftRotation)
                .rotateY(PI.toFloat())
                .transformPosition(Vector3f(samplePoint))
            assertTrue(expectedBodyPt.distance(mountedWorldPt) < 1e-3f, "Mounted chest boat mismatch at yaw=$yawDeg: $expectedBodyPt vs $mountedWorldPt")
            
            // Compare left paddle against vanilla AbstractBoatRenderer + scale(-1,-1,1) * rotY(90) * translate(px,py,pz)
            val paddleTf = BoatGeometry.paddlePieceTransform(BoatModelKind.BOAT, 0, 0f, pose)
            val displayPaddle = Matrix4f()
                .rotateY(-yawRad)
                .translate(paddleTf.translation)
                .rotate(paddleTf.leftRotation)
                .rotateY(PI.toFloat())
            val vanillaPaddle = Matrix4f(vanillaBase)
                .scale(-1f, -1f, 1f)
                .rotateY(PI.toFloat() / 2f)
                .translate(3f / 16f, -5f / 16f, 9f / 16f)
                .rotate(Quaternionf().rotationZYX(PI.toFloat() / 16f, (sin(1.0).toFloat() + 1f) * 0.5f * (PI.toFloat() / 2f) - PI.toFloat() / 4f, (-PI.toFloat() / 3f + -PI.toFloat() / 12f) * 0.5f))
            val expectedPaddlePt = vanillaPaddle.transformPosition(Vector3f(samplePoint))
            val actualPaddlePt = displayPaddle.transformPosition(Vector3f(samplePoint))
            assertTrue(expectedPaddlePt.distance(actualPaddlePt) < 2e-3f, "Paddle mismatch at yaw=$yawDeg: $expectedPaddlePt vs $actualPaddlePt")
            assertEquals(0.5, BoatModelKind.RAFT.rideHeight(0.5625), 1e-4)
            assertEquals(0.1875, BoatModelKind.BOAT.rideHeight(0.5625), 1e-4)
        }
    }
    
}
