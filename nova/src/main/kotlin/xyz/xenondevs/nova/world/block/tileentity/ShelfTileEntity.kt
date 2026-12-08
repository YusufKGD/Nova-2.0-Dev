package xyz.xenondevs.nova.world.block.tileentity

import org.bukkit.GameEvent
import org.bukkit.Location
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import org.joml.Vector3f
import xyz.xenondevs.cbf.Compound
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.packetentity.PacketItemDisplay
import xyz.xenondevs.nova.packetentity.packetItemDisplay
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.behavior.Shelf
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.novaTileEntity
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * First-class Nova [TileEntity] for MC 26.3 custom Shelves (`ShelfBlock` / `ShelfBlockEntity`).
 *
 * Register with `tickrate(0)`, `behaviors(Shelf, TileEntityInteractive, BlockDrops)`, and
 * `shapedBacked(ShapedBackingPool.SHELF)`.
 *
 * Supports:
 * - 3 persisted item slots rendered inside the 3 shelf alcoves via reactive [PacketItemDisplay]s (zero entities for empty slots)
 * - Unpowered single-slot swap when right-clicking the front face (exact left/center/right slot detection)
 * - Powered multi-slot hotbar swap across chained shelves (1 shelf -> 3 hotbar slots, 2 -> 6, 3 -> all 9!)
 * - Redstone comparator analog output (`0..7` bitmask) and item drops on break
 */
open class ShelfTileEntity(
    block: Block,
    blockState: NovaBlockState,
    data: Compound
) : TileEntity(block, blockState, data) {
    
    private var slot0: ItemStack? by storedValue("slot0")
    private var slot1: ItemStack? by storedValue("slot1")
    private var slot2: ItemStack? by storedValue("slot2")
    
    private val itemDisplays = arrayOfNulls<PacketItemDisplay>(SLOT_COUNT)
    
    fun getItem(slot: Int): ItemStack? = when (slot) {
        0 -> slot0?.takeUnless { it.isEmpty }
        1 -> slot1?.takeUnless { it.isEmpty }
        2 -> slot2?.takeUnless { it.isEmpty }
        else -> null
    }
    
    fun setItem(slot: Int, stack: ItemStack?) {
        val normalized = stack?.takeUnless { it.isEmpty }?.clone()
        when (slot) {
            0 -> slot0 = normalized
            1 -> slot1 = normalized
            2 -> slot2 = normalized
            else -> return
        }
        refreshDisplays()
        updateComparators()
    }
    
    /**
     * Computes vanilla MC 26.3 Shelf comparator output bitmask:
     * bit 0 (`1`) = slot 0 occupied, bit 1 (`2`) = slot 1 occupied, bit 2 (`4`) = slot 2 occupied.
     */
    fun computeComparatorSignal(): Int {
        var signal = 0
        if (getItem(0) != null) signal = signal or 1
        if (getItem(1) != null) signal = signal or 2
        if (getItem(2) != null) signal = signal or 4
        return signal
    }
    
    override fun handleEnable() {
        super.handleEnable()
        refreshDisplays()
    }
    
    override fun handleDisable() {
        removeDisplays()
        super.handleDisable()
    }
    
    override fun handleBreak(ctx: Context<BlockBreak>) {
        removeDisplays()
        val dropLoc = block.location.add(0.5, 0.5, 0.5)
        for (i in 0 until SLOT_COUNT) {
            val stack = getItem(i)
            if (stack != null && !stack.isEmpty) {
                block.world.dropItemNaturally(dropLoc, stack)
            }
        }
        slot0 = null
        slot1 = null
        slot2 = null
        super.handleBreak(ctx)
    }
    
    override fun useItemOn(ctx: Context<BlockInteract>): InteractionResult =
        handleInteract(ctx)
    
    override fun use(ctx: Context<BlockInteract>): InteractionResult =
        handleInteract(ctx)
    
    private fun handleInteract(ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hand = ctx[BlockInteract.HELD_HAND] ?: EquipmentSlot.HAND
        if (hand != EquipmentSlot.HAND)
            return InteractionResult.Pass
        
        val liveState = (block.blockData as? NovaBlockState) ?: blockState
        val facing = liveState[FACING_HORIZONTAL] ?: BlockFace.NORTH
        val clickedFace = ctx[BlockInteract.CLICKED_BLOCK_FACE]
        if (clickedFace != null && clickedFace != facing)
            return InteractionResult.Pass
        
        val isPowered = liveState[POWERED] == true
        val loc = block.location.add(0.5, 0.5, 0.5)
        
        if (isPowered) {
            // Powered shelf: swap hotbar slots with the connected shelf chain (1..3 shelves -> 3/6/9 slots)
            val chain = Shelf.collectPoweredChain(block, facing).ifEmpty { listOf(block) }
            val chainTiles = chain.mapNotNull { it.novaTileEntity as? ShelfTileEntity }
            if (chainTiles.isEmpty())
                return InteractionResult.Pass
            
            val totalSlots = chainTiles.size * SLOT_COUNT
            val hotbarStart = (9 - totalSlots).coerceAtLeast(0)
            var swappedAny = false
            
            for ([shelfIdx, te] in chainTiles.withIndex()) {
                for (slotIdx in 0 until SLOT_COUNT) {
                    val hotbarSlot = hotbarStart + shelfIdx * SLOT_COUNT + slotIdx
                    if (hotbarSlot !in 0..8) continue
                    val rawPlayerItem = player.inventory.getItem(hotbarSlot)
                    val playerItem = if (rawPlayerItem != null && !rawPlayerItem.isEmpty) rawPlayerItem.clone() else null
                    val shelfItem = te.getItem(slotIdx)?.clone()
                    if (playerItem != null || shelfItem != null) {
                        te.setItem(slotIdx, playerItem)
                        player.inventory.setItem(hotbarSlot, shelfItem)
                        swappedAny = true
                    }
                }
            }
            
            if (swappedAny) {
                block.world.playSound(loc, "minecraft:block.shelf.multi_swap", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true)
            }
            return InteractionResult.Pass
        }
        
        // Unpowered shelf: swap main-hand item with the exact clicked alcove slot (0, 1, or 2)
        val clickLoc = ctx[BlockInteract.CLICKED_LOCATION] ?: loc
        val dx = clickLoc.x - (block.x + 0.5)
        val dz = clickLoc.z - (block.z + 0.5)
        val slotIdx = Shelf.resolveClickedSlot(facing, dx, dz)
        
        val heldItem = player.inventory.itemInMainHand.takeUnless { it.isEmpty }?.clone()
        val existingItem = getItem(slotIdx)?.clone()
        if (heldItem == null && existingItem == null)
            return InteractionResult.Pass
        
        setItem(slotIdx, heldItem)
        val sound = when {
            heldItem != null && existingItem != null -> "minecraft:block.shelf.single_swap"
            heldItem != null -> "minecraft:block.shelf.place_item"
            else -> "minecraft:block.shelf.take_item"
        }
        block.world.playSound(loc, sound, SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        
        return InteractionResult.Success(
            swing = true,
            action = ItemAction.ConvertStack(existingItem ?: ItemStack.empty())
        )
    }
    
    fun refreshDisplays() {
        if (!isEnabled)
            return
        val liveState = (block.blockData as? NovaBlockState) ?: blockState
        val facing = liveState[FACING_HORIZONTAL] ?: BlockFace.NORTH
        val leftDir = Shelf.viewerLeft(facing)
        val yaw = Sign.facingToTextYaw(facing)
        
        for (i in 0 until SLOT_COUNT) {
            val item = getItem(i)
            val existing = itemDisplays[i]
            if (item == null || item.isEmpty) {
                existing?.despawn()
                itemDisplays[i] = null
                continue
            }
            
            // Slot 0 = +5/16 along viewerLeft, Slot 1 = 0, Slot 2 = -5/16 along viewerLeft
            val lateralOffset = (1 - i) * SLOT_SPACING
            val x = block.x + 0.5 + facing.modX * DEPTH_OFFSET + leftDir.modX * lateralOffset
            val y = block.y + ITEM_CENTER_Y
            val z = block.z + 0.5 + facing.modZ * DEPTH_OFFSET + leftDir.modZ * lateralOffset
            val location = Location(block.world, x, y, z, yaw, 0f)
            
            if (existing != null) {
                existing.location = location
                existing.metadata.itemStack = item
            } else {
                val display = packetItemDisplay {
                    this.location by location
                    metadata {
                        itemStack by item
                        itemDisplay by ItemDisplay.ItemDisplayTransform.FIXED
                        scale by Vector3f(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE)
                        billboardRenderConstraints by Display.Billboard.FIXED
                        viewRange by 1.0f
                    }
                }
                display.spawn()
                itemDisplays[i] = display
            }
        }
    }
    
    private fun removeDisplays() {
        for (i in 0 until SLOT_COUNT) {
            itemDisplays[i]?.despawn()
            itemDisplays[i] = null
        }
    }
    
    private fun updateComparators() {
        val level = block.world.serverLevel
        val pos = block.nmsPos
        level.updateNeighbourForOutputSignal(pos, level.getBlockState(pos).block)
    }
    
    companion object {
        const val SLOT_COUNT = 3
        private const val SLOT_SPACING = 5.0 / 16.0
        private const val DEPTH_OFFSET = -0.28
        private const val ITEM_CENTER_Y = 0.5
        private const val ITEM_SCALE = 0.25f
    }
    
}
