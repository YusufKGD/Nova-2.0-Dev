@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.projectile.FishingHook
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.level.gameevent.GameEvent
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.entity.Entity
import org.bukkit.entity.FishHook
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.orElse
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage.PRE_WORLD
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskLater
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.NovaItem
import net.minecraft.world.item.ItemStack as NmsItemStack

/**
 * Defines custom behavior for a [FishingRod] when casting and reeling in.
 */
interface FishingRodLogic {

    /**
     * Whether [player] can currently cast [rod].
     */
    fun canCast(player: Player, rod: ItemStack): Boolean = true

    /**
     * Called right after a [hook] is spawned for [player] casting [rod] from [hand].
     */
    fun onCast(player: Player, rod: ItemStack, hand: EquipmentSlot, hook: FishHook) = Unit

    /**
     * Called right after [player] reels in [hook] using [rod] in [hand], with the vanilla durability [damage] incurred.
     * Returns the final durability damage to apply to the rod.
     */
    fun onReel(player: Player, rod: ItemStack, hand: EquipmentSlot, hook: FishHook, damage: Int): Int = damage

    /**
     * Called when a fish bites the [hook] cast by [player] with [rod] in [hand].
     */
    fun onBite(player: Player, rod: ItemStack, hand: EquipmentSlot, hook: FishHook) = Unit

    /**
     * Called when [player] catches [caught] on [hook] using [rod] in [hand].
     */
    fun onCatch(player: Player, rod: ItemStack, hand: EquipmentSlot, hook: FishHook, caught: Entity?) = Unit

    /**
     * Default vanilla-faithful fishing rod logic.
     */
    object Vanilla : FishingRodLogic

}

/**
 * Creates a factory for [FishingRod] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param luckBonus Inherent fishing luck bonus added on top of the Luck of the Sea enchantment. Defaults to `0`.
 * Used when `luck_bonus` is not specified in the config.
 *
 * @param lureSpeedBonus Inherent fishing time reduction (in ticks) added on top of the Lure enchantment. Defaults to `0`.
 * Used when `lure_speed_bonus` is not specified in the config.
 *
 * @param castSound Sound played when casting the bobber, or `null` for silence. Defaults to `minecraft:entity.fishing_bobber.throw`.
 * Used when `cast_sound` is not specified in the config.
 *
 * @param retrieveSound Sound played when reeling in the bobber, or `null` for silence. Defaults to `minecraft:entity.fishing_bobber.retrieve`.
 * Used when `retrieve_sound` is not specified in the config.
 *
 * @param logic Optional [FishingRodLogic] callbacks for custom casting/reeling behavior.
 */
fun FishingRod(
    luckBonus: Int = 0,
    lureSpeedBonus: Int = 0,
    castSound: Key? = SoundEventKeys.ENTITY_FISHING_BOBBER_THROW.key(),
    retrieveSound: Key? = SoundEventKeys.ENTITY_FISHING_BOBBER_RETRIEVE.key(),
    logic: FishingRodLogic = FishingRodLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    FishingRod(
        luckBonus = cfg.entry(luckBonus, "luck_bonus"),
        lureSpeedBonus = cfg.entry(lureSpeedBonus, "lure_speed_bonus"),
        castSound = cfg.optionalEntry<Key>("cast_sound").orElse(castSound),
        retrieveSound = cfg.optionalEntry<Key>("retrieve_sound").orElse(retrieveSound),
        logic = logic
    )
}

/**
 * Allows items to behave like fishing rods with native bobber casting/reeling, client-side fishing line
 * rendering, Luck of the Sea / Lure enchantments, inherent luck & lure bonuses, and custom sounds/callbacks.
 */
class FishingRod(
    luckBonus: Provider<Int>,
    lureSpeedBonus: Provider<Int>,
    castSound: Provider<Key?>,
    retrieveSound: Provider<Key?>,
    internal val logic: FishingRodLogic = FishingRodLogic.Vanilla
) : ItemBehavior {

    /**
     * Inherent fishing luck bonus added on top of Luck of the Sea.
     */
    val luckBonus: Int by luckBonus

    /**
     * Inherent lure speed bonus (in ticks) added on top of Lure.
     */
    val lureSpeedBonus: Int by lureSpeedBonus

    /**
     * The key of the sound played when casting the fishing bobber.
     */
    val castSoundKey: Key? by castSound

    /**
     * The sound played when casting the fishing bobber, or `null` if silent or a custom resource-pack sound.
     */
    val castSound: Sound?
        get() = castSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * The key of the sound played when retrieving the fishing bobber.
     */
    val retrieveSoundKey: Key? by retrieveSound

    /**
     * The sound played when retrieving the fishing bobber, or `null` if silent or a custom resource-pack sound.
     */
    val retrieveSound: Sound?
        get() = retrieveSoundKey?.let(Registry.SOUND_EVENT::get)

    override val tags = provider(
        setOf(
            ItemTypeTags.ENCHANTABLE_FISHING,
            ItemTypeTags.ENCHANTABLE_DURABILITY
        )
    )

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass

        val serverPlayer = player.serverPlayer
        val serverLevel = serverPlayer.level()
        val nmsHand = hand.nmsInteractionHand
        val nmsStack = itemStack.unwrap()

        val existingHook = serverPlayer.fishing
        if (existingHook != null) {
            val bukkitHook = existingHook.bukkitEntity as FishHook
            val baseDamage = existingHook.retrieve(nmsStack, nmsHand)
            if (!existingHook.isRemoved && serverPlayer.fishing === existingHook)
                return InteractionResult.Pass

            val finalDamage = logic.onReel(player, itemStack.clone(), hand, bukkitHook, baseDamage)

            retrieveSoundKey?.toNmsSoundHolder()?.value()?.let { sound ->
                // Client-side ItemType.FISHING_ROD predicts vanilla retrieve sound locally; exclude acting player for default sound
                val excludePlayer = if (retrieveSoundKey == SoundEventKeys.ENTITY_FISHING_BOBBER_RETRIEVE.key()) serverPlayer else null
                serverLevel.playSound(
                    excludePlayer,
                    serverPlayer.x,
                    serverPlayer.y,
                    serverPlayer.z,
                    sound,
                    SoundSource.NEUTRAL,
                    1.0f,
                    0.4f / (serverLevel.random.nextFloat() * 0.4f + 0.8f)
                )
            }
            nmsStack.causeUseVibration(serverPlayer, GameEvent.ITEM_INTERACT_FINISH)

            val action = if (finalDamage > 0) ItemAction.Damage(finalDamage) else ItemAction.None
            return InteractionResult.Success(swing = true, action = action)
        }

        if (!logic.canCast(player, itemStack.clone()))
            return InteractionResult.Fail

        val enchantTimeReduction =
            (EnchantmentHelper.getFishingTimeReduction(serverLevel, nmsStack, serverPlayer) * 20.0f).toInt()
        val enchantLuck = EnchantmentHelper.getFishingLuckBonus(serverLevel, nmsStack, serverPlayer)
        val totalLuck = (enchantLuck + luckBonus).coerceAtLeast(0)
        val totalSpeed = (enchantTimeReduction + lureSpeedBonus).coerceAtLeast(0)

        val hook = FishingHook(serverPlayer, serverLevel, totalLuck, totalSpeed)
        val bukkitHook = hook.bukkitEntity as FishHook
        val fishEvent = PlayerFishEvent(player, null, bukkitHook, hand, PlayerFishEvent.State.FISHING)
        if (!fishEvent.callEvent()) {
            serverPlayer.fishing = null
            return InteractionResult.Pass
        }

        castSoundKey?.toNmsSoundHolder()?.value()?.let { sound ->
            serverLevel.playSound(
                null,
                serverPlayer.x,
                serverPlayer.y,
                serverPlayer.z,
                sound,
                SoundSource.NEUTRAL,
                0.5f,
                0.4f / (serverLevel.random.nextFloat() * 0.4f + 0.8f)
            )
        }
        Projectile.spawnProjectile(hook, serverLevel, nmsStack)
        nmsStack.causeUseVibration(serverPlayer, GameEvent.ITEM_INTERACT_START)
        logic.onCast(player, itemStack.clone(), hand, bukkitHook)

        return InteractionResult.Success(swing = true, action = ItemAction.None)
    }

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        ItemType.FISHING_ROD

    override fun toString(itemStack: ItemStack): String =
        "FishingRod(luckBonus=$luckBonus, lureSpeedBonus=$lureSpeedBonus)"

    companion object : ItemBehaviorFactory<FishingRod> {

        private val defaultFactory by lazy { FishingRod() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): FishingRod =
            defaultFactory.create(entry, config)

        /**
         * Reels in the player's currently active bobber for [rod] in [hand] and optionally recasts after [recastDelayTicks].
         */
        fun autoReel(player: Player, hand: EquipmentSlot, recastDelayTicks: Long = -1L) {
            val serverPlayer = player.serverPlayer
            val hook = serverPlayer.fishing ?: return
            val stack = player.inventory.getItem(hand)
            if (stack.isEmpty) return
            val nmsStack = stack.unwrap()
            val novaItem = nmsStack.item as? NovaItem ?: return
            val behavior = novaItem.getBehaviorOrNull(FishingRod::class.java) ?: return

            val bukkitHook = hook.bukkitEntity as FishHook
            val baseDamage = hook.retrieve(nmsStack, hand.nmsInteractionHand)
            if (!hook.isRemoved && serverPlayer.fishing === hook)
                return

            val finalDamage = behavior.logic.onReel(player, stack.clone(), hand, bukkitHook, baseDamage)
            behavior.retrieveSoundKey?.toNmsSoundHolder()?.value()?.let { sound ->
                serverPlayer.level().playSound(
                    null, serverPlayer.x, serverPlayer.y, serverPlayer.z,
                    sound, SoundSource.NEUTRAL, 1.0f,
                    0.4f / (serverPlayer.level().random.nextFloat() * 0.4f + 0.8f)
                )
            }
            if (finalDamage > 0) {
                ItemAction.Damage(finalDamage).apply(player, hand)
            }

            if (recastDelayTicks >= 0L) {
                runTaskLater(recastDelayTicks) {
                    if (!player.isOnline || player.isDead) return@runTaskLater
                    val currentStack = player.inventory.getItem(hand)
                    if (currentStack.isEmpty || serverPlayer.fishing != null) return@runTaskLater
                    val currentNova = currentStack.unwrap().item as? NovaItem ?: return@runTaskLater
                    val currentBehavior = currentNova.getBehaviorOrNull(FishingRod::class.java) ?: return@runTaskLater
                    if (currentBehavior !== behavior) return@runTaskLater
                    val ctx = Context.intention(ItemUse)
                        .param(ItemUse.SOURCE_ENTITY, player)
                        .param(ItemUse.HELD_HAND, hand)
                        .param(ItemUse.HELD_ITEM_STACK, currentStack)
                        .build()
                    currentBehavior.use(currentStack, ctx)
                }
            }
        }

        /**
         * Returns whether [nmsStack] is a Nova item with the [FishingRod] behavior.
         * Called by `FishingHookMixin` so active bobbers are not discarded while holding a custom fishing rod.
         */
        @JvmStatic
        fun isNovaFishingRod(nmsStack: NmsItemStack): Boolean =
            (nmsStack.item as? NovaItem)?.hasBehavior(FishingRod::class.java) == true

    }

}

internal object FishingRodListener : Listener {

    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleFishEvent(event: PlayerFishEvent) {
        if (event.state != PlayerFishEvent.State.BITE &&
            event.state != PlayerFishEvent.State.CAUGHT_FISH &&
            event.state != PlayerFishEvent.State.CAUGHT_ENTITY
        ) return

        val player = event.player
        val hand = event.hand ?: findRodHand(player) ?: return
        val stack = player.inventory.getItem(hand)
        val novaItem = stack.unwrap().item as? NovaItem ?: return
        val behavior = novaItem.getBehaviorOrNull(FishingRod::class.java) ?: return

        when (event.state) {
            PlayerFishEvent.State.BITE -> behavior.logic.onBite(player, stack.clone(), hand, event.hook)
            PlayerFishEvent.State.CAUGHT_FISH, PlayerFishEvent.State.CAUGHT_ENTITY ->
                behavior.logic.onCatch(player, stack.clone(), hand, event.hook, event.caught)
            else -> Unit
        }
    }

    private fun findRodHand(player: Player): EquipmentSlot? {
        for (slot in listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            val stack = player.inventory.getItem(slot)
            if ((stack.unwrap().item as? NovaItem)?.hasBehavior(FishingRod::class.java) == true)
                return slot
        }
        return null
    }

}
