@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.util.Prediction
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.SlotAccess
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.inventory.ClickAction
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.BundleItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.Bees
import net.minecraft.world.item.component.BundleContents
import net.minecraft.world.item.component.Consumable
import org.apache.commons.lang3.math.Fraction
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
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
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.RegistryEntrySet
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.asBukkitMirror
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.NovaItem
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider
import xyz.xenondevs.nova.world.item.itemType
import kotlin.jvm.optionals.getOrNull
import kotlin.math.roundToInt
import net.minecraft.world.entity.player.Player as NmsPlayer
import net.minecraft.world.item.ItemStack as NmsItemStack
import net.minecraft.world.item.ItemUseAnimation as NmsItemUseAnimation

/**
 * Defines custom behavior for a [Bundle] when inserting or removing items.
 */
interface BundleLogic {

    /**
     * Whether [item] can be inserted into [bundle] by [player].
     * Called in addition to vanilla bundle rules and `allowedItems`.
     */
    fun canInsert(player: Player?, bundle: ItemStack, item: ItemStack): Boolean = true

    /**
     * Called immediately after [amount] items of [inserted] are placed into [bundle] by [player].
     */
    fun onInsert(player: Player, bundle: ItemStack, inserted: ItemStack, amount: Int) = Unit

    /**
     * Called immediately after [removed] is extracted or dropped from [bundle] by [player].
     */
    fun onRemove(player: Player, bundle: ItemStack, removed: ItemStack) = Unit

    /**
     * Default vanilla-faithful bundle logic.
     */
    object Vanilla : BundleLogic

}

/**
 * Creates a factory for [Bundle] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param capacity The maximum storage capacity of the bundle, measured in standard 1/64-stack units
 * (a vanilla bundle has a capacity of `64`, i.e. 1 full stack; `256` holds 4 full stacks).
 * Used when `capacity` is not specified in the config.
 *
 * @param showCapacityLore Whether to append a dynamic `Capacity: <used> / <max>` lore line when [capacity]
 * differs from `64` or when [useDurabilityBar] is `true`.
 * Defaults to `true`.
 * Used when `show_capacity_lore` is not specified in the config.
 *
 * @param useDurabilityBar Whether to display fullness using a standard durability bar that scales accurately
 * to any [capacity], along with a Shulker-style lore preview of stored items, instead of the vanilla client-side
 * `minecraft:bundle` item (whose fullness bar is hardcoded to `64`). Enabling this trades the vanilla 4×3 grid
 * tooltip and scroll-wheel item selector for an accurate durability fullness bar on oversized bundles.
 * Defaults to `false`.
 * Used when `use_durability_bar` is not specified in the config.
 *
 * @param allowedItems Optional item filter restricting which item types may be inserted into this bundle
 * (for example `ItemTypeTags.ARROWS` for a quiver). `null` allows any bundleable item.
 * Defaults to `null`.
 * Used when `allowed_items` is not specified in the config.
 *
 * @param insertSound Sound played when inserting an item, or `null` for silence.
 * Defaults to `minecraft:item.bundle.insert`.
 * Used when `insert_sound` is not specified in the config.
 *
 * @param insertFailSound Sound played when an insertion fails, or `null` for silence.
 * Defaults to `minecraft:item.bundle.insert_fail`.
 * Used when `insert_fail_sound` is not specified in the config.
 *
 * @param removeSound Sound played when taking an item out in an inventory, or `null` for silence.
 * Defaults to `minecraft:item.bundle.remove_one`.
 * Used when `remove_sound` is not specified in the config.
 *
 * @param dropContentsSound Sound played when dropping items by holding right-click, or `null` for silence.
 * Defaults to `minecraft:item.bundle.drop_contents`.
 * Used when `drop_contents_sound` is not specified in the config.
 *
 * @param logic Optional [BundleLogic] callbacks for custom insertion filtering and insert/remove hooks.
 */
fun Bundle(
    capacity: Int = Bundle.DEFAULT_CAPACITY,
    showCapacityLore: Boolean = true,
    useDurabilityBar: Boolean = false,
    allowedItems: RegistryEntrySet.Paper<ItemType>? = null,
    insertSound: Key? = SoundEventKeys.ITEM_BUNDLE_INSERT.key(),
    insertFailSound: Key? = SoundEventKeys.ITEM_BUNDLE_INSERT_FAIL.key(),
    removeSound: Key? = SoundEventKeys.ITEM_BUNDLE_REMOVE_ONE.key(),
    dropContentsSound: Key? = SoundEventKeys.ITEM_BUNDLE_DROP_CONTENTS.key(),
    logic: BundleLogic = BundleLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Bundle(
        capacity = cfg.entry(capacity, "capacity"),
        showCapacityLore = cfg.entry(showCapacityLore, "show_capacity_lore"),
        useDurabilityBar = cfg.entry(useDurabilityBar, "use_durability_bar"),
        allowedItems = cfg.optionalEntry<RegistryEntrySet.Paper<ItemType>>("allowed_items").orElse(allowedItems),
        insertSound = cfg.optionalEntry<Key>("insert_sound").orElse(insertSound),
        insertFailSound = cfg.optionalEntry<Key>("insert_fail_sound").orElse(insertFailSound),
        removeSound = cfg.optionalEntry<Key>("remove_sound").orElse(removeSound),
        dropContentsSound = cfg.optionalEntry<Key>("drop_contents_sound").orElse(dropContentsSound),
        logic = logic
    )
}

/**
 * Allows items to act like vanilla Bundles with configurable storage [capacity], storing nested items via
 * `minecraft:bundle_contents`, supporting inventory click insertion/extraction, scroll-wheel item selection, hold-right-click
 * emptying, native bundle tooltip/fullness bar rendering, and spilling contents when destroyed.
 */
open class Bundle(
    capacity: Provider<Int>,
    showCapacityLore: Provider<Boolean> = provider(true),
    useDurabilityBar: Provider<Boolean> = provider(false),
    allowedItems: Provider<RegistryEntrySet.Paper<ItemType>?> = provider(null),
    insertSound: Provider<Key?> = provider(SoundEventKeys.ITEM_BUNDLE_INSERT.key()),
    insertFailSound: Provider<Key?> = provider(SoundEventKeys.ITEM_BUNDLE_INSERT_FAIL.key()),
    removeSound: Provider<Key?> = provider(SoundEventKeys.ITEM_BUNDLE_REMOVE_ONE.key()),
    dropContentsSound: Provider<Key?> = provider(SoundEventKeys.ITEM_BUNDLE_DROP_CONTENTS.key()),
    private val logic: BundleLogic = BundleLogic.Vanilla
) : ItemBehavior {

    /**
     * The maximum storage capacity in standard 1/64-stack units (`64` = 1 full stack).
     */
    val capacity: Int by capacity

    /**
     * Whether to append a dynamic capacity lore line when [capacity] differs from `64` or [useDurabilityBar] is enabled.
     */
    val showCapacityLore: Boolean by showCapacityLore

    /**
     * Whether to display fullness via a scaled durability bar and lore item list instead of the vanilla `minecraft:bundle` client item.
     */
    val useDurabilityBar: Boolean by useDurabilityBar

    /**
     * Optional item filter restricting which item types can be inserted into this bundle.
     */
    val allowedItems: RegistryEntrySet.Paper<ItemType>? by allowedItems

    /**
     * The key of the sound played when inserting an item into this bundle.
     */
    val insertSoundKey: Key? by insertSound

    /**
     * The sound played when inserting an item into this bundle, or `null` if silent or custom.
     */
    val insertSound: Sound?
        get() = insertSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * The key of the sound played when an item cannot be inserted into this bundle.
     */
    val insertFailSoundKey: Key? by insertFailSound

    /**
     * The sound played when an item cannot be inserted, or `null` if silent or custom.
     */
    val insertFailSound: Sound?
        get() = insertFailSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * The key of the sound played when removing an item from this bundle.
     */
    val removeSoundKey: Key? by removeSound

    /**
     * The sound played when removing an item from this bundle, or `null` if silent or custom.
     */
    val removeSound: Sound?
        get() = removeSoundKey?.let(Registry.SOUND_EVENT::get)

    /**
     * The key of the sound played when dropping contents from this bundle.
     */
    val dropContentsSoundKey: Key? by dropContentsSound

    /**
     * The sound played when dropping contents from this bundle, or `null` if silent or custom.
     */
    val dropContentsSound: Sound?
        get() = dropContentsSoundKey?.let(Registry.SOUND_EVENT::get)

    override val tags = provider(setOf(ItemTypeTags.BUNDLES))

    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        this[DataComponents.MAX_STACK_SIZE] = 1
        this[DataComponents.BUNDLE_CONTENTS] = BundleContents.EMPTY
    }

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass
        val contents = itemStack.unwrap().get(DataComponents.BUNDLE_CONTENTS) ?: BundleContents.EMPTY
        if (contents.isEmpty)
            return InteractionResult.Pass
        player.serverPlayer.startUsingItem(hand.nmsInteractionHand)
        return InteractionResult.Success(swing = false, action = ItemAction.None)
    }

    override fun handleUseTick(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction? {
        val player = entity as? Player ?: return null
        val nmsPlayer = player.serverPlayer
        val nmsHand = hand.nmsInteractionHand
        val liveStack = nmsPlayer.getItemInHand(nmsHand)
        val elapsed = USE_DURATION - remainingUseTicks
        val shouldDrop = elapsed == 0 ||
                (elapsed >= TICKS_AFTER_FIRST_THROW && (elapsed - TICKS_AFTER_FIRST_THROW) % TICKS_BETWEEN_THROWS == 0)
        if (shouldDrop) {
            val contents = liveStack.get(DataComponents.BUNDLE_CONTENTS) ?: run {
                nmsPlayer.stopUsingItem()
                return null
            }
            val mutable = MutableBundleContents.from(contents, maxWeight())
            val removed = mutable.removeOne() ?: run {
                nmsPlayer.stopUsingItem()
                return null
            }
            val updatedContents = mutable.toImmutable()
            liveStack.set(DataComponents.BUNDLE_CONTENTS, updatedContents)
            val removedBukkit = removed.asBukkitCopy()
            val dropped = nmsPlayer.drop(removed, true, Prediction.SERVER_ONLY)
            if (dropped == null) {
                // PlayerDropItemEvent was cancelled; restore bundle contents to prevent item deletion
                liveStack.set(DataComponents.BUNDLE_CONTENTS, contents)
                nmsPlayer.stopUsingItem()
                return null
            }
            playDropContentsSound(nmsPlayer)
            player.swingHand(hand)
            logic.onRemove(player, liveStack.asBukkitCopy(), removedBukkit)
            broadcastChangesOnContainerMenu(nmsPlayer)
            if (updatedContents.isEmpty) {
                nmsPlayer.stopUsingItem()
            }
        }
        return null
    }

    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int =
        USE_DURATION

    override fun modifyUseAnimation(itemStack: ItemStack, animation: ItemUseAnimation): ItemUseAnimation =
        ItemUseAnimation.BUNDLE

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        if (useDurabilityBar) client else ItemType.BUNDLE

    override fun modifyClientSideStack(player: Player?, server: ItemStack, client: ItemStack): ItemStack {
        val maxCapacity = capacity.coerceAtLeast(1)
        val contents = server.unwrap().get(DataComponents.BUNDLE_CONTENTS) ?: BundleContents.EMPTY
        val usedWeight = contents.weight().result().getOrNull() ?: Fraction.ZERO
        val rawUsed = Mth.mulAndTruncate(usedWeight, DEFAULT_CAPACITY)
        val usedUnits = if (rawUsed == 0 && usedWeight > Fraction.ZERO) 1 else rawUsed

        if (useDurabilityBar) {
            val nmsClient = client.unwrap()
            if (!nmsClient.has(DataComponents.CONSUMABLE)) {
                nmsClient.set(
                    DataComponents.CONSUMABLE,
                    Consumable(
                        DURABILITY_BAR_USE_SECONDS,
                        NmsItemUseAnimation.BUNDLE,
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.EMPTY),
                        false,
                        emptyList()
                    )
                )
            }
            val damage = computeDurabilityBarDamage(usedWeight, maxWeight())
            if (damage > 0) {
                nmsClient.set(DataComponents.MAX_DAMAGE, DURABILITY_BAR_MAX_DAMAGE)
                nmsClient.set(DataComponents.DAMAGE, damage)
            }
        }

        val includeCapacityLine = showCapacityLore && (maxCapacity != DEFAULT_CAPACITY || useDurabilityBar)
        val includeContentsList = useDurabilityBar && !contents.isEmpty
        if (includeCapacityLine || includeContentsList) {
            val lore = client.lore() ?: mutableListOf()
            if (includeCapacityLine) {
                val color = if (usedUnits >= maxCapacity) NamedTextColor.RED else NamedTextColor.GRAY
                lore += Component.text("Capacity: $usedUnits / $maxCapacity", color)
                    .decoration(TextDecoration.ITALIC, false)
            }
            if (includeContentsList) {
                val items = contents.items()
                for (template in items.take(MAX_PREVIEW_LORE_ITEMS)) {
                    val stack = template.create()
                    lore += Component.text()
                        .color(NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)
                        .append(stack.asBukkitMirror().effectiveName())
                        .append(Component.text(" x${stack.count}"))
                        .build()
                }
                if (items.size > MAX_PREVIEW_LORE_ITEMS) {
                    lore += Component.translatable(
                        "item.container.more_items",
                        Component.text(items.size - MAX_PREVIEW_LORE_ITEMS)
                    )
                        .color(NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, true)
                }
            }
            client.lore(lore)
        }
        return client
    }

    internal fun overrideStackedOnOther(
        nmsStack: NmsItemStack,
        slot: Slot,
        action: ClickAction,
        player: NmsPlayer
    ): Boolean {
        if (nmsStack.count != 1)
            return false
        val contents = nmsStack.get(DataComponents.BUNDLE_CONTENTS) ?: return false
        val slotStack = slot.item
        val mutable = MutableBundleContents.from(contents, maxWeight())
        val bukkitPlayer = player.bukkitEntity as? Player
        if (action == ClickAction.PRIMARY && !slotStack.isEmpty) {
            val candidate = slotStack.asBukkitCopy()
            val inserted =
                if (canInsertItem(bukkitPlayer, nmsStack, slotStack)) mutable.tryTransfer(slot, player) else 0
            if (inserted > 0) {
                playInsertSound(player)
                nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
                if (bukkitPlayer != null) logic.onInsert(bukkitPlayer, nmsStack.asBukkitCopy(), candidate, inserted)
            } else {
                playInsertFailSound(player)
                nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
            }
            broadcastChangesOnContainerMenu(player)
            return true
        } else if (action == ClickAction.SECONDARY && slotStack.isEmpty) {
            val removed = mutable.removeOne()
            if (removed != null) {
                val removedCopy = removed.asBukkitCopy()
                val leftover = slot.safeInsert(removed)
                if (leftover.count > 0) {
                    mutable.tryInsert(leftover)
                } else {
                    playRemoveOneSound(player)
                    if (bukkitPlayer != null) logic.onRemove(bukkitPlayer, nmsStack.asBukkitCopy(), removedCopy)
                }
            }
            nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
            broadcastChangesOnContainerMenu(player)
            return true
        }
        return false
    }

    internal fun overrideOtherStackedOnMe(
        nmsStack: NmsItemStack,
        other: NmsItemStack,
        slot: Slot,
        action: ClickAction,
        player: NmsPlayer,
        access: SlotAccess
    ): Boolean {
        if (nmsStack.count != 1)
            return false
        if (action == ClickAction.PRIMARY && other.isEmpty) {
            BundleItem.toggleSelectedItem(nmsStack, BundleContents.NO_SELECTED_ITEM_INDEX)
            return false
        }
        val contents = nmsStack.get(DataComponents.BUNDLE_CONTENTS) ?: return false
        val mutable = MutableBundleContents.from(contents, maxWeight())
        val bukkitPlayer = player.bukkitEntity as? Player
        if (action == ClickAction.PRIMARY && !other.isEmpty) {
            val candidate = other.asBukkitCopy()
            val inserted = if (slot.allowModification(player) && canInsertItem(bukkitPlayer, nmsStack, other)) {
                mutable.tryInsert(other)
            } else 0
            if (inserted > 0) {
                playInsertSound(player)
                nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
                if (bukkitPlayer != null) logic.onInsert(bukkitPlayer, nmsStack.asBukkitCopy(), candidate, inserted)
            } else {
                playInsertFailSound(player)
                nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
            }
            broadcastChangesOnContainerMenu(player)
            return true
        } else if (action == ClickAction.SECONDARY && other.isEmpty) {
            if (slot.allowModification(player)) {
                val removed = mutable.removeOne()
                if (removed != null) {
                    val removedCopy = removed.asBukkitCopy()
                    playRemoveOneSound(player)
                    access.set(removed)
                    if (bukkitPlayer != null) logic.onRemove(bukkitPlayer, nmsStack.asBukkitCopy(), removedCopy)
                }
            }
            nmsStack.set(DataComponents.BUNDLE_CONTENTS, mutable.toImmutable())
            broadcastChangesOnContainerMenu(player)
            return true
        }
        BundleItem.toggleSelectedItem(nmsStack, BundleContents.NO_SELECTED_ITEM_INDEX)
        return false
    }

    internal fun canInsertItem(player: Player?, bundleStack: NmsItemStack, itemStack: NmsItemStack): Boolean {
        if (itemStack.isEmpty || !BundleContents.canItemBeInBundle(itemStack))
            return false
        val bukkitItem = itemStack.asBukkitCopy()
        val filter = allowedItems
        return (filter == null || bukkitItem.itemType in filter) && logic.canInsert(
            player,
            bundleStack.asBukkitCopy(),
            bukkitItem
        )
    }

    internal fun onDestroyed(itemEntity: ItemEntity) {
        Items.BUNDLE.onDestroyed(itemEntity)
    }

    internal fun maxWeight(): Fraction =
        Fraction.getReducedFraction(capacity.coerceAtLeast(1), DEFAULT_CAPACITY)

    override fun toString(itemStack: ItemStack): String =
        "Bundle(capacity=$capacity, showCapacityLore=$showCapacityLore, useDurabilityBar=$useDurabilityBar)"

    private fun playBundleSound(entity: Entity, soundKey: Key?, defaultKey: Key, volume: Float, pitch: Float) {
        val sound = soundKey?.toNmsSoundHolder()?.value() ?: return
        // When useDurabilityBar is true (client item = shulker_shell) or a custom sound is configured,
        // the client does not predict the sound locally, so send to all players including the actor.
        val excludeActor = !useDurabilityBar && soundKey == defaultKey && entity is NmsPlayer
        entity.level().playSound(
            if (excludeActor) entity else null,
            entity.x, entity.y, entity.z,
            sound, SoundSource.PLAYERS, volume, pitch
        )
    }

    private fun playRemoveOneSound(entity: Entity) {
        playBundleSound(
            entity, removeSoundKey, SoundEventKeys.ITEM_BUNDLE_REMOVE_ONE.key(),
            0.8f, 0.8f + entity.level().random.nextFloat() * 0.4f
        )
    }

    private fun playInsertSound(entity: Entity) {
        playBundleSound(
            entity, insertSoundKey, SoundEventKeys.ITEM_BUNDLE_INSERT.key(),
            0.8f, 0.8f + entity.level().random.nextFloat() * 0.4f
        )
    }

    private fun playInsertFailSound(entity: Entity) {
        playBundleSound(
            entity, insertFailSoundKey, SoundEventKeys.ITEM_BUNDLE_INSERT_FAIL.key(),
            1.0f, 1.0f
        )
    }

    private fun playDropContentsSound(entity: Entity) {
        playBundleSound(
            entity, dropContentsSoundKey, SoundEventKeys.ITEM_BUNDLE_DROP_CONTENTS.key(),
            0.8f, 0.8f + entity.level().random.nextFloat() * 0.4f
        )
    }

    companion object : ItemBehaviorFactory<Bundle> {

        const val DEFAULT_CAPACITY = 64
        private const val USE_DURATION = 200
        private const val TICKS_AFTER_FIRST_THROW = 10
        private const val TICKS_BETWEEN_THROWS = 2
        internal const val MAX_STACK_ENTRIES = 256
        internal const val DURABILITY_BAR_MAX_DAMAGE = 1000
        private const val DURABILITY_BAR_USE_SECONDS = 10.0f
        private const val MAX_PREVIEW_LORE_ITEMS = 5
        internal val BUNDLE_IN_BUNDLE_WEIGHT: Fraction = Fraction.getFraction(1, 16)

        private val defaultFactory by lazy { Bundle() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Bundle =
            defaultFactory.create(entry, config)

        @JvmStatic
        fun isNovaBundleItem(item: Item): Boolean =
            item is NovaItem && item.hasBehavior(Bundle::class.java)

        internal fun computeMaxAmountToAdd(
            currentWeight: Fraction,
            itemUnitWeight: Fraction,
            maxWeight: Fraction
        ): Int {
            val remaining = maxWeight.subtract(currentWeight)
            if (remaining <= Fraction.ZERO)
                return 0
            return maxOf(remaining.divideBy(itemUnitWeight).toInt(), 0)
        }

        internal fun computeDurabilityBarDamage(usedWeight: Fraction, maxWeight: Fraction): Int {
            if (usedWeight <= Fraction.ZERO || maxWeight <= Fraction.ZERO)
                return 0
            val fillRatio = (usedWeight.toDouble() / maxWeight.toDouble()).coerceIn(0.0, 1.0)
            // Durability bar fullness is (MAX_DAMAGE - damage) / MAX_DAMAGE; keep >= 1 so MC renders the bar
            return ((1.0 - fillRatio) * DURABILITY_BAR_MAX_DAMAGE).roundToInt()
                .coerceIn(1, DURABILITY_BAR_MAX_DAMAGE - 1)
        }

        internal fun computeItemWeight(stack: NmsItemStack): Fraction {
            val nested = stack.get(DataComponents.BUNDLE_CONTENTS)
            if (nested != null) {
                return (nested.weight().result().getOrNull() ?: Fraction.ZERO).add(BUNDLE_IN_BUNDLE_WEIGHT)
            }
            val bees = stack.getOrDefault(DataComponents.BEES, Bees.EMPTY)
            if (bees.bees().isNotEmpty()) {
                return Fraction.ONE
            }
            return Fraction.getFraction(1, stack.maxStackSize)
        }

        private fun broadcastChangesOnContainerMenu(player: NmsPlayer) {
            player.containerMenu.slotsChanged(player.inventory)
        }

    }

}

internal class MutableBundleContents(
    val items: MutableList<NmsItemStack>,
    var weight: Fraction,
    var selectedItem: Int,
    val maxWeight: Fraction
) {

    fun tryInsert(stackToAdd: NmsItemStack): Int {
        if (stackToAdd.isEmpty || !BundleContents.canItemBeInBundle(stackToAdd))
            return 0
        val unitWeight = Bundle.computeItemWeight(stackToAdd)
        val maxAdd = Bundle.computeMaxAmountToAdd(weight, unitWeight, maxWeight)
        val targetAdd = minOf(stackToAdd.count, maxAdd)
        if (targetAdd <= 0)
            return 0

        var remaining = targetAdd
        var added = 0

        // Fill any existing matching partial stacks first (respecting maxStackSize)
        var index = 0
        while (remaining > 0 && index < items.size) {
            val existing = items[index]
            if (existing.count < existing.maxStackSize && NmsItemStack.isSameItemSameComponents(existing, stackToAdd)) {
                val toMerge = minOf(remaining, existing.maxStackSize - existing.count)
                items.removeAt(index)
                items.add(0, existing.copyWithCount(existing.count + toMerge))
                remaining -= toMerge
                added += toMerge
                // Restart from index 1 because the merged stack moved to index 0
                index = 1
            } else {
                index++
            }
        }

        // Insert overflow as new stack entries (up to the 256-entry codec limit)
        while (remaining > 0 && items.size < Bundle.MAX_STACK_ENTRIES) {
            val chunk = minOf(remaining, stackToAdd.maxStackSize)
            items.add(0, stackToAdd.copyWithCount(chunk))
            remaining -= chunk
            added += chunk
        }

        if (added > 0) {
            stackToAdd.shrink(added)
            weight = weight.add(unitWeight.multiplyBy(Fraction.getFraction(added, 1)))
            selectedItem = BundleContents.NO_SELECTED_ITEM_INDEX
        }
        return added
    }

    fun tryTransfer(slot: Slot, player: NmsPlayer): Int {
        val slotStack = slot.item
        if (slotStack.isEmpty || !BundleContents.canItemBeInBundle(slotStack))
            return 0
        val unitWeight = Bundle.computeItemWeight(slotStack)
        val maxByWeight = Bundle.computeMaxAmountToAdd(weight, unitWeight, maxWeight)
        val maxBySlots = maxInsertableCountFor(slotStack)
        val maxToTake = minOf(maxByWeight, maxBySlots)
        if (maxToTake <= 0)
            return 0
        val taken = slot.safeTake(slotStack.count, maxToTake, player)
        return if (!taken.isEmpty) tryInsert(taken) else 0
    }

    fun removeOne(): NmsItemStack? {
        if (items.isEmpty())
            return null
        val index = if (selectedItem in items.indices) selectedItem else 0
        val removed = items.removeAt(index).copy()
        val stackWeight = Bundle.computeItemWeight(removed).multiplyBy(Fraction.getFraction(removed.count, 1))
        weight = weight.subtract(stackWeight)
        selectedItem = BundleContents.NO_SELECTED_ITEM_INDEX
        return removed
    }

    fun toImmutable(): BundleContents {
        val base = BundleContents(items.map(ItemStackTemplate::fromNonEmptyStack))
        return if (selectedItem in items.indices) {
            base.asMutable().apply { toggleSelectedItem(selectedItem) }.toImmutable()
        } else {
            base
        }
    }

    private fun maxInsertableCountFor(stack: NmsItemStack): Int {
        var capacity = 0L
        for (existing in items) {
            if (existing.count < existing.maxStackSize && NmsItemStack.isSameItemSameComponents(existing, stack)) {
                capacity += existing.maxStackSize - existing.count
            }
        }
        val freeEntries = (Bundle.MAX_STACK_ENTRIES - items.size).coerceAtLeast(0)
        capacity += freeEntries.toLong() * stack.maxStackSize.toLong()
        return capacity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    companion object {

        fun from(contents: BundleContents, maxWeight: Fraction): MutableBundleContents {
            val mutableItems = contents.items().mapTo(ArrayList(contents.size())) { it.create() }
            val weight = contents.weight().result().getOrNull() ?: Fraction.ZERO
            return MutableBundleContents(mutableItems, weight, contents.selectedItemIndex, maxWeight)
        }

    }

}
