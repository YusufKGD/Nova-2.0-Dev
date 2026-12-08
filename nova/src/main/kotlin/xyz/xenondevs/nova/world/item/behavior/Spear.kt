@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.registry.keys.SoundEventKeys
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.sounds.SoundEvent
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.item.SwingAnimationType
import net.minecraft.world.item.component.AttackRange
import net.minecraft.world.item.component.KineticWeapon
import net.minecraft.world.item.component.PiercingWeapon
import net.minecraft.world.item.component.SwingAnimation
import net.minecraft.world.item.component.UseEffects
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.combinedProvider
import xyz.xenondevs.commons.provider.orElse
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.REGISTRY_ACCESS
import xyz.xenondevs.nova.util.toIdentifier
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider
import java.util.Optional

/**
 * Creates a factory for [Spear] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * Implements Minecraft's native data-component-driven spear mechanics:
 * - Right-click charge jousting (`minecraft:kinetic_weapon`)
 * - Left-click multi-target piercing jab (`minecraft:piercing_weapon`)
 * - Extended reach & hitbox margin (`minecraft:attack_range`)
 * - Full-charge attack requirement (`minecraft:minimum_attack_charge`)
 * - Stab swing animation (`minecraft:attack_animation`)
 * - Spear damage type (`minecraft:damage_type`)
 *
 * Combine with [Weapon], [Damageable], and [Enchantable] for full vanilla spear stats.
 *
 * @param contactCooldown Cooldown in ticks between kinetic contact hits. Defaults to `10`.
 * Used when `contact_cooldown` is not specified in the config.
 * @param delay Startup delay in ticks before kinetic charge hits activate. Defaults to `10`.
 * Used when `delay` is not specified in the config.
 * @param dismountCondition Optional [Spear.KineticCondition] for dismounting targets while charging.
 * Used when `dismount_condition` is not specified in the config.
 * @param knockbackCondition Optional [Spear.KineticCondition] for knocking back targets while charging.
 * Used when `knockback_condition` is not specified in the config.
 * @param damageCondition Optional [Spear.KineticCondition] for dealing kinetic damage while charging.
 * Used when `damage_condition` is not specified in the config.
 * @param forwardMovement Forward charge lunge speed bonus. Defaults to `0.38f`.
 * Used when `forward_movement` is not specified in the config.
 * @param damageMultiplier Multiplier applied to kinetic charge damage. Defaults to `1.075f`.
 * Used when `damage_multiplier` is not specified in the config.
 * @param kineticUseSound Sound played when beginning a kinetic spear charge.
 * Used when `kinetic_use_sound` is not specified in the config.
 * @param kineticHitSound Sound played when hitting a target during a kinetic charge.
 * Used when `kinetic_hit_sound` is not specified in the config.
 * @param piercingDealsKnockback Whether piercing jabs deal knockback. Defaults to `true`.
 * Used when `piercing_deals_knockback` is not specified in the config.
 * @param piercingDismounts Whether piercing jabs dismount targets. Defaults to `false`.
 * Used when `piercing_dismounts` is not specified in the config.
 * @param piercingAttackSound Sound played when performing a piercing jab.
 * Used when `piercing_attack_sound` is not specified in the config.
 * @param piercingHitSound Sound played when a piercing jab hits a target.
 * Used when `piercing_hit_sound` is not specified in the config.
 * @param minReach Minimum attack reach in blocks. Defaults to `2.0f`.
 * @param maxReach Maximum attack reach in blocks. Defaults to `4.5f`.
 * @param minCreativeReach Minimum attack reach in Creative mode. Defaults to `2.0f`.
 * @param maxCreativeReach Maximum attack reach in Creative mode. Defaults to `6.5f`.
 * @param hitboxMargin Extra hitbox expansion margin. Defaults to `0.125f`.
 * @param mobFactor Reach multiplier when wielded by mobs. Defaults to `0.5f`.
 * @param minimumAttackCharge Minimum attack cooldown charge required to strike (`0.0`..`1.0`). Defaults to `1.0f`.
 * @param swingDuration Duration of the stab swing animation in ticks. Defaults to `19`.
 * Used when `swing_duration` is not specified in the config.
 */
fun Spear(
    contactCooldown: Int = 10,
    delay: Int = 10,
    dismountCondition: Spear.KineticCondition? = Spear.KineticCondition(maxDuration = 60, minSpeed = 7.5f),
    knockbackCondition: Spear.KineticCondition? = Spear.KineticCondition(maxDuration = 110, minSpeed = 5.1f),
    damageCondition: Spear.KineticCondition? = Spear.KineticCondition(maxDuration = 175, minRelativeSpeed = 4.6f),
    forwardMovement: Float = 0.38f,
    damageMultiplier: Float = 1.075f,
    kineticUseSound: Key? = SoundEventKeys.ITEM_SPEAR_USE.key(),
    kineticHitSound: Key? = SoundEventKeys.ITEM_SPEAR_HIT.key(),
    piercingDealsKnockback: Boolean = true,
    piercingDismounts: Boolean = false,
    piercingAttackSound: Key? = SoundEventKeys.ITEM_SPEAR_ATTACK.key(),
    piercingHitSound: Key? = SoundEventKeys.ITEM_SPEAR_HIT.key(),
    minReach: Float = 2.0f,
    maxReach: Float = 4.5f,
    minCreativeReach: Float = 2.0f,
    maxCreativeReach: Float = 6.5f,
    hitboxMargin: Float = 0.125f,
    mobFactor: Float = 0.5f,
    minimumAttackCharge: Float = 1.0f,
    swingDuration: Int = 19
) = ItemBehaviorFactory { _, cfg ->
    Spear(
        contactCooldown = cfg.entry(contactCooldown, "contact_cooldown"),
        delay = cfg.entry(delay, "delay"),
        dismountCondition = cfg.optionalEntry<Spear.KineticCondition>("dismount_condition").orElse(dismountCondition),
        knockbackCondition = cfg.optionalEntry<Spear.KineticCondition>("knockback_condition")
            .orElse(knockbackCondition),
        damageCondition = cfg.optionalEntry<Spear.KineticCondition>("damage_condition").orElse(damageCondition),
        forwardMovement = cfg.entry(forwardMovement, "forward_movement"),
        damageMultiplier = cfg.entry(damageMultiplier, "damage_multiplier"),
        kineticUseSound = cfg.optionalEntry<Key>("kinetic_use_sound").orElse(kineticUseSound),
        kineticHitSound = cfg.optionalEntry<Key>("kinetic_hit_sound").orElse(kineticHitSound),
        piercingDealsKnockback = cfg.entry(piercingDealsKnockback, "piercing_deals_knockback"),
        piercingDismounts = cfg.entry(piercingDismounts, "piercing_dismounts"),
        piercingAttackSound = cfg.optionalEntry<Key>("piercing_attack_sound").orElse(piercingAttackSound),
        piercingHitSound = cfg.optionalEntry<Key>("piercing_hit_sound").orElse(piercingHitSound),
        minReach = cfg.entry(minReach, "min_reach"),
        maxReach = cfg.entry(maxReach, "max_reach"),
        minCreativeReach = cfg.entry(minCreativeReach, "min_creative_reach"),
        maxCreativeReach = cfg.entry(maxCreativeReach, "max_creative_reach"),
        hitboxMargin = cfg.entry(hitboxMargin, "hitbox_margin"),
        mobFactor = cfg.entry(mobFactor, "mob_factor"),
        minimumAttackCharge = cfg.entry(minimumAttackCharge, "minimum_attack_charge"),
        swingDuration = cfg.entry(swingDuration, "swing_duration")
    )
}

/**
 * Allows items to behave like Minecraft spears with piercing jabs, kinetic charge jousting,
 * custom attack reach, stab swing animations, and spear enchantments (including Lunge).
 */
class Spear(
    contactCooldown: Provider<Int>,
    delay: Provider<Int>,
    dismountCondition: Provider<KineticCondition?>,
    knockbackCondition: Provider<KineticCondition?>,
    damageCondition: Provider<KineticCondition?>,
    forwardMovement: Provider<Float>,
    damageMultiplier: Provider<Float>,
    kineticUseSound: Provider<Key?>,
    kineticHitSound: Provider<Key?>,
    piercingDealsKnockback: Provider<Boolean>,
    piercingDismounts: Provider<Boolean>,
    piercingAttackSound: Provider<Key?>,
    piercingHitSound: Provider<Key?>,
    minReach: Provider<Float>,
    maxReach: Provider<Float>,
    minCreativeReach: Provider<Float>,
    maxCreativeReach: Provider<Float>,
    hitboxMargin: Provider<Float>,
    mobFactor: Provider<Float>,
    minimumAttackCharge: Provider<Float>,
    swingDuration: Provider<Int>
) : ItemBehavior {

    val contactCooldown: Int by contactCooldown
    val delay: Int by delay
    val dismountCondition: KineticCondition? by dismountCondition
    val knockbackCondition: KineticCondition? by knockbackCondition
    val damageCondition: KineticCondition? by damageCondition
    val forwardMovement: Float by forwardMovement
    val damageMultiplier: Float by damageMultiplier
    val kineticUseSoundKey: Key? by kineticUseSound
    val kineticUseSound: Sound?
        get() = kineticUseSoundKey?.let(Registry.SOUND_EVENT::get)
    val kineticHitSoundKey: Key? by kineticHitSound
    val kineticHitSound: Sound?
        get() = kineticHitSoundKey?.let(Registry.SOUND_EVENT::get)
    val piercingDealsKnockback: Boolean by piercingDealsKnockback
    val piercingDismounts: Boolean by piercingDismounts
    val piercingAttackSoundKey: Key? by piercingAttackSound
    val piercingAttackSound: Sound?
        get() = piercingAttackSoundKey?.let(Registry.SOUND_EVENT::get)
    val piercingHitSoundKey: Key? by piercingHitSound
    val piercingHitSound: Sound?
        get() = piercingHitSoundKey?.let(Registry.SOUND_EVENT::get)
    val minReach: Float by minReach
    val maxReach: Float by maxReach
    val minCreativeReach: Float by minCreativeReach
    val maxCreativeReach: Float by maxCreativeReach
    val hitboxMargin: Float by hitboxMargin
    val mobFactor: Float by mobFactor
    val minimumAttackCharge: Float by minimumAttackCharge
    val swingDuration: Int by swingDuration

    override val tags = provider(
        setOf(
            ItemTypeTags.SPEARS,
            ItemTypeTags.ENCHANTABLE_LUNGE,
            ItemTypeTags.ENCHANTABLE_MELEE_WEAPON,
            ItemTypeTags.ENCHANTABLE_WEAPON
        )
    )

    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        this[DataComponents.DAMAGE_TYPE] =
            REGISTRY_ACCESS.lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.SPEAR)

        this[DataComponents.KINETIC_WEAPON] = combinedProvider(
            contactCooldown,
            delay,
            dismountCondition,
            knockbackCondition,
            damageCondition,
            forwardMovement,
            damageMultiplier,
            kineticUseSound,
            kineticHitSound
        ) { cooldown, delay, dismount, knockback, damage, forward, dmgMult, useSnd, hitSnd ->
            KineticWeapon(
                cooldown,
                delay,
                Optional.ofNullable(dismount?.toNms()),
                Optional.ofNullable(knockback?.toNms()),
                Optional.ofNullable(damage?.toNms()),
                forward,
                dmgMult,
                Optional.ofNullable(useSnd?.toNmsSoundHolder()),
                Optional.ofNullable(hitSnd?.toNmsSoundHolder())
            )
        }

        this[DataComponents.PIERCING_WEAPON] = combinedProvider(
            piercingDealsKnockback,
            piercingDismounts,
            piercingAttackSound,
            piercingHitSound
        ) { kb, dismount, attackSnd, hitSnd ->
            PiercingWeapon(
                kb,
                dismount,
                Optional.ofNullable(attackSnd?.toNmsSoundHolder()),
                Optional.ofNullable(hitSnd?.toNmsSoundHolder())
            )
        }

        this[DataComponents.ATTACK_RANGE] = combinedProvider(
            minReach,
            maxReach,
            minCreativeReach,
            maxCreativeReach,
            hitboxMargin,
            mobFactor
        ) { minR, maxR, minCR, maxCR, margin, mobFac ->
            AttackRange(minR, maxR, minCR, maxCR, margin, mobFac)
        }

        this[DataComponents.MINIMUM_ATTACK_CHARGE] = minimumAttackCharge

        this[DataComponents.ATTACK_ANIMATION] = swingDuration.map { duration ->
            SwingAnimation(SwingAnimationType.STAB, duration)
        }

        // Matches vanilla Item.Properties.spear: allow sprinting at full speed while charging kinetic attacks
        this[DataComponents.USE_EFFECTS] = UseEffects(true, false, 1.0f)
    }

    override fun toString(itemStack: ItemStack): String {
        return "Spear(" +
                "damageMultiplier=$damageMultiplier, " +
                "minReach=$minReach, " +
                "maxReach=$maxReach, " +
                "swingDuration=$swingDuration" +
                ")"
    }

    /**
     * Defines a speed and duration threshold for one of a [Spear]'s kinetic charge effects
     * (dismounting, knockback, or dealing kinetic damage).
     *
     * @param maxDuration The maximum charge duration (in ticks) after delay during which this condition can trigger.
     * @param minSpeed The minimum attacker speed required (blocks/tick).
     * @param minRelativeSpeed The minimum relative closing speed between attacker and target (blocks/tick).
     */
    @Serializable
    data class KineticCondition(
        @SerialName("max_duration")
        val maxDuration: Int,
        @SerialName("min_speed")
        val minSpeed: Float = 0f,
        @SerialName("min_relative_speed")
        val minRelativeSpeed: Float = 0f
    ) {

        internal fun toNms(): KineticWeapon.Condition =
            KineticWeapon.Condition(maxDuration, minSpeed, minRelativeSpeed)

    }

    companion object : ItemBehaviorFactory<Spear> {

        private val defaultFactory by lazy { Spear() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Spear =
            defaultFactory.create(entry, config)

    }

}

internal fun Key.toNmsSoundHolder(): Holder<SoundEvent> {
    val id = toIdentifier()
    val existing = BuiltInRegistries.SOUND_EVENT.get(id)
    return if (existing.isPresent) {
        existing.get()
    } else {
        Holder.direct(SoundEvent.createVariableRangeEvent(id))
    }
}
