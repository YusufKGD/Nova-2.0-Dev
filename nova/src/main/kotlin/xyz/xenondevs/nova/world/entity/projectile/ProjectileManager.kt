/*
 * Implemented for Nova 2.0 to manage custom projectile registration, persistence across chunk
 * reloads, tick-based physics and trail simulation, Loyalty return tracking, and lifecycle events.
 */
package xyz.xenondevs.nova.world.entity.projectile

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import net.minecraft.world.entity.UpdateInterval
import net.minecraft.world.entity.projectile.arrow.AbstractArrow as NmsAbstractArrow
import net.minecraft.world.entity.projectile.arrow.ThrownTrident as NmsThrownTrident
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Projectile
import org.bukkit.entity.ThrowableProjectile as BukkitThrowableProjectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitTask
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.event.unregisterPacketListener
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.util.unregisterEvents
import xyz.xenondevs.nova.world.item.behavior.ProjectileProvider
import xyz.xenondevs.nova.world.item.novaItem
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.sqrt

/**
 * Coordinates lifecycle, persistence, physics overrides, sync-interval tuning, trails, sounds,
 * and callback dispatch for all active [CustomProjectile] instances.
 */
object ProjectileManager : Listener {

    internal val PROJECTILE_ITEM_KEY = NamespacedKey("nova", "projectile_item")

    internal val projectiles = ConcurrentHashMap<Int, CustomProjectile>()
    private val lastIntervals = ConcurrentHashMap<Int, Int>()
    private var tickTask: BukkitTask? = null

    @InternalInit(stage = InternalInitStage.POST_WORLD)
    private fun init() {
        registerEvents()
        with(ProjectilePacketHandler) { registerPacketListener() }

        // Scan any already-loaded projectiles across loaded worlds
        for (world in Bukkit.getWorlds()) {
            for (entity in world.entities) {
                if (entity is Projectile) {
                    handleProjectileLoad(entity, launch = false)
                }
            }
        }

        tickTask = runTaskTimer(1L, 1L, ::tick)
    }

    @DisableFun
    private fun disable() {
        tickTask?.cancel()
        tickTask = null
        unregisterEvents()
        with(ProjectilePacketHandler) { unregisterPacketListener() }
        projectiles.clear()
        lastIntervals.clear()
    }

    /**
     * Looks up a tracked [CustomProjectile] by its entity ID, or `null` if untracked.
     */
    fun getByEntityId(entityId: Int): CustomProjectile? = projectiles[entityId]

    /**
     * Looks up a tracked [CustomProjectile] for [projectile], or `null` if untracked.
     */
    fun get(projectile: Projectile): CustomProjectile? = projectiles[projectile.entityId]

    /**
     * Registers [projectile] with [item] and [meta] for custom visuals, physics, sounds, trails,
     * and callbacks. Persists [item] into the entity's PDC so custom behavior survives chunk reloads.
     */
    fun register(
        projectile: Projectile,
        item: ItemStack,
        meta: ProjectileMeta,
        isLaunch: Boolean = true
    ): CustomProjectile {
        val clonedItem = item.clone()
        ensureItemPersisted(projectile, clonedItem)

        val customProjectile = CustomProjectile(projectile, clonedItem, meta)
        projectiles[projectile.entityId] = customProjectile
        applyInitialMeta(customProjectile, isLaunch)
        return customProjectile
    }

    /**
     * Stops tracking the projectile with [entityId] and invokes its [ProjectileEvents.onRemove] hook.
     */
    fun unregister(entityId: Int) {
        lastIntervals.remove(entityId)
        val removed = projectiles.remove(entityId) ?: return
        removed.meta.events.onRemove(removed)
    }

    internal fun extractItemFromProjectile(projectile: Projectile, readPdc: Boolean): ItemStack? {
        val nmsEntity = projectile.nmsEntity
        if (nmsEntity is NmsAbstractArrow) {
            val pickup = nmsEntity.pickupItemStackOrigin
            if (!pickup.isEmpty) {
                return pickup.asBukkitCopy()
            }
        }
        if (projectile is BukkitThrowableProjectile) {
            val stack = projectile.item
            if (!stack.isEmpty) {
                return stack
            }
        }
        if (readPdc) {
            val bytes = projectile.persistentDataContainer.get(PROJECTILE_ITEM_KEY, PersistentDataType.BYTE_ARRAY)
            if (bytes != null) {
                return runCatching { ItemStack.deserializeBytes(bytes) }.getOrNull()
            }
        }
        return null
    }

    internal fun ensureItemPersisted(projectile: Projectile, item: ItemStack) {
        val pdc = projectile.persistentDataContainer
        if (!pdc.has(PROJECTILE_ITEM_KEY, PersistentDataType.BYTE_ARRAY)) {
            runCatching {
                pdc.set(PROJECTILE_ITEM_KEY, PersistentDataType.BYTE_ARRAY, item.serializeAsBytes())
            }
        }
    }

    internal fun handleProjectileLoad(projectile: Projectile, launch: Boolean) {
        if (projectiles.containsKey(projectile.entityId))
            return

        val item = extractItemFromProjectile(projectile, readPdc = true) ?: return
        if (item.isEmpty)
            return

        val novaItem = item.novaItem ?: return
        val provider = novaItem.getBehaviorOrNull(ProjectileProvider::class.java) ?: return
        val meta = provider.getProjectileMeta(item) ?: return

        ensureItemPersisted(projectile, item)
        val customProjectile = CustomProjectile(projectile, item.clone(), meta)
        if (projectiles.putIfAbsent(projectile.entityId, customProjectile) == null) {
            applyInitialMeta(customProjectile, launch)
        }
    }

    private fun applyInitialMeta(custom: CustomProjectile, isLaunch: Boolean) {
        val projectile = custom.entity
        val meta = custom.meta

        meta.gravity?.let { projectile.setGravity(it) }

        if (projectile is AbstractArrow) {
            meta.damage?.let { projectile.damage = it }
            meta.pierceLevel?.let { projectile.pierceLevel = it }
            meta.pickupStatus?.let { projectile.pickupStatus = it }
        }

        if (isLaunch) {
            if (meta.velocityMultiplier != 1.0f) {
                projectile.velocity = projectile.velocity.multiply(meta.velocityMultiplier.toDouble())
            }
            meta.sounds?.launchSound?.play(projectile.location)
            meta.events.onLaunch(custom)
        }

        if (meta.display != null) {
            setSyncInterval(custom.entityId, projectile.nmsEntity, period = 1)
        }
    }

    private fun tick() {
        if (projectiles.isEmpty())
            return

        val iterator = projectiles.entries.iterator()
        while (iterator.hasNext()) {
            val [entityId, custom] = iterator.next()
            val projectile = custom.entity
            if (!projectile.isValid || projectile.isDead) {
                iterator.remove()
                lastIntervals.remove(entityId)
                custom.meta.events.onRemove(custom)
                continue
            }

            custom.ageTicks++
            val nmsEntity = projectile.nmsEntity
            val isArrow = nmsEntity is NmsAbstractArrow
            val inGround = isArrow && nmsEntity.isInGround

            // Detect Loyalty trident return start
            if (!custom.isReturning && nmsEntity is NmsThrownTrident && nmsEntity.clientSideReturnTridentTickCount > 0) {
                custom.isReturning = true
                custom.meta.sounds?.returnSound?.play(projectile.location)
                custom.meta.events.onReturn(custom)
            }

            // Apply custom in-flight physics overrides
            if (!inGround || custom.isReturning) {
                val meta = custom.meta
                var delta = nmsEntity.deltaMovement
                var modified = false

                if (!nmsEntity.isNoGravity && meta.gravityScale != 1.0f) {
                    val baseGravity = nmsEntity.gravity
                    if (baseGravity != 0.0) {
                        // Compensate for the vanilla gravity step and apply the configured scale
                        delta = delta.add(0.0, baseGravity * (1.0 - meta.gravityScale), 0.0)
                        modified = true
                    }
                }

                val dragFactor = if (nmsEntity.isInWater) meta.waterDragMultiplier else meta.acceleration
                if (dragFactor != 1.0f) {
                    delta = delta.scale(dragFactor.toDouble())
                    modified = true
                }

                val maxSpeed = meta.maxSpeed
                if (maxSpeed != null && maxSpeed > 0.0) {
                    val speedSq = delta.lengthSqr()
                    if (speedSq > maxSpeed * maxSpeed) {
                        delta = delta.scale(maxSpeed / sqrt(speedSq))
                        modified = true
                    }
                }

                if (modified) {
                    nmsEntity.deltaMovement = delta
                    nmsEntity.needsSync = true
                }
            }

            // Keep ItemDisplay packets smooth in flight (1 tick) and relax when resting in a block (20 ticks)
            if (custom.meta.display != null) {
                val hasLoyalty = custom.item.getEnchantmentLevel(Enchantment.LOYALTY) > 0
                val needsFastSync = !isArrow || hasLoyalty || !inGround
                setSyncInterval(entityId, nmsEntity, if (needsFastSync) 1 else 20)
            }

            // Spawn configured trail particles
            val trail = custom.meta.trail
            if (trail != null && (!trail.onlyInFlight || !inGround)) {
                val interval = trail.intervalTicks.coerceAtLeast(1)
                if (custom.ageTicks % interval == 0) {
                    val loc = projectile.location
                    val world = loc.world
                    if (world != null) {
                        val particle = if (nmsEntity.isInWater && trail.waterBubbles && custom.meta.spawnWaterBubbles) {
                            Particle.BUBBLE
                        } else {
                            trail.particle
                        }
                        world.spawnParticle(
                            particle,
                            loc,
                            trail.count,
                            trail.offset.x(),
                            trail.offset.y(),
                            trail.offset.z(),
                            trail.extra
                        )
                    }
                }
            }

            custom.meta.events.onTick(custom)
        }
    }

    private fun setSyncInterval(entityId: Int, nmsEntity: net.minecraft.world.entity.Entity, period: Int) {
        val previous = lastIntervals[entityId]
        if (previous == period)
            return

        @Suppress("UNNECESSARY_SAFE_CALL") // Moonrise's tracked entity can be null before chunk tracking begins
        val serverEntity = nmsEntity.`moonrise$getTrackedEntity`()?.serverEntity ?: return
        serverEntity.updateInterval = UpdateInterval.periodic(period)
        lastIntervals[entityId] = period
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleProjectileLaunch(event: ProjectileLaunchEvent) {
        handleProjectileLoad(event.entity, launch = true)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleEntityAddToWorld(event: EntityAddToWorldEvent) {
        val projectile = event.entity as? Projectile ?: return
        handleProjectileLoad(projectile, launch = false)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleEntityRemoveFromWorld(event: EntityRemoveFromWorldEvent) {
        val projectile = event.entity as? Projectile ?: return
        if (projectiles.containsKey(projectile.entityId)) {
            unregister(projectile.entityId)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleWorldUnload(event: WorldUnloadEvent) {
        val world = event.world
        val toRemove = projectiles.entries
            .filter { it.value.entity.world == world }
            .map { it.key }
        for (entityId in toRemove) {
            unregister(entityId)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleProjectileHit(event: ProjectileHitEvent) {
        val projectile = event.entity
        val custom = projectiles[projectile.entityId] ?: return
        val meta = custom.meta

        val hitBlock = event.hitBlock
        if (hitBlock != null) {
            meta.sounds?.hitBlockSound?.play(projectile.location)
            meta.events.onHitBlock(custom, hitBlock, event.hitBlockFace, event)
        }

        val hitEntity = event.hitEntity
        if (hitEntity != null) {
            meta.sounds?.hitEntitySound?.play(projectile.location)
            meta.events.onHitEntity(custom, hitEntity, event)
        }

        if (meta.removeOnHit && projectile.isValid) {
            projectile.remove()
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handlePickupArrow(event: PlayerPickupArrowEvent) {
        val custom = projectiles[event.arrow.entityId] ?: return
        custom.meta.sounds?.pickupSound?.play(event.arrow.location)
        custom.meta.events.onPickup(custom, event.player, event)
    }

}
