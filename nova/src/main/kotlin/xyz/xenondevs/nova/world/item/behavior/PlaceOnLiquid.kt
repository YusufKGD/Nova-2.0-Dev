/*
 * Implemented for Nova 2.0 following vanilla PlaceOnWaterBlockItem semantics so floating plants
 * (lily pads, water lotuses, magma lotuses) can be placed directly onto water or lava surfaces.
 */
package xyz.xenondevs.nova.world.item.behavior

import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.integration.protection.ProtectionManager
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.clientsideBlockState
import xyz.xenondevs.nova.world.block.novaBlock
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Allows an item to place [block] directly on top of a liquid surface (like vanilla Lily Pads
 * via `PlaceOnWaterBlockItem`).
 *
 * When the player right-clicks facing a liquid source matching [onWater] / [onLava], this behavior
 * ray-traces with [FluidCollisionMode.SOURCE_ONLY], validates protection and `canSurvive`,
 * fires [BlockPlaceEvent], places the block via Nova's [BlockUtils.placeBlock], and consumes
 * 1 item in survival mode.
 *
 * Fully bootstrap-safe during `InitStage.PRE_PACK` (resolves Bukkit [Fluid] entries lazily at runtime).
 *
 * @param block The bootstrap-safe [BlockType] entry to place above the liquid surface.
 * @param onWater Allow placing directly onto water source surfaces (defaults to `true`).
 * @param onLava Allow placing directly onto lava source surfaces (defaults to `false`).
 */
open class PlaceOnLiquid(
    private val block: RegistryEntry.Paper<BlockType>,
    private val onWater: Boolean = true,
    private val onLava: Boolean = false
) : ItemBehavior {

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: EquipmentSlot.HAND
        return tryPlaceOnLiquid(player, itemStack, hand)
    }

    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: EquipmentSlot.HAND
        return tryPlaceOnLiquid(player, itemStack, hand)
    }

    private fun tryPlaceOnLiquid(
        player: Player,
        itemStack: ItemStack,
        hand: EquipmentSlot
    ): InteractionResult {
        if (player.gameMode == GameMode.SPECTATOR)
            return InteractionResult.Pass
        val reach = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE)?.value ?: 4.5
        val hit = player.rayTraceBlocks(reach, FluidCollisionMode.SOURCE_ONLY)
            ?: return InteractionResult.Pass
        val hitBlock = hit.hitBlock ?: return InteractionResult.Pass
        val fluidType = hitBlock.world.getFluidData(hitBlock.x, hitBlock.y, hitBlock.z).fluidType
        val matchesFluid = (onWater && fluidType == Fluid.WATER) || (onLava && fluidType == Fluid.LAVA)
        if (!matchesFluid)
            return InteractionResult.Pass

        val targetBlock = hitBlock.getRelative(BlockFace.UP)
        if (targetBlock.y >= targetBlock.world.maxHeight)
            return InteractionResult.Pass
        if (!targetBlock.isEmpty && !targetBlock.blockData.isReplaceable)
            return InteractionResult.Pass
        if (targetBlock.world.getFluidData(targetBlock.x, targetBlock.y, targetBlock.z).fluidType != Fluid.EMPTY)
            return InteractionResult.Pass

        if (!ProtectionManager.canPlace(player, itemStack, targetBlock))
            return InteractionResult.Fail

        val placeCtx = Context.intention(BlockPlace)
            .param(BlockPlace.BLOCK, targetBlock)
            .param(BlockPlace.BLOCK_TYPE, block.get())
            .param(BlockPlace.PREVIOUS_BLOCK_STATE, targetBlock.blockData)
            .param(BlockPlace.BLOCK_ITEM_STACK, itemStack)
            .param(BlockPlace.SOURCE_ENTITY, player)
            .param(BlockPlace.HELD_ITEM_STACK, itemStack)
            .param(BlockPlace.HELD_HAND, hand)
            .param(BlockPlace.CLICKED_BLOCK_FACE, BlockFace.UP)
            .param(BlockPlace.CLICKED_LOCATION, hit.hitPosition.toLocation(targetBlock.world))
            .build()

        val targetState = placeCtx[BlockPlace.BLOCK_STATE]
        val novaBlock = block.get().novaBlock
        if (novaBlock != null && targetState is NovaBlockState) {
            if (!BlockUtils.isUnobstructed(targetBlock, player, targetState.clientsideBlockState))
                return InteractionResult.Pass
            if (!novaBlock.behaviors.all { it.canSurvive(targetBlock, targetState) })
                return InteractionResult.Pass
        }

        val replacedState = targetBlock.state
        val event = BlockPlaceEvent(targetBlock, replacedState, hitBlock, itemStack, player, true, hand)
        Bukkit.getPluginManager().callEvent(event)
        if (event.isCancelled || !event.canBuild())
            return InteractionResult.Fail

        if (!BlockUtils.placeBlock(placeCtx))
            return InteractionResult.Fail

        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

}
