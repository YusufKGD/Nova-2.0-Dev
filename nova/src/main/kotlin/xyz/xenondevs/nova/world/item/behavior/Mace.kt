@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.minecraft.core.Direction
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.TamableAnimal
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.player.Player as NmsPlayer
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.phys.Vec3
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.craftbukkit.damage.CraftDamageSource
import org.bukkit.damage.DamageSource
import org.bukkit.damage.DamageType
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.orElse
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.nmsEntity
import java.util.UUID
import net.minecraft.world.entity.LivingEntity as NmsLivingEntity

/**
 * Defines custom behavior for a [Mace] smash attack.
 */
interface MaceLogic {

    /**
     * Whether [attacker] can trigger a mace smash attack with [mace].
     * Called in addition to the fall distance and non-gliding checks.
     */
    fun canSmash(attacker: LivingEntity, mace: ItemStack): Boolean = true

    /**
     * Allows modifying the computed smash [bonusDamage] (including enchantments) before it is applied to [target].
     */
    fun modifySmashDamage(
        attacker: LivingEntity,
        target: Entity,
        mace: ItemStack,
        fallDistance: Double,
        bonusDamage: Double
    ): Double = bonusDamage

    /**
     * Called immediately after [attacker] performs a smash attack against [target] with [mace].
     */
    fun onSmash(attacker: LivingEntity, target: LivingEntity, mace: ItemStack, fallDistance: Double, heavy: Boolean) =
        Unit

    /**
     * Default vanilla-faithful mace logic.
     */
    object Vanilla : MaceLogic

}

/**
 * Creates a factory for [Mace] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * Implements vanilla-faithful mace smash mechanics:
 * - Fall-distance bonus damage with piecewise scaling + Density enchantment support
 * - `minecraft:mace_smash` damage type (enabling Breach / Wind Burst synergies)
 * - Fall damage negation and velocity reset on smash impact
 * - Area-of-effect smash knockback (2x strength on heavy smashes)
 * - Ground, heavy ground, and aerial smash sounds & fall dust particles
 *
 * Combine with [Weapon], [Damageable], and [Enchantable] for full vanilla mace stats.
 *
 * @param smashFallThreshold Minimum fall distance in blocks required to trigger a smash attack. Defaults to `1.5`.
 * @param heavySmashThreshold Fall distance in blocks above which a smash is considered heavy (heavy sound + 2x AoE knockback). Defaults to `5.0`.
 * @param firstStageBlocks Number of initial fallen blocks that use [firstStageDamagePerBlock]. Defaults to `3.0`.
 * @param secondStageBlocks Total fallen blocks up to which [secondStageDamagePerBlock] applies. Defaults to `8.0`.
 * @param firstStageDamagePerBlock Bonus damage per fallen block in the first stage. Defaults to `4.0`.
 * @param secondStageDamagePerBlock Bonus damage per fallen block in the second stage. Defaults to `2.0`.
 * @param extraDamagePerBlock Bonus damage per fallen block beyond [secondStageBlocks]. Defaults to `1.0`.
 * @param knockbackRadius Radius in blocks around the target for AoE smash knockback. Defaults to `3.5`.
 * @param knockbackPower Base knockback power multiplier for AoE smash knockback. Defaults to `0.7`.
 * @param resetFallDamage Whether a smash attack resets the attacker's fall distance. Defaults to `true`.
 * @param smashGroundSound Sound played when smashing a grounded target below [heavySmashThreshold].
 * @param smashGroundHeavySound Sound played when smashing a grounded target above [heavySmashThreshold].
 * @param smashAirSound Sound played when smashing an airborne target.
 * @param logic Optional [MaceLogic] callbacks for custom smash conditions, damage scaling, and impact effects.
 */
fun Mace(
    smashFallThreshold: Double = 1.5,
    heavySmashThreshold: Double = 5.0,
    firstStageBlocks: Double = 3.0,
    secondStageBlocks: Double = 8.0,
    firstStageDamagePerBlock: Double = 4.0,
    secondStageDamagePerBlock: Double = 2.0,
    extraDamagePerBlock: Double = 1.0,
    knockbackRadius: Double = 3.5,
    knockbackPower: Double = 0.7,
    resetFallDamage: Boolean = true,
    smashGroundSound: Key? = SoundEventKeys.ITEM_MACE_SMASH_GROUND.key(),
    smashGroundHeavySound: Key? = SoundEventKeys.ITEM_MACE_SMASH_GROUND_HEAVY.key(),
    smashAirSound: Key? = SoundEventKeys.ITEM_MACE_SMASH_AIR.key(),
    logic: MaceLogic = MaceLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Mace(
        smashFallThreshold = cfg.entry(smashFallThreshold, "smash_fall_threshold"),
        heavySmashThreshold = cfg.entry(heavySmashThreshold, "heavy_smash_threshold"),
        firstStageBlocks = cfg.entry(firstStageBlocks, "first_stage_blocks"),
        secondStageBlocks = cfg.entry(secondStageBlocks, "second_stage_blocks"),
        firstStageDamagePerBlock = cfg.entry(firstStageDamagePerBlock, "first_stage_damage_per_block"),
        secondStageDamagePerBlock = cfg.entry(secondStageDamagePerBlock, "second_stage_damage_per_block"),
        extraDamagePerBlock = cfg.entry(extraDamagePerBlock, "extra_damage_per_block"),
        knockbackRadius = cfg.entry(knockbackRadius, "knockback_radius"),
        knockbackPower = cfg.entry(knockbackPower, "knockback_power"),
        resetFallDamage = cfg.entry(resetFallDamage, "reset_fall_damage"),
        smashGroundSound = cfg.optionalEntry<Key>("smash_ground_sound").orElse(smashGroundSound),
        smashGroundHeavySound = cfg.optionalEntry<Key>("smash_ground_heavy_sound").orElse(smashGroundHeavySound),
        smashAirSound = cfg.optionalEntry<Key>("smash_air_sound").orElse(smashAirSound),
        logic = logic
    )
}

/**
 * Makes items perform mace smash attacks when striking targets while falling.
 */
class Mace(
    smashFallThreshold: Provider<Double>,
    heavySmashThreshold: Provider<Double>,
    firstStageBlocks: Provider<Double>,
    secondStageBlocks: Provider<Double>,
    firstStageDamagePerBlock: Provider<Double>,
    secondStageDamagePerBlock: Provider<Double>,
    extraDamagePerBlock: Provider<Double>,
    knockbackRadius: Provider<Double>,
    knockbackPower: Provider<Double>,
    resetFallDamage: Provider<Boolean>,
    smashGroundSound: Provider<Key?>,
    smashGroundHeavySound: Provider<Key?>,
    smashAirSound: Provider<Key?>,
    private val logic: MaceLogic = MaceLogic.Vanilla
) : ItemBehavior {

    val smashFallThreshold: Double by smashFallThreshold
    val heavySmashThreshold: Double by heavySmashThreshold
    val firstStageBlocks: Double by firstStageBlocks
    val secondStageBlocks: Double by secondStageBlocks
    val firstStageDamagePerBlock: Double by firstStageDamagePerBlock
    val secondStageDamagePerBlock: Double by secondStageDamagePerBlock
    val extraDamagePerBlock: Double by extraDamagePerBlock
    val knockbackRadius: Double by knockbackRadius
    val knockbackPower: Double by knockbackPower
    val resetFallDamage: Boolean by resetFallDamage
    val smashGroundSoundKey: Key? by smashGroundSound
    val smashGroundSound: Sound?
        get() = smashGroundSoundKey?.let(Registry.SOUND_EVENT::get)
    val smashGroundHeavySoundKey: Key? by smashGroundHeavySound
    val smashGroundHeavySound: Sound?
        get() = smashGroundHeavySoundKey?.let(Registry.SOUND_EVENT::get)
    val smashAirSoundKey: Key? by smashAirSound
    val smashAirSound: Sound?
        get() = smashAirSoundKey?.let(Registry.SOUND_EVENT::get)

    override val tags = provider(
        setOf(
            ItemTypeTags.ENCHANTABLE_MACE,
            ItemTypeTags.ENCHANTABLE_WEAPON,
            ItemTypeTags.ENCHANTABLE_DURABILITY,
            ItemTypeTags.ENCHANTABLE_FIRE_ASPECT,
            ItemTypeTags.BREAKS_DECORATED_POTS
        )
    )

    private val pendingFallReset = HashSet<UUID>()

    /**
     * Returns whether [attacker] currently satisfies the conditions for a mace smash attack.
     */
    fun canSmashAttack(attacker: LivingEntity): Boolean {
        return canSmashAttack(attacker.nmsEntity)
    }

    private fun canSmashAttack(attacker: NmsLivingEntity): Boolean =
        attacker.fallDistance > smashFallThreshold && !attacker.isFallFlying

    /**
     * Computes the base (non-enchantment) fall damage bonus for a given [fallDistance].
     */
    internal fun calculateBaseFallDamageBonus(fallDistance: Double): Double {
        if (fallDistance <= smashFallThreshold)
            return 0.0

        val stage1 = firstStageBlocks.coerceAtLeast(0.0)
        val stage2 = secondStageBlocks.coerceAtLeast(stage1)
        return when {
            fallDistance <= stage1 -> firstStageDamagePerBlock * fallDistance
            fallDistance <= stage2 ->
                (firstStageDamagePerBlock * stage1) + secondStageDamagePerBlock * (fallDistance - stage1)

            else ->
                (firstStageDamagePerBlock * stage1) +
                        (secondStageDamagePerBlock * (stage2 - stage1)) +
                        extraDamagePerBlock * (fallDistance - stage2)
        }
    }

    override fun getAttackDamageType(attacker: LivingEntity, itemStack: ItemStack): DamageType? {
        return if (canSmashAttack(attacker) && logic.canSmash(
                attacker,
                itemStack.clone()
            )
        ) DamageType.MACE_SMASH else null
    }

    override fun modifyAttackDamageBonus(
        attacker: LivingEntity,
        target: Entity,
        itemStack: ItemStack,
        baseAttackDamage: Float,
        damageSource: DamageSource,
        bonus: Float
    ): Float {
        val nmsAttacker = attacker.nmsEntity
        if (!canSmashAttack(nmsAttacker) || !logic.canSmash(attacker, itemStack.clone()))
            return bonus

        val fallDistance = nmsAttacker.fallDistance
        var smashBonus = calculateBaseFallDamageBonus(fallDistance)

        val serverLevel = nmsAttacker.level() as? ServerLevel
        val nmsSource = (damageSource as? CraftDamageSource)?.handle
        if (serverLevel != null && nmsSource != null) {
            val enchantPerBlock = EnchantmentHelper.modifyFallBasedDamage(
                serverLevel,
                nmsAttacker.weaponItem,
                target.nmsEntity,
                nmsSource,
                0f
            )
            smashBonus += enchantPerBlock.toDouble() * fallDistance
        }

        smashBonus = logic.modifySmashDamage(attacker, target, itemStack.clone(), fallDistance, smashBonus)
        return bonus + smashBonus.toFloat()
    }

    override fun handleHurtEnemy(attacker: LivingEntity, target: LivingEntity, itemStack: ItemStack) {
        val nmsAttacker = attacker.nmsEntity
        val nmsTarget = target.nmsEntity
        if (!canSmashAttack(nmsAttacker) || !logic.canSmash(attacker, itemStack.clone()))
            return

        val serverLevel = nmsAttacker.level() as? ServerLevel ?: return

        nmsAttacker.deltaMovement = nmsAttacker.deltaMovement.with(Direction.Axis.Y, 0.01)
        nmsAttacker.setIgnoreFallDamageFromCurrentImpulse(true, calculateImpactPosition(nmsAttacker))
        if (nmsAttacker is ServerPlayer) {
            nmsAttacker.connection.send(ClientboundSetEntityMotionPacket(nmsAttacker))
        }

        val fallDistance = nmsAttacker.fallDistance
        val heavy = fallDistance > heavySmashThreshold
        if (nmsTarget.onGround()) {
            if (nmsAttacker is ServerPlayer) {
                nmsAttacker.setSpawnExtraParticlesOnFall(true)
            }
            serverLevel.levelEvent(2013, nmsTarget.onPos, 750)
            val soundKey = if (heavy) smashGroundHeavySoundKey else smashGroundSoundKey
            playSmashSound(serverLevel, nmsAttacker, soundKey)
        } else {
            playSmashSound(serverLevel, nmsAttacker, smashAirSoundKey)
        }

        if (resetFallDamage) {
            pendingFallReset.add(nmsAttacker.uuid)
        }
        applyAreaKnockback(serverLevel, nmsAttacker, nmsTarget)
        logic.onSmash(attacker, target, itemStack.clone(), fallDistance, heavy)
    }

    override fun handlePostHurtEnemy(attacker: LivingEntity, target: LivingEntity, itemStack: ItemStack) {
        if (!resetFallDamage)
            return
        val nmsAttacker = attacker.nmsEntity
        if (pendingFallReset.remove(nmsAttacker.uuid) || (canSmashAttack(nmsAttacker) && logic.canSmash(attacker, itemStack.clone()))) {
            nmsAttacker.resetFallDistance()
        }
    }

    private fun playSmashSound(level: ServerLevel, attacker: NmsLivingEntity, soundKey: Key?) {
        val sound = soundKey?.toNmsSoundHolder()?.value() ?: return
        level.playSound(
            null,
            attacker.x,
            attacker.y,
            attacker.z,
            sound,
            attacker.soundSource,
            1.0f,
            1.0f
        )
    }

    private fun calculateImpactPosition(attacker: NmsLivingEntity): Vec3 {
        return if (
            attacker.isIgnoringFallDamageFromCurrentImpulse &&
            attacker.currentImpulseImpactPos != null &&
            attacker.currentImpulseImpactPos!!.y <= attacker.position().y
        ) {
            attacker.currentImpulseImpactPos!!
        } else {
            attacker.position()
        }
    }

    private fun applyAreaKnockback(level: ServerLevel, attacker: NmsLivingEntity, target: NmsLivingEntity) {
        val radius = knockbackRadius
        if (radius <= 0.0 || knockbackPower <= 0.0)
            return

        val radiusSq = radius * radius
        val nearby = level.getEntitiesOfClass(
            NmsLivingEntity::class.java,
            target.boundingBox.inflate(radius)
        ) { entity ->
            !entity.isSpectator &&
                    entity !== attacker &&
                    entity !== target &&
                    !attacker.isAlliedTo(entity) &&
                    !(entity is TamableAnimal && entity.isTame && entity.isOwnedBy(target)) &&
                    !(entity is ArmorStand && entity.isMarker) &&
                    target.distanceToSqr(entity) <= radiusSq &&
                    !(entity is NmsPlayer && entity.isCreative && entity.abilities.flying)
        }

        val heavyMultiplier = if (attacker.fallDistance > heavySmashThreshold) 2.0 else 1.0
        for (entity in nearby) {
            val delta = entity.position().subtract(target.position())
            val distance = delta.length()
            if (distance <= 1e-6)
                continue

            val knockbackResistance = entity.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)
            val power = (radius - distance) * knockbackPower * heavyMultiplier * (1.0 - knockbackResistance)
            if (power <= 0.0)
                continue

            val push = delta.normalize().scale(power)
            entity.push(push.x, knockbackPower, push.z, attacker)
            if (entity is ServerPlayer) {
                entity.connection.send(ClientboundSetEntityMotionPacket(entity))
            }
        }
    }

    override fun toString(itemStack: ItemStack): String {
        return "Mace(" +
                "smashFallThreshold=$smashFallThreshold, " +
                "heavySmashThreshold=$heavySmashThreshold, " +
                "knockbackRadius=$knockbackRadius, " +
                "resetFallDamage=$resetFallDamage" +
                ")"
    }

    companion object : ItemBehaviorFactory<Mace> {

        private val defaultFactory by lazy { Mace() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Mace =
            defaultFactory.create(entry, config)

    }

}
