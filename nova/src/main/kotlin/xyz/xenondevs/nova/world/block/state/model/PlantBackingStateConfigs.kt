package xyz.xenondevs.nova.world.block.state.model

import net.minecraft.world.level.block.CactusBlock
import net.minecraft.world.level.block.CaveVines
import net.minecraft.world.level.block.GrowingPlantHeadBlock
import net.minecraft.world.level.block.SaplingBlock
import net.minecraft.world.level.block.SugarCaneBlock
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.block.BlockType
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.util.nmsBlock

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

    companion object :
        SaplingBackingStateConfigType<OakSaplingBackingStateConfig>(::OakSaplingBackingStateConfig, "oak_sapling")
}

internal class SpruceSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.SPRUCE_SAPLING) {
    override val type = SpruceSaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<SpruceSaplingBackingStateConfig>(
        ::SpruceSaplingBackingStateConfig,
        "spruce_sapling"
    )
}

internal class BirchSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.BIRCH_SAPLING) {
    override val type = BirchSaplingBackingStateConfig

    companion object :
        SaplingBackingStateConfigType<BirchSaplingBackingStateConfig>(::BirchSaplingBackingStateConfig, "birch_sapling")
}

internal class JungleSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.JUNGLE_SAPLING) {
    override val type = JungleSaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<JungleSaplingBackingStateConfig>(
        ::JungleSaplingBackingStateConfig,
        "jungle_sapling"
    )
}

internal class AcaciaSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.ACACIA_SAPLING) {
    override val type = AcaciaSaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<AcaciaSaplingBackingStateConfig>(
        ::AcaciaSaplingBackingStateConfig,
        "acacia_sapling"
    )
}

internal class DarkOakSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.DARK_OAK_SAPLING) {
    override val type = DarkOakSaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<DarkOakSaplingBackingStateConfig>(
        ::DarkOakSaplingBackingStateConfig,
        "dark_oak_sapling"
    )
}

internal class CherrySaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.CHERRY_SAPLING) {
    override val type = CherrySaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<CherrySaplingBackingStateConfig>(
        ::CherrySaplingBackingStateConfig,
        "cherry_sapling"
    )
}

internal class PaleOakSaplingBackingStateConfig : SaplingBackingStateConfig(BlockTypeEntries.PALE_OAK_SAPLING) {
    override val type = PaleOakSaplingBackingStateConfig

    companion object : SaplingBackingStateConfigType<PaleOakSaplingBackingStateConfig>(
        ::PaleOakSaplingBackingStateConfig,
        "pale_oak_sapling"
    )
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
// VINES (Cave Vines: 24 non-luminous states, Weeping Vines: 25 states, Twisting Vines: 25 states)
// =============================================================================

internal class CaveVinesBackingStateConfig(age: Int) : BackingStateConfig() {

    override val type = CaveVinesBackingStateConfig
    override val id = age
    override val waterlogged = false
    override val variantMap = mapOf("age" to "$age", "berries" to "false")
    override val blockType = BlockTypeEntries.CAVE_VINES

    override val vanillaBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(GrowingPlantHeadBlock.AGE, age)
            .setValue(CaveVines.BERRIES, false)
    }

    override val maskedBlockState: BlockState by blockType.map {
        it.nmsBlock.defaultBlockState()
            .setValue(GrowingPlantHeadBlock.AGE, 0)
            .setValue(CaveVines.BERRIES, false)
    }

    companion object : BackingStateConfigType<CaveVinesBackingStateConfig>(24, "cave_vines") {

        // Reserve age=0 for vanilla masking and age=25 (outside maxId 24) for sheared vanilla vines.
        // Only berries=false states are used because berries=true emits client-side light level 14.
        override val blockedIds: Set<Int> = hashSetOf(0)
        override val properties = hashSetOf("age", "berries")
        override val isWaterloggable = false

        override fun of(id: Int, waterlogged: Boolean): CaveVinesBackingStateConfig {
            if (waterlogged)
                throw UnsupportedOperationException("Cave vines cannot be waterlogged")
            return CaveVinesBackingStateConfig(id.coerceIn(0, 24))
        }

        override fun of(properties: Map<String, String>): CaveVinesBackingStateConfig =
            CaveVinesBackingStateConfig((properties["age"]?.toIntOrNull() ?: 0).coerceIn(0, 24))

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
