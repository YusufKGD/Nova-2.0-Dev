package xyz.xenondevs.nova.world.block.tileentity

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import net.minecraft.world.item.DyeColor as NmsDyeColor
import net.minecraft.world.level.block.entity.SignTextSlot
import net.minecraft.world.level.block.SignBlock as NmsSignBlock
import org.bukkit.Color
import org.bukkit.DyeColor
import org.bukkit.GameEvent
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.sign.Side
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import org.joml.Vector3f
import xyz.xenondevs.cbf.Compound
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.packetentity.PacketTextDisplay
import xyz.xenondevs.nova.packetentity.hasShadow
import xyz.xenondevs.nova.packetentity.packetTextDisplay
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.util.runTaskLater
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockTypeOrNull
import xyz.xenondevs.nova.world.block.getBehaviorOrNull
import xyz.xenondevs.nova.world.block.hasBehavior
import xyz.xenondevs.nova.world.block.behavior.HangingSign
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.behavior.SignFaceLayout
import xyz.xenondevs.nova.world.block.behavior.SignTextLayout
import xyz.xenondevs.nova.world.block.logic.PacketBlocks
import xyz.xenondevs.nova.world.block.logic.SignEditorManager
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_ROTATION
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * First-class Nova [TileEntity] for custom writable signs and hanging signs.
 *
 * Register with `tickrate(0)` and behaviors `Sign` (or `HangingSign`), `TileEntityInteractive`,
 * and `BlockDrops` (or `TileEntityDrops` to retain text in broken items):
 * ```kotlin
 * MyAddon.tileEntity("my_sign", ::SignTileEntity) {
 *     tickrate(0)
 *     behaviors(Sign, TileEntityInteractive, BlockDrops)
 *     shapedBacked(ShapedBackingPool.SIGN) { ... }
 * }
 * ```
 *
 * Supports:
 * - Native Minecraft Sign Editor GUI (`SignEditScreen` / `HangingSignEditScreen`) on place & right-click
 * - Double-sided 4-line text persisted in CBF (`frontLines`, `backLines`)
 * - Honeycomb waxing, 16 vanilla dye colors per side, and Glow Ink / Ink Sac per side
 * - Zero ticking overhead and zero entities spawned for blank sides
 */
open class SignTileEntity(
    block: Block,
    blockState: NovaBlockState,
    data: Compound
) : TileEntity(block, blockState, data) {
    
    var frontLines: List<String> by storedValue("frontLines") { listOf("", "", "", "") }
        private set
    var backLines: List<String> by storedValue("backLines") { listOf("", "", "", "") }
        private set
    
    private var frontColorName: String by storedValue("frontColor") { DyeColor.BLACK.name }
    private var backColorName: String by storedValue("backColor") { DyeColor.BLACK.name }
    
    var frontGlowing: Boolean by storedValue("frontGlowing") { false }
        private set
    var backGlowing: Boolean by storedValue("backGlowing") { false }
        private set
    
    var isWaxed: Boolean by storedValue("waxed") { false }
        private set
    
    private var frontDisplay: PacketTextDisplay? = null
    private var backDisplay: PacketTextDisplay? = null
    
    val isHangingSign: Boolean
        get() = blockType.hasBehavior<HangingSign>()
    
    val signBehavior: Sign?
        get() = blockType.getBehaviorOrNull<Sign>()
    
    val textLayout: SignTextLayout
        get() = signBehavior?.textLayout
            ?: if (isHangingSign) SignTextLayout.VANILLA_HANGING_SIGN else SignTextLayout.VANILLA_SIGN
    
    fun getLines(side: Side): List<String> =
        if (side == Side.FRONT) frontLines else backLines
    
    fun getColor(side: Side): DyeColor {
        val raw = if (side == Side.FRONT) frontColorName else backColorName
        return runCatching { DyeColor.valueOf(raw) }.getOrDefault(DyeColor.BLACK)
    }
    
    fun isGlowing(side: Side): Boolean =
        if (side == Side.FRONT) frontGlowing else backGlowing
    
    fun setLines(side: Side, lines: List<String>) {
        val normalized = List(4) { i -> lines.getOrNull(i) ?: "" }
        if (side == Side.FRONT) {
            frontLines = normalized
        } else {
            backLines = normalized
        }
        refreshDisplays()
    }
    
    fun setColor(side: Side, color: DyeColor): Boolean {
        if (getColor(side) == color)
            return false
        if (side == Side.FRONT) {
            frontColorName = color.name
        } else {
            backColorName = color.name
        }
        refreshDisplays()
        return true
    }
    
    fun setGlowing(side: Side, glowing: Boolean): Boolean {
        if (isGlowing(side) == glowing)
            return false
        if (side == Side.FRONT) {
            frontGlowing = glowing
        } else {
            backGlowing = glowing
        }
        refreshDisplays()
        return true
    }
    
    fun setWaxed(waxed: Boolean): Boolean {
        if (isWaxed == waxed)
            return false
        isWaxed = waxed
        return true
    }
    
    override fun handlePlace(ctx: Context<BlockPlace>) {
        super.handlePlace(ctx)
        val player = ctx[BlockPlace.SOURCE_PLAYER] ?: return
        val openOnPlace = signBehavior?.openEditorOnPlace ?: true
        if (!openOnPlace || isWaxed)
            return
        // Schedule 2 ticks later so the block placement packet finishes arriving before opening the editor
        runTaskLater(2L) {
            if (isEnabled && player.isOnline && player.world == block.world) {
                SignEditorManager.openEditor(player, this, SignTextSlot.FRONT)
            }
        }
    }
    
    override fun handleEnable() {
        super.handleEnable()
        SignEditorManager.registerRealSign(this)
        refreshDisplays()
    }
    
    override fun handleDisable() {
        SignEditorManager.unregisterRealSign(this)
        SignEditorManager.closeEditorsFor(block)
        removeDisplays()
        super.handleDisable()
    }
    
    override fun handleBreak(ctx: Context<BlockBreak>) {
        SignEditorManager.unregisterRealSign(this)
        SignEditorManager.closeEditorsFor(block)
        removeDisplays()
        super.handleBreak(ctx)
    }
    
    internal fun usesNativeSignBacking(): Boolean =
        PacketBlocks.getClientSideState(currentState().nmsBlockState).block is NmsSignBlock
    
    private fun currentState(): NovaBlockState =
        (block.blockData as? NovaBlockState) ?: blockState

    internal fun currentFacing(): BlockFace {
        val st = currentState()
        return st[FACING_ROTATION] ?: st[FACING_HORIZONTAL] ?: BlockFace.NORTH
    }

    internal fun currentAttachFace(): FaceAttachable.AttachedFace =
        currentState()[ATTACH_FACE]
            ?: if (isHangingSign) FaceAttachable.AttachedFace.CEILING else FaceAttachable.AttachedFace.FLOOR

    override fun useItemOn(ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        if (!player.serverPlayer.mayBuild())
            return InteractionResult.Pass

        val itemType = ctx[BlockInteract.HELD_ITEM_TYPE]
        // Vanilla hanging sign chaining: clicking a hanging sign with a hanging sign places a chained one instead of editing
        if (isHangingSign && isHangingSignItem(itemType))
            return InteractionResult.Pass

        val facing = currentFacing()
        val attachFace = currentAttachFace()
        val side = Sign.resolveSidePlayerIsFacing(block, facing, attachFace, player)
        val loc = block.location.add(0.5, 0.5, 0.5)
        
        // Honeycomb waxing
        if (itemType == ItemType.HONEYCOMB) {
            if (isWaxed) {
                playWaxedFail(player, loc)
                return InteractionResult.Success(swing = true)
            }
            if (setWaxed(true)) {
                block.world.playSound(loc, "minecraft:item.honeycomb.wax_on", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.spawnParticle(Particle.WAX_ON, loc, 10, 0.35, 0.35, 0.35, 0.0)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            return InteractionResult.Pass
        }
        
        // Glow Ink Sac
        if (itemType == ItemType.GLOW_INK_SAC) {
            if (isWaxed) {
                playWaxedFail(player, loc)
                return InteractionResult.Success(swing = true)
            }
            if (setGlowing(side, true)) {
                block.world.playSound(loc, "minecraft:item.glow_ink_sac.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            return InteractionResult.Pass
        }
        
        // Ink Sac (removes glow)
        if (itemType == ItemType.INK_SAC) {
            if (isWaxed) {
                playWaxedFail(player, loc)
                return InteractionResult.Success(swing = true)
            }
            if (setGlowing(side, false)) {
                block.world.playSound(loc, "minecraft:item.ink_sac.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            return InteractionResult.Pass
        }
        
        // 16 Vanilla Dyes
        val dyeColor = itemTypeToDyeColor(itemType)
        if (dyeColor != null) {
            if (isWaxed) {
                playWaxedFail(player, loc)
                return InteractionResult.Success(swing = true)
            }
            if (setColor(side, dyeColor)) {
                block.world.playSound(loc, "minecraft:item.dye.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            return InteractionResult.Pass
        }
        
        return InteractionResult.Pass
    }
    
    override fun use(ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        if (!player.serverPlayer.mayBuild())
            return InteractionResult.Pass

        val held = ctx[BlockInteract.HELD_HAND]?.let(player.inventory::getItem) ?: player.inventory.itemInMainHand
        if (isHangingSign && !held.isEmpty && isHangingSignItem(held.type.asItemType()))
            return InteractionResult.Pass

        val loc = block.location.add(0.5, 0.5, 0.5)
        if (isWaxed) {
            playWaxedFail(player, loc)
            return InteractionResult.Success(swing = true)
        }
        
        val facing = currentFacing()
        val attachFace = currentAttachFace()
        val side = Sign.resolveSidePlayerIsFacing(block, facing, attachFace, player)
        val slot = if (side == Side.FRONT) SignTextSlot.FRONT else SignTextSlot.BACK
        
        // Defer to next tick so Paper's post-interact block resync does not overwrite the temporary sign state
        runTask {
            if (isEnabled && player.isOnline && player.world == block.world) {
                SignEditorManager.openEditor(player, this, slot)
            }
        }
        return InteractionResult.Success(swing = true)
    }

    private fun isHangingSignItem(itemType: ItemType?): Boolean {
        if (itemType == null) return false
        if (itemType.blockTypeOrNull?.hasBehavior<HangingSign>() == true) return true
        return itemType.key.value().endsWith("_hanging_sign")
    }
    
    private fun playWaxedFail(player: Player, loc: Location) {
        val sound = if (isHangingSign) "minecraft:block.hanging_sign.waxed_interact_fail" else "minecraft:block.sign.waxed_interact_fail"
        block.world.playSound(loc, sound, SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
    }
    
    /**
     * Synchronizes sign text to clients: when backed by a real vanilla sign block, broadcasts a native
     * `ClientboundBlockEntityDataPacket` so the client's own `SignRenderer` draws crisp vanilla text;
     * otherwise falls back to reactive front and back [PacketTextDisplay] entities.
     */
    fun refreshDisplays() {
        if (!isEnabled)
            return
        
        if (usesNativeSignBacking()) {
            removeDisplays()
            SignEditorManager.broadcastSignData(this)
            return
        }
        
        val attachFace = currentAttachFace()
        val facing = currentFacing()
        val faceLayout = textLayout.forAttachFace(attachFace)
        
        frontDisplay = syncSideDisplay(
            existing = frontDisplay,
            side = Side.FRONT,
            displayFacing = facing,
            offsetAlongFacing = faceLayout.frontOffset,
            layout = faceLayout
        )
        
        backDisplay = if (faceLayout.renderBackFace) {
            syncSideDisplay(
                existing = backDisplay,
                side = Side.BACK,
                displayFacing = facing.oppositeFace,
                offsetAlongFacing = faceLayout.backOffset,
                layout = faceLayout
            )
        } else {
            backDisplay?.despawn()
            null
        }
    }
    
    private fun syncSideDisplay(
        existing: PacketTextDisplay?,
        side: Side,
        displayFacing: BlockFace,
        offsetAlongFacing: Double,
        layout: SignFaceLayout
    ): PacketTextDisplay? {
        val lines = getLines(side)
        if (lines.all { it.isEmpty() }) {
            existing?.despawn()
            return null
        }
        
        val signFacing = currentFacing()
        val [nx, nz] = Sign.facingToDirectionVector(signFacing)
        val x = block.x + 0.5 + nx * offsetAlongFacing
        val y = block.y + layout.textAnchorY
        val z = block.z + 0.5 + nz * offsetAlongFacing
        val yaw = Sign.facingToTextYaw(displayFacing)
        val location = Location(block.world, x, y, z, yaw, 0f)
        
        val glowing = isGlowing(side)
        val component = buildSideComponent(lines, getColor(side), glowing)
        val scaleVec = Vector3f(layout.textScale, layout.textScale, layout.textScale)
        val brightness = if (glowing) Display.Brightness(15, 15) else null
        
        if (existing != null) {
            existing.location = location
            existing.metadata.text = component
            existing.metadata.scale = scaleVec
            existing.metadata.lineWidth = layout.lineWidth
            existing.metadata.brightnessOverride = brightness
            existing.metadata.hasShadow = glowing
            return existing
        }
        
        val display = packetTextDisplay {
            this.location by location
            metadata {
                text by component
                scale by scaleVec
                lineWidth by layout.lineWidth
                backgroundColor by Color.fromARGB(0, 0, 0, 0)
                billboardRenderConstraints by Display.Billboard.FIXED
                brightnessOverride by brightness
                hasShadow by glowing
                viewRange by 1.0f
            }
        }
        display.spawn()
        return display
    }
    
    private fun removeDisplays() {
        frontDisplay?.despawn()
        frontDisplay = null
        backDisplay?.despawn()
        backDisplay = null
    }
    
    companion object {
        
        internal fun buildSideComponent(lines: List<String>, dyeColor: DyeColor, glowing: Boolean = false): Component {
            val textRgb = if (glowing && dyeColor == DyeColor.BLACK) {
                0xF0EBCC
            } else {
                NmsDyeColor.entries.firstOrNull { it.name == dyeColor.name }?.textColor
                    ?: dyeColor.color.asRGB()
            }
            val textColor = TextColor.color(textRgb)
            val joined = List(4) { i -> lines.getOrNull(i) ?: "" }.joinToString("\n")
            return Component.text(joined, textColor)
        }
        
        internal fun itemTypeToDyeColor(itemType: ItemType): DyeColor? = when (itemType) {
            ItemType.WHITE_DYE -> DyeColor.WHITE
            ItemType.ORANGE_DYE -> DyeColor.ORANGE
            ItemType.MAGENTA_DYE -> DyeColor.MAGENTA
            ItemType.LIGHT_BLUE_DYE -> DyeColor.LIGHT_BLUE
            ItemType.YELLOW_DYE -> DyeColor.YELLOW
            ItemType.LIME_DYE -> DyeColor.LIME
            ItemType.PINK_DYE -> DyeColor.PINK
            ItemType.GRAY_DYE -> DyeColor.GRAY
            ItemType.LIGHT_GRAY_DYE -> DyeColor.LIGHT_GRAY
            ItemType.CYAN_DYE -> DyeColor.CYAN
            ItemType.PURPLE_DYE -> DyeColor.PURPLE
            ItemType.BLUE_DYE -> DyeColor.BLUE
            ItemType.BROWN_DYE -> DyeColor.BROWN
            ItemType.GREEN_DYE -> DyeColor.GREEN
            ItemType.RED_DYE -> DyeColor.RED
            ItemType.BLACK_DYE -> DyeColor.BLACK
            else -> null
        }
        
    }
    
}
