@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.Items
import net.minecraft.world.item.TridentItem
import net.minecraft.world.item.enchantment.EnchantmentHelper
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.persistence.PersistentDataType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.novaKey
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.entity.projectile.ProjectileDisplay
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMeta
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMetaBuilder
import xyz.xenondevs.nova.world.entity.projectile.projectileMeta
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Defines how [Trident] items charge, throw, and perform Riptide spin attacks.
 */
interface TridentLogic {

    /**
     * Whether [entity] can currently begin charging [trident].
     */
    fun canCharge(entity: LivingEntity, trident: ItemStack): Boolean

    /**
     * Called every tick while [entity] is charging [trident], with [tick] counting up from `0`.
     */
    fun handleChargeTick(entity: LivingEntity, trident: ItemStack, tick: Int) = Unit

    /**
     * Called when [entity] releases [trident] from [hand] after charging for [chargeTime] ticks.
     *
     * Returns the resulting [ItemStack] to place back in [hand] (e.g., an empty stack when thrown
     * in survival, or the damaged stack after a Riptide dash), or `null` if no action was taken.
     */
    fun release(entity: LivingEntity, hand: EquipmentSlot, trident: ItemStack, chargeTime: Int): ItemStack?

    /**
     * Default vanilla-faithful trident logic supporting charging, throwing a native `ThrownTrident`
     * with item-identity preservation, Loyalty, Channeling, Impaling, Riptide spin attacks,
     * durability protection on the last durability point, and creative-mode pickup rules.
     */
    object Vanilla : TridentLogic {

        private val tridentItem: TridentItem by lazy { Items.TRIDENT as TridentItem }

        override fun canCharge(entity: LivingEntity, trident: ItemStack): Boolean {
            val nmsStack = trident.unwrap()
            if (nmsStack.nextDamageWillBreak())
                return false

            val nmsEntity = entity.nmsEntity
            val spinAttack = EnchantmentHelper.getTridentSpinAttackStrength(nmsStack, nmsEntity)
            return !(spinAttack > 0f && !nmsEntity.isInWaterOrRain)
        }

        override fun release(
            entity: LivingEntity,
            hand: EquipmentSlot,
            trident: ItemStack,
            chargeTime: Int
        ): ItemStack? {
            if (chargeTime < TridentItem.THROW_THRESHOLD_TIME)
                return null

            val nmsEntity = entity.nmsEntity
            val level = nmsEntity.level() as? ServerLevel ?: return null
            val nmsStack = trident.unwrap().copy()
            val remainingTime = USE_DURATION - chargeTime

            val released = tridentItem.releaseUsing(nmsStack, level, nmsEntity, remainingTime)
            if (!released)
                return null

            return nmsStack.asBukkitCopy()
        }

    }

}

private val CAN_USE_TRIDENT_KEY = novaKey("can_use_trident")
private const val USE_DURATION: Int = 72000

/**
 * Creates a factory for [Trident] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param chargeThreshold Minimum number of ticks the trident must be charged before it can be thrown or trigger Riptide.
 * Defaults to `10` (vanilla trident charge threshold).
 * Used when `charge_threshold` is not specified in the config.
 *
 * @param logic Custom [TridentLogic] controlling charging, ticking, and releasing. Defaults to [TridentLogic.Vanilla].
 *
 * @param projectileMeta Custom projectile presentation, sounds, trails, and callbacks.
 */
fun Trident(
    chargeThreshold: Int = TridentItem.THROW_THRESHOLD_TIME,
    logic: TridentLogic = TridentLogic.Vanilla,
    projectileMeta: ProjectileMeta = ProjectileMeta(display = ProjectileDisplay.trident())
) = ItemBehaviorFactory { _, cfg ->
    Trident(
        chargeThreshold = cfg.entry(chargeThreshold, "charge_threshold"),
        logic = logic,
        projectileMeta = projectileMeta
    )
}

/**
 * Creates a factory for [Trident] behaviors with a DSL builder for custom projectile appearance, sounds, trails, and events.
 */
fun Trident(
    chargeThreshold: Int = TridentItem.THROW_THRESHOLD_TIME,
    logic: TridentLogic = TridentLogic.Vanilla,
    configureProjectile: ProjectileMetaBuilder.() -> Unit
) = Trident(
    chargeThreshold = chargeThreshold,
    logic = logic,
    projectileMeta = projectileMeta {
        display = ProjectileDisplay.trident()
        configureProjectile()
    }
)

/**
 * Makes a custom Nova item behave like a native Minecraft trident with full support for:
 *
 * - Charging pose and animation (client-side `ItemType.TRIDENT` prediction)
 * - Native `ThrownTrident` projectile physics, collision, damage, and persistence
 * - Custom projectile appearance via Nova's projectile engine ([ProjectileMeta] / [ProjectileDisplay])
 * - Loyalty return behavior and return callbacks
 * - Channeling lightning effects during thunderstorms
 * - Impaling damage bonus
 * - Riptide spin-attack movement in water or rain
 * - Durability, pickup, owner tracking, item-identity preservation, and enchanting tags
 *
 * Example item model definition using `tridentModel(...)`:
 * ```kotlin
 * modelDefinition {
 *     model = tridentModel(
 *         inventoryModel = { getModel("example:item/custom_trident") },
 *         inHandModel = { getModel("example:item/custom_trident_in_hand") },
 *         throwingModel = { getModel("example:item/custom_trident_throwing") }
 *     )
 * }
 * ```
 */
open class Trident(
    chargeThreshold: Provider<Int>,
    val logic: TridentLogic = TridentLogic.Vanilla,
    val projectileMeta: ProjectileMeta = ProjectileMeta(display = ProjectileDisplay.trident())
) : ProjectileProvider {

    /**
     * Minimum number of ticks the trident must be charged before releasing throws it.
     */
    val chargeThreshold: Int by chargeThreshold

    override val tags = provider {
        setOf(
            ItemTypeTags.ENCHANTABLE_TRIDENT,
            ItemTypeTags.ENCHANTABLE_DURABILITY,
            ItemTypeTags.BREAKS_DECORATED_POTS
        )
    }

    override fun getProjectileMeta(itemStack: ItemStack): ProjectileMeta = projectileMeta

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val entity = ctx[ItemUse.SOURCE_LIVING_ENTITY] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass
        if (!logic.canCharge(entity, itemStack.clone()))
            return InteractionResult.Fail

        entity.startUsingItem(hand)
        return InteractionResult.Success(swing = false, action = ItemAction.None)
    }

    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int {
        if (logic.canCharge(entity, itemStack.clone()))
            return USE_DURATION
        return 0
    }

    override fun modifyUseAnimation(itemStack: ItemStack, animation: ItemUseAnimation): ItemUseAnimation =
        ItemUseAnimation.TRIDENT

    override fun handleUseTick(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction? {
        val tick = USE_DURATION - remainingUseTicks
        logic.handleChargeTick(entity, itemStack.clone(), tick)
        return null
    }

    override fun handleUseStopped(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction? {
        val chargeTime = USE_DURATION - remainingUseTicks
        if (chargeTime < chargeThreshold)
            return null
        val effectiveChargeTime = maxOf(chargeTime, TridentItem.THROW_THRESHOLD_TIME)
        val result = logic.release(entity, hand, itemStack.clone(), effectiveChargeTime)
            ?: return null
        return ItemAction.ConvertStack(result)
    }

    //<editor-fold desc="disabling client-side prediction if necessary">
    override fun handleEquipmentTick(player: Player, itemStack: ItemStack, slot: EquipmentSlot) {
        if (logic == TridentLogic.Vanilla || !slot.isHand)
            return

        val currentCanUse = itemStack.persistentDataContainer.has(CAN_USE_TRIDENT_KEY)
        val canUse = logic.canCharge(player, itemStack.clone())

        if (currentCanUse && !canUse) {
            itemStack.editPersistentDataContainer { pdc -> pdc.remove(CAN_USE_TRIDENT_KEY) }
            player.inventory.setItem(slot, itemStack)
        } else if (!currentCanUse && canUse) {
            itemStack.editPersistentDataContainer { pdc ->
                pdc.set(
                    CAN_USE_TRIDENT_KEY,
                    PersistentDataType.BOOLEAN,
                    true
                )
            }
            player.inventory.setItem(slot, itemStack)
        }
    }

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType {
        if (logic == TridentLogic.Vanilla || server.persistentDataContainer.has(CAN_USE_TRIDENT_KEY))
            return ItemType.TRIDENT
        return client
    }
    //</editor-fold>

    override fun toString(itemStack: ItemStack): String =
        "Trident(chargeThreshold=$chargeThreshold, logic=${logic::class.simpleName})"

    companion object : ItemBehaviorFactory<Trident> {

        private val defaultFactory by lazy { Trident() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Trident =
            defaultFactory.create(entry, config)

    }

}
