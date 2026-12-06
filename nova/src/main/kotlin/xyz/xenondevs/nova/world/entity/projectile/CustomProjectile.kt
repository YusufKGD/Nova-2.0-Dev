/*
 * Inspired by and partially ported from CraftEngine's projectile architecture (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Adapted and extended for Nova 2.0 with native Paper 26.3 APIs, typed callbacks,
 * and Kotlin DSL builders.
 */
package xyz.xenondevs.nova.world.entity.projectile

import net.kyori.adventure.key.Key
import net.minecraft.world.entity.projectile.arrow.ThrownTrident
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Display
import org.bukkit.entity.Egg
import org.bukkit.entity.EnderPearl
import org.bukkit.entity.Entity
import org.bukkit.entity.Firework
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.LargeFireball
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.SmallFireball
import org.bukkit.entity.Snowball
import org.bukkit.entity.SpectralArrow
import org.bukkit.entity.Arrow
import org.bukkit.entity.ThrownExpBottle
import org.bukkit.entity.Trident
import org.bukkit.entity.WindCharge
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.player.PlayerPickupArrowEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.projectiles.ProjectileSource
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Quaternionfc
import org.joml.Vector3d
import org.joml.Vector3dc
import org.joml.Vector3f
import org.joml.Vector3fc
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.unwrap

/**
 * Supported native Minecraft projectile entity types that can be spawned and customized
 * through Nova's projectile engine.
 */
enum class ProjectileType {
    TRIDENT,
    ARROW,
    SPECTRAL_ARROW,
    SNOWBALL,
    EGG,
    ENDER_PEARL,
    EXPERIENCE_BOTTLE,
    SMALL_FIREBALL,
    LARGE_FIREBALL,
    WIND_CHARGE,
    FIREWORK;
    
    /**
     * Spawns a native Minecraft [Projectile] of this type at [location] with the given [shooter],
     * [velocity], and associated [itemStack].
     */
    fun spawn(
        location: Location,
        shooter: ProjectileSource?,
        itemStack: ItemStack,
        velocity: Vector? = null,
        isCritical: Boolean = false
    ): Projectile {
        val world = requireNotNull(location.world) { "Spawn location must have a world" }
        val projectile: Projectile = when (this) {
            TRIDENT -> world.spawn(location, Trident::class.java) { trident ->
                trident.shooter = shooter
                val nmsTrident = trident.nmsEntity as ThrownTrident
                val nmsStack = itemStack.unwrap().copyWithCount(1)
                nmsTrident.setPickupItemStack(nmsStack)
                trident.isCritical = isCritical
                trident.loyaltyLevel = itemStack.getEnchantmentLevel(Enchantment.LOYALTY)
            }
            
            ARROW -> world.spawn(location, Arrow::class.java) { arrow ->
                arrow.shooter = shooter
                arrow.isCritical = isCritical
                arrow.itemStack = itemStack.clone().apply { amount = 1 }
            }
            
            SPECTRAL_ARROW -> world.spawn(location, SpectralArrow::class.java) { arrow ->
                arrow.shooter = shooter
                arrow.isCritical = isCritical
                arrow.itemStack = itemStack.clone().apply { amount = 1 }
            }
            
            SNOWBALL -> world.spawn(location, Snowball::class.java) { snowball ->
                snowball.shooter = shooter
                snowball.item = itemStack.clone().apply { amount = 1 }
            }
            
            EGG -> world.spawn(location, Egg::class.java) { egg ->
                egg.shooter = shooter
                egg.item = itemStack.clone().apply { amount = 1 }
            }
            
            ENDER_PEARL -> world.spawn(location, EnderPearl::class.java) { pearl ->
                pearl.shooter = shooter
                pearl.item = itemStack.clone().apply { amount = 1 }
            }
            
            EXPERIENCE_BOTTLE -> world.spawn(location, ThrownExpBottle::class.java) { bottle ->
                bottle.shooter = shooter
                bottle.item = itemStack.clone().apply { amount = 1 }
            }
            
            SMALL_FIREBALL -> world.spawn(location, SmallFireball::class.java) { fireball ->
                fireball.shooter = shooter
                fireball.displayItem = itemStack.clone().apply { amount = 1 }
            }
            
            LARGE_FIREBALL -> world.spawn(location, LargeFireball::class.java) { fireball ->
                fireball.shooter = shooter
                fireball.displayItem = itemStack.clone().apply { amount = 1 }
            }
            
            WIND_CHARGE -> world.spawn(location, WindCharge::class.java) { charge ->
                charge.shooter = shooter
            }
            
            FIREWORK -> world.spawn(location, Firework::class.java) { firework ->
                firework.shooter = shooter
                val meta = itemStack.itemMeta
                if (meta is org.bukkit.inventory.meta.FireworkMeta) {
                    firework.fireworkMeta = meta
                }
            }
        }
        
        if (velocity != null) {
            projectile.velocity = velocity
        }
        return projectile
    }
    
}

/**
 * Sound playback configuration for projectile lifecycle events.
 */
data class ProjectileSound(
    val sound: Key,
    val volume: Float = 1.0f,
    val pitch: Float = 1.0f,
    val category: SoundCategory = SoundCategory.NEUTRAL
) {
    
    constructor(
        sound: String,
        volume: Float = 1.0f,
        pitch: Float = 1.0f,
        category: SoundCategory = SoundCategory.NEUTRAL
    ) : this(Key.key(sound), volume, pitch, category)
    
    fun play(location: Location) {
        location.world?.playSound(location, sound.asString(), category, volume, pitch)
    }
    
}

/**
 * Collection of optional custom sounds for a projectile's lifecycle.
 */
data class ProjectileSounds(
    val launchSound: ProjectileSound? = null,
    val hitEntitySound: ProjectileSound? = null,
    val hitBlockSound: ProjectileSound? = null,
    val returnSound: ProjectileSound? = null,
    val pickupSound: ProjectileSound? = null,
    val silenceVanillaSounds: Boolean = false
)

/**
 * Particle trail configuration for a tracked custom projectile.
 */
data class ProjectileTrail(
    val particle: Particle,
    val count: Int = 1,
    val offset: Vector3dc = Vector3d(0.0, 0.0, 0.0),
    val extra: Double = 0.0,
    val intervalTicks: Int = 1,
    val onlyInFlight: Boolean = true,
    val waterBubbles: Boolean = true
)

/**
 * Visual presentation configuration for a custom projectile rendered client-side via `ItemDisplay` packet replacement.
 *
 * The server-side projectile remains the authoritative Minecraft entity for physics, collision, damage,
 * enchantments (such as Loyalty and Channeling), and persistence.
 *
 * @param item The item stack to render in the client-side `ItemDisplay`. When `null`, uses the projectile's own item stack.
 * @param displayTransform The [ItemDisplay.ItemDisplayTransform] applied to the item model.
 * @param billboard The [Display.Billboard] constraint of the display entity.
 * @param translation Local translation offset applied to the display entity.
 * @param scale Scale vector applied to the display entity.
 * @param leftRotation Left rotation quaternion applied to the display entity.
 * @param rightRotation Right rotation quaternion applied to the display entity.
 * @param interpolationDuration Client-side interpolation duration in ticks for smooth movement/rotation.
 * @param inheritVisualComponents Whether enchantments, enchantment glint override, and armor trims are copied from the projectile's item.
 * @param viewerItemResolver Optional per-viewer item resolver allowing viewer-specific projectile appearances.
 */
data class ProjectileDisplay(
    val item: (() -> ItemStack)? = null,
    val displayTransform: ItemDisplay.ItemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE,
    val billboard: Display.Billboard = Display.Billboard.FIXED,
    val translation: Vector3fc = Vector3f(0f, 0f, 0f),
    val scale: Vector3fc = Vector3f(1f, 1f, 1f),
    val leftRotation: Quaternionfc = Quaternionf(),
    val rightRotation: Quaternionfc = Quaternionf(),
    val interpolationDuration: Int = 1,
    val viewRange: Float = 1.5f,
    val inheritVisualComponents: Boolean = true,
    val viewerItemResolver: ((viewer: Player, baseItem: ItemStack) -> ItemStack)? = null
) {
    
    companion object {
        
        /**
         * Default display configuration tuned for trident-style 3D models (oriented tip-forward
         * along the projectile flight axis).
         *
         * Defaults to neutral `scale = (1, 1, 1)` for 1:1 Minecraft-scale models (31 model units
         * long like vanilla's `TridentModel`). For half-scale in-hand models that use
         * `thirdperson_righthand.scale = [2, 2, 2]`, pass `scale = Vector3f(2f, 2f, 2f)` to match
         * vanilla thrown trident size.
         */
        fun trident(
            item: (() -> ItemStack)? = null,
            scale: Vector3fc = Vector3f(1f, 1f, 1f),
            translation: Vector3fc = Vector3f(0f, 0f, 0f),
            leftRotation: Quaternionfc = Quaternionf(1f, 1f, 1f, 1f).normalize(),
            displayTransform: ItemDisplay.ItemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE,
            viewRange: Float = 1.5f
        ): ProjectileDisplay = ProjectileDisplay(
            item = item,
            displayTransform = displayTransform,
            billboard = Display.Billboard.FIXED,
            translation = translation,
            scale = scale,
            leftRotation = leftRotation,
            viewRange = viewRange
        )
        
        /**
         * Creates a bootstrap-safe display configuration that lazily resolves a [RegistryEntry.Paper] of [ItemType].
         */
        fun ofItem(
            itemEntry: RegistryEntry.Paper<ItemType>,
            displayTransform: ItemDisplay.ItemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE,
            billboard: Display.Billboard = Display.Billboard.FIXED,
            translation: Vector3fc = Vector3f(0f, 0f, 0f),
            scale: Vector3fc = Vector3f(1f, 1f, 1f),
            leftRotation: Quaternionfc = Quaternionf()
        ): ProjectileDisplay = ProjectileDisplay(
            item = { itemEntry.get().createItemStack() },
            displayTransform = displayTransform,
            billboard = billboard,
            translation = translation,
            scale = scale,
            leftRotation = leftRotation
        )
        
        /**
         * Creates a display configuration that renders a specific [ItemType].
         */
        fun ofItemType(
            itemType: ItemType,
            displayTransform: ItemDisplay.ItemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE,
            billboard: Display.Billboard = Display.Billboard.FIXED,
            translation: Vector3fc = Vector3f(0f, 0f, 0f),
            scale: Vector3fc = Vector3f(1f, 1f, 1f),
            leftRotation: Quaternionfc = Quaternionf()
        ): ProjectileDisplay = ProjectileDisplay(
            item = itemType::createItemStack,
            displayTransform = displayTransform,
            billboard = billboard,
            translation = translation,
            scale = scale,
            leftRotation = leftRotation
        )
        
    }
    
}

/**
 * Lifecycle callbacks for a tracked [CustomProjectile].
 */
data class ProjectileEvents(
    val onLaunch: (CustomProjectile) -> Unit = {},
    val onTick: (CustomProjectile) -> Unit = {},
    val onHitEntity: (CustomProjectile, Entity, ProjectileHitEvent) -> Unit = { _, _, _ -> },
    val onHitBlock: (CustomProjectile, Block, BlockFace?, ProjectileHitEvent) -> Unit = { _, _, _, _ -> },
    val onReturn: (CustomProjectile) -> Unit = {},
    val onPickup: (CustomProjectile, Player, PlayerPickupArrowEvent) -> Unit = { _, _, _ -> },
    val onRemove: (CustomProjectile) -> Unit = {}
) {
    
    companion object {
        val EMPTY = ProjectileEvents()
    }
    
}

/**
 * DSL builder for [ProjectileEvents].
 */
class ProjectileEventsBuilder {
    
    private var onLaunch: (CustomProjectile) -> Unit = {}
    private var onTick: (CustomProjectile) -> Unit = {}
    private var onHitEntity: (CustomProjectile, Entity, ProjectileHitEvent) -> Unit = { _, _, _ -> }
    private var onHitBlock: (CustomProjectile, Block, BlockFace?, ProjectileHitEvent) -> Unit = { _, _, _, _ -> }
    private var onReturn: (CustomProjectile) -> Unit = {}
    private var onPickup: (CustomProjectile, Player, PlayerPickupArrowEvent) -> Unit = { _, _, _ -> }
    private var onRemove: (CustomProjectile) -> Unit = {}
    
    fun onLaunch(handler: (CustomProjectile) -> Unit) {
        onLaunch = handler
    }
    
    fun onTick(handler: (CustomProjectile) -> Unit) {
        onTick = handler
    }
    
    fun onHitEntity(handler: (CustomProjectile, Entity, ProjectileHitEvent) -> Unit) {
        onHitEntity = handler
    }
    
    fun onHitBlock(handler: (CustomProjectile, Block, BlockFace?, ProjectileHitEvent) -> Unit) {
        onHitBlock = handler
    }
    
    fun onReturn(handler: (CustomProjectile) -> Unit) {
        onReturn = handler
    }
    
    fun onPickup(handler: (CustomProjectile, Player, PlayerPickupArrowEvent) -> Unit) {
        onPickup = handler
    }
    
    fun onRemove(handler: (CustomProjectile) -> Unit) {
        onRemove = handler
    }
    
    fun build(): ProjectileEvents = ProjectileEvents(
        onLaunch = onLaunch,
        onTick = onTick,
        onHitEntity = onHitEntity,
        onHitBlock = onHitBlock,
        onReturn = onReturn,
        onPickup = onPickup,
        onRemove = onRemove
    )
    
}

/**
 * Complete behavioral, physical, audio, and visual specification for a custom projectile.
 *
 * All physics multipliers default to `1.0f` (`null` for overrides), preserving exact vanilla
 * Minecraft projectile behavior (e.g., trident launch speed `2.5` blocks/tick, gravity `0.05`,
 * air/water inertia `0.99`) while allowing per-item customization of speed, gravity, acceleration,
 * water drag, and maximum speed.
 *
 * @param display Optional client-side `ItemDisplay` appearance override.
 * @param gravity Overrides `Entity.setGravity` when non-null; `null` keeps vanilla behavior.
 * @param gravityScale Scales effective gravity per tick while in flight (`1.0f` = vanilla, `0.5f` = half gravity, `2.0f` = double).
 * @param velocityMultiplier Scales initial launch velocity (`1.0f` = vanilla).
 * @param acceleration Additional per-tick velocity multiplier while in air (`1.0f` = vanilla drag, `> 1.0f` accelerates, `< 1.0f` slows faster).
 * @param waterDragMultiplier Additional per-tick velocity multiplier while submerged in water (`1.0f` = vanilla water inertia).
 * @param maxSpeed Optional speed cap in blocks/tick applied after [acceleration] / [waterDragMultiplier].
 */
data class ProjectileMeta(
    val display: ProjectileDisplay? = null,
    val gravity: Boolean? = null,
    val gravityScale: Float = 1.0f,
    val velocityMultiplier: Float = 1.0f,
    val acceleration: Float = 1.0f,
    val waterDragMultiplier: Float = 1.0f,
    val maxSpeed: Double? = null,
    val damage: Double? = null,
    val pierceLevel: Int? = null,
    val removeOnHit: Boolean = false,
    val pickupStatus: AbstractArrow.PickupStatus? = null,
    val sounds: ProjectileSounds? = null,
    val trail: ProjectileTrail? = null,
    val spawnWaterBubbles: Boolean = true,
    val events: ProjectileEvents = ProjectileEvents.EMPTY
)

/**
 * DSL builder for [ProjectileMeta].
 */
class ProjectileMetaBuilder {
    
    var display: ProjectileDisplay? = null
    var gravity: Boolean? = null
    var gravityScale: Float = 1.0f
    var velocityMultiplier: Float = 1.0f
    var acceleration: Float = 1.0f
    var waterDragMultiplier: Float = 1.0f
    var maxSpeed: Double? = null
    var damage: Double? = null
    var pierceLevel: Int? = null
    var removeOnHit: Boolean = false
    var pickupStatus: AbstractArrow.PickupStatus? = null
    var sounds: ProjectileSounds? = null
    var trail: ProjectileTrail? = null
    var spawnWaterBubbles: Boolean = true
    private var events: ProjectileEvents = ProjectileEvents.EMPTY
    
    fun events(configure: ProjectileEventsBuilder.() -> Unit) {
        events = ProjectileEventsBuilder().apply(configure).build()
    }
    
    fun build(): ProjectileMeta = ProjectileMeta(
        display = display,
        gravity = gravity,
        gravityScale = gravityScale,
        velocityMultiplier = velocityMultiplier,
        acceleration = acceleration,
        waterDragMultiplier = waterDragMultiplier,
        maxSpeed = maxSpeed,
        damage = damage,
        pierceLevel = pierceLevel,
        removeOnHit = removeOnHit,
        pickupStatus = pickupStatus,
        sounds = sounds,
        trail = trail,
        spawnWaterBubbles = spawnWaterBubbles,
        events = events
    )
    
}

/**
 * Builds a [ProjectileMeta] using the Kotlin DSL.
 */
fun projectileMeta(configure: ProjectileMetaBuilder.() -> Unit): ProjectileMeta =
    ProjectileMetaBuilder().apply(configure).build()

/**
 * Represents a live, server-authoritative custom projectile entity tracked by [ProjectileManager].
 */
class CustomProjectile internal constructor(
    val entity: Projectile,
    val item: ItemStack,
    val meta: ProjectileMeta
) {
    
    val entityId: Int = entity.entityId
    
    /**
     * Whether this projectile (typically a Loyalty trident) has started returning to its owner.
     */
    var isReturning: Boolean = false
        internal set
    
    /**
     * Number of server ticks elapsed while tracked by [ProjectileManager].
     */
    var ageTicks: Int = 0
        internal set
    
}
