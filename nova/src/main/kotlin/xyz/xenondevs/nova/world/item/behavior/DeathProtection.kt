@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.DeathProtection.deathProtection
import net.minecraft.server.level.ServerPlayer
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityResurrectEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage.PRE_WORLD
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.MobEffectEntries
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.serverPlayer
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
    logic: DeathProtectionLogic = DeathProtectionLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    DeathProtection(
        deathEffects = cfg.entry(deathEffects, "death_effects"),
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        logic = logic
    )
}

/**
 * Protects the holder from lethal damage while held in either hand, playing the totem
 * resurrection animation, and applying [deathEffects] via `minecraft:death_protection`.
 *
 * Automatically respects [Cooldown] (`minecraft:use_cooldown`) when present on the item:
 * resurrection is skipped while on cooldown and the cooldown is started upon triggering.
 */
class DeathProtection(
    deathEffects: Provider<List<ConsumeEffect>>,
    consume: Provider<Boolean> = provider(true),
    durabilityDamage: Provider<Int> = provider(0),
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

        behavior.logic.onProtect(entity, bukkitStack, hand)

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

}
