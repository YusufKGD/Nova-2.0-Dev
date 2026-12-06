package xyz.xenondevs.nova.resources.builder.layout.block

import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.nova.resources.builder.layout.item.ItemModelDefinitionBuilder
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.ColliderCube
import xyz.xenondevs.nova.world.block.HitboxCuboid
import xyz.xenondevs.nova.world.block.state.model.BackingStateConfigType

internal val DEFAULT_BLOCK_STATE_SELECTOR: BlockSelectorScope.() -> BlockData = { BlockType.BARRIER.createBlockData() }
internal val DEFAULT_EXTRA_COLLIDER_SELECTOR: BlockSelectorScope.() -> List<ColliderCube> = { emptyList() }
internal val DEFAULT_BLOCK_MODEL_SELECTOR: BlockModelSelectorScope.() -> ModelBuilder = { defaultModel }

internal sealed interface BlockModelLayout {
    
    class StateBacked(
        val priority: Int,
        val configTypes: List<BackingStateConfigType<*>>,
        val fallbackCollider: Provider<BlockData>,
        val eraseFallbackVanillaModel: Boolean = false,
        val modelSelector: BlockModelSelectorScope.() -> ModelBuilder
    ) : BlockModelLayout {
        
        override fun toString(): String =
            "StateBacked(priority=$priority, configTypes=$configTypes, eraseFallback=$eraseFallbackVanillaModel)"
        
    }
    
    /**
     * State-backed layout whose preferred [BackingStateCategory] list is selected per block state
     * (e.g. young crop stages using [BackingStateCategory.TRIPWIRE_ATTACHED] and mature stages using
     * [BackingStateCategory.TRIPWIRE_UNATTACHED]).
     */
    class DynamicStateBacked(
        val priority: Int,
        val categorySelector: BlockSelectorScope.() -> List<BackingStateCategory>,
        val modelSelector: BlockModelSelectorScope.() -> ModelBuilder
    ) : BlockModelLayout {
        
        override fun toString(): String =
            "DynamicStateBacked(priority=$priority)"
        
    }
    
    /**
     * Real-first shaped backing layout: attempts to claim an entire unused/masked vanilla block slot
     * from [pool] (zero display entities, zero state stealing). Only once every slot in [pool] is
     * exhausted does Nova fall back to entity-backed state stealing using [fallbackStateSelector].
     */
    class ShapedBacked(
        val priority: Int,
        val pool: ShapedBackingPool,
        val fallbackStateSelector: BlockSelectorScope.() -> BlockData = pool.fallbackStateSelector,
        val extraColliderSelector: BlockSelectorScope.() -> List<ColliderCube> = DEFAULT_EXTRA_COLLIDER_SELECTOR,
        val extraHitboxSelector: BlockSelectorScope.() -> List<HitboxCuboid> = { emptyList() },
        val modelSelector: BlockModelSelectorScope.() -> ModelBuilder = DEFAULT_BLOCK_MODEL_SELECTOR
    ) : BlockModelLayout {
        
        override fun toString(): String =
            "ShapedBacked(priority=$priority, pool=$pool)"
        
    }
    
    sealed interface EntityBacked : BlockModelLayout {
        val stateSelector: BlockSelectorScope.() -> BlockData
        val eraseSelectedVanillaModels: Boolean
        val extraColliderSelector: BlockSelectorScope.() -> List<ColliderCube>
        val extraHitboxSelector: BlockSelectorScope.() -> List<HitboxCuboid>
    }
    
    class SimpleEntityBacked(
        override val stateSelector: BlockSelectorScope.() -> BlockData,
        override val eraseSelectedVanillaModels: Boolean,
        override val extraColliderSelector: BlockSelectorScope.() -> List<ColliderCube>,
        override val extraHitboxSelector: BlockSelectorScope.() -> List<HitboxCuboid>,
        val modelSelector: BlockModelSelectorScope.() -> ModelBuilder
    ) : EntityBacked
    
    class ItemEntityBacked(
        override val stateSelector: BlockSelectorScope.() -> BlockData,
        override val eraseSelectedVanillaModels: Boolean,
        override val extraColliderSelector: BlockSelectorScope.() -> List<ColliderCube>,
        override val extraHitboxSelector: BlockSelectorScope.() -> List<HitboxCuboid>,
        val definitionConfigurator: ItemModelDefinitionBuilder<BlockModelSelectorScope>.() -> Unit
    ) : EntityBacked
    
    class Hybrid(
        val priority: Int,
        val configTypes: List<BackingStateConfigType<*>>,
        val fallbackCollider: Provider<BlockData>,
        val eraseFallbackVanillaModel: Boolean = false,
        val useStateBacked: BlockSelectorScope.() -> Boolean,
        val stateSelector: BlockSelectorScope.() -> BlockData,
        val eraseSelectedVanillaModels: Boolean,
        val extraColliderSelector: BlockSelectorScope.() -> List<ColliderCube>,
        val extraHitboxSelector: BlockSelectorScope.() -> List<HitboxCuboid>,
        val modelSelector: BlockModelSelectorScope.() -> ModelBuilder
    ) : BlockModelLayout {
        
        override fun toString(): String =
            "Hybrid(priority=$priority, configTypes=$configTypes)"
        
    }
    
    class ModelLess(
        val stateSelector: BlockSelectorScope.() -> BlockData
    ) : BlockModelLayout
    
    companion object {
        
        val DEFAULT = SimpleEntityBacked(
            DEFAULT_BLOCK_STATE_SELECTOR,
            false,
            DEFAULT_EXTRA_COLLIDER_SELECTOR,
            { emptyList() },
            DEFAULT_BLOCK_MODEL_SELECTOR
        )
        
    }
    
}
