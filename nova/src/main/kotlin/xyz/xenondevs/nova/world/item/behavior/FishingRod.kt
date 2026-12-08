@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.projectile.FishingHook
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.level.gameevent.GameEvent
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.craftbukkit.entity.CraftFishHook
import org.bukkit.entity.Entity
import org.bukkit.entity.FishHook
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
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
import xyz.xenondevs.nova.util.nmsEquipmentSlot
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.util.runTaskLater
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.NovaItem
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.sqrt
import kotlin.random.Random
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
 * rendering, Luck of the Sea / Lure enchantments, multi-bobber enchantment support, inherent luck & lure
 * bonuses, and custom sounds/callbacks.
 */
class FishingRod(
    luckBonus: Provider<Int>,
    lureSpeedBonus: Provider<Int>,
    castSound: Provider<Key?>,
    retrieveSound: Provider<Key?>,
    internal val logic: FishingRodLogic = FishingRodLogic.Vanilla
) : ItemBehavior {

    val luckBonus: Int by luckBonus
    val lureSpeedBonus: Int by lureSpeedBonus
    val castSoundKey: Key? by castSound
    val castSound: Sound?
        get() = castSoundKey?.let(Registry.SOUND_EVENT::get)
    val retrieveSoundKey: Key? by retrieveSound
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
            val aliveExtras = FishingRodListener.getAliveExtraHooks(player.uniqueId)
            val totalDamage: Int
            val reeledBukkitHook: FishHook

            if (aliveExtras.isEmpty() || player.isSneaking) {
                // Single hook or Shift+Right-Click: reel ALL active hooks together
                reeledBukkitHook = existingHook.bukkitEntity as FishHook
                val baseDamage = FishingRodListener.retrievePrimaryHookOnly(player, existingHook, hand, nmsStack)
                if (!existingHook.isRemoved && serverPlayer.fishing === existingHook)
                    return InteractionResult.Pass
                val extraDamage = FishingRodListener.retrieveExtraHooks(player, hand, nmsStack)
                totalDamage = baseDamage + extraDamage
            } else {
                // Multi-hook normal Right-Click: reel ONLY the single hook the player is looking at
                val candidates = ArrayList<FishingHook>(1 + aliveExtras.size).apply {
                    add(existingHook)
                    addAll(aliveExtras)
                }
                val chosen = FishingRodListener.selectLookedAtHook(player, candidates)
                reeledBukkitHook = chosen.bukkitEntity as FishHook
                totalDamage = if (chosen === existingHook) {
                    val dmg = FishingRodListener.retrievePrimaryHookOnly(player, existingHook, hand, nmsStack)
                    if (!existingHook.isRemoved && serverPlayer.fishing === existingHook)
                        return InteractionResult.Pass
                    FishingRodListener.promoteNextExtraHook(player)
                    dmg
                } else {
                    FishingRodListener.retrieveSingleExtraHook(player, chosen, hand, nmsStack)
                }
            }

            val finalDamage = logic.onReel(player, itemStack.clone(), hand, reeledBukkitHook, totalDamage)

            retrieveSoundKey?.toNmsSoundHolder()?.value()?.let { sound ->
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
        private val extraHookProviders = CopyOnWriteArrayList<(Player, ItemStack) -> Int>()
        internal val extraHookIds = ConcurrentHashMap.newKeySet<Int>()
        private val pendingAutoReels = ConcurrentHashMap.newKeySet<Int>()

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): FishingRod =
            defaultFactory.create(entry, config)

        /**
         * Registers a provider returning the number of extra bobbers to cast alongside the primary
         * bobber for both vanilla fishing rods and custom Nova [FishingRod] items (e.g. a custom
         * `Hooking` enchantment returning its enchantment level `1` or `2`).
         */
        fun registerExtraHookProvider(provider: (Player, ItemStack) -> Int) {
            extraHookProviders += provider
        }

        internal fun computeExtraHookCount(player: Player, rod: ItemStack): Int {
            var total = 0
            for (provider in extraHookProviders) {
                total += provider(player, rod).coerceAtLeast(0)
            }
            return total.coerceIn(0, 4)
        }

        /**
         * Pure geometric helper selecting the index of the candidate hook closest to the player's
         * look ray (highest cosine similarity from eye position to hook position).
         */
        internal fun selectLookedAtHookIndex(
            eyeX: Double,
            eyeY: Double,
            eyeZ: Double,
            lookX: Double,
            lookY: Double,
            lookZ: Double,
            hookPositions: List<Triple<Double, Double, Double>>
        ): Int {
            if (hookPositions.size <= 1) return 0
            val lookLen = sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ)
            if (lookLen < 1e-9) return 0
            val nlx = lookX / lookLen
            val nly = lookY / lookLen
            val nlz = lookZ / lookLen

            var bestIdx = 0
            var bestDot = Double.NEGATIVE_INFINITY
            for (i in hookPositions.indices) {
                val [hx, hy, hz] = hookPositions[i]
                val dx = hx - eyeX
                val dy = hy - eyeY
                val dz = hz - eyeZ
                val dist = sqrt(dx * dx + dy * dy + dz * dz)
                val dot = if (dist < 1e-6) {
                    1.0
                } else {
                    (dx * nlx + dy * nly + dz * nlz) / dist
                }
                if (dot > bestDot) {
                    bestDot = dot
                    bestIdx = i
                }
            }
            return bestIdx
        }

        /**
         * Reels in ONLY the single biting bobber ([hook], or the player's primary bobber if null)
         * after [reelDelayTicks] (default `2L` ticks so Paper's `FishingHook.catchingFish()` finishes
         * setting `nibble > 0` after firing `PlayerFishEvent.State.BITE` and awards the fish/loot)
         * without disturbing any other active bobbers from multi-bobber enchantments, then recasts
         * a single replacement bobber after [recastDelayTicks].
         */
        fun autoReel(
            player: Player,
            hand: EquipmentSlot,
            recastDelayTicks: Long = -1L,
            hook: FishHook? = null,
            reelDelayTicks: Long = 2L
        ) {
            val targetNmsHook = (hook as? CraftFishHook)?.handle ?: player.serverPlayer.fishing ?: return
            val hookId = targetNmsHook.id
            if (!pendingAutoReels.add(hookId))
                return

            val delay = reelDelayTicks.coerceAtLeast(1L)
            runTaskLater(delay) {
                pendingAutoReels.remove(hookId)
                if (!player.isOnline || player.isDead) return@runTaskLater
                val serverPlayer = player.serverPlayer
                val stack = player.inventory.getItem(hand)
                if (stack.isEmpty) return@runTaskLater
                val nmsStack = stack.unwrap()
                val novaItem = nmsStack.item as? NovaItem ?: return@runTaskLater
                val behavior = novaItem.getBehaviorOrNull(FishingRod::class.java) ?: return@runTaskLater

                if (targetNmsHook.isRemoved) return@runTaskLater

                val isExtra = isExtraHook(targetNmsHook)
                val bukkitHook = targetNmsHook.bukkitEntity as FishHook

                // Always pull ONLY this single biting hook one-by-one!
                // If it was the primary hook and extra hooks are still active, promote one extra hook
                // to primary so all other bobbers remain undisturbed waiting for their own fish bites.
                val baseDamage = if (isExtra) {
                    FishingRodListener.retrieveSingleExtraHook(player, targetNmsHook, hand, nmsStack)
                } else {
                    val dmg = FishingRodListener.retrievePrimaryHookOnly(player, targetNmsHook, hand, nmsStack)
                    if (!targetNmsHook.isRemoved && serverPlayer.fishing === targetNmsHook)
                        return@runTaskLater
                    FishingRodListener.promoteNextExtraHook(player)
                    dmg
                }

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
                        if (currentStack.isEmpty) return@runTaskLater
                        val currentNova = currentStack.unwrap().item as? NovaItem ?: return@runTaskLater
                        val currentBehavior = currentNova.getBehaviorOrNull(FishingRod::class.java) ?: return@runTaskLater
                        if (currentBehavior !== behavior) return@runTaskLater

                        val maxTotalHooks = 1 + computeExtraHookCount(player, currentStack)
                        val activeTotalHooks = FishingRodListener.countActiveHooks(player)
                        if (activeTotalHooks >= maxTotalHooks)
                            return@runTaskLater

                        if (serverPlayer.fishing != null) {
                            // Another hook is still active in water; cast exactly 1 replacement bobber
                            val spreadDeg = (Random.nextFloat() * 24f) - 12f
                            FishingRodListener.spawnSingleExtraHook(player, hand, currentStack, spreadDeg)
                        } else {
                            // No hooks remain in water; cast a fresh primary (and any extras via listener)
                            val ctx = Context.intention(ItemUse)
                                .param(ItemUse.SOURCE_ENTITY, player)
                                .param(ItemUse.HELD_HAND, hand)
                                .param(ItemUse.HELD_ITEM_STACK, currentStack)
                                .build()
                            currentBehavior.use(currentStack, ctx)
                        }
                    }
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

        /**
         * Returns whether [hook] is a secondary multi-bobber hook tracked by Nova.
         * Called by `FishingHookMixin` so secondary hooks never overwrite `player.fishing`.
         */
        @JvmStatic
        fun isExtraHook(hook: FishingHook): Boolean =
            hook.id in extraHookIds

    }

}

internal object FishingRodListener : Listener {

    private val extraHooksByPlayer = ConcurrentHashMap<UUID, MutableList<FishingHook>>()
    private val retrievingPlayers = ConcurrentHashMap.newKeySet<UUID>()

    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
    }

    @EventHandler(priority = EventPriority.HIGH)
    private fun handleVanillaRodRightClick(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK)
            return
        if (event.useItemInHand() == Event.Result.DENY)
            return
        val hand = event.hand ?: return
        val item = event.item ?: return
        if (item.isEmpty) return
        val nmsStack = item.unwrap()
        // Only intercept vanilla minecraft:fishing_rod here; Nova FishingRod items handle this in FishingRod.use
        if (!nmsStack.`is`(Items.FISHING_ROD))
            return

        val player = event.player
        if (event.action == Action.RIGHT_CLICK_BLOCK && !player.isSneaking) {
            val clicked = event.clickedBlock
            @Suppress("DEPRECATION")
            if (clicked != null && clicked.blockType.isInteractable)
                return
        }

        val serverPlayer = player.serverPlayer
        val primary = serverPlayer.fishing ?: return
        val aliveExtras = getAliveExtraHooks(player.uniqueId)
        if (aliveExtras.isEmpty())
            return

        event.isCancelled = true
        val serverLevel = serverPlayer.level()
        val totalDamage = if (player.isSneaking) {
            // Shift + Right-Click: reel ALL active hooks together
            val baseDmg = retrievePrimaryHookOnly(player, primary, hand, nmsStack)
            if (!primary.isRemoved && serverPlayer.fishing === primary)
                return
            baseDmg + retrieveExtraHooks(player, hand, nmsStack)
        } else {
            // Normal Right-Click: reel ONLY the single hook the player is looking at
            val candidates = ArrayList<FishingHook>(1 + aliveExtras.size).apply {
                add(primary)
                addAll(aliveExtras)
            }
            val chosen = selectLookedAtHook(player, candidates)
            if (chosen === primary) {
                val dmg = retrievePrimaryHookOnly(player, primary, hand, nmsStack)
                if (!primary.isRemoved && serverPlayer.fishing === primary)
                    return
                promoteNextExtraHook(player)
                dmg
            } else {
                retrieveSingleExtraHook(player, chosen, hand, nmsStack)
            }
        }

        if (totalDamage > 0) {
            nmsStack.hurtAndBreak(totalDamage, serverPlayer, hand.nmsEquipmentSlot)
        }
        serverLevel.playSound(
            null,
            serverPlayer.x,
            serverPlayer.y,
            serverPlayer.z,
            net.minecraft.sounds.SoundEvents.FISHING_BOBBER_RETRIEVE,
            SoundSource.NEUTRAL,
            1.0f,
            0.4f / (serverLevel.random.nextFloat() * 0.4f + 0.8f)
        )
        nmsStack.causeUseVibration(serverPlayer, GameEvent.ITEM_INTERACT_FINISH)
        if (hand == EquipmentSlot.HAND) player.swingMainHand() else player.swingOffHand()
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleFishEvent(event: PlayerFishEvent) {
        val player = event.player
        val hookHandle = (event.hook as? CraftFishHook)?.handle

        // 1. Multi-bobber casting on ANY rod (vanilla OR Nova!) when primary bobber is cast
        if (event.state == PlayerFishEvent.State.FISHING) {
            if (hookHandle != null && FishingRod.isExtraHook(hookHandle))
                return
            val hand = event.hand ?: findAnyRodHand(player) ?: return
            val stack = player.inventory.getItem(hand)
            if (stack.isEmpty) return
            val extraCount = FishingRod.computeExtraHookCount(player, stack)
            if (extraCount > 0) {
                runTask {
                    if (!player.isOnline || player.isDead || player.serverPlayer.fishing == null)
                        return@runTask
                    val currentStack = player.inventory.getItem(hand)
                    if (currentStack.isEmpty) return@runTask
                    spawnExtraHooks(player, hand, currentStack, extraCount)
                }
            }
            return
        }

        // 2. Fallback if primary bobber is reeled externally (not via our controlled single/shift reel):
        //    if Shift-reeling pull remaining extras, otherwise promote an extra hook so other bobbers stay active!
        if (event.state == PlayerFishEvent.State.REEL_IN ||
            event.state == PlayerFishEvent.State.CAUGHT_FISH ||
            event.state == PlayerFishEvent.State.CAUGHT_ENTITY ||
            event.state == PlayerFishEvent.State.IN_GROUND ||
            event.state == PlayerFishEvent.State.FAILED_ATTEMPT
        ) {
            if (hookHandle != null && !FishingRod.isExtraHook(hookHandle) && player.uniqueId !in retrievingPlayers) {
                if (player.isSneaking) {
                    val hand = event.hand ?: findAnyRodHand(player) ?: EquipmentSlot.HAND
                    val stack = player.inventory.getItem(hand)
                    if (!stack.isEmpty) {
                        retrieveExtraHooks(player, hand, stack.unwrap())
                    } else {
                        clearExtraHooks(player.uniqueId)
                    }
                } else {
                    runTask {
                        if (player.isOnline && !player.isDead && player.serverPlayer.fishing == null) {
                            promoteNextExtraHook(player)
                        }
                    }
                }
            }
        }

        // 3. Forward BITE / CAUGHT callbacks to Nova FishingRodLogic
        if (event.state != PlayerFishEvent.State.BITE &&
            event.state != PlayerFishEvent.State.CAUGHT_FISH &&
            event.state != PlayerFishEvent.State.CAUGHT_ENTITY
        ) return

        val hand = event.hand ?: findNovaRodHand(player) ?: return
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

    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) = clearExtraHooks(event.player.uniqueId)

    @EventHandler
    private fun handleWorldChange(event: PlayerChangedWorldEvent) = clearExtraHooks(event.player.uniqueId)

    @EventHandler
    private fun handleDeath(event: PlayerDeathEvent) = clearExtraHooks(event.entity.uniqueId)

    private fun spawnExtraHooks(player: Player, hand: EquipmentSlot, rodStack: ItemStack, extraCount: Int) {
        clearExtraHooks(player.uniqueId)
        val angles = when (extraCount) {
            1 -> floatArrayOf(12f)
            2 -> floatArrayOf(-14f, 14f)
            3 -> floatArrayOf(-18f, 10f, 22f)
            else -> FloatArray(extraCount) { idx -> -20f + idx * (40f / (extraCount - 1).coerceAtLeast(1)) }
        }
        for (spreadDeg in angles) {
            spawnSingleExtraHook(player, hand, rodStack, spreadDeg)
        }
    }

    internal fun spawnSingleExtraHook(player: Player, hand: EquipmentSlot, rodStack: ItemStack, spreadDeg: Float) {
        val serverPlayer = player.serverPlayer
        val primary = serverPlayer.fishing ?: return
        val serverLevel = serverPlayer.level()
        val nmsStack = rodStack.unwrap()
        val novaBehavior = (nmsStack.item as? NovaItem)?.getBehaviorOrNull(FishingRod::class.java)

        val enchantTimeReduction =
            (EnchantmentHelper.getFishingTimeReduction(serverLevel, nmsStack, serverPlayer) * 20.0f).toInt()
        val enchantLuck = EnchantmentHelper.getFishingLuckBonus(serverLevel, nmsStack, serverPlayer)
        val totalLuck = (enchantLuck + (novaBehavior?.luckBonus ?: 0)).coerceAtLeast(0)
        val totalSpeed = (enchantTimeReduction + (novaBehavior?.lureSpeedBonus ?: 0)).coerceAtLeast(0)

        val savedYaw = serverPlayer.yRot
        serverPlayer.yRot = savedYaw + spreadDeg
        val extraHook = try {
            FishingHook(serverPlayer, serverLevel, totalLuck, totalSpeed)
        } finally {
            serverPlayer.yRot = savedYaw
            serverPlayer.fishing = primary
        }

        FishingRod.extraHookIds += extraHook.id
        extraHooksByPlayer.computeIfAbsent(player.uniqueId) { CopyOnWriteArrayList() }.add(extraHook)
        Projectile.spawnProjectile(extraHook, serverLevel, nmsStack)
        novaBehavior?.logic?.onCast(player, rodStack.clone(), hand, extraHook.bukkitEntity as FishHook)
    }

    internal fun getAliveExtraHooks(playerId: UUID): List<FishingHook> {
        val list = extraHooksByPlayer[playerId] ?: return emptyList()
        val alive = ArrayList<FishingHook>(list.size)
        for (hook in list) {
            if (hook.isRemoved) {
                list.remove(hook)
                FishingRod.extraHookIds.remove(hook.id)
            } else {
                alive += hook
            }
        }
        if (list.isEmpty()) extraHooksByPlayer.remove(playerId, list)
        return alive
    }

    internal fun countActiveHooks(player: Player): Int {
        val primary = player.serverPlayer.fishing
        val primaryCount = if (primary != null && !primary.isRemoved) 1 else 0
        return primaryCount + getAliveExtraHooks(player.uniqueId).size
    }

    internal fun selectLookedAtHook(player: Player, candidates: List<FishingHook>): FishingHook {
        if (candidates.size <= 1) return candidates.first()
        val eye = player.eyeLocation
        val dir = eye.direction
        val positions = candidates.map { Triple(it.x, it.y, it.z) }
        val idx = FishingRod.selectLookedAtHookIndex(eye.x, eye.y, eye.z, dir.x, dir.y, dir.z, positions)
        return candidates[idx]
    }

    internal fun retrievePrimaryHookOnly(
        player: Player,
        hook: FishingHook,
        hand: EquipmentSlot,
        nmsStack: NmsItemStack
    ): Int {
        val wasMarked = retrievingPlayers.add(player.uniqueId)
        return try {
            hook.retrieve(nmsStack, hand.nmsInteractionHand)
        } finally {
            if (wasMarked) retrievingPlayers.remove(player.uniqueId)
        }
    }

    internal fun promoteNextExtraHook(player: Player): FishingHook? {
        val list = extraHooksByPlayer[player.uniqueId] ?: return null
        while (list.isNotEmpty()) {
            val next = list.removeAt(0)
            FishingRod.extraHookIds.remove(next.id)
            if (!next.isRemoved) {
                player.serverPlayer.fishing = next
                if (list.isEmpty()) extraHooksByPlayer.remove(player.uniqueId, list)
                return next
            }
        }
        extraHooksByPlayer.remove(player.uniqueId, list)
        return null
    }

    internal fun retrieveSingleExtraHook(
        player: Player,
        hook: FishingHook,
        hand: EquipmentSlot,
        nmsStack: NmsItemStack
    ): Int {
        extraHooksByPlayer[player.uniqueId]?.remove(hook)
        val wasMarked = retrievingPlayers.add(player.uniqueId)
        return try {
            if (!hook.isRemoved) hook.retrieve(nmsStack, hand.nmsInteractionHand) else 0
        } finally {
            FishingRod.extraHookIds.remove(hook.id)
            if (wasMarked) retrievingPlayers.remove(player.uniqueId)
        }
    }

    internal fun retrieveExtraHooks(player: Player, hand: EquipmentSlot, nmsStack: NmsItemStack): Int {
        val list = extraHooksByPlayer.remove(player.uniqueId) ?: return 0
        if (list.isEmpty() || !retrievingPlayers.add(player.uniqueId))
            return 0
        var totalDamage = 0
        try {
            for (extra in list) {
                if (!extra.isRemoved) {
                    totalDamage += extra.retrieve(nmsStack, hand.nmsInteractionHand)
                }
                FishingRod.extraHookIds.remove(extra.id)
            }
        } finally {
            retrievingPlayers.remove(player.uniqueId)
        }
        return totalDamage
    }

    private fun clearExtraHooks(playerId: UUID) {
        val list = extraHooksByPlayer.remove(playerId) ?: return
        for (extra in list) {
            if (!extra.isRemoved) {
                extra.discard()
            }
            FishingRod.extraHookIds.remove(extra.id)
        }
    }

    private fun findNovaRodHand(player: Player): EquipmentSlot? {
        for (slot in listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            val stack = player.inventory.getItem(slot)
            if (!stack.isEmpty && (stack.unwrap().item as? NovaItem)?.hasBehavior(FishingRod::class.java) == true)
                return slot
        }
        return null
    }

    private fun findAnyRodHand(player: Player): EquipmentSlot? {
        for (slot in listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)) {
            val stack = player.inventory.getItem(slot)
            if (stack.isEmpty) continue
            val nms = stack.unwrap()
            if (nms.`is`(Items.FISHING_ROD) || FishingRod.isNovaFishingRod(nms))
                return slot
        }
        return null
    }

}
