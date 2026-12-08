@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.DeathProtection.deathProtection
import net.minecraft.server.level.ServerPlayer
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityResurrectEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.combinedProvider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage.PRE_WORLD
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.MobEffectEntries
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.NovaItem
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect.ApplyStatusEffects
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect.ApplyStatusEffects.Effect
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect.ClearAllStatusEffects
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider

/**
 * Defines custom behavior for a [DeathProtection] item when protecting a holder from lethal damage.
 */
interface DeathProtectionLogic {

    /**
     * Whether [totem] in [hand] can currently save [entity] from lethal damage.
     */
    fun canProtect(entity: LivingEntity, totem: ItemStack, hand: EquipmentSlot): Boolean = true

    /**
     * Called immediately after [totem] in [hand] saves [entity] from lethal damage.
     */
    fun onProtect(entity: LivingEntity, totem: ItemStack, hand: EquipmentSlot) = Unit

    /**
     * Called when a void-capable [DeathProtection] totem rescues [entity] from falling into the void.
     */
    fun onVoidProtect(entity: LivingEntity, totem: ItemStack, hand: EquipmentSlot?) = Unit

    /**
     * Default vanilla-faithful death protection logic.
     */
    object Vanilla : DeathProtectionLogic

}

/**
 * Creates a factory for [DeathProtection] behaviors (custom Totems of Undying) using the given values,
 * if not specified otherwise in the item's config.
 *
 * Combine with [Cooldown] to add a cooldown between triggers and [Damageable] to limit the number of uses
 * when [consume] is `false`.
 *
 * @param deathEffects The [ConsumeEffects][ConsumeEffect] applied when this item saves the holder from lethal damage.
 * Defaults to [DeathProtection.DEFAULT_EFFECTS] (matching a vanilla Totem of Undying).
 * Used when `death_effects` is not specified in the config.
 *
 * @param consume Whether triggering death protection consumes 1 item.
 * Defaults to `true` (vanilla behavior).
 * Set to `false` for reusable totems (optionally combined with [durabilityDamage], [Damageable], and [Cooldown]).
 * Used when `consume` is not specified in the config.
 *
 * @param durabilityDamage Durability damage applied when [consume] is `false`.
 * Defaults to `0`.
 * Pair with [Damageable] so the totem breaks after reaching max durability.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param logic Optional [DeathProtectionLogic] callbacks for custom gating and resurrection side effects.
 */
fun DeathProtection(
    deathEffects: List<ConsumeEffect> = DeathProtection.DEFAULT_EFFECTS,
    consume: Boolean = true,
    durabilityDamage: Int = 0,
    protectFromVoid: Boolean = false,
    allowFromInventory: Boolean = false,
    voidTeleportOffset: Double = 64.0,
    logic: DeathProtectionLogic = DeathProtectionLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    DeathProtection(
        deathEffects = cfg.entry(deathEffects, "death_effects"),
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        protectFromVoid = cfg.entry(protectFromVoid, "protect_from_void"),
        allowFromInventory = cfg.entry(allowFromInventory, "allow_from_inventory"),
        voidTeleportOffset = cfg.entry(voidTeleportOffset, "void_teleport_offset"),
        logic = logic
    )
}

/**
 * Protects the holder from lethal damage while held in either hand, playing the totem
 * resurrection animation, and applying [deathEffects] via `minecraft:death_protection`.
 *
 * When [protectFromVoid] is enabled, also rescues the holder from lethal void damage below the world
 * floor by teleporting them above the world with Slow Falling.
 *
 * Automatically respects [Cooldown] (`minecraft:use_cooldown`) when present on the item:
 * resurrection is skipped while on cooldown and the cooldown is started upon triggering.
 */
class DeathProtection(
    deathEffects: Provider<List<ConsumeEffect>>,
    consume: Provider<Boolean> = provider(true),
    durabilityDamage: Provider<Int> = provider(0),
    protectFromVoid: Provider<Boolean> = provider(false),
    allowFromInventory: Provider<Boolean> = provider(false),
    voidTeleportOffset: Provider<Double> = provider(64.0),
    internal val logic: DeathProtectionLogic = DeathProtectionLogic.Vanilla
) : ItemBehavior {

    /**
     * The effects applied when this item prevents death.
     */
    val deathEffects: List<ConsumeEffect> by deathEffects

    /**
     * Whether triggering death protection consumes 1 item.
     */
    val consume: Boolean by consume

    /**
     * Durability damage applied when [consume] is `false`.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Whether this totem can rescue the holder from lethal void damage below world min height.
     */
    val protectFromVoid: Boolean by protectFromVoid

    /**
     * Whether void rescue may also trigger from anywhere in a player's inventory (not just hands).
     */
    val allowFromInventory: Boolean by allowFromInventory

    /**
     * Extra vertical blocks above world max height when rescuing from the void.
     */
    val voidTeleportOffset: Double by voidTeleportOffset

    override val tags = combinedProvider(consume, durabilityDamage) { c, dmg ->
        if (!c && dmg > 0) setOf(ItemTypeTags.ENCHANTABLE_DURABILITY) else emptySet()
    }

    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        this[DataComponentTypes.DEATH_PROTECTION] = deathEffects.map { effects ->
            deathProtection(effects.map(ConsumeEffect::toPaper))
        }
    }

    override fun toString(itemStack: ItemStack): String =
        "DeathProtection(deathEffects=$deathEffects, consume=$consume, durabilityDamage=$durabilityDamage)"

    companion object : ItemBehaviorFactory<DeathProtection> {

        /**
         * The default effects applied by a vanilla Totem of Undying upon saving an entity from death:
         * clears all status effects, then grants Regeneration II (45s), Absorption II (5s), and Fire Resistance I (40s).
         */
        val DEFAULT_EFFECTS: List<ConsumeEffect> = listOf(
            ClearAllStatusEffects,
            ApplyStatusEffects(
                listOf(
                    Effect(MobEffectEntries.REGENERATION, duration = 900, amplifier = 1),
                    Effect(MobEffectEntries.ABSORPTION, duration = 100, amplifier = 1),
                    Effect(MobEffectEntries.FIRE_RESISTANCE, duration = 800, amplifier = 0)
                )
            )
        )

        private val defaultFactory by lazy { DeathProtection() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): DeathProtection =
            defaultFactory.create(entry, config)

    }

}

internal object DeathProtectionListener : Listener {

    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    private fun handleResurrectCooldownCheck(event: EntityResurrectEvent) {
        val hand = event.hand ?: return
        val entity = event.entity
        val nmsStack = entity.nmsEntity.getItemInHand(hand.nmsInteractionHand)
        val novaItem = nmsStack.item as? NovaItem ?: return
        val behavior = novaItem.getBehaviorOrNull(DeathProtection::class.java) ?: return

        if (entity is Player && entity.serverPlayer.cooldowns.isOnCooldown(nmsStack)) {
            event.isCancelled = true
            return
        }

        if (!behavior.logic.canProtect(entity, nmsStack.asBukkitCopy(), hand)) {
            event.isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleResurrectConsumeAndCooldown(event: EntityResurrectEvent) {
        val hand = event.hand ?: return
        val entity = event.entity
        val nmsEntity = entity.nmsEntity
        val nmsStack = nmsEntity.getItemInHand(hand.nmsInteractionHand)
        val novaItem = nmsStack.item as? NovaItem ?: return
        val behavior = novaItem.getBehaviorOrNull(DeathProtection::class.java) ?: return
        val bukkitStack = nmsStack.asBukkitCopy()

        if (nmsEntity is ServerPlayer) {
            val cooldown = bukkitStack.getData(DataComponentTypes.USE_COOLDOWN)
            if (cooldown != null) {
                (entity as Player).setCooldown(bukkitStack, (cooldown.seconds() * 20).toInt())
            }
        }

        // Run onProtect on the next tick after NMS finishes applying setHealth(1.0F) and ClearAllStatusEffects
        runTask {
            if (entity.isValid && !entity.isDead) {
                behavior.logic.onProtect(entity, bukkitStack, hand)
            }
        }

        if (!behavior.consume) {
            if (behavior.durabilityDamage > 0) {
                ItemAction.Damage(behavior.durabilityDamage).apply(entity, hand)
            }
            // Vanilla's LivingEntity.checkTotemDeathProtection immediately calls handStack.shrink(1)
            // after EntityResurrectEvent returns if !handStack.isEmpty(). Counteract it unless broken.
            if (!nmsStack.isEmpty) {
                nmsStack.grow(1)
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    private fun handleVoidRescue(event: EntityDamageEvent) {
        if (event.cause != EntityDamageEvent.DamageCause.VOID)
            return
        val entity = event.entity as? LivingEntity ?: return
        if (entity.location.y >= entity.world.minHeight)
            return
        if (entity.health - event.finalDamage > 0.0)
            return

        val match = findVoidTotem(entity) ?: return
        val [behavior, stack, hand, invSlot] = match

        event.isCancelled = true
        entity.health = 1.0
        entity.fallDistance = 0f
        entity.velocity = Vector(0.0, 0.0, 0.0)

        // Consume or damage the totem
        if (behavior.consume) {
            stack.amount -= 1
            if (invSlot != null && entity is Player) {
                entity.inventory.setItem(invSlot, if (stack.amount <= 0) null else stack)
            } else if (hand != null) {
                entity.equipment?.setItem(hand, if (stack.amount <= 0) null else stack)
            }
        } else if (behavior.durabilityDamage > 0 && hand != null) {
            ItemAction.Damage(behavior.durabilityDamage).apply(entity, hand)
        }

        // Apply cooldown if present
        if (entity is Player) {
            val cooldown = stack.getData(DataComponentTypes.USE_COOLDOWN)
            if (cooldown != null) {
                entity.setCooldown(stack, (cooldown.seconds() * 20).toInt())
            }
        }

        // Teleport safely above world max height with Slow Falling & standard totem buffs
        val world = entity.world
        val targetY = (world.maxHeight + behavior.voidTeleportOffset.coerceAtLeast(8.0))
        val targetLoc = entity.location.clone().apply { y = targetY }
        entity.teleport(targetLoc)
        entity.fallDistance = 0f
        entity.velocity = Vector(0.0, 0.0, 0.0)

        val nmsEntity = entity.nmsEntity
        nmsEntity.removeAllEffects()
        // Apply configured death protection effects via Bukkit/NMS + Slow Falling for safe descent
        for (effect in behavior.deathEffects) {
            if (effect is ApplyStatusEffects) {
                for (e in effect.effects) {
                    val bukkitType = org.bukkit.Registry.EFFECT.get(e.id.key) ?: continue
                    entity.addPotionEffect(PotionEffect(bukkitType, e.duration, e.amplifier, e.ambient, e.showParticles, e.showIcon))
                }
            }
        }
        entity.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, 600, 0, false, true, true))
        nmsEntity.level().broadcastEntityEvent(nmsEntity, 35.toByte())
        world.playSound(targetLoc, Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1.0f, 1.0f)

        behavior.logic.onVoidProtect(entity, stack.clone(), hand)
        if (hand != null) {
            behavior.logic.onProtect(entity, stack.clone(), hand)
        }
    }

    private data class VoidTotemMatch(
        val behavior: DeathProtection,
        val stack: ItemStack,
        val hand: EquipmentSlot?,
        val inventorySlot: Int?
    )

    private fun findVoidTotem(entity: LivingEntity): VoidTotemMatch? {
        val equipment = entity.equipment
        for (hand in listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            val stack = equipment?.getItem(hand) ?: continue
            val match = checkVoidCandidate(entity, stack, hand, null)
            if (match != null) return match
        }
        if (entity is Player) {
            val contents = entity.inventory.contents
            for (slot in contents.indices) {
                val stack = contents[slot] ?: continue
                val match = checkVoidCandidate(entity, stack, null, slot)
                if (match != null && match.behavior.allowFromInventory) return match
            }
        }
        return null
    }

    private fun checkVoidCandidate(
        entity: LivingEntity,
        stack: ItemStack,
        hand: EquipmentSlot?,
        invSlot: Int?
    ): VoidTotemMatch? {
        if (stack.isEmpty) return null
        val nmsStack = stack.unwrap()
        val novaItem = nmsStack.item as? NovaItem ?: return null
        val behavior = novaItem.getBehaviorOrNull(DeathProtection::class.java) ?: return null
        if (!behavior.protectFromVoid) return null
        if (entity is Player && entity.serverPlayer.cooldowns.isOnCooldown(nmsStack)) return null
        if (!behavior.logic.canProtect(entity, stack.clone(), hand ?: EquipmentSlot.HAND)) return null
        return VoidTotemMatch(behavior, stack, hand, invSlot)
    }

}
