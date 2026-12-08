package xyz.xenondevs.nova.world.entity.projectile

import org.bukkit.Particle
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.joml.Quaternionf
import org.joml.Vector3f
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProjectileTest {

    @Test
    fun `clampPitch clamps extreme angles to valid ItemDisplay pitch range`() {
        assertEquals(0.0f, ProjectilePacketHandler.clampPitch(0.0f))
        assertEquals(45.5f, ProjectilePacketHandler.clampPitch(45.5f))
        assertEquals(-45.5f, ProjectilePacketHandler.clampPitch(-45.5f))
        assertEquals(90.0f, ProjectilePacketHandler.clampPitch(120.0f))
        assertEquals(-90.0f, ProjectilePacketHandler.clampPitch(-135.0f))
    }

    @Test
    fun `projectile packet rotation converts to aligned ItemDisplay yaw and pitch`() {
        // Projectile flying East (+X): atan2(+1, 0) = +90 -> ItemDisplay yaw = -90
        assertEquals(-90.0f, ProjectilePacketHandler.toDisplayYaw(90.0f))
        // Projectile flying West (-X): atan2(-1, 0) = -90 -> ItemDisplay yaw = +90
        assertEquals(90.0f, ProjectilePacketHandler.toDisplayYaw(-90.0f))
        // Projectile pitching up (+45) -> ItemDisplay pitch = -45
        assertEquals(-45.0f, ProjectilePacketHandler.toDisplayPitch(45.0f))
        // Extreme pitch clamped to [-90, 90]
        assertEquals(-90.0f, ProjectilePacketHandler.toDisplayPitch(140.0f))
        assertEquals(90.0f, ProjectilePacketHandler.toDisplayPitch(-140.0f))

        // Default trident quaternion maps local +Y (upright model) onto +Z (display forward)
        val forward = Vector3f(0f, 1f, 0f).rotate(ProjectileDisplay.trident().leftRotation)
        assertEquals(0f, forward.x, 1e-4f)
        assertEquals(0f, forward.y, 1e-4f)
        assertEquals(1f, forward.z, 1e-4f)
    }

    @Test
    fun `projectileMeta DSL builds expected configuration and callbacks`() {
        var launched = false
        var returned = false

        val meta = projectileMeta {
            display = ProjectileDisplay.trident()
            gravity = true
            gravityScale = 0.25f
            velocityMultiplier = 1.25f
            acceleration = 1.05f
            waterDragMultiplier = 0.95f
            maxSpeed = 4.0
            damage = 9.5
            pierceLevel = 2
            removeOnHit = false
            sounds = ProjectileSounds(
                launchSound = ProjectileSound("minecraft:item.trident.throw"),
                hitEntitySound = ProjectileSound("minecraft:item.trident.hit"),
                hitBlockSound = ProjectileSound("minecraft:item.trident.hit_ground")
            )
            trail = ProjectileTrail(Particle.ENCHANT, count = 2, intervalTicks = 2)
            events {
                onLaunch { launched = true }
                onReturn { returned = true }
            }
        }

        assertNotNull(meta.display)
        val display = requireNotNull(meta.display)
        assertEquals(ItemDisplay.ItemDisplayTransform.NONE, display.displayTransform)
        assertEquals(Display.Billboard.FIXED, display.billboard)
        assertEquals(Vector3f(1.0f, 1.0f, 1.0f), display.scale)
        assertEquals(1.5f, display.viewRange)
        assertEquals(true, meta.gravity)
        assertEquals(0.25f, meta.gravityScale)
        assertEquals(1.25f, meta.velocityMultiplier)
        assertEquals(1.05f, meta.acceleration)
        assertEquals(0.95f, meta.waterDragMultiplier)
        assertEquals(4.0, meta.maxSpeed)
        assertEquals(9.5, meta.damage)
        assertEquals(2, meta.pierceLevel)
        assertEquals(false, meta.removeOnHit)
        assertEquals("minecraft:item.trident.throw", meta.sounds?.launchSound?.sound?.asString())
        assertEquals(Particle.ENCHANT, meta.trail?.particle)

        // Rotation quaternion for trident display should be unit-normalized
        val rot = display.leftRotation
        val lenSq = rot.x() * rot.x() + rot.y() * rot.y() + rot.z() * rot.z() + rot.w() * rot.w()
        assertTrue(kotlin.math.abs(lenSq - 1.0f) < 1e-4f)

        // Verify default quaternion on plain ProjectileDisplay is identity and default physics match vanilla
        val defaultDisplay = ProjectileDisplay()
        assertEquals(Quaternionf(), defaultDisplay.leftRotation)
        val vanillaDefaults = ProjectileMeta()
        assertEquals(1.0f, vanillaDefaults.velocityMultiplier)
        assertEquals(1.0f, vanillaDefaults.gravityScale)
        assertEquals(1.0f, vanillaDefaults.acceleration)
        assertEquals(1.0f, vanillaDefaults.waterDragMultiplier)
        assertEquals(null, vanillaDefaults.maxSpeed)
        assertEquals(false, launched)
        assertEquals(false, returned)
    }

}
