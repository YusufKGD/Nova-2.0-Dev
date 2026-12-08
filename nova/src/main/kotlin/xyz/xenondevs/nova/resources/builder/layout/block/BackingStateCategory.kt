package xyz.xenondevs.nova.resources.builder.layout.block

import org.bukkit.block.BlockType
import org.bukkit.block.data.Ageable
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.world.block.state.model.AcaciaLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.AcaciaSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.AzaleaLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.BackingStateConfigType
import xyz.xenondevs.nova.world.block.state.model.BirchLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.BirchSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.BrownMushroomBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.CactusBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.CaveVinesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.CherryLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.CherrySaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.DarkOakLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.DarkOakSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.FloweringAzaleaLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.JungleLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.JungleSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.KelpBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.MangroveLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.MushroomStemBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.NoteBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.OakLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.OakSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.OrangePoplarLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.PaleOakLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.PaleOakSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.RedMushroomBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.RedPoplarLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.SpruceLeavesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.SpruceSaplingBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.SugarCaneBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.TripwireBackingStateConfigType
import xyz.xenondevs.nova.world.block.state.model.TwistingVinesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.WeepingVinesBackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.YellowPoplarLeavesBackingStateConfig

/**
 * Shared bootstrap-safe vanilla collider [BlockData] builders used as common entity-backed
 * fallbacks for custom plants when real backing states run out (or when explicitly using
 * entity-backed rendering).
 *
 * Each shared collider is chosen for accurate hitbox, zero collision, zero random XZ offset,
 * and minimal impact on naturally generated vanilla worlds:
 * - [pitcherCropTop]: `pitcher_crop[half=upper, age=4]` (`10x15x10` hitbox) — saplings, sugar cane, cactus, tall plants
 * - [pitcherCropBulb]: `pitcher_crop[half=lower, age=0]` (`6x5x6` hitbox) — tiny seedlings and ground bulbs
 * - [torchflowerCropGrown]: `torchflower_crop[age=1]` (`6x10x6` hitbox) — flowers and grown crops
 * - [torchflowerCropYoung]: `torchflower_crop[age=0]` (`6x6x6` hitbox) — young crop seedlings
 * - [deadCoralWaterlogged]: `dead_tube_coral[waterlogged=true]` (`12x15x12` waterlogged hitbox) — underwater plants
 */
object SharedPlantColliders {

    /**
     * `pitcher_crop[half=upper, age=4]` — shared collider for saplings, sugar cane, cactus, and tall plants.
     */
    fun pitcherCropTop(): BlockData =
        BlockTypeEntries.PITCHER_CROP.get().createBlockData().apply {
            (this as Bisected).half = Bisected.Half.TOP
            (this as Ageable).age = 4
        }

    /**
     * `pitcher_crop[half=lower, age=0]` — shared collider for tiny seedlings and ground bulbs (`6x5x6`, centered).
     */
    fun pitcherCropBulb(): BlockData =
        BlockTypeEntries.PITCHER_CROP.get().createBlockData().apply {
            (this as Bisected).half = Bisected.Half.BOTTOM
            (this as Ageable).age = 0
        }

    /**
     * `torchflower_crop[age=1]` — shared collider for flowers and grown/near-grown crops (`6x10x6`, centered).
     */
    fun torchflowerCropGrown(): BlockData =
        BlockTypeEntries.TORCHFLOWER_CROP.get().createBlockData().apply {
            (this as Ageable).age = 1
        }

    /**
     * `torchflower_crop[age=0]` — shared collider for young crop seedlings (`6x6x6`, centered).
     */
    fun torchflowerCropYoung(): BlockData =
        BlockTypeEntries.TORCHFLOWER_CROP.get().createBlockData().apply {
            (this as Ageable).age = 0
        }

    /**
     * `dead_tube_coral[waterlogged=waterlogged]` — shared waterloggable tall non-solid collider (`12x15x12`,
     * never spawns naturally in vanilla worlds).
     */
    fun deadCoral(waterlogged: Boolean): BlockData =
        BlockTypeEntries.DEAD_TUBE_CORAL.get().createBlockData().apply {
            (this as Waterlogged).isWaterlogged = waterlogged
        }

    /**
     * `dead_tube_coral[waterlogged=true]` — shared collider for simple underwater plants (never spawns naturally in oceans).
     */
    fun deadCoralWaterlogged(): BlockData = deadCoral(true)

}

/**
 * Represent the different block types whose states can be used to display a custom block model.
 *
 * State-backed custom block models are generally more performant than entity-backed models, but have some limitations.
 * There is also only a certain amount of total block states available that can be used for custom block models.
 * When a category's real states are exhausted, Nova automatically falls back to entity-backed display
 * using [fallbackCollider] (stealing that single shared vanilla state only when [eraseFallbackVanillaModel] is `true`).
 */
enum class BackingStateCategory(
    internal val fallbackCollider: Provider<BlockData>,
    internal val eraseFallbackVanillaModel: Boolean,
    internal vararg val backingStateConfigTypes: BackingStateConfigType<*>
) {

    /**
     * The block model uses note block states.
     *
     * - Limited to 1349 different models
     * - Models cannot be transparent
     * - Full block hitbox
     * - Full block collider
     * - Cannot be waterlogged
     * - Client-side arm swing animation on right-click
     */
    NOTE_BLOCK(
        fallbackCollider = BlockTypeEntries.BARRIER,
        NoteBackingStateConfig
    ),

    /**
     * The block model uses mushroom block states.
     *
     * - Limited to 189 different models
     * - Models cannot be transparent
     * - Full block hitbox
     * - Full block collider
     * - Cannot be waterlogged
     */
    MUSHROOM_BLOCK(
        fallbackCollider = BlockTypeEntries.BARRIER,
        RedMushroomBackingStateConfig, BrownMushroomBackingStateConfig, MushroomStemBackingStateConfig
    ),

    /**
     * The block model uses leaf block states.
     *
     * - Limited to 182 different models
     * - Models can be transparent, translucent textures are disabled on "fancy" graphics setting
     * - Full block hitbox
     * - Full block collider
     * - Can be waterlogged
     * - Some shaders might animate blocks of this type to blow in the wind
     */
    LEAVES(
        fallbackCollider = BlockTypeEntries.BARRIER,
        OakLeavesBackingStateConfig, JungleLeavesBackingStateConfig, AcaciaLeavesBackingStateConfig,
        DarkOakLeavesBackingStateConfig, MangroveLeavesBackingStateConfig,
        SpruceLeavesBackingStateConfig, BirchLeavesBackingStateConfig,
        AzaleaLeavesBackingStateConfig, FloweringAzaleaLeavesBackingStateConfig,
        CherryLeavesBackingStateConfig, PaleOakLeavesBackingStateConfig,
        RedPoplarLeavesBackingStateConfig, OrangePoplarLeavesBackingStateConfig, YellowPoplarLeavesBackingStateConfig
    ),

    /**
     * The block model uses unattached tripwire block states (`attached=false`).
     * Ideal for grown / near-grown crop stages.
     *
     * - Limited to 48 different models
     * - Models can be transparent
     * - Half-height block hitbox (8px)
     * - No collider
     * - Cannot be waterlogged
     * - Falls back to `torchflower_crop[age=1]` state stealing when exhausted
     */
    TRIPWIRE_UNATTACHED(
        fallbackCollider = BlockTypeEntries.TORCHFLOWER_CROP.map {
            it.createBlockData().apply { (this as Ageable).age = 1 }
        },
        eraseFallbackVanillaModel = true,
        TripwireBackingStateConfigType.Unattached
    ),

    /**
     * The block model uses attached tripwire block states (`attached=true`).
     * Ideal for newly planted / young crop stages.
     *
     * - Limited to 48 different models
     * - Models can be transparent
     * - Block hitbox: 1x0.09375x1, offset by +0.0625y (1.5px)
     * - No collider
     * - Cannot be waterlogged
     * - Falls back to `torchflower_crop[age=0]` state stealing when exhausted
     */
    TRIPWIRE_ATTACHED(
        fallbackCollider = BlockTypeEntries.TORCHFLOWER_CROP.map {
            it.createBlockData().apply { (this as Ageable).age = 0 }
        },
        eraseFallbackVanillaModel = true,
        TripwireBackingStateConfigType.Attached
    ),

    /**
     * The block model uses real vanilla sapling `stage=1` states (masked to `stage=0`).
     *
     * - Limited to 8 different models
     * - Models can be transparent
     * - Sapling hitbox (`12x12x12`), no collider, no random XZ offset
     * - Falls back to shared `pitcher_crop[half=upper, age=4]` state stealing when exhausted
     */
    SAPLING(
        fallbackCollider = BlockTypeEntries.PITCHER_CROP.map {
            it.createBlockData().apply {
                (this as Bisected).half = Bisected.Half.TOP
                (this as Ageable).age = 4
            }
        },
        eraseFallbackVanillaModel = true,
        OakSaplingBackingStateConfig, SpruceSaplingBackingStateConfig, BirchSaplingBackingStateConfig,
        JungleSaplingBackingStateConfig, AcaciaSaplingBackingStateConfig, DarkOakSaplingBackingStateConfig,
        CherrySaplingBackingStateConfig, PaleOakSaplingBackingStateConfig
    ),

    /**
     * The block model uses real `sugar_cane[age=1..15]` states (masked to `age=0`).
     * Ideal for reeds, bamboo-like crops, and tall non-solid plants.
     *
     * - Limited to 15 different models
     * - Tall plant hitbox (`12x16x12`), no collider
     * - Falls back to shared `pitcher_crop[half=upper, age=4]` state stealing when exhausted
     */
    SUGAR_CANE(
        fallbackCollider = BlockTypeEntries.PITCHER_CROP.map {
            it.createBlockData().apply {
                (this as Bisected).half = Bisected.Half.TOP
                (this as Ageable).age = 4
            }
        },
        eraseFallbackVanillaModel = true,
        SugarCaneBackingStateConfig
    ),

    /**
     * The block model uses real `cactus[age=1..15]` states (masked to `age=0`).
     * Ideal for cactus-like blocks with a `14x15x14` solid collider.
     *
     * - Limited to 15 different models
     * - Falls back to solid `barrier` display entity when exhausted
     */
    CACTUS(
        fallbackCollider = BlockTypeEntries.BARRIER,
        CactusBackingStateConfig
    ),

    /**
     * The block model uses real `kelp[age=1..25]` states (masked to `age=0`).
     * Ideal for underwater kelp and submerged growing plants.
     *
     * - Limited to 25 different models
     * - Always submerged in water on client (no air pocket), no collider
     * - Falls back to shared `dead_tube_coral[waterlogged=true]` state stealing when exhausted
     */
    KELP(
        fallbackCollider = BlockTypeEntries.DEAD_TUBE_CORAL.map {
            it.createBlockData().apply { (this as Waterlogged).isWaterlogged = true }
        },
        eraseFallbackVanillaModel = true,
        KelpBackingStateConfig
    ),

    /**
     * The block model uses real `cave_vines[age=1..24, berries=false]` states (masked to `age=0, berries=false`).
     * Only `berries=false` states are used because `berries=true` emits client-side light level 14.
     * Ideal for hanging climbable vines.
     *
     * - Limited to 24 different models
     * - Climbable on client, no solid collider
     * - Falls back to shared `pitcher_crop[half=upper, age=4]` state stealing when exhausted
     */
    CAVE_VINES(
        fallbackCollider = BlockTypeEntries.PITCHER_CROP.map {
            it.createBlockData().apply {
                (this as Bisected).half = Bisected.Half.TOP
                (this as Ageable).age = 4
            }
        },
        eraseFallbackVanillaModel = true,
        CaveVinesBackingStateConfig
    ),

    /**
     * The block model uses real `weeping_vines[age=1..25]` states (masked to `age=0`).
     * Ideal for ceiling-hanging climbable vines.
     *
     * - Limited to 25 different models
     * - Falls back to shared `pitcher_crop[half=upper, age=4]` state stealing when exhausted
     */
    WEEPING_VINES(
        fallbackCollider = BlockTypeEntries.PITCHER_CROP.map {
            it.createBlockData().apply {
                (this as Bisected).half = Bisected.Half.TOP
                (this as Ageable).age = 4
            }
        },
        eraseFallbackVanillaModel = true,
        WeepingVinesBackingStateConfig
    ),

    /**
     * The block model uses real `twisting_vines[age=1..25]` states (masked to `age=0`).
     * Ideal for floor-growing upward climbable vines.
     *
     * - Limited to 25 different models
     * - Falls back to shared `pitcher_crop[half=upper, age=4]` state stealing when exhausted
     */
    TWISTING_VINES(
        fallbackCollider = BlockTypeEntries.PITCHER_CROP.map {
            it.createBlockData().apply {
                (this as Bisected).half = Bisected.Half.TOP
                (this as Ageable).age = 4
            }
        },
        eraseFallbackVanillaModel = true,
        TwistingVinesBackingStateConfig
    );

    constructor(
        fallbackCollider: RegistryEntry.Paper<BlockType>,
        vararg backingStateConfigTypes: BackingStateConfigType<*>
    ) :
            this(fallbackCollider.map { it.createBlockData() }, false, *backingStateConfigTypes)

}
