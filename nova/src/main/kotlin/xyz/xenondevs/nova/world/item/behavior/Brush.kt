@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import net.kyori.adventure.key.Key
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.EntitySelector
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.entity.projectile.ProjectileUtil
import net.minecraft.world.item.BrushItem
import net.minecraft.world.level.block.BrushableBlock
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.entity.BrushableBlockEntity
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import org.bukkit.Registry
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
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
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.blockFace
import xyz.xenondevs.nova.util.nmsInteractionHand
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Defines custom behavior for a [Brush] item when brushing blocks.
 */
interface BrushLogic {

    /**
     * Whether [player] can begin brushing [block] on [face] with [brush].
     */
    fun canBrush(player: Player, brush: ItemStack, block: Block, face: BlockFace): Boolean = true

    /**
     * Called on each brush stroke against [block] on [face], with [stroke] counting up from `1`.
     */
    fun handleBrushStroke(player: Player, brush: ItemStack, block: Block, face: BlockFace, stroke: Int) = Unit

    /**
     * Called on each brush stroke against a non-vanilla-brushable block.
     * Return `true` to signal that brushing completed and apply durability damage.
     */
    fun brushBlock(player: Player, brush: ItemStack, block: Block, face: BlockFace): Boolean = false

    /**
     * Called after brushing [block] on [face] completes (either vanilla excavation or [brushBlock] returning `true`).
     */
    fun onBrushComplete(player: Player, brush: ItemStack, block: Block, face: BlockFace) = Unit

    /**
     * Default vanilla-faithful brush logic.
     */
    object Vanilla : BrushLogic

}

/**
 * Creates a factory for [Brush] behaviors using the given values, if not specified otherwise in the item's config.
 *
 * @param useDuration Maximum duration in ticks the brush can be continuously held.
 * Defaults to `200` (vanilla brush).
 * Used when `use_duration` is not specified in the config.
 *
 * @param brushInterval Ticks between each brushing stroke.
 * Defaults to `10` (vanilla brush).
 * Used when `brush_interval` is not specified in the config.
 *
 * @param durabilityDamage Durability damage dealt to the brush when a block finishes brushing.
 * Defaults to `1`.
 * Used when `durability_damage` is not specified in the config.
 *
 * @param brushSound Optional override sound played on each brush stroke.
 * When `null`, uses the target block's vanilla brush sound (falling back to `minecraft:item.brush.brushing.generic`).
 * Defaults to `null`.
 * Used when `brush_sound` is not specified in the config.
 *
 * @param logic Optional [BrushLogic] callbacks for custom brushing rules and custom block excavation.
 */
fun Brush(
    useDuration: Int = 200,
    brushInterval: Int = BrushItem.ANIMATION_DURATION,
    durabilityDamage: Int = 1,
    brushSound: Key? = null,
    logic: BrushLogic = BrushLogic.Vanilla
) = ItemBehaviorFactory { _, cfg ->
    Brush(
        useDuration = cfg.entry(useDuration, "use_duration"),
        brushInterval = cfg.entry(brushInterval, "brush_interval"),
        durabilityDamage = cfg.entry(durabilityDamage, "durability_damage"),
        brushSound = cfg.optionalEntry<Key>("brush_sound").orElse(brushSound),
        logic = logic
    )
}

/**
 * Makes items act like archaeology brushes with brushing arm animation, block dust particles,
 * brush sounds, vanilla [BrushableBlockEntity] excavation, and customizable [BrushLogic].
 */
class Brush(
    useDuration: Provider<Int>,
    brushInterval: Provider<Int>,
    durabilityDamage: Provider<Int>,
    brushSound: Provider<Key?> = provider(null),
    private val logic: BrushLogic = BrushLogic.Vanilla
) : ItemBehavior {

    /**
     * Maximum duration in ticks the brush can be continuously used.
     */
    val useDuration: Int by useDuration

    /**
     * Ticks between each brushing stroke.
     */
    val brushInterval: Int by brushInterval

    /**
     * Durability damage applied when brushing completes.
     */
    val durabilityDamage: Int by durabilityDamage

    /**
     * The key of the override sound played on each brush stroke, or `null` to use the block's default brush sound.
     */
    val brushSoundKey: Key? by brushSound

    /**
     * The override sound played on each brush stroke, or `null` if unset or a custom resource-pack sound.
     */
    val brushSound: Sound?
        get() = brushSoundKey?.let(Registry.SOUND_EVENT::get)

    override val tags = provider(setOf(ItemTypeTags.ENCHANTABLE_DURABILITY))

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: return InteractionResult.Pass
        val face = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: return InteractionResult.Pass

        if (!logic.canBrush(player, itemStack.clone(), block, face))
            return InteractionResult.Fail

        val serverPlayer = player.serverPlayer
        val hit = ProjectileUtil.getHitResultOnViewVector(
            serverPlayer,
            EntitySelector.CAN_BE_PICKED,
            serverPlayer.blockInteractionRange()
        )
        if (hit.type == HitResult.Type.BLOCK) {
            serverPlayer.startUsingItem(hand.nmsInteractionHand)
        }
        return InteractionResult.Success(swing = false, action = ItemAction.None)
    }

    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int =
        useDuration

    override fun modifyUseAnimation(itemStack: ItemStack, animation: ItemUseAnimation): ItemUseAnimation =
        ItemUseAnimation.BRUSH

    override fun handleUseTick(
        entity: LivingEntity,
        itemStack: ItemStack,
        hand: EquipmentSlot,
        remainingUseTicks: Int
    ): ItemAction? {
        if (remainingUseTicks < 0 || entity !is Player)
            return null

        val serverPlayer = entity.serverPlayer
        val hit = ProjectileUtil.getHitResultOnViewVector(
            serverPlayer,
            EntitySelector.CAN_BE_PICKED,
            serverPlayer.blockInteractionRange()
        )
        if (hit !is BlockHitResult || hit.type != HitResult.Type.BLOCK) {
            serverPlayer.releaseUsingItem()
            return null
        }

        val interval = brushInterval.coerceAtLeast(1)
        val elapsed = useDuration - remainingUseTicks + 1
        val triggerOffset = (interval / 2).coerceAtLeast(0)
        if (elapsed % interval != triggerOffset)
            return null

        val serverLevel = serverPlayer.level()
        val pos = hit.blockPos
        val blockState = serverLevel.getBlockState(pos)

        if (blockState.shouldSpawnTerrainParticles() && blockState.renderShape != RenderShape.INVISIBLE) {
            val arm = if (hand == EquipmentSlot.HAND) serverPlayer.mainArm else serverPlayer.mainArm.opposite
            val particlePos = hit.location
            val sideOffset = if (arm == HumanoidArm.RIGHT) 1.0 else -1.0
            val view = serverPlayer.getViewVector(0.0f)
            val dir = hit.direction
            val particle = BlockParticleOption(ParticleTypes.BLOCK, blockState)
            val count = serverLevel.random.nextInt(7, 12)
            repeat(count) {
                val dx =
                    (if (dir.stepX == 0) view.x * 0.1 * sideOffset else dir.stepX * 0.1) + (serverLevel.random.nextDouble() - 0.5) * 0.1
                val dy = (if (dir.stepY == 0) 0.1 else dir.stepY * 0.1) + serverLevel.random.nextDouble() * 0.05
                val dz =
                    (if (dir.stepZ == 0) view.z * 0.1 * sideOffset else dir.stepZ * 0.1) + (serverLevel.random.nextDouble() - 0.5) * 0.1
                serverLevel.sendParticles(
                    particle,
                    particlePos.x,
                    particlePos.y,
                    particlePos.z,
                    0,
                    dx,
                    dy,
                    dz,
                    1.0
                )
            }
        }

        val bukkitBlock = entity.world.getBlockAt(pos.x, pos.y, pos.z)
        val face = hit.direction.blockFace
        if (!logic.canBrush(entity, itemStack.clone(), bukkitBlock, face)) {
            serverPlayer.stopUsingItem()
            return null
        }

        val sound = brushSoundKey?.toNmsSoundHolder()?.value()
            ?: (blockState.block as? BrushableBlock)?.brushSound
            ?: SoundEvents.BRUSH_GENERIC
        val excludeActor = brushSoundKey == null
        serverLevel.playSound(if (excludeActor) serverPlayer else null, pos, sound, SoundSource.BLOCKS)

        val stroke = (elapsed / interval) + 1
        logic.handleBrushStroke(entity, itemStack.clone(), bukkitBlock, face, stroke)

        val blockEntity = serverLevel.getBlockEntity(pos)
        val completed = if (blockEntity is BrushableBlockEntity) {
            blockEntity.brush(serverLevel.gameTime, serverLevel, serverPlayer, hit.direction, itemStack.unwrap())
        } else {
            logic.brushBlock(entity, itemStack.clone(), bukkitBlock, face)
        }

        if (completed) {
            logic.onBrushComplete(entity, itemStack.clone(), bukkitBlock, face)
            return if (durabilityDamage > 0) ItemAction.Damage(durabilityDamage) else ItemAction.None
        }
        return null
    }

    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        ItemType.BRUSH

    override fun toString(itemStack: ItemStack): String =
        "Brush(useDuration=$useDuration, brushInterval=$brushInterval, durabilityDamage=$durabilityDamage)"

    companion object : ItemBehaviorFactory<Brush> {

        private val defaultFactory by lazy { Brush() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Brush =
            defaultFactory.create(entry, config)

    }

}
