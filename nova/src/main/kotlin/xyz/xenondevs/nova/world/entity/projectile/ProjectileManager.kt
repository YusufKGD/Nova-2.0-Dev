/*
 * Ported and adapted from CraftEngine's BukkitProjectileManager and PaperProjectileEventListener (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native Paper 26.3 UpdateInterval integration,
 * typed lifecycle callbacks, Loyalty return detection, and custom particle trails.
 */
package xyz.xenondevs.nova.world.entity.projectile

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent
import net.minecraft.world.entity.UpdateInterval
import net.minecraft.world.entity.projectile.arrow.AbstractArrow as NmsAbstractArrow
import net.minecraft.world.entity.projectile.arrow.ThrownTrident
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Firework
import org.bukkit.entity.Projectile
import org.bukkit.entity.SizedFireball
import org.bukkit.entity.ThrowableProjectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityPortalEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import xyz.xenondevs.nova.LOGGER
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.world.item.behavior.ProjectileProvider
import xyz.xenondevs.nova.world.item.novaItem
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages the lifecycle, tracking, simulation tweaks, persistence, and callbacks of all active
 * [CustomProjectile]s in Nova.
 */
object ProjectileManager : Listener {
    
    internal val PROJECTILE_ITEM_KEY = NamespacedKey("nova", "projectile_item")
    
    // Accessed from both the server main thread and Netty I/O threads by ProjectilePacketHandler
    internal val projectiles = ConcurrentHashMap<Int, CustomProjectile>()
    private val lastIntervals = ConcurrentHashMap<Int, Boolean>()
    
    @InternalInit(stage = POST_WORLD)
    private fun init() {
        registerEvents()
        for (world in Bukkit.getWorlds()) {
            for (entity in world.entities) {
                if (entity is Projectile) {
                    handleProjectileLoad(entity, launch = false)
                }
            }
        }
        runTaskTimer(0, 1, ::tickProjectiles)
    }
    
    @DisableFun
    private fun disable() {
        projectiles.clear()
        lastIntervals.clear()
    }
    
    /**
     * Gets the tracked [CustomProjectile] for the given [entityId], or `null` if untracked.
     */
    fun getByEntityId(entityId: Int): CustomProjectile? = projectiles[entityId]
    
    /**
     * Gets the tracked [CustomProjectile] for the given [projectile], or `null` if untracked.
     */
    fun get(projectile: Projectile): CustomProjectile? = projectiles[projectile.entityId]
    
    /**
     * Explicitly registers a [projectile] with its source [item] and custom [meta].
     *
     * Use this when spawning projectiles programmatically outside of a [ProjectileProvider] item behavior.
     */
    fun register(
        projectile: Projectile,
        item: ItemStack,
        meta: ProjectileMeta,
        isLaunch: Boolean = true
    ): CustomProjectile {
        ensureItemPersisted(projectile, item)
        val customProjectile = CustomProjectile(projectile, item.clone(), meta)
        projectiles[projectile.entityId] = customProjectile
        applyMetaOnLoad(customProjectile, isLaunch)
        return customProjectile
    }
    
    /**
     * Unregisters a tracked projectile by [entityId].
     */
    fun unregister(entityId: Int) {
        val removed = projectiles.remove(entityId)
        lastIntervals.remove(entityId)
        if (removed != null) {
            runSafely("onRemove", removed) { removed.meta.events.onRemove(removed) }
        }
    }
    
    internal fun extractItemFromProjectile(projectile: Projectile, readPdc: Boolean): ItemStack? {
        when (projectile) {
            is ThrowableProjectile -> return projectile.item
            is AbstractArrow -> {
                val nmsArrow = projectile.nmsEntity as NmsAbstractArrow
                val pickup = nmsArrow.pickupItemStackOrigin
                if (!pickup.isEmpty) return pickup.asBukkitCopy()
            }
            is Firework -> return projectile.item
            is SizedFireball -> return projectile.displayItem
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
        if (extractItemFromProjectile(projectile, readPdc = false) == null) {
            projectile.persistentDataContainer.set(
                PROJECTILE_ITEM_KEY,
                PersistentDataType.BYTE_ARRAY,
                item.serializeAsBytes()
            )
        }
    }
    
    internal fun handleProjectileLoad(projectile: Projectile, launch: Boolean) {
        if (projectiles.containsKey(projectile.entityId))
            return
        
        val item = extractItemFromProjectile(projectile, readPdc = true)
            ?: return
        if (item.isEmpty)
            return
        
        val novaItem = item.novaItem ?: return
        val provider = novaItem.getBehaviorOrNull(ProjectileProvider::class.java) ?: return
        val meta = provider.getProjectileMeta(item) ?: return
        
        val customProjectile = CustomProjectile(projectile, item, meta)
        projectiles[projectile.entityId] = customProjectile
        applyMetaOnLoad(customProjectile, launch)
    }
    
    private fun applyMetaOnLoad(custom: CustomProjectile, launch: Boolean) {
        val projectile = custom.entity
        val meta = custom.meta
        
        meta.gravity?.let(projectile::setGravity)
        if (launch && meta.velocityMultiplier != 1.0f) {
            projectile.velocity = projectile.velocity.multiply(meta.velocityMultiplier)
        }
        if (projectile is AbstractArrow) {
            meta.damage?.let(projectile::setDamage)
            meta.pierceLevel?.let { projectile.pierceLevel = it.coerceIn(0, 127) }
            meta.pickupStatus?.let { projectile.pickupStatus = it }
        }
        
        val sounds = meta.sounds
        if (sounds != null) {
            if (sounds.silenceVanillaSounds) {
                projectile.isSilent = true
            }
            if (launch) {
                sounds.launchSound?.play(projectile.location)
            }
        }
        
        if (launch) {
            runSafely("onLaunch", custom) { meta.events.onLaunch(custom) }
        }
    }
    
    private fun tickProjectiles() {
        val iterator = projectiles.entries.iterator()
        while (iterator.hasNext()) {
            val [entityId, custom] = iterator.next()
            val projectile = custom.entity
            if (!projectile.isValid) {
                iterator.remove()
                lastIntervals.remove(entityId)
                runSafely("onRemove", custom) { custom.meta.events.onRemove(custom) }
                continue
            }
            
            custom.ageTicks++
            val nmsEntity = projectile.nmsEntity
            val isArrow = nmsEntity is NmsAbstractArrow
            val inGround = isArrow && nmsEntity.isInGround
            
            // Detect Loyalty trident starting to return to its owner
            if (nmsEntity is ThrownTrident && !custom.isReturning && nmsEntity.clientSideReturnTridentTickCount > 0) {
                custom.isReturning = true
                custom.meta.sounds?.returnSound?.play(projectile.location)
                runSafely("onReturn", custom) { custom.meta.events.onReturn(custom) }
            }
            
            // Apply optional custom flight physics (all default to 1.0 / null for exact vanilla behavior).
            // Skip tick 1 because tickProjectiles runs before Entity.tick() (which applies the first physics step).
            if (custom.ageTicks > 1 && !inGround && !custom.isReturning) {
                val meta = custom.meta
                var delta = nmsEntity.deltaMovement
                var modified = false
                
                if (meta.gravityScale != 1.0f && projectile.hasGravity()) {
                    val baseGravity = nmsEntity.gravity
                    if (baseGravity > 0.0) {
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
                        delta = delta.scale(maxSpeed / kotlin.math.sqrt(speedSq))
                        modified = true
                    }
                }
                
                if (modified) {
                    nmsEntity.deltaMovement = delta
                }
            }
            
            // Tune ServerEntity update interval so ItemDisplay-backed projectiles interpolate smoothly every tick
            if (custom.meta.display != null) {
                val hasLoyalty = custom.item.getEnchantmentLevel(Enchantment.LOYALTY) > 0
                val needsFastSync = !isArrow || hasLoyalty || !inGround
                updateTrackingInterval(nmsEntity, entityId, needsFastSync)
                
                if (custom.meta.spawnWaterBubbles && nmsEntity.isInWater && (!isArrow || !inGround || hasLoyalty)) {
                    projectile.world.spawnParticle(Particle.BUBBLE, projectile.location, 3, 0.1, 0.1, 0.1, 0.0)
                }
            }
            
            // Custom particle trail
            val trail = custom.meta.trail
            if (trail != null && (!trail.onlyInFlight || !inGround) && custom.ageTicks % trail.intervalTicks.coerceAtLeast(1) == 0) {
                projectile.world.spawnParticle(
                    trail.particle,
                    projectile.location,
                    trail.count,
                    trail.offset.x(),
                    trail.offset.y(),
                    trail.offset.z(),
                    trail.extra
                )
            }
            
            runSafely("onTick", custom) { custom.meta.events.onTick(custom) }
        }
    }
    
    private fun updateTrackingInterval(nmsEntity: net.minecraft.world.entity.Entity, entityId: Int, fastSync: Boolean) {
        val previous = lastIntervals[entityId]
        if (previous == fastSync)
            return
        @Suppress("UNNECESSARY_SAFE_CALL")
        val serverEntity = nmsEntity.`moonrise$getTrackedEntity`()?.serverEntity ?: return
        serverEntity.updateInterval = if (fastSync) UpdateInterval.periodic(1) else UpdateInterval.NEVER
        lastIntervals[entityId] = fastSync
    }
    
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    private fun onPlayerLaunchProjectile(event: PlayerLaunchProjectileEvent) {
        ensureItemPersisted(event.projectile, event.itemStack)
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun onProjectileLaunch(event: ProjectileLaunchEvent) {
        handleProjectileLoad(event.entity, launch = true)
    }
    
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    private fun onEntityAdd(event: EntityAddToWorldEvent) {
        val projectile = event.entity as? Projectile ?: return
        handleProjectileLoad(projectile, launch = false)
        val custom = projectiles[projectile.entityId] ?: return
        if (custom.meta.display != null) {
            updateTrackingInterval(projectile.nmsEntity, projectile.entityId, fastSync = true)
        }
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun onEntitiesLoad(event: EntitiesLoadEvent) {
        for (entity in event.entities) {
            if (entity is Projectile) {
                handleProjectileLoad(entity, launch = false)
            }
        }
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun onEntityRemove(event: EntityRemoveFromWorldEvent) {
        if (event.entity is Projectile) {
            unregister(event.entity.entityId)
        }
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun onEntityPortal(event: EntityPortalEvent) {
        if (event.entity is Projectile) {
            unregister(event.entity.entityId)
        }
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun onWorldUnload(event: WorldUnloadEvent) {
        val world = event.world
        val toRemove = projectiles.entries
            .filter { [_, custom] -> custom.entity.world == world }
            .map { [id, _] -> id }
        toRemove.forEach(::unregister)
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun onProjectileHit(event: ProjectileHitEvent) {
        val projectile = event.entity
        val custom = projectiles[projectile.entityId] ?: return
        val meta = custom.meta
        
        val hitBlock = event.hitBlock
        if (hitBlock != null) {
            meta.sounds?.hitBlockSound?.play(projectile.location)
            runSafely("onHitBlock", custom) { meta.events.onHitBlock(custom, hitBlock, event.hitBlockFace, event) }
        }
        
        val hitEntity = event.hitEntity
        if (hitEntity != null) {
            meta.sounds?.hitEntitySound?.play(projectile.location)
            runSafely("onHitEntity", custom) { meta.events.onHitEntity(custom, hitEntity, event) }
        }
        
        if (meta.removeOnHit && projectile.isValid) {
            projectile.remove()
        }
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun onPlayerPickupArrow(event: PlayerPickupArrowEvent) {
        val custom = projectiles[event.arrow.entityId] ?: return
        custom.meta.sounds?.pickupSound?.play(event.player.location)
        runSafely("onPickup", custom) { custom.meta.events.onPickup(custom, event.player, event) }
    }
    
    private inline fun runSafely(name: String, custom: CustomProjectile, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            LOGGER.error("Failed to run projectile callback '$name' for entity ${custom.entityId}", t)
        }
    }
    
}
