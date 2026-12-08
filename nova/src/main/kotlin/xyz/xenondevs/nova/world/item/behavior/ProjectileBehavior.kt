@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import org.bukkit.GameMode
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.entity.projectile.CustomProjectile
import xyz.xenondevs.nova.world.entity.projectile.ProjectileManager
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMeta
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMetaBuilder
import xyz.xenondevs.nova.world.entity.projectile.ProjectileType
import xyz.xenondevs.nova.world.entity.projectile.projectileMeta
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Implemented by [ItemBehavior]s that associate a [ProjectileMeta] with projectiles launched
 * from items carrying this behavior.
 *
 * [ProjectileManager] automatically queries this interface when projectiles are launched or
 * loaded from chunks so that custom display rendering, sounds, trails, and callbacks remain
 * active across chunk unloads and server restarts.
 */
interface ProjectileProvider : ItemBehavior {

    /**
     * Returns the [ProjectileMeta] for a projectile created from [itemStack], or `null` to skip
     * custom projectile handling for this stack.
     */
    fun getProjectileMeta(itemStack: ItemStack): ProjectileMeta?

}

/**
 * Defines custom behavior for a [ThrowableProjectile] item when launching projectiles.
 */
interface ThrowableProjectileLogic {

    /**
     * Whether [shooter] can currently launch a projectile from [itemStack].
     */
    fun canLaunch(shooter: LivingEntity, itemStack: ItemStack): Boolean = true

    /**
     * Called immediately after [shooter] launches [projectile] from [itemStack].
     */
    fun onLaunch(shooter: LivingEntity, itemStack: ItemStack, projectile: CustomProjectile) = Unit

    /**
     * Default vanilla-faithful throwable projectile logic.
     */
    object Vanilla : ThrowableProjectileLogic

}

/**
 * Creates a factory for [ThrowableProjectile] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * Pair with [Cooldown] to add a throw cooldown, and with [Damageable] when [consume] is `false` and [durabilityDamage] > 0.
 *
 * @param projectileType The native Minecraft projectile entity type to spawn.
 * @param baseSpeed Initial launch speed applied along the shooter's look direction. Defaults to `1.5`.
 * Used when `base_speed` is not specified in the config.
 * @param consume Whether launching consumes 1 item in non-creative mode. Defaults to `true`.
 * Used when `consume` is not specified in the config.
 * @param durabilityDamage Durability damage applied when [consume] is `false`. Defaults to `0`.
 * Used when `durability_damage` is not specified in the config.
 * @param logic Optional [ThrowableProjectileLogic] callbacks for custom launch gating and side effects.
 * @param meta Configuration for projectile presentation, physics, sounds, trails, and callbacks.
 */
fun ThrowableProjectile(
    projectileType: ProjectileType,
    baseSpeed: Double = 1.5,
    consume: Boolean = true,
    durabilityDamage: Int = 0,
    logic: ThrowableProjectileLogic = ThrowableProjectileLogic.Vanilla,
    meta: ProjectileMeta = ProjectileMeta()
) = ItemBehaviorFactory { _, cfg ->
    ThrowableProjectile(
        projectileType = projectileType,
        baseSpeed = cfg.entry(baseSpeed, "base_speed"),
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        logic = logic,
        meta = meta
    )
}

/**
 * Creates a factory for [ThrowableProjectile] behaviors with a DSL builder for custom projectile presentation,
 * physics, sounds, trails, and callbacks.
 */
fun ThrowableProjectile(
    projectileType: ProjectileType,
    baseSpeed: Double = 1.5,
    consume: Boolean = true,
    durabilityDamage: Int = 0,
    logic: ThrowableProjectileLogic = ThrowableProjectileLogic.Vanilla,
    configure: ProjectileMetaBuilder.() -> Unit
) = ThrowableProjectile(
    projectileType = projectileType,
    baseSpeed = baseSpeed,
    consume = consume,
    durabilityDamage = durabilityDamage,
    logic = logic,
    meta = projectileMeta(configure)
)

/**
 * A general-purpose [ItemBehavior] that launches a native Minecraft projectile of [projectileType]
 * on right-click and integrates it with [ProjectileManager] for custom visuals, physics overrides,
 * sounds, particle trails, and lifecycle callbacks.
 */
open class ThrowableProjectile(
    val projectileType: ProjectileType,
    baseSpeed: Provider<Double> = provider(1.5),
    consume: Provider<Boolean> = provider(true),
    durabilityDamage: Provider<Int> = provider(0),
    private val logic: ThrowableProjectileLogic = ThrowableProjectileLogic.Vanilla,
    val meta: ProjectileMeta = ProjectileMeta()
) : ProjectileProvider {

    /**
     * Initial launch speed applied along the shooter's look direction.
     */
    val baseSpeed: Double by baseSpeed

    /**
     * Whether launching consumes 1 item in non-creative mode.
     */
    val consume: Boolean by consume

    /**
     * Durability damage applied when [consume] is `false`.
     */
    val durabilityDamage: Int by durabilityDamage

    override fun getProjectileMeta(itemStack: ItemStack): ProjectileMeta = meta

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val shooter = ctx[ItemUse.SOURCE_LIVING_ENTITY] ?: return InteractionResult.Pass
        if (!logic.canLaunch(shooter, itemStack.clone()))
            return InteractionResult.Pass

        val eye = shooter.eyeLocation
        val direction = eye.direction.normalize()
        val spawnLoc = eye.clone().add(direction.clone().multiply(0.3))
        val velocity = direction.multiply(baseSpeed * meta.velocityMultiplier)

        val projectile = projectileType.spawn(
            location = spawnLoc,
            shooter = shooter,
            itemStack = itemStack.clone(),
            velocity = velocity
        )
        val custom = ProjectileManager.register(projectile, itemStack.clone(), meta, isLaunch = true)
        logic.onLaunch(shooter, itemStack.clone(), custom)

        val isCreative = shooter is Player && shooter.gameMode == GameMode.CREATIVE
        val action = when {
            isCreative -> ItemAction.None
            consume -> ItemAction.Consume()
            durabilityDamage > 0 -> ItemAction.Damage(durabilityDamage)
            else -> ItemAction.None
        }

        return InteractionResult.Success(swing = true, action = action)
    }

    override fun toString(itemStack: ItemStack): String =
        "ThrowableProjectile(type=$projectileType, baseSpeed=$baseSpeed, consume=$consume, durabilityDamage=$durabilityDamage)"

}
