package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockSupport
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.sign.Side
import org.bukkit.entity.Player
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACHED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_ROTATION
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import kotlin.math.cos
import kotlin.math.sin
import xyz.xenondevs.nova.world.block.tileentity.SignTileEntity

/**
 * Geometric layout describing where front and back text planes sit on a custom sign model
 * (in block-local coordinates relative to `(block.x + 0.5, block.y, block.z + 0.5)`).
 *
 * @param boardCenterY Height of the vertical center of the sign board above block bottom (`0..1.5`).
 * @param frontOffset Distance along `FACING_HORIZONTAL` from block center to the front text plane.
 * @param backOffset Distance along `FACING_HORIZONTAL` from block center to the back text plane.
 * @param textScale `TextDisplay` scale factor (`0.4167f` matches vanilla standing/wall sign text; `0.375f` matches hanging sign text).
 * @param lineWidth Maximum pixel line width on the `TextDisplay` (defaults to `200` so lines from the Sign Editor never wrap unexpectedly).
 * @param renderBackFace Whether the back face text should be rendered (true for all double-sided signs).
 */
data class SignFaceLayout(
    val boardCenterY: Double,
    val frontOffset: Double,
    val backOffset: Double,
    val textScale: Float,
    val lineWidth: Int = 200,
    val renderBackFace: Boolean = true
) {
    
    /**
     * Anchor Y for a `TextDisplay` (which anchors at the bottom-center of its 4-line text block).
     */
    val textAnchorY: Double
        get() = boardCenterY - (textScale.toDouble() / 2.0)
    
}

/**
 * Complete sign text layout configuration for a custom [Sign] or [HangingSign] block.
 */
data class SignTextLayout(
    val primaryLayout: SignFaceLayout,
    val wallLayout: SignFaceLayout
) {
    
    fun forAttachFace(attachFace: FaceAttachable.AttachedFace): SignFaceLayout =
        if (attachFace == FaceAttachable.AttachedFace.WALL) wallLayout else primaryLayout
    
    companion object {
        
        /**
         * Matches vanilla `StandingSignBlock` / `WallSignBlock` (and Farmer's Delight canvas signs):
         * - Standing board: `y = 9.333..17.333` (`centerY = 0.8333`), `z = 7.333..8.667` (`±0.047`)
         * - Wall board: `y = 4.333..12.333` (`centerY = 0.5208`), `z = 14.667..16.0` (`front = -0.412`, `back = -0.498`)
         */
        val VANILLA_SIGN = SignTextLayout(
            primaryLayout = SignFaceLayout(
                boardCenterY = 13.333 / 16.0,
                frontOffset = 0.047,
                backOffset = -0.047,
                textScale = 0.4167f
            ),
            wallLayout = SignFaceLayout(
                boardCenterY = 8.333 / 16.0,
                frontOffset = -(6.667 / 16.0) + 0.005,
                backOffset = -0.498,
                textScale = 0.4167f
            )
        )
        
        /**
         * Matches vanilla `CeilingHangingSignBlock` / `WallHangingSignBlock` (and Farmer's Delight hanging canvas signs):
         * - Ceiling & Wall board: `y = 0..10` (`centerY = 0.3125`), thickness `2px` (`±0.068`), scale `0.375f`.
         */
        val VANILLA_HANGING_SIGN = SignTextLayout(
            primaryLayout = SignFaceLayout(
                boardCenterY = 5.0 / 16.0,
                frontOffset = 0.068,
                backOffset = -0.068,
                textScale = 0.375f
            ),
            wallLayout = SignFaceLayout(
                boardCenterY = 5.0 / 16.0,
                frontOffset = 0.068,
                backOffset = -0.068,
                textScale = 0.375f
            )
        )
        
    }
    
}

/**
 * Full vanilla-parity Standing + Wall Sign behavior (`StandingSignBlock` / `WallSignBlock`).
 *
 * Pair with [SignTileEntity] (registered via `tileEntity(id, ::SignTileEntity) { tickrate(0); behaviors(Sign, TileEntityInteractive, BlockDrops); ... }`)
 * to obtain:
 * - Native Minecraft Sign Editor GUI on placement and right-click (front & back sides!)
 * - Double-sided persisted text rendered cleanly via reactive `PacketTextDisplay` entities
 * - Honeycomb waxing (`HONEYCOMB`), 16-color dyeing (`*_DYE`), and Glow Ink (`GLOW_INK_SAC` / `INK_SAC`)
 * - Proper floor & wall attachment, waterlogging, and support-loss breaking
 */
open class Sign(
    val textLayout: SignTextLayout = SignTextLayout.VANILLA_SIGN,
    val openEditorOnPlace: Boolean = true,
    val waterloggable: Boolean = true,
    val rotation16: Boolean = false
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(ATTACH_FACE)
            add(if (rotation16) FACING_ROTATION else FACING_HORIZONTAL)
            if (waterloggable) add(WATERLOGGED)
        }
    
    override val tags = provider(setOf(BlockTypeTags.SIGNS, BlockTypeTags.ALL_SIGNS))
    
    override val defaultFluidFlowMode: (BlockSelectorScope.() -> FluidFlowMode)?
        get() = if (waterloggable) ({ FluidFlowMode.WATERLOG_OUT }) else null
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val attachFace = state[ATTACH_FACE] ?: FaceAttachable.AttachedFace.FLOOR
        return when (attachFace) {
            FaceAttachable.AttachedFace.FLOOR -> {
                val below = block.getRelative(BlockFace.DOWN)
                !below.isEmpty && !below.isLiquid && below.blockData.isFaceSturdy(BlockFace.UP, BlockSupport.CENTER)
            }
            
            FaceAttachable.AttachedFace.WALL -> {
                val facing = state[FACING_HORIZONTAL] ?: state[FACING_ROTATION]?.let(::toCardinalFace) ?: BlockFace.NORTH
                val wall = block.getRelative(facing.oppositeFace)
                !wall.isEmpty && !wall.isLiquid && wall.blockData.isFaceSturdy(facing, BlockSupport.FULL)
            }
            
            FaceAttachable.AttachedFace.CEILING -> false
        }
    }
    
    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val rawYaw = ctx.resolve(BlockPlace.SOURCE_DIRECTION)?.calculateYaw()
        val playerFacing = rawYaw?.let(BlockFaceUtils::toCartesianFace) ?: BlockFace.NORTH
        // Standing sign front faces TOWARD the placing player
        val towardPlayer = playerFacing.oppositeFace
        val towardPlayer16 = rawYaw?.let(BlockFaceUtils::toFace)?.oppositeFace ?: towardPlayer
        
        val orderedFaces = buildList {
            if (clickedFace != null && clickedFace != BlockFace.DOWN) add(clickedFace)
            add(BlockFace.UP)
            add(towardPlayer)
            add(BlockFace.NORTH)
            add(BlockFace.EAST)
            add(BlockFace.SOUTH)
            add(BlockFace.WEST)
        }.distinct()
        
        val waterlogged = waterloggable && block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        
        for (face in orderedFaces) {
            val attachFace = if (face == BlockFace.UP) FaceAttachable.AttachedFace.FLOOR else FaceAttachable.AttachedFace.WALL
            val facing = if (attachFace == FaceAttachable.AttachedFace.WALL) face else if (rotation16) towardPlayer16 else towardPlayer
            val candidate = state.clone().apply {
                this[ATTACH_FACE] = attachFace
                if (rotation16) this[FACING_ROTATION] = facing else this[FACING_HORIZONTAL] = facing
                if (waterloggable) this[WATERLOGGED] = waterlogged
            }
            if (canSurvive(block, candidate))
                return candidate
        }
        
        return state.clone().apply {
            this[ATTACH_FACE] = FaceAttachable.AttachedFace.FLOOR
            if (rotation16) this[FACING_ROTATION] = towardPlayer16 else this[FACING_HORIZONTAL] = towardPlayer
            if (waterloggable) this[WATERLOGGED] = waterlogged
        }
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val attachFace = state[ATTACH_FACE] ?: FaceAttachable.AttachedFace.FLOOR
        val supportDir = when (attachFace) {
            FaceAttachable.AttachedFace.FLOOR -> BlockFace.DOWN
            FaceAttachable.AttachedFace.WALL -> (state[FACING_HORIZONTAL] ?: state[FACING_ROTATION]?.let(::toCardinalFace) ?: BlockFace.NORTH).oppositeFace
            FaceAttachable.AttachedFace.CEILING -> return BlockType.AIR.createBlockData()
        }
        if (dir == supportDir && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    companion object : Sign() {
        
        /**
         * Determines whether [player] is looking at the [Side.FRONT] or [Side.BACK] of a sign
         * facing [signFacing] at [block].
         */
        fun resolveSidePlayerIsFacing(block: Block, signFacing: BlockFace, player: Player): Side =
            resolveSidePlayerIsFacing(block, signFacing, FaceAttachable.AttachedFace.FLOOR, player)

        /**
         * Determines whether [player] is looking at the [Side.FRONT] or [Side.BACK] of a sign,
         * accounting for wall-sign board offset so standing close to a wall sign always targets [Side.FRONT].
         */
        fun resolveSidePlayerIsFacing(
            block: Block,
            signFacing: BlockFace,
            attachFace: FaceAttachable.AttachedFace,
            player: Player
        ): Side {
            val [nx, nz] = facingToDirectionVector(signFacing)
            val boardOffset = if (attachFace == FaceAttachable.AttachedFace.WALL) -0.4167 else 0.0
            val eye = player.eyeLocation
            val dx = eye.x - (block.x + 0.5 + nx * boardOffset)
            val dz = eye.z - (block.z + 0.5 + nz * boardOffset)
            return resolveSideFromVector(nx, nz, dx, dz)
        }
        
        internal fun resolveSideFromDelta(signFacing: BlockFace, dx: Double, dz: Double): Side {
            val [nx, nz] = facingToDirectionVector(signFacing)
            return resolveSideFromVector(nx, nz, dx, dz)
        }

        private fun resolveSideFromVector(nx: Double, nz: Double, dx: Double, dz: Double): Side {
            val dot = dx * nx + dz * nz
            return if (dot >= 0.0) Side.FRONT else Side.BACK
        }
        
        /**
         * Maps any 4-way or 16-angle horizontal [BlockFace] onto the yaw angle (degrees) for a `TextDisplay`
         * whose front face points along that direction (`SOUTH = 0`, `WEST = 90`, `NORTH = 180`, `EAST = -90`).
         */
        fun facingToTextYaw(facing: BlockFace): Float {
            val rot16 = faceToRotation16(facing)
            val raw = rot16 * 22.5f
            return if (raw > 180f) raw - 360f else raw
        }

        /**
         * Returns the unit `(x, z)` direction vector pointing out of the front face for any 4-way or 16-angle [BlockFace].
         */
        fun facingToDirectionVector(facing: BlockFace): Pair<Double, Double> {
            val yawRad = Math.toRadians(facingToTextYaw(facing).toDouble())
            return Pair(-sin(yawRad), cos(yawRad))
        }

        /**
         * Converts a 16-angle [BlockFace] to vanilla MC `ROTATION_16` (`0` = SOUTH, `4` = WEST, `8` = NORTH, `12` = EAST).
         */
        fun faceToRotation16(facing: BlockFace): Int = when (facing) {
            BlockFace.SOUTH -> 0
            BlockFace.SOUTH_SOUTH_WEST -> 1
            BlockFace.SOUTH_WEST -> 2
            BlockFace.WEST_SOUTH_WEST -> 3
            BlockFace.WEST -> 4
            BlockFace.WEST_NORTH_WEST -> 5
            BlockFace.NORTH_WEST -> 6
            BlockFace.NORTH_NORTH_WEST -> 7
            BlockFace.NORTH -> 8
            BlockFace.NORTH_NORTH_EAST -> 9
            BlockFace.NORTH_EAST -> 10
            BlockFace.EAST_NORTH_EAST -> 11
            BlockFace.EAST -> 12
            BlockFace.EAST_SOUTH_EAST -> 13
            BlockFace.SOUTH_EAST -> 14
            BlockFace.SOUTH_SOUTH_EAST -> 15
            else -> 0
        }

        internal fun toCardinalFace(face: BlockFace): BlockFace = when (face) {
            BlockFace.NORTH, BlockFace.NORTH_NORTH_EAST, BlockFace.NORTH_NORTH_WEST -> BlockFace.NORTH
            BlockFace.EAST, BlockFace.NORTH_EAST, BlockFace.EAST_NORTH_EAST, BlockFace.EAST_SOUTH_EAST -> BlockFace.EAST
            BlockFace.SOUTH, BlockFace.SOUTH_EAST, BlockFace.SOUTH_SOUTH_EAST, BlockFace.SOUTH_SOUTH_WEST -> BlockFace.SOUTH
            BlockFace.WEST, BlockFace.SOUTH_WEST, BlockFace.WEST_SOUTH_WEST, BlockFace.WEST_NORTH_WEST, BlockFace.NORTH_WEST -> BlockFace.WEST
            else -> BlockFace.NORTH
        }
        
        /**
         * Creates a zero-worldgen, zero-BER `stateSelector` for standing and wall signs:
         * - Floor standing sign -> `pitcher_crop[half=upper, age=4]` (`10x15x10` centered, no collision)
         * - Wall sign -> configurable wall `button` (`BackingBlockConfig.button()`, flush on exact wall face, no collision)
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            val attachFace = getPropertyValueOrNull(ATTACH_FACE) ?: FaceAttachable.AttachedFace.FLOOR
            if (attachFace == FaceAttachable.AttachedFace.WALL) {
                val rawFacing = getPropertyValueOrNull(FACING_HORIZONTAL)
                    ?: getPropertyValueOrNull(FACING_ROTATION)?.let(::toCardinalFace)
                    ?: BlockFace.NORTH
                BackingBlockConfig.button().apply {
                    attachedFace = FaceAttachable.AttachedFace.WALL
                    facing = rawFacing
                    isPowered = false
                }
            } else {
                SharedPlantColliders.pitcherCropTop()
            }
        }
        
    }
    
}

/**
 * Full vanilla-parity Ceiling + Wall Hanging Sign behavior (`CeilingHangingSignBlock` / `WallHangingSignBlock`).
 *
 * - Attaches under ceilings/chains/fences/walls/ropes (`ATTACH_FACE = CEILING`) or sideways to a wall (`ATTACH_FACE = WALL`).
 * - On walls, follows vanilla `WallHangingSignBlock` semantics: the top wooden bar runs perpendicular
 *   to `FACING_HORIZONTAL` into the supporting side wall(s), so `FACING_HORIZONTAL` ALWAYS points along
 *   the sign's **FRONT** writable face toward the player, leaving BOTH front and back faces exposed.
 * - Pair with [SignTileEntity] (`tickrate(0)`, `behaviors(HangingSign, TileEntityInteractive, BlockDrops)`).
 */
open class HangingSign(
    textLayout: SignTextLayout = SignTextLayout.VANILLA_HANGING_SIGN,
    openEditorOnPlace: Boolean = true,
    waterloggable: Boolean = true,
    rotation16: Boolean = false
) : Sign(textLayout, openEditorOnPlace, waterloggable, rotation16) {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(ATTACH_FACE)
            add(if (rotation16) FACING_ROTATION else FACING_HORIZONTAL)
            if (rotation16) add(ATTACHED)
            if (waterloggable) add(WATERLOGGED)
        }
    
    override val tags = provider(setOf(BlockTypeTags.ALL_HANGING_SIGNS, BlockTypeTags.ALL_SIGNS))
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val attachFace = state[ATTACH_FACE] ?: FaceAttachable.AttachedFace.CEILING
        return when (attachFace) {
            FaceAttachable.AttachedFace.CEILING -> hasCeilingSupport(block)
            FaceAttachable.AttachedFace.WALL -> {
                val facing = state[FACING_HORIZONTAL] ?: state[FACING_ROTATION]?.let(::toCardinalFace) ?: BlockFace.NORTH
                hasWallBarSupport(block, facing)
            }
            FaceAttachable.AttachedFace.FLOOR -> false
        }
    }
    
    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val rawYaw = ctx.resolve(BlockPlace.SOURCE_DIRECTION)?.calculateYaw()
        val playerFacing = rawYaw?.let(BlockFaceUtils::toCartesianFace) ?: BlockFace.NORTH
        val towardPlayer = playerFacing.oppositeFace
        val towardPlayer16 = rawYaw?.let(BlockFaceUtils::toFace)?.oppositeFace ?: towardPlayer
        val waterlogged = waterloggable && block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        val attached = rotation16 && shouldUseVChains(block, towardPlayer16)
        
        // 1. Clicked bottom of a ceiling/chain/fence block -> try CEILING first
        if (clickedFace == BlockFace.DOWN && hasCeilingSupport(block)) {
            return state.clone().apply {
                this[ATTACH_FACE] = FaceAttachable.AttachedFace.CEILING
                if (rotation16) {
                    this[FACING_ROTATION] = towardPlayer16
                    this[ATTACHED] = attached
                } else {
                    this[FACING_HORIZONTAL] = towardPlayer
                }
                if (waterloggable) this[WATERLOGGED] = waterlogged
            }
        }
        
        // 2. Clicked a horizontal wall face -> try WALL hanging sign (bar attaches to clicked wall, board perpendicular to wall facing player!)
        if (clickedFace != null && clickedFace in HORIZONTAL_FACES) {
            val leftPerp = rotateCW(clickedFace)
            val rightPerp = rotateCCW(clickedFace)
            val preferredFront = when {
                towardPlayer == leftPerp || towardPlayer == rightPerp -> towardPlayer
                else -> leftPerp
            }
            val wallCandidate = state.clone().apply {
                this[ATTACH_FACE] = FaceAttachable.AttachedFace.WALL
                if (rotation16) {
                    this[FACING_ROTATION] = preferredFront
                    this[ATTACHED] = false
                } else {
                    this[FACING_HORIZONTAL] = preferredFront
                }
                if (waterloggable) this[WATERLOGGED] = waterlogged
            }
            if (canSurvive(block, wallCandidate))
                return wallCandidate
        }
        
        // 3. Fallback: try CEILING, then any valid WALL orientation
        if (hasCeilingSupport(block)) {
            return state.clone().apply {
                this[ATTACH_FACE] = FaceAttachable.AttachedFace.CEILING
                if (rotation16) {
                    this[FACING_ROTATION] = towardPlayer16
                    this[ATTACHED] = attached
                } else {
                    this[FACING_HORIZONTAL] = towardPlayer
                }
                if (waterloggable) this[WATERLOGGED] = waterlogged
            }
        }
        
        for (front in listOf(towardPlayer, rotateCW(towardPlayer), rotateCCW(towardPlayer), playerFacing)) {
            val candidate = state.clone().apply {
                this[ATTACH_FACE] = FaceAttachable.AttachedFace.WALL
                if (rotation16) {
                    this[FACING_ROTATION] = front
                    this[ATTACHED] = false
                } else {
                    this[FACING_HORIZONTAL] = front
                }
                if (waterloggable) this[WATERLOGGED] = waterlogged
            }
            if (canSurvive(block, candidate))
                return candidate
        }
        
        return state.clone().apply {
            this[ATTACH_FACE] = FaceAttachable.AttachedFace.CEILING
            if (rotation16) {
                this[FACING_ROTATION] = towardPlayer16
                this[ATTACHED] = attached
            } else {
                this[FACING_HORIZONTAL] = towardPlayer
            }
            if (waterloggable) this[WATERLOGGED] = waterlogged
        }
    }

    private fun shouldUseVChains(block: Block, facing16: BlockFace): Boolean {
        val above = block.getRelative(BlockFace.UP)
        val fullCeiling = !above.isEmpty && !above.isLiquid && above.blockData.isFaceSturdy(BlockFace.DOWN, BlockSupport.FULL)
        val diagonal = faceToRotation16(facing16) % 4 != 0
        return !fullCeiling || diagonal
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val attachFace = state[ATTACH_FACE] ?: FaceAttachable.AttachedFace.CEILING
        return when (attachFace) {
            FaceAttachable.AttachedFace.CEILING -> {
                if (dir == BlockFace.UP && !hasCeilingSupport(block)) {
                    BlockUtils.playBreakEffects(state, block, null)
                    BlockType.AIR.createBlockData()
                } else {
                    state
                }
            }
            
            FaceAttachable.AttachedFace.WALL -> {
                // Vanilla WallHangingSignBlock does NOT auto-break on side neighbor removal (stays suspended like vanilla),
                // matching vanilla WallHangingSignBlock.updateShape semantics.
                state
            }
            
            FaceAttachable.AttachedFace.FLOOR -> BlockType.AIR.createBlockData()
        }
    }
    
    companion object : HangingSign() {
        
        private val HORIZONTAL_FACES = setOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
        
        internal fun rotateCW(face: BlockFace): BlockFace = when (face) {
            BlockFace.NORTH -> BlockFace.EAST
            BlockFace.EAST -> BlockFace.SOUTH
            BlockFace.SOUTH -> BlockFace.WEST
            BlockFace.WEST -> BlockFace.NORTH
            else -> BlockFace.NORTH
        }
        
        internal fun rotateCCW(face: BlockFace): BlockFace = when (face) {
            BlockFace.NORTH -> BlockFace.WEST
            BlockFace.WEST -> BlockFace.SOUTH
            BlockFace.SOUTH -> BlockFace.EAST
            BlockFace.EAST -> BlockFace.NORTH
            else -> BlockFace.NORTH
        }
        
        private fun hasCeilingSupport(block: Block): Boolean {
            val above = block.getRelative(BlockFace.UP)
            if (above.isEmpty || above.isLiquid) return false
            val data = above.blockData
            if (data.isFaceSturdy(BlockFace.DOWN, BlockSupport.CENTER)) return true
            val path = data.blockType.key().value()
            return path.endsWith("_chain") || path == "chain" ||
                path.endsWith("_fence") || path.endsWith("_wall") ||
                path.endsWith("_bars") || path.contains("hanging_sign") ||
                path.contains("hanging_canvas_sign") || path == "rope"
        }
        
        private fun hasWallBarSupport(block: Block, signFacing: BlockFace): Boolean {
            val leftDir = rotateCW(signFacing)
            val rightDir = rotateCCW(signFacing)
            return canAttachBarTo(block.getRelative(leftDir), leftDir.oppositeFace) ||
                canAttachBarTo(block.getRelative(rightDir), rightDir.oppositeFace)
        }
        
        private fun canAttachBarTo(neighbor: Block, faceTowardSign: BlockFace): Boolean {
            if (neighbor.isEmpty || neighbor.isLiquid) return false
            val data = neighbor.blockData
            if (data.isFaceSturdy(faceTowardSign, BlockSupport.FULL)) return true
            val path = data.blockType.key().value()
            return path.contains("hanging_sign") || path.contains("hanging_canvas_sign")
        }
        
        /**
         * Creates a zero-worldgen, zero-BER `stateSelector` for ceiling and wall hanging signs
         * (`pitcher_crop[half=upper, age=4]` covers `y=0..15` with zero collision).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.pitcherCropTop()
        }
        
    }
    
}
