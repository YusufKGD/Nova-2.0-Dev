package xyz.xenondevs.nova.world.block.state.model

import net.minecraft.world.level.block.BaseCoralPlantTypeBlock
import net.minecraft.world.level.block.CactusBlock
import net.minecraft.world.level.block.CaveVines
import net.minecraft.world.level.block.GrowingPlantHeadBlock
import net.minecraft.world.level.block.SaplingBlock
import net.minecraft.world.level.block.SugarCaneBlock
import net.minecraft.world.level.block.WaterloggedTransparentBlock
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.block.BlockType
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.util.intValue
import xyz.xenondevs.nova.util.nmsBlock

// =============================================================================
// COPPER GRATES (4 waterloggable transparent full-cube blocks, masked to waxed)
// =============================================================================

internal abstract class CopperGrateBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>,
    override val waterlogged: Boolean
) : BackingStateConfig() {
    
    override val id = 0
    override val variantMap = mapOf("waterlogged" to "$waterlogged")
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(WaterloggedTransparentBlock.WATERLOGGED, waterlogged)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(WaterloggedTransparentBlock.WATERLOGGED, waterlogged)
    }
    
}

internal abstract class CopperGrateBackingStateConfigType<T : CopperGrateBackingStateConfig>(
    private val ctor: (waterlogged: Boolean) -> T,
    fileName: String
) : BackingStateConfigType<T>(0, fileName) {
    
    override val blockedIds: Set<Int> = emptySet()
    override val properties = hashSetOf("waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T = ctor(waterlogged)
    
    override fun of(properties: Map<String, String>): T =
        ctor(properties["waterlogged"]?.toBoolean() == true)
    
}

internal class UnwaxedCopperGrateBackingStateConfig(waterlogged: Boolean) :
    CopperGrateBackingStateConfig(BlockTypeEntries.COPPER_GRATE, BlockTypeEntries.WAXED_COPPER_GRATE, waterlogged) {
    override val type = UnwaxedCopperGrateBackingStateConfig
    companion object : CopperGrateBackingStateConfigType<UnwaxedCopperGrateBackingStateConfig>(::UnwaxedCopperGrateBackingStateConfig, "copper_grate")
}

internal class ExposedCopperGrateBackingStateConfig(waterlogged: Boolean) :
    CopperGrateBackingStateConfig(BlockTypeEntries.EXPOSED_COPPER_GRATE, BlockTypeEntries.WAXED_EXPOSED_COPPER_GRATE, waterlogged) {
    override val type = ExposedCopperGrateBackingStateConfig
    companion object : CopperGrateBackingStateConfigType<ExposedCopperGrateBackingStateConfig>(::ExposedCopperGrateBackingStateConfig, "exposed_copper_grate")
}

internal class WeatheredCopperGrateBackingStateConfig(waterlogged: Boolean) :
    CopperGrateBackingStateConfig(BlockTypeEntries.WEATHERED_COPPER_GRATE, BlockTypeEntries.WAXED_WEATHERED_COPPER_GRATE, waterlogged) {
    override val type = WeatheredCopperGrateBackingStateConfig
    companion object : CopperGrateBackingStateConfigType<WeatheredCopperGrateBackingStateConfig>(::WeatheredCopperGrateBackingStateConfig, "weathered_copper_grate")
}

internal class OxidizedCopperGrateBackingStateConfig(waterlogged: Boolean) :
    CopperGrateBackingStateConfig(BlockTypeEntries.OXIDIZED_COPPER_GRATE, BlockTypeEntries.WAXED_OXIDIZED_COPPER_GRATE, waterlogged) {
    override val type = OxidizedCopperGrateBackingStateConfig
    companion object : CopperGrateBackingStateConfigType<OxidizedCopperGrateBackingStateConfig>(::OxidizedCopperGrateBackingStateConfig, "oxidized_copper_grate")
}

// =============================================================================
// SAPLINGS (8 real sapling states using stage=1, masked to stage=0)
// =============================================================================

internal abstract class SaplingBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>
) : BackingStateConfig() {
    
    override val id = 0
    override val waterlogged = false
    override val variantMap = mapOf("stage" to "1")
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(SaplingBlock.STAGE, 1)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(SaplingBlock.STAGE, 0)
    }
    
}

internal abstract class SaplingBackingStateConfigType<T : SaplingBackingStateConfig>(
    private val ctor: () -> T,
    fileName: String
) : BackingStateConfigType<T>(0, fileName) {
    
    override val blockedIds: Set<Int> = emptySet()
    override val properties = hashSetOf("stage")
    override val isWaterloggable = false
    
    override fun of(id: Int, waterlogged: Boolean): T {
        if (waterlogged)
            throw UnsupportedOperationException("Sapling cannot be waterlogged")
        return ctor()
    }
    
    override fun of(properties: Map<String, String>): T = ctor()
    
}

internal class OakSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.OAK_SAPLING) {
    override val type = OakSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<OakSaplingBackingStateConfig>(::OakSaplingBackingStateConfig, "oak_sapling")
}

internal class SpruceSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.SPRUCE_SAPLING) {
    override val type = SpruceSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<SpruceSaplingBackingStateConfig>(::SpruceSaplingBackingStateConfig, "spruce_sapling")
}

internal class BirchSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.BIRCH_SAPLING) {
    override val type = BirchSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<BirchSaplingBackingStateConfig>(::BirchSaplingBackingStateConfig, "birch_sapling")
}

internal class JungleSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.JUNGLE_SAPLING) {
    override val type = JungleSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<JungleSaplingBackingStateConfig>(::JungleSaplingBackingStateConfig, "jungle_sapling")
}

internal class AcaciaSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.ACACIA_SAPLING) {
    override val type = AcaciaSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<AcaciaSaplingBackingStateConfig>(::AcaciaSaplingBackingStateConfig, "acacia_sapling")
}

internal class DarkOakSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.DARK_OAK_SAPLING) {
    override val type = DarkOakSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<DarkOakSaplingBackingStateConfig>(::DarkOakSaplingBackingStateConfig, "dark_oak_sapling")
}

internal class CherrySaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.CHERRY_SAPLING) {
    override val type = CherrySaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<CherrySaplingBackingStateConfig>(::CherrySaplingBackingStateConfig, "cherry_sapling")
}

internal class PaleOakSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.PALE_OAK_SAPLING) {
    override val type = PaleOakSaplingBackingStateConfig
    companion object : SaplingBackingStateConfigType<PaleOakSaplingBackingStateConfig>(::PaleOakSaplingBackingStateConfig, "pale_oak_sapling")
}

// =============================================================================
// SUGAR CANE (15 tall-plant states: age=1..15 masked to age=0)
// =============================================================================

internal class SugarCaneBackingStateConfig(age: Int) : BackingStateConfig() {
    
    override val type = SugarCaneBackingStateConfig
    override val id = age
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age")
    override val blockType = BlockTypeEntries.SUGAR_CANE
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(SugarCaneBlock.AGE, age)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(SugarCaneBlock.AGE, 0)
    }
    
    companion object : BackingStateConfigType<SugarCaneBackingStateConfig>(15, "sugar_cane") {
        
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age")
        override val isWaterloggable = false
        
        override fun of(id: Int, waterlogged: Boolean): SugarCaneBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Sugar cane cannot be waterlogged")
            return SugarCaneBackingStateConfig(id.coerceIn(0, 15))
        }
        
        override fun of(properties: Map<String, String>): SugarCaneBackingStateConfig =
            SugarCaneBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 15))
        
    }
    
}

// =============================================================================
// CACTUS (15 14x15x14 solid states: age=1..15 masked to age=0)
// =============================================================================

internal class CactusBackingStateConfig(age: Int) : BackingStateConfig() {
    
    override val type = CactusBackingStateConfig
    override val id = age
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age")
    override val blockType = BlockTypeEntries.CACTUS
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(CactusBlock.AGE, age)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(CactusBlock.AGE, 0)
    }
    
    companion object : BackingStateConfigType<CactusBackingStateConfig>(15, "cactus") {
        
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age")
        override val isWaterloggable = false
        
        override fun of(id: Int, waterlogged: Boolean): CactusBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Cactus cannot be waterlogged")
            return CactusBackingStateConfig(id.coerceIn(0, 15))
        }
        
        override fun of(properties: Map<String, String>): CactusBackingStateConfig =
            CactusBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 15))
        
    }
    
}

// =============================================================================
// KELP (25 underwater plant states: age=1..25 masked to age=0)
// =============================================================================

internal class KelpBackingStateConfig(age: Int) : BackingStateConfig() {
    
    override val type = KelpBackingStateConfig
    override val id = age
    override val waterlogged = true
    override val variantMap = mapOf("age" to "$age")
    override val blockType = BlockTypeEntries.KELP
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, age)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, 0)
    }
    
    companion object : BackingStateConfigType<KelpBackingStateConfig>(25, "kelp") {
        
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age")
        override val isWaterloggable = true
        
        override fun of(id: Int, waterlogged: Boolean): KelpBackingStateConfig =
            KelpBackingStateConfig(id.coerceIn(0, 25))
        
        override fun of(properties: Map<String, String>): KelpBackingStateConfig =
            KelpBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 25))
        
    }
    
}

// =============================================================================
// DEAD CORALS (9 real underwater plant states using waterlogged=true;
// dead_tube_coral[waterlogged=true] is reserved as shared state-stealing fallback)
// =============================================================================

internal abstract class DeadCoralBackingStateConfig(
    override val blockType: RegistryEntry.Paper<BlockType>,
    private val maskedBlockType: RegistryEntry.Paper<BlockType>
) : BackingStateConfig() {
    
    override val id = 0
    override val waterlogged = true
    override val variantMap = mapOf("waterlogged" to "true")
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(BaseCoralPlantTypeBlock.WATERLOGGED, true)
    }
    
    override val maskedBlockState: BlockState by maskedBlockType.map {
        it.nmsBlock.defaultBlockState().setValue(BaseCoralPlantTypeBlock.WATERLOGGED, true)
    }
    
}

internal abstract class DeadCoralBackingStateConfigType<T : DeadCoralBackingStateConfig>(
    private val ctor: () -> T,
    fileName: String
) : BackingStateConfigType<T>(0, fileName) {
    
    override val blockedIds: Set<Int> = emptySet()
    override val properties = hashSetOf("waterlogged")
    override val isWaterloggable = true
    
    override fun of(id: Int, waterlogged: Boolean): T = ctor()
    
    override fun of(properties: Map<String, String>): T = ctor()
    
}

internal class DeadBrainCoralBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_BRAIN_CORAL, BlockTypeEntries.BRAIN_CORAL) {
    override val type = DeadBrainCoralBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadBrainCoralBackingStateConfig>(::DeadBrainCoralBackingStateConfig, "dead_brain_coral")
}

internal class DeadBubbleCoralBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_BUBBLE_CORAL, BlockTypeEntries.BUBBLE_CORAL) {
    override val type = DeadBubbleCoralBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadBubbleCoralBackingStateConfig>(::DeadBubbleCoralBackingStateConfig, "dead_bubble_coral")
}

internal class DeadFireCoralBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_FIRE_CORAL, BlockTypeEntries.FIRE_CORAL) {
    override val type = DeadFireCoralBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadFireCoralBackingStateConfig>(::DeadFireCoralBackingStateConfig, "dead_fire_coral")
}

internal class DeadHornCoralBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_HORN_CORAL, BlockTypeEntries.HORN_CORAL) {
    override val type = DeadHornCoralBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadHornCoralBackingStateConfig>(::DeadHornCoralBackingStateConfig, "dead_horn_coral")
}

internal class DeadTubeCoralFanBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_TUBE_CORAL_FAN, BlockTypeEntries.TUBE_CORAL_FAN) {
    override val type = DeadTubeCoralFanBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadTubeCoralFanBackingStateConfig>(::DeadTubeCoralFanBackingStateConfig, "dead_tube_coral_fan")
}

internal class DeadBrainCoralFanBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_BRAIN_CORAL_FAN, BlockTypeEntries.BRAIN_CORAL_FAN) {
    override val type = DeadBrainCoralFanBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadBrainCoralFanBackingStateConfig>(::DeadBrainCoralFanBackingStateConfig, "dead_brain_coral_fan")
}

internal class DeadBubbleCoralFanBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_BUBBLE_CORAL_FAN, BlockTypeEntries.BUBBLE_CORAL_FAN) {
    override val type = DeadBubbleCoralFanBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadBubbleCoralFanBackingStateConfig>(::DeadBubbleCoralFanBackingStateConfig, "dead_bubble_coral_fan")
}

internal class DeadFireCoralFanBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_FIRE_CORAL_FAN, BlockTypeEntries.FIRE_CORAL_FAN) {
    override val type = DeadFireCoralFanBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadFireCoralFanBackingStateConfig>(::DeadFireCoralFanBackingStateConfig, "dead_fire_coral_fan")
}

internal class DeadHornCoralFanBackingStateConfig :
    DeadCoralBackingStateConfig(BlockTypeEntries.DEAD_HORN_CORAL_FAN, BlockTypeEntries.HORN_CORAL_FAN) {
    override val type = DeadHornCoralFanBackingStateConfig
    companion object : DeadCoralBackingStateConfigType<DeadHornCoralFanBackingStateConfig>(::DeadHornCoralFanBackingStateConfig, "dead_horn_coral_fan")
}

// =============================================================================
// VINES (Cave Vines: 48 states, Weeping Vines: 25 states, Twisting Vines: 25 states)
// =============================================================================

internal class CaveVinesBackingStateConfig(age: Int, berries: Boolean) : BackingStateConfig() {
    
    override val type = CaveVinesBackingStateConfig
    override val id = (age shl 1) or berries.intValue
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age", "berries" to "$berries")
    override val blockType = BlockTypeEntries.CAVE_VINES
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(GrowingPlantHeadBlock.AGE, age)
            .setValue(CaveVines.BERRIES, berries)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(GrowingPlantHeadBlock.AGE, 0)
            .setValue(CaveVines.BERRIES, berries)
    }
    
    companion object : BackingStateConfigType<CaveVinesBackingStateConfig>(49, "cave_vines") {
        
        // Reserve age=0 (ids 0,1) for vanilla masking and age=25 (outside maxId 49) for sheared vanilla vines
        override val blockedIds: Set<Int> = hashSetOf(0, 1)
        override val properties = hashSetOf("age", "berries")
        override val isWaterloggable = false
        
        override fun of(id: Int, waterlogged: Boolean): CaveVinesBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Cave vines cannot be waterlogged")
            return CaveVinesBackingStateConfig((id shr 1).coerceIn(0, 24), (id and 1) == 1)
        }
        
        override fun of(properties: Map<String, String>): CaveVinesBackingStateConfig =
            CaveVinesBackingStateConfig(
                (properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 24),
                properties["berries"]?.toBoolean() == true
            )
        
    }
    
}

internal class WeepingVinesBackingStateConfig(age: Int) : BackingStateConfig() {
    
    override val type = WeepingVinesBackingStateConfig
    override val id = age
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age")
    override val blockType = BlockTypeEntries.WEEPING_VINES
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, age)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, 0)
    }
    
    companion object : BackingStateConfigType<WeepingVinesBackingStateConfig>(25, "weeping_vines") {
        
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age")
        override val isWaterloggable = false
        
        override fun of(id: Int, waterlogged: Boolean): WeepingVinesBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Weeping vines cannot be waterlogged")
            return WeepingVinesBackingStateConfig(id.coerceIn(0, 25))
        }
        
        override fun of(properties: Map<String, String>): WeepingVinesBackingStateConfig =
            WeepingVinesBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 25))
        
    }
    
}

internal class TwistingVinesBackingStateConfig(age: Int) : BackingStateConfig() {
    
    override val type = TwistingVinesBackingStateConfig
    override val id = age
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age")
    override val blockType = BlockTypeEntries.TWISTING_VINES
    
    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, age)
    }
    
    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState().setValue(GrowingPlantHeadBlock.AGE, 0)
    }
    
    companion object : BackingStateConfigType<TwistingVinesBackingStateConfig>(25, "twisting_vines") {
        
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age")
        override val isWaterloggable = false
        
        override fun of(id: Int, waterlogged: Boolean): TwistingVinesBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Twisting vines cannot be waterlogged")
            return TwistingVinesBackingStateConfig(id.coerceIn(0, 25))
        }
        
        override fun of(properties: Map<String, String>): TwistingVinesBackingStateConfig =
            TwistingVinesBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 25))
        
    }
    
}
