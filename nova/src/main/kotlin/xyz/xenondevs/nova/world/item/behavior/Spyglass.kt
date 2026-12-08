@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Abilities
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.item.Items
import net.minecraft.world.item.SpyglassItem
import net.minecraft.world.item.component.Consumable
import net.minecraft.world.item.equipment.Equippable
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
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
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.toIdentifier
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.logic.PacketItems
import java.util.Optional
import java.util.UUID
import kotlin.math.abs
import net.minecraft.world.entity.EquipmentSlot as NmsEquipmentSlot
import net.minecraft.world.item.ItemStack as NmsItemStack
import net.minecraft.world.item.ItemUseAnimation as NmsItemUseAnimation

/**
 * Defines custom behavior for a [Spyglass] when scoping.
 */
interface SpyglassLogic {

    /**
     * Whether [entity] can currently begin scoping with [spyglass].
     */
    fun canScope(entity: LivingEntity, spyglass: ItemStack): Boolean = true

    /**
     * Called when [entity] starts looking through [spyglass] in [hand].
     */
    fun onStartScoping(entity: LivingEntity, spyglass: ItemStack, hand: EquipmentSlot) = Unit

    /**
     * Called every tick while [entity] is looking through [spyglass] in [hand], with [tick] counting up from `0`.
     */
    fun handleScopeTick(entity: LivingEntity, spyglass: ItemStack, hand: EquipmentSlot, tick: Int) = Unit

    /**
     * Called when [entity] stops looking through [spyglass] in [hand] after [duration] ticks.
     */
    fun onStopScoping(entity: LivingEntity, spyglass: ItemStack, hand: EquipmentSlot, duration: Int) = Unit

    /**
     * Default vanilla-faithful spyglass logic.
     */
    object Vanilla : SpyglassLogic

}

/**
 * Creates a factory for [Spyglass] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param useDuration The maximum duration in ticks the spyglass can be held up before stopping.
 * Defaults to `1200` (vanilla spyglass duration).
 * Used when `use_duration` is not specified in the config.
 *
 * @param useSound The sound played when the player begins looking through the spyglass, or `null` for silence.
 * Defaults to `minecraft:item.spyglass.use`.
 * Used when `use_sound` is not specified in the config.
 *
 * @param stopUsingSound The sound played when the player stops looking through the spyglass, or `null` for silence.
 * Defaults to `minecraft:item.spyglass.stop_using`.
 * Used when `stop_using_sound` is not specified in the config.
 *
 * @param zoom Optional custom zoom multiplier (for example `2.0f` for 2×, `10.0f` for vanilla 10×, `15.0f` for 15×),
 * or `null` to use vanilla zoom (10×). When both [zoom] is `null` and [overlay] is [Spyglass.VANILLA_OVERLAY],
 * the native vanilla spyglass client item is used directly with zero extra packets.
 * Used when `zoom` is not specified in the config.
 *
 * @param overlay Optional fullscreen camera overlay texture key (for example `novashowcase:misc/eagle_scope`,
 * resolved to `assets/<namespace>/textures/<path>.png`), or `null` for no scope overlay.
 * Defaults to [Spyglass.VANILLA_OVERLAY] (`minecraft:misc/spyglass_scope`).
 * Used when `overlay` is not specified in the config.
 *
 * @param logic Optional [SpyglassLogic] callbacks for custom scoping conditions, per-tick effects, and end callbacks.
 */
fun Spyglass(
    useDuration: Int = SpyglassItem.USE_DURATION,
    useSound: Key? = SoundEventKeys.ITEM_SPYGLASS_USE.key(),
    stopUsingSound: Key? = SoundEventKeys.ITEM_SPYGLASS_STOP_USING.key(),
    zoom: Float? = null,
    overlay: Key? = Spyglass.VANILLA_OVERLAY,
    logic: SpyglassLogic = SpyglassLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Spyglass(
        useDuration = cfg.entry(useDuration, "use_duration"),
        useSound = cfg.optionalEntry<Key>("use_sound").orElse(useSound),
        stopUsingSound = cfg.optionalEntry<Key>("stop_using_sound").orElse(stopUsingSound),
        zoom = cfg.optionalEntry<Float>("zoom").orElse(zoom),
        overlay = cfg.optionalEntry<Key>("overlay").orElse(overlay),
        logic = logic
    )
}

/**
 * Makes items act like spyglasses with configurable zoom FOV, optional custom scope overlay, and start/stop sounds.
 */
class Spyglass(
    useDuration: Provider<Int>,
    useSound: Provider<Key?>,
    stopUsingSound: Provider<Key?>,
    zoom: Provider<Float?> = provider(null),
    overlay: Provider<Key?> = provider(VANILLA_OVERLAY),
    private val logic: SpyglassLogic = SpyglassLogic.Vanilla
) : ItemBehavior {

    /**
     * The maximum duration in ticks the spyglass can be held up.
     */
    val useDuration: Int by useDuration

    /**
     * The key of the sound played when beginning to look through the spyglass.
     */
    val useSoundKey: Key? by useSound

    /**
     * The sound played when beginning to look through the spyglass, or `null` if silent or a custom resource-pack sound.
     */
    val useSound: Sound?
        get() = useSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * The key of the sound played when stopping looking through the spyglass.
     */
    val stopUsingSoundKey: Key? by stopUsingSound

    /**
     * The sound played when stopping looking through the spyglass, or `null` if silent or a custom resource-pack sound.
     */
    val stopUsingSound: Sound?
        get() = stopUsingSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * Custom zoom multiplier, or `null` for default vanilla zoom (`10.0f`).
     */
    val zoom: Float? by zoom

    /**
     * Fullscreen camera overlay texture key, or `null` for no scope overlay.
     */
    val overlay: Key? by overlay

    /**
     * Whether this spyglass uses unmodified vanilla zoom and vanilla scope overlay.
     */
    internal val usesVanillaClientItem: Boolean
        get() = zoom == null && overlay == VANILLA_OVERLAY

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val entity = ctx[ItemUse.SOURCE_LIVING_ENTITY] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass

        if (!logic.canScope(entity, itemStack.clone()))
            return InteractionResult.Fail

        playSound(entity, useSoundKey)
        entity.startUsingItem(hand)
        if (!usesVanillaClientItem && entity is Player) {
            SpyglassSessionManager.startScoping(entity, this)
        }
        logic.onStartScoping(entity, itemStack.clone(), hand)
        return InteractionResult.Success(swing = false, action = ItemAction.None)
    }

    override fun handleUseTick(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction? {
        if (!usesVanillaClientItem && entity is Player) {
            SpyglassSessionManager.tickScoping(entity)
        }
        val tick = (useDuration - remainingUseTicks).coerceAtLeast(0)
        logic.handleScopeTick(entity, itemStack.clone(), hand, tick)
        return null
    }

    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int =
        if (logic.canScope(entity, itemStack.clone())) useDuration else 0

    override fun modifyUseAnimation(itemStack: ItemStack, animation: ItemUseAnimation): ItemUseAnimation =
        ItemUseAnimation.SPYGLASS

    override fun handleUseStopped(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction {
        if (entity is Player) {
            SpyglassSessionManager.stopScoping(entity)
        }
        playSound(entity, stopUsingSoundKey)
        logic.onStopScoping(entity, itemStack.clone(), hand, (useDuration - remainingUseTicks).coerceAtLeast(0))
        return ItemAction.None
    }

    override fun handleUseFinished(entity: LivingEntity, itemStack: ItemStack, hand: EquipmentSlot): ItemAction {
        if (entity is Player) {
            SpyglassSessionManager.stopScoping(entity)
        }
        playSound(entity, stopUsingSoundKey)
        logic.onStopScoping(entity, itemStack.clone(), hand, useDuration)
        return ItemAction.None
    }

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        if (usesVanillaClientItem) ItemType.SPYGLASS else client

    override fun modifyClientSideStack(player: Player?, server: ItemStack, client: ItemStack): ItemStack {
        if (!usesVanillaClientItem) {
            val nmsClient = client.unwrap()
            if (!nmsClient.has(DataComponents.CONSUMABLE)) {
                nmsClient.set(
                    DataComponents.CONSUMABLE,
                    Consumable(
                        useDuration.coerceAtLeast(1) / 20f,
                        NmsItemUseAnimation.SPYGLASS,
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY),
                        false,
                        emptyList()
                    )
                )
            }
        }
        return client
    }

    private fun playSound(entity: LivingEntity, soundKey: Key?) {
        val sound = soundKey?.toNmsSoundHolder()?.value() ?: return
        val nmsEntity = entity.nmsEntity
        // Only exclude acting player when client predicts the vanilla spyglass sound locally
        val excludeActor = usesVanillaClientItem &&
            (soundKey == SoundEventKeys.ITEM_SPYGLASS_USE.key() || soundKey == SoundEventKeys.ITEM_SPYGLASS_STOP_USING.key()) &&
            nmsEntity is net.minecraft.world.entity.player.Player
        nmsEntity.level().playSound(
            if (excludeActor) nmsEntity else null,
            nmsEntity.x, nmsEntity.y, nmsEntity.z,
            sound, nmsEntity.soundSource, 1.0f, 1.0f
        )
    }

    override fun toString(itemStack: ItemStack): String =
        "Spyglass(useDuration=$useDuration, useSound=${useSoundKey?.asString()}, stopUsingSound=${stopUsingSoundKey?.asString()}, zoom=$zoom, overlay=${overlay?.asString()})"

    companion object : ItemBehaviorFactory<Spyglass> {

        /**
         * Vanilla spyglass zoom factor (`10.0f`, corresponding to Minecraft's hardcoded `0.1f` FOV modifier).
         */
        const val DEFAULT_ZOOM: Float = 10.0f

        /**
         * Vanilla spyglass scope overlay texture key (`minecraft:misc/spyglass_scope`).
         */
        val VANILLA_OVERLAY: Key = Key.key("minecraft", "misc/spyglass_scope")

        private val defaultFactory by lazy { Spyglass() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Spyglass =
            defaultFactory.create(entry, config)

        /**
         * Solves Minecraft's `AbstractClientPlayer.getFieldOfViewModifier` equation
         * `f = (flying ? 1.1 : 1.0) * ((movementSpeed / walkingSpeed) + 1.0) / 2.0`
         * for the `walkingSpeed` value that produces an FOV modifier of `1.0 / zoom`.
         */
        internal fun calculateZoomWalkingSpeed(movementSpeed: Double, flying: Boolean, zoom: Float): Float {
            val safeZoom = zoom.coerceAtLeast(1.0f).toDouble()
            if (movementSpeed <= 0.0)
                return 0.1f
            val targetFov = 1.0 / safeZoom
            val flyMultiplier = if (flying) 1.1 else 1.0
            var denom = 2.0 * (targetFov / flyMultiplier) - 1.0
            if (abs(denom) < 1e-4) {
                denom = if (denom >= 0.0) 1e-4 else -1e-4
            }
            return (movementSpeed / denom).toFloat()
        }

    }

}

internal object SpyglassSessionManager : Listener {

    private data class Session(
        val zoom: Float?,
        val hasOverlay: Boolean,
        var lastMovementSpeed: Double,
        var lastFlying: Boolean
    )

    private val activeSessions = HashMap<UUID, Session>()

    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
    }

    fun startScoping(player: Player, behavior: Spyglass) {
        val serverPlayer = player.serverPlayer
        val effectiveZoom = (behavior.zoom ?: Spyglass.DEFAULT_ZOOM).coerceAtLeast(1.0f)
        val activeZoom = effectiveZoom.takeIf { it > 1.0f }
        val overlayKey = behavior.overlay
        val movementSpeed = serverPlayer.getAttributeValue(Attributes.MOVEMENT_SPEED)
        val flying = serverPlayer.abilities.flying

        activeSessions[player.uniqueId] = Session(activeZoom, overlayKey != null, movementSpeed, flying)

        if (activeZoom != null) {
            sendZoomAbilities(serverPlayer, movementSpeed, flying, activeZoom)
        }
        if (overlayKey != null) {
            sendOverlayHelmet(player, serverPlayer, overlayKey)
        }
    }

    fun tickScoping(player: Player) {
        val session = activeSessions[player.uniqueId] ?: return
        val zoom = session.zoom ?: return
        val serverPlayer = player.serverPlayer
        val movementSpeed = serverPlayer.getAttributeValue(Attributes.MOVEMENT_SPEED)
        val flying = serverPlayer.abilities.flying
        if (movementSpeed != session.lastMovementSpeed || flying != session.lastFlying) {
            session.lastMovementSpeed = movementSpeed
            session.lastFlying = flying
            sendZoomAbilities(serverPlayer, movementSpeed, flying, zoom)
        }
    }

    fun stopScoping(player: Player) {
        val session = activeSessions.remove(player.uniqueId) ?: return
        val serverPlayer = player.serverPlayer
        if (session.zoom != null) {
            serverPlayer.onUpdateAbilities()
        }
        if (session.hasOverlay) {
            val realHead = serverPlayer.getItemBySlot(NmsEquipmentSlot.HEAD).copy()
            serverPlayer.connection.send(
                ClientboundContainerSetSlotPacket(
                    0,
                    serverPlayer.inventoryMenu.incrementStateId(),
                    InventoryMenu.ARMOR_SLOT_START,
                    realHead
                )
            )
        }
    }

    private fun sendZoomAbilities(serverPlayer: ServerPlayer, movementSpeed: Double, flying: Boolean, zoom: Float) {
        val walkingSpeed = Spyglass.calculateZoomWalkingSpeed(movementSpeed, flying, zoom)
        val abilities = Abilities().apply {
            apply(serverPlayer.abilities.pack())
            setWalkingSpeed(walkingSpeed)
        }
        serverPlayer.connection.send(ClientboundPlayerAbilitiesPacket(abilities))
    }

    private fun sendOverlayHelmet(player: Player, serverPlayer: ServerPlayer, overlay: Key) {
        val overlayId = overlay.toIdentifier()
        val realHead = serverPlayer.getItemBySlot(NmsEquipmentSlot.HEAD)
        val fakeHelmet = if (realHead.isEmpty) {
            NmsItemStack(Items.PAPER).apply {
                set(
                    DataComponents.EQUIPPABLE,
                    Equippable.builder(NmsEquipmentSlot.HEAD)
                        .setCameraOverlay(overlayId)
                        .build()
                )
                set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace("air"))
            }
        } else {
            // Leave raw server stack; PacketItems.handleSetSlotPacket will convert it once without double-processing
            val copyHead = realHead.copy()
            val existing = copyHead.get(DataComponents.EQUIPPABLE)
            val updated = if (existing != null) {
                Equippable(
                    NmsEquipmentSlot.HEAD,
                    existing.equipSound(),
                    existing.assetId(),
                    Optional.of(overlayId),
                    existing.allowedEntities(),
                    existing.dispensable(),
                    existing.swappable(),
                    existing.damageOnHurt(),
                    existing.equipOnInteract(),
                    existing.canBeSheared(),
                    existing.shearingSound()
                )
            } else {
                Equippable.builder(NmsEquipmentSlot.HEAD)
                    .setCameraOverlay(overlayId)
                    .build()
            }
            copyHead.set(DataComponents.EQUIPPABLE, updated)
            copyHead
        }

        serverPlayer.connection.send(
            ClientboundContainerSetSlotPacket(
                0,
                serverPlayer.inventoryMenu.incrementStateId(),
                InventoryMenu.ARMOR_SLOT_START,
                fakeHelmet
            )
        )
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleItemHeld(event: PlayerItemHeldEvent) {
        stopScoping(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleSwapHand(event: PlayerSwapHandItemsEvent) {
        stopScoping(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleInventoryOpen(event: InventoryOpenEvent) {
        (event.player as? Player)?.let(::stopScoping)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleDeath(event: PlayerDeathEvent) {
        stopScoping(event.entity)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleChangedWorld(event: PlayerChangedWorldEvent) {
        stopScoping(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleQuit(event: PlayerQuitEvent) {
        activeSessions.remove(event.player.uniqueId)
    }

}
