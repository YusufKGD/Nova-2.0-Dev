@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import net.minecraft.core.Direction
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.Shearable
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.BeehiveBlock
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.CampfireBlock
import net.minecraft.world.level.block.CarvedPumpkinBlock
import net.minecraft.world.level.block.entity.BeehiveBlockEntity
import net.minecraft.world.level.gameevent.GameEvent
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.craftbukkit.event.CraftEventFactory
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.EntityInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.nmsDirection
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction
import net.minecraft.world.item.ItemStack as NmsItemStack

/**
 * Defines custom behavior for a [Shearing] item when shearing blocks or entities.
 */
interface ShearingLogic {

    /**
     * Whether [player] can shear [block] on [face] with [shears].
     */
    fun canShearBlock(player: Player, shears: ItemStack, block: Block, face: BlockFace): Boolean = true

    /**
     * Whether [player] can shear [entity] with [shears].
     */
    fun canShearEntity(player: Player, shears: ItemStack, entity: Entity): Boolean = true

    /**
     * Called immediately after [player] shears [block] on [face] with [shears].
     */
    fun onShearBlock(player: Player, shears: ItemStack, block: Block, face: BlockFace) = Unit

    /**
     * Called immediately after [player] shears [entity] with [shears].
     */
    fun onShearEntity(player: Player, shears: ItemStack, entity: Entity) = Unit

    /**
     * Default vanilla-faithful shearing logic.
     */
    object Vanilla : ShearingLogic

}

/**
 * Creates a factory for [Shearing] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param durabilityDamage Durability damage applied each time a block or entity is sheared.
 * Defaults to `1`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param canShearBlocks Whether this item can shear blocks (pumpkins, beehives/bee nests, growing plants).
 * Defaults to `true`.
 * Used when `can_shear_blocks` is not specified in the config.
 *
 * @param canShearEntities Whether this item can shear entities (sheep, mooshrooms, snow golems, bogged, etc.).
 * Defaults to `true`.
 * Used when `can_shear_entities` is not specified in the config.
 *
 * @param logic Optional [ShearingLogic] callbacks for custom shearing rules and side effects.
 */
fun Shearing(
    durabilityDamage: Int = 1,
    canShearBlocks: Boolean = true,
    canShearEntities: Boolean = true,
    logic: ShearingLogic = ShearingLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Shearing(
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        canShearBlocks = cfg.entry(canShearBlocks, "can_shear_blocks"),
        canShearEntities = cfg.entry(canShearEntities, "can_shear_entities"),
        logic = logic
    )
}

/**
 * Allows items to shear entities (sheep, mooshrooms, snow golems, bogged, copper golems, etc.)
 * and shearable blocks (pumpkins, beehives/bee nests, and growing plants), matching vanilla Shears behavior.
 */
class Shearing(
    durabilityDamage: Provider<Int>,
    canShearBlocks: Provider<Boolean> = provider(true),
    canShearEntities: Provider<Boolean> = provider(true),
    private val logic: ShearingLogic = ShearingLogic.Vanilla
) : ItemBehavior {

    /**
     * Durability damage applied each time a block or entity is sheared.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * Whether this item can shear blocks.
     */
    val canShearBlocks: Boolean by canShearBlocks

    /**
     * Whether this item can shear entities.
     */
    val canShearEntities: Boolean by canShearEntities

    override val tags = provider(
        setOf(
            ItemTypeTags.ENCHANTABLE_DURABILITY,
            ItemTypeTags.ENCHANTABLE_MINING
        )
    )

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        if (!canShearBlocks)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: return InteractionResult.Pass
        val face = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: return InteractionResult.Pass

        if (!logic.canShearBlock(player, itemStack.clone(), block, face))
            return InteractionResult.Fail

        val serverLevel = block.world.serverLevel
        val serverPlayer = player.serverPlayer
        val pos = block.nmsPos
        val state = serverLevel.getBlockState(pos)

        // Carve pumpkin -> carved pumpkin + 4 pumpkin seeds
        if (state.`is`(Blocks.PUMPKIN)) {
            val clickedDir = face.nmsDirection
            val facing = if (clickedDir.axis == Direction.Axis.Y) serverPlayer.direction.opposite else clickedDir
            serverLevel.playSound(null, pos, SoundEvents.PUMPKIN_CARVE, SoundSource.BLOCKS, 1.0f, 1.0f)
            serverLevel.setBlock(
                pos,
                Blocks.CARVED_PUMPKIN.defaultBlockState().setValue(CarvedPumpkinBlock.FACING, facing),
                11
            )
            val seedEntity = ItemEntity(
                serverLevel,
                pos.x + 0.5 + facing.stepX * 0.65,
                pos.y + 0.1,
                pos.z + 0.5 + facing.stepZ * 0.65,
                NmsItemStack(Items.PUMPKIN_SEEDS, 4)
            )
            seedEntity.setDeltaMovement(
                0.05 * facing.stepX + serverLevel.random.nextDouble() * 0.02,
                0.05,
                0.05 * facing.stepZ + serverLevel.random.nextDouble() * 0.02
            )
            serverLevel.addFreshEntity(seedEntity)
            serverLevel.gameEvent(serverPlayer, GameEvent.SHEAR, pos)
            logic.onShearBlock(player, itemStack.clone(), block, face)
            return InteractionResult.Success(swing = true, action = createDamageAction())
        }

        // Harvest honeycomb from full beehive / bee nest
        val blockType = state.block
        if (blockType is BeehiveBlock && state.getValue(BeehiveBlock.HONEY_LEVEL) >= BeehiveBlock.MAX_HONEY_LEVELS) {
            serverLevel.playSound(null, pos, SoundEvents.BEEHIVE_SHEAR, SoundSource.BLOCKS, 1.0f, 1.0f)
            BeehiveBlock.dropHoneycomb(
                serverLevel,
                itemStack.unwrap(),
                state,
                serverLevel.getBlockEntity(pos),
                serverPlayer,
                pos
            )
            if (!CampfireBlock.isSmokeyPos(serverLevel, pos)) {
                val blockEntity = serverLevel.getBlockEntity(pos)
                if (blockEntity is BeehiveBlockEntity && !blockEntity.isEmpty) {
                    blockEntity.emptyAllLivingFromHive(
                        serverPlayer,
                        state,
                        BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY
                    )
                }
            }
            blockType.resetHoneyLevel(serverLevel, state, pos)
            serverLevel.gameEvent(serverPlayer, GameEvent.SHEAR, pos)
            logic.onShearBlock(player, itemStack.clone(), block, face)
            return InteractionResult.Success(swing = true, action = createDamageAction())
        }

        // Growing plant heads (kelp, weeping/twisting vines, cave vines, etc.)
        val result = useVanillaOnBlock(player, hand, itemStack, block, face) { context ->
            Items.SHEARS.useOn(context)
        }
        if (result !is InteractionResult.Success)
            return result

        logic.onShearBlock(player, itemStack.clone(), block, face)
        return result.copy(action = createDamageAction())
    }

    override fun useOnEntity(itemStack: ItemStack, entity: Entity, ctx: Context<EntityInteract>): InteractionResult {
        if (!canShearEntities)
            return InteractionResult.Pass
        val player = ctx[EntityInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[EntityInteract.HELD_HAND] ?: return InteractionResult.Pass

        val nmsEntity = entity.nmsEntity
        if (nmsEntity !is Shearable || !nmsEntity.readyForShearing())
            return InteractionResult.Pass

        if (!logic.canShearEntity(player, itemStack.clone(), entity))
            return InteractionResult.Fail

        val serverPlayer = player.serverPlayer
        val serverLevel = serverPlayer.level()
        val nmsHand = hand.nmsInteractionHand
        val nmsStack = itemStack.unwrap()

        val drops = nmsEntity.generateDefaultDrops(serverLevel, nmsStack)
        val shearEvent = CraftEventFactory.handlePlayerShearEntityEvent(
            serverPlayer,
            nmsEntity,
            nmsStack,
            nmsHand,
            drops
        )
        if (shearEvent.isCancelled)
            return InteractionResult.Pass

        val eventDrops = shearEvent.drops.map { it.unwrap() }
        nmsEntity.shear(serverLevel, SoundSource.PLAYERS, nmsStack, eventDrops)
        nmsEntity.gameEvent(GameEvent.SHEAR, serverPlayer)

        logic.onShearEntity(player, itemStack.clone(), entity)
        return InteractionResult.Success(swing = true, action = createDamageAction())
    }

    private fun createDamageAction(): ItemAction =
        if (durabilityDamage > 0) ItemAction.Damage(durabilityDamage) else ItemAction.None

    override fun toString(itemStack: ItemStack): String =
        "Shearing(durabilityDamage=$durabilityDamage, canShearBlocks=$canShearBlocks, canShearEntities=$canShearEntities)"

    companion object : ItemBehaviorFactory<Shearing> {

        private val defaultFactory by lazy { Shearing() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Shearing =
            defaultFactory.create(entry, config)

    }

}
