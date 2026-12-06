/*
 * Implemented for Nova 2.0 following vanilla SlimeBlock / HayBlock / BedBlock bounce and fall
 * damage mitigation semantics using NovaBlock.fallOn and NovaBlock.stepOn hooks.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.runTaskLater
import xyz.xenondevs.nova.world.block.NovaBlockState
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Provides configurable bounce and fall-damage reduction (Slime blocks, trampolines, cushions,
 * beds, hay bales):
 * - Scales fall damage by [fallDamageMultiplier] (`0.0` = zero fall damage like Slime Block,
 *   `0.2` = Hay Bale, `0.5` = Bed)
 * - Launches non-sneaking falling entities upward proportionally to impact speed when [bounceStrength] > 0
 * - Optionally slows walking speed like Slime Blocks when [stickyStepMultiplier] < `1.0`
 */
open class Bouncy(
    private val bounceStrength: Double = 0.8,
    private val fallDamageMultiplier: Double = 0.0,
    private val stickyStepMultiplier: Double = 1.0,
    private val minBounceFallDistance: Double = 0.25,
    private val maxBounceVelocity: Double = 2.5
) : BlockBehavior {
    
    override fun handleFallOn(block: Block, state: NovaBlockState, entity: Entity, fallDistance: Double): Boolean {
        val nms = entity.nmsEntity
        if (nms.isSuppressingBounce) {
            return false // sneaking suppresses bounce and applies normal fall damage
        }
        
        if (fallDamageMultiplier > 0.0) {
            nms.causeFallDamage(fallDistance, fallDamageMultiplier.toFloat(), nms.level().damageSources().fall())
        }
        
        if (bounceStrength > 0.0 && fallDistance >= minBounceFallDistance) {
            val bounceY = computeBounceVelocity(fallDistance, bounceStrength, entity is LivingEntity, maxBounceVelocity)
            if (bounceY > 0.035) {
                val vel = entity.velocity
                val bounced = Vector(vel.x, bounceY, vel.z)
                entity.velocity = bounced
                if (entity is Player) {
                    runTaskLater(1) {
                        if (entity.isOnline && !entity.isDead) {
                            entity.velocity = bounced
                        }
                    }
                }
            }
        }
        return true
    }
    
    override fun handleStepOn(block: Block, state: NovaBlockState, entity: Entity) {
        if (stickyStepMultiplier >= 1.0)
            return
        val nms = entity.nmsEntity
        if (nms.isSteppingCarefully)
            return
        val vel = entity.velocity
        if (abs(vel.y) < 0.1) {
            val scale = stickyStepMultiplier + abs(vel.y) * 0.2
            entity.velocity = Vector(vel.x * scale, vel.y, vel.z * scale)
        }
    }
    
    companion object : Bouncy() {
        
        /**
         * Hay-bale preset: reduces fall damage by 80% with no bounce.
         */
        val CUSHION: Bouncy = Bouncy(bounceStrength = 0.0, fallDamageMultiplier = 0.2)
        
        internal fun computeBounceVelocity(
            fallDistance: Double,
            bounceStrength: Double,
            isLiving: Boolean,
            maxVelocity: Double
        ): Double {
            if (fallDistance <= 0.0 || bounceStrength <= 0.0)
                return 0.0
            val impactSpeed = sqrt(2.0 * 0.08 * fallDistance)
            val entityFactor = if (isLiving) 1.0 else 0.8
            return (impactSpeed * bounceStrength * entityFactor).coerceAtMost(maxVelocity)
        }
        
    }
    
}
