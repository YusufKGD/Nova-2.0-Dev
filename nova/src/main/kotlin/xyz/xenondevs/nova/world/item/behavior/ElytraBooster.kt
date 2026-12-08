@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent
import net.minecraft.core.component.DataComponents
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.projectile.FireworkRocketEntity
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.Fireworks
import org.bukkit.GameMode
import org.bukkit.entity.Firework
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction
import net.minecraft.world.item.ItemStack as NmsItemStack

/**
 * Defines custom behavior for an [ElytraBooster] when propelling a gliding player.
 */
interface ElytraBoosterLogic {

    /**
     * Whether [player] can currently trigger a boost using [booster] in [hand].
     */
    fun canBoost(player: Player, booster: ItemStack, hand: EquipmentSlot): Boolean = true

    /**
     * Called immediately after [player] launches [rocket] using [booster] in [hand].
     */
    fun onBoost(player: Player, booster: ItemStack, hand: EquipmentSlot, rocket: Firework) = Unit

    /**
     * Default vanilla-faithful elytra booster logic.
     */
    object Vanilla : ElytraBoosterLogic

}

/**
 * Creates a factory for [ElytraBooster] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * Allows an item to propel gliding players like a Firework Rocket without requiring the item to be a vanilla firework.
 * Supports both consumable boosters (like rockets) and reusable/durable boosters
 * (set `consume = false` and pair with [Damageable] and/or [Cooldown]).
 *
 * @param flightDuration The firework flight duration level (`1`, `2`, `3`, etc.) controlling boost duration.
 * Defaults to `1`.
 * Used when `flight_duration` is not specified in the config.
 *
 * @param consume Whether boosting consumes 1 item in non-creative mode.
 * Defaults to `true`.
 * Used when `consume` is not specified in the config.
 *
 * @param durabilityDamage Optional durability damage applied on boost when [consume] is `false`.
 * Defaults to `0`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param breakLeads Whether boosting breaks leads attached to the player (matching vanilla).
 * Defaults to `true`.
 * Used when `break_leads` is not specified in the config.
 *
 * @param logic Optional [ElytraBoosterLogic] callbacks for custom boost gating and effects.
 */
fun ElytraBooster(
    flightDuration: Int = 1,
    consume: Boolean = true,
    durabilityDamage: Int = 0,
    breakLeads: Boolean = true,
    logic: ElytraBoosterLogic = ElytraBoosterLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    ElytraBooster(
        flightDuration = cfg.entry(flightDuration, "flight_duration"),
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        breakLeads = cfg.entry(breakLeads, "break_leads"),
        logic = logic
    )
}

/**
 * Allows items to boost players gliding with an elytra or [Glider] item.
 */
class ElytraBooster(
    flightDuration: Provider<Int>,
    consume: Provider<Boolean>,
    durabilityDamage: Provider<Int>,
    breakLeads: Provider<Boolean>,
    private val logic: ElytraBoosterLogic = ElytraBoosterLogic.Vanilla
) : ItemBehavior {

    /**
     * Firework flight duration level controlling boost length.
     */
    val flightDuration: Int by flightDuration

    /**
     * Whether boosting consumes 1 item in survival mode.
     */
    val consume: Boolean by consume

    /**
     * Durability damage applied on boost when [consume] is `false`.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Whether boosting breaks leads attached to the player.
     */
    val breakLeads: Boolean by breakLeads

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass
        if (!player.isGliding)
            return InteractionResult.Pass
        if (!logic.canBoost(player, itemStack.clone(), hand))
            return InteractionResult.Fail

        val serverPlayer = player.serverPlayer
        val serverLevel = serverPlayer.level()
        val nmsStack = itemStack.unwrap()
        val fireworkStack = createFireworkStack(nmsStack)

        val delayed = Projectile.spawnProjectileDelayed(
            FireworkRocketEntity(serverLevel, fireworkStack, serverPlayer),
            serverLevel,
            fireworkStack
        ) { rocket ->
            rocket.spawningEntity = serverPlayer.uuid
        }

        val bukkitRocket = delayed.projectile.bukkitEntity as Firework
        val boostEvent = PlayerElytraBoostEvent(player, itemStack.clone(), bukkitRocket, hand)
        boostEvent.setShouldConsume(consume)
        if (!boostEvent.callEvent() || !delayed.attemptSpawn()) {
            serverPlayer.containerMenu.forceHeldSlot(hand.nmsInteractionHand)
            return InteractionResult.Fail
        }

        if (breakLeads && serverPlayer.dropAllLeashConnections(null)) {
            serverLevel.playSound(null, serverPlayer, SoundEvents.LEAD_BREAK, SoundSource.NEUTRAL, 1.0f, 1.0f)
        }

        logic.onBoost(player, itemStack.clone(), hand, bukkitRocket)

        val action = when {
            boostEvent.shouldConsume() && player.gameMode != GameMode.CREATIVE -> ItemAction.Consume()
            durabilityDamage > 0 && player.gameMode != GameMode.CREATIVE -> ItemAction.Damage(durabilityDamage)
            else -> ItemAction.None
        }

        return InteractionResult.Success(swing = true, action = action)
    }

    private fun createFireworkStack(original: NmsItemStack): NmsItemStack {
        val existingFireworks = original.get(DataComponents.FIREWORKS)
        val stack = NmsItemStack(Items.FIREWORK_ROCKET)
        stack.set(
            DataComponents.FIREWORKS,
            existingFireworks ?: Fireworks(flightDuration.coerceIn(0, 255), emptyList())
        )
        return stack
    }

    override fun toString(itemStack: ItemStack): String =
        "ElytraBooster(flightDuration=$flightDuration, consume=$consume, durabilityDamage=$durabilityDamage, breakLeads=$breakLeads)"

    companion object : ItemBehaviorFactory<ElytraBooster> {

        private val defaultFactory by lazy { ElytraBooster() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): ElytraBooster =
            defaultFactory.create(entry, config)

    }

}
