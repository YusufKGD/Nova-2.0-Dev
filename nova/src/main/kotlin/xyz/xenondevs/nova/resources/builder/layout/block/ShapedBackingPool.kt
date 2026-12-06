package xyz.xenondevs.nova.resources.builder.layout.block

import org.bukkit.block.data.BlockData
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.world.block.behavior.DirectionalAttached
import xyz.xenondevs.nova.world.block.behavior.Door
import xyz.xenondevs.nova.world.block.behavior.FenceGate
import xyz.xenondevs.nova.world.block.behavior.Lantern
import xyz.xenondevs.nova.world.block.behavior.Pane
import xyz.xenondevs.nova.world.block.behavior.Slab
import xyz.xenondevs.nova.world.block.behavior.Stairs
import xyz.xenondevs.nova.world.block.behavior.Trapdoor
import xyz.xenondevs.nova.world.block.state.model.AcaciaDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.AcaciaFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.AcaciaTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BambooDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BambooFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BambooTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BirchDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BirchFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.BirchTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CherryDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CherryFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CherryTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperBarsBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperDoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperLanternBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CopperTrapdoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CrimsonDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CrimsonFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CrimsonTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.CutCopperSlabBackingState
import xyz.xenondevs.nova.world.block.state.model.CutCopperStairsBackingState
import xyz.xenondevs.nova.world.block.state.model.DarkOakDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.DarkOakFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.DarkOakTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperBarsBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperDoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperLanternBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCopperTrapdoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCutCopperSlabBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedCutCopperStairsBackingState
import xyz.xenondevs.nova.world.block.state.model.ExposedLightningRodBackingState
import xyz.xenondevs.nova.world.block.state.model.IronDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.IronTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.JungleDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.JungleFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.JungleTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.LightningRodBackingState
import xyz.xenondevs.nova.world.block.state.model.MangroveDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.MangroveFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.MangroveTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OakDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OakFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OakTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperBarsBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperDoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperLanternBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCopperTrapdoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCutCopperSlabBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedCutCopperStairsBackingState
import xyz.xenondevs.nova.world.block.state.model.OxidizedLightningRodBackingState
import xyz.xenondevs.nova.world.block.state.model.PaleOakDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.PaleOakFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.PaleOakTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.PetrifiedOakSlabBackingState
import xyz.xenondevs.nova.world.block.state.model.ShapedBackingStateConfigType
import xyz.xenondevs.nova.world.block.state.model.SpruceDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.SpruceFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.SpruceTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WarpedDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WarpedFenceGatePoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WarpedTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperBarsBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperDoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperDoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperLanternBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperTrapdoorPoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCopperTrapdoorUnpoweredBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCutCopperSlabBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredCutCopperStairsBackingState
import xyz.xenondevs.nova.world.block.state.model.WeatheredLightningRodBackingState

/**
 * Pools of real vanilla shaped blocks whose duplicate/unused states (e.g. `petrified_oak_slab`,
 * unwaxed copper variants masked to waxed copper, or `powered=true` door/trapdoor/fence-gate
 * states masked to `powered=false`) can be allocated to custom blocks **first** with zero display
 * entities and zero state stealing.
 *
 * Only once every real slot in a pool has been claimed do additional custom blocks automatically
 * fall back to entity-backed state stealing using [fallbackStateSelector].
 */
enum class ShapedBackingPool(
    internal val slots: List<ShapedBackingStateConfigType<*>>,
    internal val fallbackStateSelector: BlockSelectorScope.() -> BlockData,
    internal val fallbackStateBackedPredicate: (BlockSelectorScope.() -> Boolean)? = null,
    internal val fallbackStateBackedCategory: BackingStateCategory? = null
) {
    
    /**
     * 5 real slab slots (`petrified_oak_slab` + 4 unwaxed cut copper slabs).
     * Overflow slabs fall back to `NOTE_BLOCK` for double slabs and state-stealing on
     * `waxed_weathered_cut_copper_slab` for single slabs.
     */
    SLAB(
        slots = listOf(
            PetrifiedOakSlabBackingState,
            CutCopperSlabBackingState,
            ExposedCutCopperSlabBackingState,
            WeatheredCutCopperSlabBackingState,
            OxidizedCutCopperSlabBackingState
        ),
        fallbackStateSelector = Slab.collider(BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_SLAB),
        fallbackStateBackedPredicate = Slab.isDouble,
        fallbackStateBackedCategory = BackingStateCategory.NOTE_BLOCK
    ),
    
    /**
     * 4 real stairs slots (4 unwaxed cut copper stairs masked to waxed).
     * Overflow stairs fall back to state-stealing on `waxed_weathered_cut_copper_stairs`.
     */
    STAIRS(
        slots = listOf(
            CutCopperStairsBackingState,
            ExposedCutCopperStairsBackingState,
            WeatheredCutCopperStairsBackingState,
            OxidizedCutCopperStairsBackingState
        ),
        fallbackStateSelector = Stairs.collider(BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_STAIRS)
    ),
    
    /**
     * 21 real door slots (`iron_door[powered=true]`, 8 unwaxed copper door slots, and 12 wooden
     * `powered=true` door slots).
     * Overflow doors fall back to state-stealing on `waxed_weathered_copper_door`.
     */
    DOOR(
        slots = listOf(
            IronDoorPoweredBackingState,
            CopperDoorUnpoweredBackingState,
            CopperDoorPoweredBackingState,
            ExposedCopperDoorUnpoweredBackingState,
            ExposedCopperDoorPoweredBackingState,
            WeatheredCopperDoorUnpoweredBackingState,
            WeatheredCopperDoorPoweredBackingState,
            OxidizedCopperDoorUnpoweredBackingState,
            OxidizedCopperDoorPoweredBackingState,
            PaleOakDoorPoweredBackingState,
            MangroveDoorPoweredBackingState,
            CherryDoorPoweredBackingState,
            BambooDoorPoweredBackingState,
            WarpedDoorPoweredBackingState,
            CrimsonDoorPoweredBackingState,
            AcaciaDoorPoweredBackingState,
            DarkOakDoorPoweredBackingState,
            JungleDoorPoweredBackingState,
            BirchDoorPoweredBackingState,
            SpruceDoorPoweredBackingState,
            OakDoorPoweredBackingState
        ),
        fallbackStateSelector = Door.collider(BlockTypeEntries.WAXED_WEATHERED_COPPER_DOOR)
    ),
    
    /**
     * 21 real trapdoor slots (`iron_trapdoor[powered=true]`, 8 unwaxed copper trapdoor slots,
     * and 12 wooden `powered=true` trapdoor slots).
     * Overflow trapdoors fall back to state-stealing on `waxed_weathered_copper_trapdoor`.
     */
    TRAPDOOR(
        slots = listOf(
            IronTrapdoorPoweredBackingState,
            CopperTrapdoorUnpoweredBackingState,
            CopperTrapdoorPoweredBackingState,
            ExposedCopperTrapdoorUnpoweredBackingState,
            ExposedCopperTrapdoorPoweredBackingState,
            WeatheredCopperTrapdoorUnpoweredBackingState,
            WeatheredCopperTrapdoorPoweredBackingState,
            OxidizedCopperTrapdoorUnpoweredBackingState,
            OxidizedCopperTrapdoorPoweredBackingState,
            PaleOakTrapdoorPoweredBackingState,
            MangroveTrapdoorPoweredBackingState,
            CherryTrapdoorPoweredBackingState,
            BambooTrapdoorPoweredBackingState,
            WarpedTrapdoorPoweredBackingState,
            CrimsonTrapdoorPoweredBackingState,
            AcaciaTrapdoorPoweredBackingState,
            DarkOakTrapdoorPoweredBackingState,
            JungleTrapdoorPoweredBackingState,
            BirchTrapdoorPoweredBackingState,
            SpruceTrapdoorPoweredBackingState,
            OakTrapdoorPoweredBackingState
        ),
        fallbackStateSelector = Trapdoor.collider(BlockTypeEntries.WAXED_WEATHERED_COPPER_TRAPDOOR)
    ),
    
    /**
     * 12 real fence gate slots (all 12 wooden fence gates with `powered=true`, masked to `powered=false`).
     * Overflow fence gates fall back to state-stealing on `mangrove_fence_gate[powered=false]`.
     */
    FENCE_GATE(
        slots = listOf(
            PaleOakFenceGatePoweredBackingState,
            MangroveFenceGatePoweredBackingState,
            CherryFenceGatePoweredBackingState,
            BambooFenceGatePoweredBackingState,
            WarpedFenceGatePoweredBackingState,
            CrimsonFenceGatePoweredBackingState,
            AcaciaFenceGatePoweredBackingState,
            DarkOakFenceGatePoweredBackingState,
            JungleFenceGatePoweredBackingState,
            BirchFenceGatePoweredBackingState,
            SpruceFenceGatePoweredBackingState,
            OakFenceGatePoweredBackingState
        ),
        fallbackStateSelector = FenceGate.collider(BlockTypeEntries.MANGROVE_FENCE_GATE)
    ),
    
    /**
     * 4 real lantern slots (4 unwaxed copper lanterns masked to waxed).
     * Overflow lanterns fall back to state-stealing on `waxed_weathered_copper_lantern`.
     */
    LANTERN(
        slots = listOf(
            CopperLanternBackingState,
            ExposedCopperLanternBackingState,
            WeatheredCopperLanternBackingState,
            OxidizedCopperLanternBackingState
        ),
        fallbackStateSelector = Lantern.collider(BlockTypeEntries.WAXED_WEATHERED_COPPER_LANTERN)
    ),
    
    /**
     * 4 real pane / bars slots (4 unwaxed copper bars masked to waxed).
     * Overflow panes fall back to state-stealing on `waxed_weathered_copper_bars`.
     */
    PANE(
        slots = listOf(
            CopperBarsBackingState,
            ExposedCopperBarsBackingState,
            WeatheredCopperBarsBackingState,
            OxidizedCopperBarsBackingState
        ),
        fallbackStateSelector = Pane.collider(BlockTypeEntries.WAXED_WEATHERED_COPPER_BARS)
    ),
    
    /**
     * 4 real 6-direction rod/cluster slots (4 unwaxed lightning rods with `powered=false` masked to waxed).
     * Overflow blocks fall back to state-stealing on `waxed_weathered_lightning_rod`.
     */
    DIRECTIONAL_ROD(
        slots = listOf(
            LightningRodBackingState,
            ExposedLightningRodBackingState,
            WeatheredLightningRodBackingState,
            OxidizedLightningRodBackingState
        ),
        fallbackStateSelector = DirectionalAttached.collider(BlockTypeEntries.WAXED_WEATHERED_LIGHTNING_ROD)
    );
    
}
