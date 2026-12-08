@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.minecraft.core.Holder
import net.minecraft.core.component.DataComponents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.item.component.InstrumentComponent
import net.minecraft.world.item.component.UseCooldown
import net.minecraft.world.level.gameevent.GameEvent
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.combinedProvider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.component.adventure.toNMSComponent
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.toIdentifier
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider
import xyz.xenondevs.nova.world.item.novaItem
import java.util.*
import net.minecraft.world.item.Instrument as NmsInstrument

/**
 * Defines custom behavior for an [Instrument] item when played.
 */
interface InstrumentLogic {

    /**
     * Whether [player] can currently play [instrument] in [hand].
     */
    fun canPlay(player: Player, instrument: ItemStack, hand: EquipmentSlot): Boolean = true

    /**
     * Called immediately after [player] plays [instrument] in [hand].
     */
    fun onPlay(player: Player, instrument: ItemStack, hand: EquipmentSlot) = Unit

    /**
     * Default vanilla-faithful instrument logic.
     */
    object Vanilla : InstrumentLogic

}

/**
 * Creates a factory for [Instrument] behaviors (goat horns and custom musical instruments) using the given values,
 * if not specified otherwise in the item's config.
 *
 * @param sound The sound event key played when the instrument is blown.
 * Defaults to `minecraft:item.goat_horn.sound.0`.
 * Used when `sound` is not specified in the config.
 *
 * @param useDuration Duration in ticks that the instrument is played and placed on cooldown.
 * Defaults to `140` (7 seconds, matching vanilla goat horns).
 * Used when `use_duration` is not specified in the config.
 *
 * @param range Audible range in blocks (converted to sound volume `range / 16f`).
 * Defaults to `256.0f`.
 * Used when `range` is not specified in the config.
 *
 * @param durabilityDamage Durability damage applied each time the instrument is played.
 * Defaults to `0`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param description Tooltip description shown under the instrument's name.
 * Defaults to `Component.empty()`.
 * Used when `description` is not specified in the config.
 *
 * @param logic Optional [InstrumentLogic] callbacks for custom play gating and effects.
 */
fun Instrument(
    sound: Key = SoundEventKeys.ITEM_GOAT_HORN_SOUND_0.key(),
    useDuration: Int = 140,
    range: Float = 256.0f,
    durabilityDamage: Int = 0,
    description: Component = Component.empty(),
    logic: InstrumentLogic = InstrumentLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Instrument(
        sound = cfg.entry(sound, "sound"),
        useDuration = cfg.entry(useDuration, "use_duration"),
        range = cfg.entry(range, "range"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        description = cfg.entry(description, "description"),
        logic = logic
    )
}

/**
 * Makes items act like goat horns / musical instruments with `minecraft:instrument`, toot animation,
 * long-range sound emission, vibration game events, cooldowns, and optional durability cost.
 */
class Instrument(
    sound: Provider<Key>,
    useDuration: Provider<Int>,
    range: Provider<Float>,
    durabilityDamage: Provider<Int>,
    description: Provider<Component>,
    private val logic: InstrumentLogic = InstrumentLogic.Vanilla
) : ItemBehavior {

    /**
     * The key of the sound event played when the instrument is used.
     */
    val soundKey: Key by sound

    /**
     * The sound played when the instrument is used, or `null` if it is a custom resource-pack sound.
     */
    val sound: Sound?
        get() = Registry.SOUND_EVENT.get(soundKey)

    /**
     * The use & cooldown duration in ticks.
     */
    val useDuration: Int by useDuration

    /**
     * The audible range in blocks.
     */
    val range: Float by range

    /**
     * Durability damage applied each time the instrument is played.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Tooltip description for this instrument.
     */
    val description: Component by description

    override val tags = durabilityDamage.map { dmg ->
        if (dmg > 0) setOf(ItemTypeTags.ENCHANTABLE_DURABILITY) else emptySet()
    }

    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        this[DataComponents.INSTRUMENT] = combinedProvider(
            sound, useDuration, range, durabilityDamage, description
        ) { snd, duration, rng, dmg, desc ->
            val nmsInstrument = NmsInstrument(
                snd.toNmsSoundHolder(),
                duration / 20.0f,
                rng,
                dmg,
                desc.toNMSComponent()
            )
            InstrumentComponent(Holder.direct(nmsInstrument))
        }
    }

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass

        if (!logic.canPlay(player, itemStack.clone(), hand))
            return InteractionResult.Fail

        val serverPlayer = player.serverPlayer
        val nmsHand = hand.nmsInteractionHand
        val nmsStack = serverPlayer.getItemInHand(nmsHand)
        val instrument = nmsStack.get(DataComponents.INSTRUMENT)?.instrument()?.value()
            ?: return InteractionResult.Fail

        if (useDuration > 0) {
            serverPlayer.startUsingItem(nmsHand)
        }

        val level = serverPlayer.level()
        val soundEvent = instrument.soundEvent.value()
        val volume = instrument.range / 16.0f
        // Client-side ItemType.GOAT_HORN plays the instrument sound locally for the blowing player
        level.playSound(serverPlayer, serverPlayer, soundEvent, SoundSource.RECORDS, volume, 1.0f)
        level.gameEvent(GameEvent.INSTRUMENT_PLAY, serverPlayer.position(), GameEvent.Context.of(serverPlayer))

        logic.onPlay(player, itemStack.clone(), hand)

        val useCooldown = nmsStack.get(DataComponents.USE_COOLDOWN)
        val cooldownTicks = if (useCooldown != null) {
            Mth.floor(useCooldown.seconds() * 20.0f)
        } else {
            Mth.floor(instrument.useDuration * 20.0f)
        }
        if (cooldownTicks > 0) {
            serverPlayer.cooldowns.addCooldown(nmsStack, cooldownTicks)
        }

        val action = if (instrument.durabilityDamage > 0) {
            ItemAction.Damage(instrument.durabilityDamage)
        } else {
            ItemAction.None
        }

        return InteractionResult.Success(swing = false, action = action)
    }

    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int =
        useDuration.coerceAtLeast(0)

    override fun modifyUseAnimation(itemStack: ItemStack, animation: ItemUseAnimation): ItemUseAnimation =
        ItemUseAnimation.TOOT_HORN

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        ItemType.GOAT_HORN

    override fun modifyClientSideStack(player: Player?, server: ItemStack, client: ItemStack): ItemStack {
        if (useDuration > 0) {
            val nmsClient = client.unwrap()
            if (!nmsClient.has(DataComponents.USE_COOLDOWN)) {
                val key = server.novaItem?.key ?: return client
                nmsClient.set(
                    DataComponents.USE_COOLDOWN,
                    UseCooldown(useDuration / 20.0f, Optional.of(key.toIdentifier()))
                )
            }
        }
        return client
    }

    override fun toString(itemStack: ItemStack): String =
        "Instrument(sound=${soundKey.asString()}, useDuration=$useDuration, range=$range, durabilityDamage=$durabilityDamage)"

    companion object : ItemBehaviorFactory<Instrument> {

        private val defaultFactory by lazy { Instrument() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Instrument =
            defaultFactory.create(entry, config)

    }

}
