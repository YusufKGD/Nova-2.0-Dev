@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import net.minecraft.world.item.Items
import org.bukkit.GameMode
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.combinedProvider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Defines custom behavior for a [Fertilizing] item when fertilizing blocks.
 */
interface FertilizingLogic {

    /**
     * Whether [player] can fertilize [block] on [face] with [itemStack].
     */
    fun canFertilize(player: Player, itemStack: ItemStack, block: Block, face: BlockFace): Boolean = true

    /**
     * Attempts to fertilize a non-vanilla-bonemealable [block] on [face].
     * Return `true` if custom fertilization succeeded.
     */
    fun fertilizeBlock(player: Player, itemStack: ItemStack, block: Block, face: BlockFace): Boolean = false

    /**
     * Called immediately after [block] on [face] is fertilized by [player] with [itemStack].
     */
    fun onFertilize(player: Player, itemStack: ItemStack, block: Block, face: BlockFace) = Unit

    /**
     * Default vanilla-faithful fertilizing logic.
     */
    object Vanilla : FertilizingLogic

}

/**
 * Creates a factory for [Fertilizing] behaviors (bone meal / watering cans / growth wands) using the given values,
 * if not specified otherwise in the item's config.
 *
 * @param consume Whether fertilizing consumes 1 item in non-creative mode.
 * Defaults to `true`.
 * Set to `false` (optionally with [durabilityDamage]) for reusable fertilizers such as watering cans.
 * Used when `consume` is not specified in the config.
 *
 * @param durabilityDamage Optional durability damage applied when [consume] is `false`.
 * Defaults to `0`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param radius Horizontal radius around the clicked block to fertilize (`0` = single block, `1` = 3×3 area).
 * Defaults to `0`.
 * Used when `radius` is not specified in the config.
 *
 * @param passes Number of bone meal growth applications attempted per block on each use.
 * Defaults to `1`.
 * Used when `passes` is not specified in the config.
 *
 * @param logic Optional [FertilizingLogic] callbacks for custom gating, custom blocks, and side effects.
 */
fun Fertilizing(
    consume: Boolean = true,
    durabilityDamage: Int = 0,
    radius: Int = 0,
    passes: Int = 1,
    overrideVanilla: Boolean = false,
    logic: FertilizingLogic = FertilizingLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Fertilizing(
        consume = cfg.entry(consume, "consume"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        radius = cfg.entry(radius, "radius"),
        passes = cfg.entry(passes, "passes"),
        overrideVanilla = cfg.entry(overrideVanilla, "override_vanilla"),
        logic = logic
    )
}

/**
 * Allows items to fertilize crops, saplings, grass, and underwater plants like Bone Meal,
 * or perform custom block-growth/withering mutations when [overrideVanilla] is `true`.
 */
class Fertilizing(
    consume: Provider<Boolean>,
    durabilityDamage: Provider<Int> = provider(0),
    radius: Provider<Int> = provider(0),
    passes: Provider<Int> = provider(1),
    overrideVanilla: Provider<Boolean> = provider(false),
    private val logic: FertilizingLogic = FertilizingLogic.Vanilla
) : ItemBehavior {

    /**
     * Whether fertilizing consumes 1 item in survival mode.
     */
    val consume: Boolean by consume

    /**
     * Durability damage applied on use when [consume] is `false`.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Horizontal radius around the clicked block to fertilize (`0` = single block).
     */
    val radius: Int by radius

    /**
     * Number of growth applications attempted per block on each use.
     */
    val passes: Int by passes

    /**
     * When `true`, skips vanilla Bone Meal growth and runs [FertilizingLogic.fertilizeBlock] directly
     * (useful for custom fertilizers such as Withered Bone Meal that reverse/wither growth).
     */
    val overrideVanilla: Boolean by overrideVanilla

    override val tags = combinedProvider(consume, durabilityDamage) { c, dmg ->
        if (!c && dmg > 0) setOf(ItemTypeTags.ENCHANTABLE_DURABILITY) else emptySet()
    }

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: return InteractionResult.Pass
        val face = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: return InteractionResult.Pass

        if (!logic.canFertilize(player, itemStack.clone(), block, face))
            return InteractionResult.Fail

        val r = radius.coerceAtLeast(0)
        val totalPasses = passes.coerceAtLeast(1)
        var anySuccess = false

        for (dx in -r..r) {
            for (dz in -r..r) {
                val target = if (dx == 0 && dz == 0) block else block.getRelative(dx, 0, dz)
                if ((dx != 0 || dz != 0) && !logic.canFertilize(player, itemStack.clone(), target, face))
                    continue

                var targetSucceeded = false
                repeat(totalPasses) {
                    if (overrideVanilla) {
                        if (logic.fertilizeBlock(player, itemStack.clone(), target, face)) {
                            targetSucceeded = true
                        }
                    } else {
                        val vanillaResult = useVanillaOnBlock(player, hand, itemStack, target, face) { context ->
                            Items.BONE_MEAL.useOn(context)
                        }
                        if (vanillaResult is InteractionResult.Success) {
                            targetSucceeded = true
                        } else if (logic.fertilizeBlock(player, itemStack.clone(), target, face)) {
                            targetSucceeded = true
                        }
                    }
                }

                if (targetSucceeded) {
                    anySuccess = true
                    logic.onFertilize(player, itemStack.clone(), target, face)
                }
            }
        }

        if (!anySuccess)
            return InteractionResult.Pass

        val action = when {
            player.gameMode == GameMode.CREATIVE -> ItemAction.None
            consume -> ItemAction.Consume()
            durabilityDamage > 0 -> ItemAction.Damage(durabilityDamage)
            else -> ItemAction.None
        }
        return InteractionResult.Success(swing = true, action = action)
    }

    override fun toString(itemStack: ItemStack): String =
        "Fertilizing(consume=$consume, durabilityDamage=$durabilityDamage, radius=$radius, passes=$passes)"

    companion object : ItemBehaviorFactory<Fertilizing> {

        private val defaultFactory by lazy { Fertilizing() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Fertilizing =
            defaultFactory.create(entry, config)

    }

}
