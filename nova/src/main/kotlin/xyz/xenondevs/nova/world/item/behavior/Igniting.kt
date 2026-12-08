@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.registry.keys.SoundEventKeys
import net.kyori.adventure.key.Key
import net.minecraft.sounds.SoundSource
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.TntBlock
import org.bukkit.GameMode
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.craftbukkit.event.CraftEventFactory
import org.bukkit.entity.Creeper
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.block.TNTPrimeEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.orElse
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.EntityInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Defines custom behavior for an [Igniting] item when igniting blocks or entities.
 */
interface IgnitingLogic {

    /**
     * Whether [player] can ignite [block] on [face] with [itemStack].
     */
    fun canIgniteBlock(player: Player, itemStack: ItemStack, block: Block, face: BlockFace): Boolean = true

    /**
     * Whether [player] can ignite [entity] with [itemStack].
     */
    fun canIgniteEntity(player: Player, itemStack: ItemStack, entity: Entity): Boolean = true

    /**
     * Called immediately after [player] ignites [block] on [face] with [itemStack].
     */
    fun onIgniteBlock(player: Player, itemStack: ItemStack, block: Block, face: BlockFace) = Unit

    /**
     * Called immediately after [player] ignites [entity] with [itemStack].
     */
    fun onIgniteEntity(player: Player, itemStack: ItemStack, entity: Entity) = Unit

    /**
     * Default vanilla-faithful igniting logic.
     */
    object Vanilla : IgnitingLogic

}

/**
 * Creates a factory for [Igniting] behaviors (Flint & Steel / Fire Charge) using the given values,
 * if not specified otherwise in the item's config.
 *
 * @param consume Whether igniting consumes 1 item in non-creative mode (e.g. `true` for Fire Charge-style items).
 * Defaults to `false`.
 * Used when `consume` is not specified in the config.
 *
 * @param durabilityDamage Durability damage applied when [consume] is `false`.
 * Defaults to `1`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param canIgniteBlocks Whether this item can ignite blocks (campfires, candles, TNT, fire placement).
 * Defaults to `true`.
 * Used when `can_ignite_blocks` is not specified in the config.
 *
 * @param canIgniteEntities Whether this item can ignite Creepers.
 * Defaults to `true`.
 * Used when `can_ignite_entities` is not specified in the config.
 *
 * @param igniteSound Sound played when igniting an entity, or `null` for silence.
 * Defaults to `minecraft:item.flintandsteel.use`.
 * Used when `ignite_sound` is not specified in the config.
 *
 * @param logic Optional [IgnitingLogic] callbacks for custom ignition gating and side effects.
 */
fun Igniting(
    consume: Boolean = false,
    durabilityDamage: Int = 1,
    canIgniteBlocks: Boolean = true,
    canIgniteEntities: Boolean = true,
    igniteSound: Key? = SoundEventKeys.ITEM_FLINTANDSTEEL_USE.key(),
    logic: IgnitingLogic = IgnitingLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Igniting(
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        canIgniteBlocks = cfg.entry(canIgniteBlocks, "can_ignite_blocks"),
        canIgniteEntities = cfg.entry(canIgniteEntities, "can_ignite_entities"),
        igniteSound = cfg.optionalEntry<Key>("ignite_sound").orElse(igniteSound),
        logic = logic
    )
}

/**
 * Allows items to ignite blocks (campfires, candles, candle cakes, TNT, fire placement) and Creepers,
 * supporting both durable Flint & Steel-style items and consumable Fire Charge-style items.
 */
class Igniting(
    consume: Provider<Boolean>,
    durabilityDamage: Provider<Int> = provider(1),
    canIgniteBlocks: Provider<Boolean> = provider(true),
    canIgniteEntities: Provider<Boolean> = provider(true),
    igniteSound: Provider<Key?> = provider(SoundEventKeys.ITEM_FLINTANDSTEEL_USE.key()),
    private val logic: IgnitingLogic = IgnitingLogic.Vanilla
) : ItemBehavior {

    /**
     * Whether igniting consumes 1 item in non-creative mode.
     */
    val consume: Boolean by consume

    /**
     * Durability damage applied on ignition when [consume] is `false`.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Whether this item can ignite blocks.
     */
    val canIgniteBlocks: Boolean by canIgniteBlocks

    /**
     * Whether this item can ignite Creepers.
     */
    val canIgniteEntities: Boolean by canIgniteEntities

    /**
     * The key of the sound played when igniting an entity.
     */
    val igniteSoundKey: Key? by igniteSound

    /**
     * The sound played when igniting an entity, or `null` if silent or a custom resource-pack sound.
     */
    val igniteSound: Sound?
        get() = igniteSoundKey?.let(Registry.SOUND_EVENT::get)

    override val tags = consume.map { isConsumable ->
        if (isConsumable) emptySet() else setOf(ItemTypeTags.ENCHANTABLE_DURABILITY)
    }

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        if (!canIgniteBlocks)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: return InteractionResult.Pass
        val face = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: return InteractionResult.Pass

        if (!logic.canIgniteBlock(player, itemStack.clone(), block, face))
            return InteractionResult.Fail

        val serverLevel = block.world.serverLevel
        val pos = block.nmsPos
        val blockState = serverLevel.getBlockState(pos)
        if (blockState.block is TntBlock) {
            if (!CraftEventFactory.callTNTPrimeEvent(serverLevel, pos, TNTPrimeEvent.PrimeCause.PLAYER, player.serverPlayer, null))
                return InteractionResult.Pass
            if (TntBlock.prime(serverLevel, pos, player.serverPlayer, itemStack.unwrap())) {
                serverLevel.setBlock(pos, Blocks.AIR.defaultBlockState(), 11)
                playBlockIgniteSound(player, block, face, excludeOthers = false)
                logic.onIgniteBlock(player, itemStack.clone(), block, face)
                return InteractionResult.Success(swing = true, action = createItemAction(player))
            }
            return InteractionResult.Fail
        }

        val result = useVanillaOnBlock(player, hand, itemStack, block, face) { context ->
            Items.FLINT_AND_STEEL.useOn(context)
        }
        if (result !is InteractionResult.Success)
            return result

        // Items.FLINT_AND_STEEL.useOn broadcasts sound with exclude = player (assuming vanilla client prediction),
        // so custom Nova items sent as non-flint-and-steel must play the ignite sound explicitly to the player.
        playBlockIgniteSound(player, block, face, excludeOthers = true)
        logic.onIgniteBlock(player, itemStack.clone(), block, face)
        return result.copy(action = createItemAction(player))
    }

    private fun playBlockIgniteSound(player: Player, block: Block, face: BlockFace, excludeOthers: Boolean) {
        val soundKey = igniteSoundKey ?: return
        val target = block.getRelative(face)
        val loc = target.location.add(0.5, 0.5, 0.5)
        val pitch = block.world.serverLevel.random.nextFloat() * 0.4f + 0.8f
        if (excludeOthers) {
            player.playSound(loc, soundKey.asString(), SoundCategory.BLOCKS, 1.0f, pitch)
        } else {
            block.world.playSound(loc, soundKey.asString(), SoundCategory.BLOCKS, 1.0f, pitch)
        }
    }

    override fun useOnEntity(itemStack: ItemStack, entity: Entity, ctx: Context<EntityInteract>): InteractionResult {
        if (!canIgniteEntities)
            return InteractionResult.Pass
        val player = ctx[EntityInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        if (entity !is Creeper || entity.isIgnited)
            return InteractionResult.Pass

        if (!logic.canIgniteEntity(player, itemStack.clone(), entity))
            return InteractionResult.Fail

        val serverPlayer = player.serverPlayer
        val level = serverPlayer.level()
        igniteSoundKey?.toNmsSoundHolder()?.value()?.let { sound ->
            level.playSound(
                null,
                entity.location.x,
                entity.location.y,
                entity.location.z,
                sound,
                SoundSource.HOSTILE,
                1.0f,
                level.random.nextFloat() * 0.4f + 0.8f
            )
        }
        entity.ignite(player)
        logic.onIgniteEntity(player, itemStack.clone(), entity)
        return InteractionResult.Success(swing = true, action = createItemAction(player))
    }

    private fun createItemAction(player: Player): ItemAction = when {
        player.gameMode == GameMode.CREATIVE -> ItemAction.None
        consume -> ItemAction.Consume()
        durabilityDamage > 0 -> ItemAction.Damage(durabilityDamage)
        else -> ItemAction.None
    }

    override fun toString(itemStack: ItemStack): String =
        "Igniting(consume=$consume, durabilityDamage=$durabilityDamage, canIgniteBlocks=$canIgniteBlocks, canIgniteEntities=$canIgniteEntities)"

    companion object : ItemBehaviorFactory<Igniting> {

        private val defaultFactory by lazy { Igniting() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Igniting =
            defaultFactory.create(entry, config)

    }

}
