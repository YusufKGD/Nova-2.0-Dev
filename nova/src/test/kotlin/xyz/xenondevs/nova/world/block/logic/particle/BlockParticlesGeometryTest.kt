package xyz.xenondevs.nova.world.block.logic.particle

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BlockParticlesGeometryTest {

    @Test
    fun `hit particle placement hugs struck face of non-full block`() {
        // Bottom slab hit from UP (+Y)
        val topHit = BlockParticles.computeHitParticlePlacement(
            0.0, 0.0, 0.0,
            1.0, 0.5, 1.0,
            0, 1, 0
        )
        assertEquals(0.5, topHit.x, 1e-6)
        assertEquals(0.58, topHit.y, 1e-6)
        assertEquals(0.5, topHit.z, 1e-6)
        assertEquals(0.25f, topHit.offsetX, 1e-5f)
        assertEquals(0f, topHit.offsetY, 1e-5f)
        assertEquals(0.25f, topHit.offsetZ, 1e-5f)

        // Fence post hit from WEST (-X)
        val westHit = BlockParticles.computeHitParticlePlacement(
            0.375, 0.0, 0.375,
            0.625, 1.0, 0.625,
            -1, 0, 0
        )
        assertEquals(0.375 - 0.08, westHit.x, 1e-6)
        assertEquals(0.5, westHit.y, 1e-6)
        assertEquals(0.5, westHit.z, 1e-6)
        assertEquals(0f, westHit.offsetX, 1e-5f)
        assertEquals(0.25f, westHit.offsetY, 1e-5f)
        assertEquals((0.25 * 0.35).toFloat(), westHit.offsetZ, 1e-5f)
    }

    @Test
    fun `break particle layout matches full cube defaults and scales down for smaller shapes`() {
        val cube = BlockParticles.computeBreakParticleLayout(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
        assertEquals(0.5, cube.x, 1e-6)
        assertEquals(0.5, cube.y, 1e-6)
        assertEquals(0.5, cube.z, 1e-6)
        assertEquals(0.3f, cube.offsetX, 1e-5f)
        assertEquals(0.3f, cube.offsetY, 1e-5f)
        assertEquals(0.3f, cube.offsetZ, 1e-5f)
        assertEquals(64, cube.amount)

        val slab = BlockParticles.computeBreakParticleLayout(0.0, 0.0, 0.0, 1.0, 0.5, 1.0)
        assertEquals(0.25, slab.y, 1e-6)
        assertEquals(0.15f, slab.offsetY, 1e-5f)
        assertEquals(32, slab.amount)

        val plate = BlockParticles.computeBreakParticleLayout(
            1.0 / 16.0, 0.0, 1.0 / 16.0,
            15.0 / 16.0, 1.0 / 16.0, 15.0 / 16.0
        )
        assertTrue(plate.offsetY <= 0.08f + 1e-5f)
        assertTrue(plate.amount in 9..16)
    }

}
