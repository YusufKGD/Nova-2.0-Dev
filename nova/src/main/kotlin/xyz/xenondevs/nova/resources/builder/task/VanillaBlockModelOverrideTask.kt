@file:OptIn(InternalResourcePackDTO::class)

package xyz.xenondevs.nova.resources.builder.task

import org.bukkit.block.BlockType
import org.joml.Matrix4f
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.registry.ProtoBlockState
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.resources.builder.data.BlockStateDefinition
import xyz.xenondevs.nova.resources.builder.data.InternalResourcePackDTO
import xyz.xenondevs.nova.resources.builder.data.ItemModel
import xyz.xenondevs.nova.resources.builder.data.ItemModelDefinition
import xyz.xenondevs.nova.resources.builder.layout.block.BlockModelLayout
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.model.BreakOverlayModelGenerator
import xyz.xenondevs.nova.resources.builder.model.DisplayEntityModelAnalyzer
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.toPropertyStringMap
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.model.BackingStateBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelData
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelProvider

/**
 * Hides selected vanilla block state models and displays them using entities.
 */
class VanillaBlockModelOverrideTask(private val builder: ResourcePackBuilder) : PackTask {

    override val stage = BuildStage.POST_WORLD
    override val runsAfter = setOf(BlockModelTask::class)
    override val runsBefore =
        setOf(BlockStateContent.Write::class, ModelContent.Write::class, ItemModelContent.Write::class)

    private val blockStateContent by builder.getBuildDataLazily<BlockStateContent>()
    private val modelContent by builder.getBuildDataLazily<ModelContent>()
    private val itemModelContent by builder.getBuildDataLazily<ItemModelContent>()
    private val resolveTextureOpacity by lazy { DisplayEntityModelAnalyzer.createOpacityResolver(builder) }

    override suspend fun run() {
        ResourceLookups.vanillaBlockModel = buildMap {
            for ([blockType, states] in findStatesToHide()) {
                val definition = getNormalizedDefinition(blockType)
                    ?: continue
                val selectedModels = states.associateWith { state ->
                    definition.getModels(state.properties).mapNotNull { models ->
                        if (models.size > 1)
                            builder.logger.warn("Using the first of ${models.size} models for $state")
                        models.firstOrNull()
                    }
                }
                putAll(createProviders(selectedModels))
                replaceModels(blockType, definition, states)
            }
        }
    }

    /**
     * Finds all block states that were requested to be hidden.
     */
    private fun findStatesToHide() = buildMap<BlockType, MutableSet<ProtoBlockState>> {
        val assignedBackingStates: Set<ProtoBlockState> = ResourceLookups.blockModel.values
            .asSequence()
            .filterIsInstance<BackingStateBlockModelProvider>()
            .mapTo(HashSet()) { ProtoBlockState(it.info.blockType, it.info.vanillaBlockState.toPropertyStringMap()) }

        fun tryAddState(blockData: org.bukkit.block.data.BlockData) {
            val blockType = blockData.blockType
            if (blockType.key.namespace() != "minecraft") {
                builder.logger.warn("Cannot hide the model of non-vanilla backing state $blockData")
                return
            }
            val proto = ProtoBlockState.from(blockData)
            if (proto in assignedBackingStates) {
                builder.logger.warn("Cannot hide the model of $blockData because this exact state is assigned to a state-backed Nova block")
                return
            }
            getOrPut(blockType, ::HashSet) += proto
        }

        // 1. Explicit entity-backed and hybrid blocks with eraseSelectedVanillaModels = true
        for ([layout, _, states] in BlockModelTask.requests.values) {
            val stateSelector: (BlockSelectorScope.() -> org.bukkit.block.data.BlockData)
            val filter: (BlockSelectorScope) -> Boolean
            when (layout) {
                is BlockModelLayout.EntityBacked -> {
                    if (!layout.eraseSelectedVanillaModels)
                        continue
                    stateSelector = layout.stateSelector
                    filter = { true }
                }

                is BlockModelLayout.Hybrid -> {
                    if (!layout.eraseSelectedVanillaModels)
                        continue
                    stateSelector = layout.stateSelector
                    filter = { scope -> !layout.useStateBacked(scope) }
                }

                else -> continue
            }
            for (protoState in states) {
                val scope = BlockSelectorScope(protoState)
                if (!filter(scope))
                    continue
                tryAddState(stateSelector(scope))
            }
        }

        // 2. Real-first state-backed / shaped-backed blocks that overflowed into state-stealing fallbacks
        for (fallbackProvider in BlockModelTask.stolenFallbackProviders) {
            tryAddState(fallbackProvider.get())
        }
    }

    /**
     * Expands partial variants of [blockType] to exact states and retains multipart cases.
     */
    private fun getNormalizedDefinition(blockType: BlockType): BlockStateDefinition? {
        val definition = blockStateContent[ResourcePath.of(ResourceType.BlockStateDefinition, blockType.key)]
        if (definition == null) {
            builder.logger.warn("Cannot hide models of ${blockType.key.asString()}: missing block state definition")
            return null
        }

        val variants = LinkedHashMap<BlockStateDefinition.Variant, List<BlockStateDefinition.Model>>()
        for (state in blockType.nmsBlock.stateDefinition.possibleStates) {
            val properties = state.toPropertyStringMap()
            val matching = definition.variants.filter { [variant, _] ->
                variant.properties.all { [name, value] -> properties[name] == value }
            }
            if (matching.size > 1) {
                builder.logger.warn("Cannot hide models of ${blockType.key.asString()}: overlapping variants for $state")
                return null
            }
            matching.values.singleOrNull()?.let { variants[BlockStateDefinition.Variant(properties)] = it }
        }
        return definition.copy(variants = variants)
    }

    /**
     * Creates matching [DisplayEntityBlockModelProvider]s for [selectedModels].
     */
    private fun createProviders(
        selectedModels: Map<ProtoBlockState, List<BlockStateDefinition.Model>>
    ): Map<ProtoBlockState, DisplayEntityBlockModelProvider> = selectedModels.mapValues { [state, variants] ->
        val modelBuilder = variants.map { variant ->
            val model = modelContent[variant.model]
                ?: error("Missing block model ${variant.model.asString()}")
            ModelBuilder(model).apply {
                if (variant.x != 0)
                    rotateX(variant.x.toDouble(), variant.uvLock)
                if (variant.y != 0)
                    rotateY(-variant.y.toDouble(), variant.uvLock)
            }
        }.reduceOrNull { builder, other -> builder.add(other) }
        val builtEntries = if (modelBuilder != null) {
            val displayBuilder = if (variants.size > 1 || variants.first().uvLock)
                ModelBuilder(modelBuilder.build(modelContent))
            else modelBuilder
            displayBuilder.buildDisplayEntity(modelContent).filterNot { [model, _] ->
                model.parent == null && model.elements.isNullOrEmpty()
            }
        } else []
        val models = builtEntries.map { [rawModel, transform] ->
            val model = BlockModelTask.normalizeModelForItemDisplay(rawModel)
            val modelId = modelContent.getOrPutGenerated(model)
            modelContent.rememberUsage(modelId)
            val itemId = itemModelContent.getOrPutGenerated(ItemModelDefinition(ItemModel.Default(modelId)))
            val bounds = DisplayEntityModelAnalyzer.computeBounds(model, transform, modelContent::get)
            val breakOverlay = BreakOverlayModelGenerator.createBreakOverlay(model, modelContent, itemModelContent)
            DisplayEntityBlockModelData.Model(
                itemId,
                Matrix4f(transform),
                withinUnitBlock = bounds.withinUnitBlock,
                breakOverlayModel = breakOverlay?.itemModel,
                breakOverlayScale = breakOverlay?.compensationScale ?: 1f,
                cullingWidth = bounds.cullingWidth,
                cullingHeight = bounds.cullingHeight
            )
        }
        val opaqueCube =
            DisplayEntityModelAnalyzer.isOpaqueFullCube(builtEntries, modelContent::get, resolveTextureOpacity)
        DisplayEntityBlockModelProvider(
            DisplayEntityBlockModelData(
                waterlogged = state.properties["waterlogged"] == "true",
                models = models,
                colliderProvider = provider(state.toBlockData()),
                extraColliders = [],
                extraHitboxes = [],
                opaqueCube = opaqueCube
            )
        )
    }

    /**
     * Writes empty models for [states] while preserving the other models in [definition].
     */
    private fun replaceModels(
        blockType: BlockType,
        definition: BlockStateDefinition,
        states: Set<ProtoBlockState>
    ) {
        val hiddenModelId = modelContent.getOrPutGenerated(createHiddenModel())
        modelContent.rememberUsage(hiddenModelId)
        val hiddenModel = BlockStateDefinition.Model(hiddenModelId)

        val hiddenModels = LinkedHashMap<BlockStateDefinition.Variant, BlockStateDefinition.Model>()
        for ((properties) in states) {
            hiddenModels[BlockStateDefinition.Variant(properties)] = hiddenModel
        }
        val allStates = blockType.nmsBlock.stateDefinition.possibleStates.map { it.toPropertyStringMap() }
        blockStateContent[ResourcePath.of(ResourceType.BlockStateDefinition, blockType.key)] =
            applyHiddenVariants(definition, hiddenModels, allStates)
    }

    internal companion object {

        private val EMPTY_PARTICLE_TEXTURE = Model.Texture("nova:block/empty")

        internal fun createHiddenModel(): Model = Model(
            textures = mapOf("particle" to EMPTY_PARTICLE_TEXTURE),
            elements = []
        )

        internal fun applyHiddenVariants(
            definition: BlockStateDefinition,
            hiddenModels: Map<BlockStateDefinition.Variant, BlockStateDefinition.Model>,
            allStates: Collection<Map<String, String>>
        ): BlockStateDefinition {
            val variants = definition.variants.toMutableMap()
            for ([variant, model] in hiddenModels) {
                variants[variant] = [model]
            }
            val coversAllStates = allStates.isNotEmpty() && allStates.all { props ->
                BlockStateDefinition.Variant(props) in variants
            }
            return definition.copy(
                variants = variants,
                multipart = if (coversAllStates) [] else definition.multipart
            )
        }

    }

}
