package xyz.xenondevs.nova.world.item.behavior

import kotlinx.coroutines.runBlocking
import net.minecraft.core.component.DataComponents
import net.minecraft.world.level.block.state.pattern.BlockInWorld
import org.bukkit.GameMode
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.integration.protection.ProtectionManager
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.isInsideWorldRestrictions
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.clientsideBlockState
import xyz.xenondevs.nova.world.block.novaBlock
import xyz.xenondevs.nova.world.block.novaBlockState
import xyz.xenondevs.nova.world.item.ItemAction

internal class BlockItemBehavior(blockType: Provider<BlockType>) : ItemBehavior {

    private val blockType by blockType

    override fun useOnBlock(itemStack: ItemStack, block: Block, ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER]
            ?: return InteractionResult.Fail
        val handItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val clickedBlock = ctx[BlockInteract.BLOCK]
        val clickedFace = ctx[BlockInteract.CLICKED_BLOCK_FACE] ?: BlockFace.NORTH
        val clickedNovaState = clickedBlock.novaBlockState
        val replacingClickedBlock = clickedBlock.blockType in BlockTypeTags.REPLACEABLE
                || (clickedNovaState != null && clickedNovaState.novaBlock.canBeReplaced(
            clickedBlock,
            clickedNovaState,
            ctx
        ))
        val targetBlock = if (replacingClickedBlock) clickedBlock else clickedBlock.getRelative(clickedFace)

        val placeCtx = Context.intention(BlockPlace)
            .param(BlockPlace.BLOCK, targetBlock)
            .param(BlockPlace.BLOCK_TYPE, blockType)
            .param(BlockPlace.PREVIOUS_BLOCK_STATE, targetBlock.blockData)
            .param(BlockPlace.BLOCK_ITEM_STACK, handItem)
            .param(BlockPlace.SOURCE_ENTITY, player)
            .param(BlockPlace.CLICKED_BLOCK_FACE, ctx[BlockInteract.CLICKED_BLOCK_FACE])
            .param(BlockPlace.CLICKED_LOCATION, ctx[BlockInteract.CLICKED_LOCATION])
            .param(BlockPlace.REPLACING_CLICKED_BLOCK, replacingClickedBlock)
            .param(BlockPlace.HELD_HAND, ctx[BlockInteract.HELD_HAND])
            .param(BlockPlace.HELD_ITEM_STACK, handItem)
            .build()

        val newState = placeCtx[BlockPlace.BLOCK_STATE]
        require(newState is NovaBlockState)

        val vanillaState = newState.clientsideBlockState

        if (targetBlock.location.isInsideWorldRestrictions()
            && BlockUtils.isUnobstructed(targetBlock, player, vanillaState)
            && ProtectionManager.canPlace(player, handItem, targetBlock)
            && canPlace(player, handItem, targetBlock, targetBlock.getRelative(clickedFace.oppositeFace, 1), ctx)
            && runBlocking {
                blockType.novaBlock?.canPlace(
                    targetBlock,
                    newState,
                    placeCtx
                ) != false
            } // assume blocking is ok because player is online
        ) {
            BlockUtils.placeBlock(placeCtx)
            return InteractionResult.Success(swing = true, action = ItemAction.Consume())
        }

        if (itemStack.unwrap().has(DataComponents.CONSUMABLE))
            return InteractionResult.Pass

        return InteractionResult.Fail
    }

    private fun canPlace(
        player: Player,
        item: ItemStack,
        block: Block,
        placedOn: Block,
        interactCtx: Context<BlockInteract>
    ): Boolean {
        val existingNovaState = block.novaBlockState
        val isReplaceable = block.blockType in BlockTypeTags.REPLACEABLE
                || (existingNovaState != null && existingNovaState.novaBlock.canBeReplaced(
            block,
            existingNovaState,
            interactCtx
        ))

        if (
            player.gameMode == GameMode.SPECTATOR
            || !block.location.isInsideWorldRestrictions()
            || !isReplaceable
        ) return false

        if (player.gameMode == GameMode.ADVENTURE) {
            val canPlaceOn = item.unwrap().get(DataComponents.CAN_PLACE_ON)
            val blockInWorld = BlockInWorld(placedOn.world.serverLevel, placedOn.nmsPos, false)
            return canPlaceOn?.test(blockInWorld) ?: false
        }

        return true
    }

}
