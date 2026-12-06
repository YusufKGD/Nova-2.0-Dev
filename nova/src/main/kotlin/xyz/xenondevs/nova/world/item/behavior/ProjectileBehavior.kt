package xyz.xenondevs.nova.world.item.behavior

import org.bukkit.GameMode
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.world.InteractionResult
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
 * A general-purpose [ItemBehavior] that launches a native Minecraft projectile of [projectileType]
 * on right-click and integrates it with [ProjectileManager] for custom visuals, physics overrides,
 * sounds, particle trails, and lifecycle callbacks.
 *
 * @param projectileType The native Minecraft projectile entity type to spawn.
 * @param meta Configuration for projectile presentation, physics, sounds, trails, and callbacks.
 * @param baseSpeed Initial launch speed applied along the shooter's look direction.
 * @param consume Whether using the item consumes 1 item in non-creative mode.
 * @param cooldownTicks Optional cooldown in ticks applied to the player after launching.
 * @param canLaunch Optional predicate controlling whether [LivingEntity] can currently launch.
 */
open class ThrowableProjectile(
    val projectileType: ProjectileType,
    val meta: ProjectileMeta = ProjectileMeta(),
    val baseSpeed: Double = 1.5,
    val consume: Boolean = true,
    val cooldownTicks: Int = 0,
    val canLaunch: (LivingEntity, ItemStack) -> Boolean = { _, _ -> true }
) : ProjectileProvider {
    
    constructor(
        projectileType: ProjectileType,
        baseSpeed: Double = 1.5,
        consume: Boolean = true,
        cooldownTicks: Int = 0,
        canLaunch: (LivingEntity, ItemStack) -> Boolean = { _, _ -> true },
        configure: ProjectileMetaBuilder.() -> Unit
    ) : this(
        projectileType = projectileType,
        meta = projectileMeta(configure),
        baseSpeed = baseSpeed,
        consume = consume,
        cooldownTicks = cooldownTicks,
        canLaunch = canLaunch
    )
    
    override fun getProjectileMeta(itemStack: ItemStack): ProjectileMeta = meta
    
    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val shooter = ctx[ItemUse.SOURCE_LIVING_ENTITY] ?: return InteractionResult.Pass
        if (!canLaunch(shooter, itemStack.clone()))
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
        ProjectileManager.register(projectile, itemStack.clone(), meta, isLaunch = true)
        
        if (cooldownTicks > 0 && shooter is Player) {
            shooter.setCooldown(itemStack, cooldownTicks)
        }
        
        val action = if (consume && (shooter !is Player || shooter.gameMode != GameMode.CREATIVE)) {
            ItemAction.Consume()
        } else {
            ItemAction.None
        }
        
        return InteractionResult.Success(swing = true, action = action)
    }
    
    override fun toString(itemStack: ItemStack): String =
        "ThrowableProjectile(type=$projectileType, baseSpeed=$baseSpeed, consume=$consume)"
    
}
