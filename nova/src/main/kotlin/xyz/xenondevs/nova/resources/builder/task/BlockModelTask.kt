@file:OptIn(InternalResourcePackDTO::class)

package xyz.xenondevs.nova.resources.builder.task

import net.minecraft.core.registries.BuiltInRegistries
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.joml.Matrix4d
import org.joml.Matrix4f
import org.joml.Vector3d
import org.joml.Vector4d
import xyz.xenondevs.commons.collections.flatMap
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.MAIN_CONFIG
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.registry.ProtoBlockState
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.resources.builder.data.BlockStateDefinition
import xyz.xenondevs.nova.resources.builder.data.InternalResourcePackDTO
import xyz.xenondevs.nova.resources.builder.data.ItemModel
import xyz.xenondevs.nova.resources.builder.data.ItemModelDefinition
import xyz.xenondevs.nova.resources.builder.data.ParticleDefinition
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockModelLayout
import xyz.xenondevs.nova.resources.builder.layout.block.BlockModelSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.ShapedBackingPool
import xyz.xenondevs.nova.resources.builder.layout.item.ItemModelDefinitionBuilder
import xyz.xenondevs.nova.resources.builder.model.BreakOverlayModelGenerator
import xyz.xenondevs.nova.resources.builder.model.DisplayEntityModelAnalyzer
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.resources.builder.task.basepack.BasePacks
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.toIdentifier
import xyz.xenondevs.nova.util.toPropertyStringMap
import xyz.xenondevs.nova.world.block.state.model.BackingStateBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.BackingStateConfig
import xyz.xenondevs.nova.world.block.state.model.BackingStateConfigType
import xyz.xenondevs.nova.world.block.state.model.BlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelData
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.LeavesBackingStateConfigType
import xyz.xenondevs.nova.world.block.state.model.ModelLessBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.ShapedBackingStateConfigType
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

private val DISABLED_BACKING_STATE_CATEGORIES: Set<BackingStateCategory> by MAIN_CONFIG.entry(
    "resource_pack",
    "generation",
    "disabled_backing_state_categories"
)

/**
 * Deals with generating and assigning custom block models to block states
 * (i.e. creating block state variant entries) or items.
 */
class BlockModelTask(private val builder: ResourcePackBuilder) : PackTask {

    override val stage = BuildStage.PRE_WORLD
    override val runsAfter = setOf(
        BasePacks.Include::class,
        ExtractTask::class,
        ModelContent.LoadCustom::class,
        BlockStateContent.PreLoadAll::class
    )
    override val runsBefore = setOf(
        ModelContent.Write::class,
        ItemModelContent.Write::class,
        BlockStateContent.Write::class,
        SoundOverridesContent.Write::class
    )

    private val variantByConfig = HashMap<BackingStateConfig, BlockStateDefinition.Model>()
    private val configsByVariant = HashMap<BlockStateDefinition.Model, ArrayList<BackingStateConfig>>()

    private val blockStatePosition = HashMap<BackingStateConfigType<*>, Int>()
    private val usedShapedSlots = HashSet<ShapedBackingStateConfigType<*>>()

    private val basePacks by builder.getBuildDataLazily<BasePacks>()
    private val modelContent by builder.getBuildDataLazily<ModelContent>()
    private val itemModelContent by builder.getBuildDataLazily<ItemModelContent>()
    private val blockStateContent by builder.getBuildDataLazily<BlockStateContent>()
    private val soundOverridesContent by builder.getBuildDataLazily<SoundOverridesContent>()
    private val resolveTextureOpacity by lazy { DisplayEntityModelAnalyzer.createOpacityResolver(builder) }

    override suspend fun run() {
        stolenFallbackProviders.clear()
        loadExistingBlockStateVariants()
        assignBlockModels()
        writeBlockStateFiles()
    }

    /**
     * Tries to load existing block state variants into [variantByConfig] and [configsByVariant]
     * in order to not override them. Ignores variants that do not seem to be intended for custom blocks,
     * e.g. variants that cover multiple block states.
     */
    private fun loadExistingBlockStateVariants() {
        val categoryTypes = BackingStateCategory.entries.asSequence()
            .filter { it !in DISABLED_BACKING_STATE_CATEGORIES }
            .flatMap { it.backingStateConfigTypes }
        val shapedTypes = ShapedBackingPool.entries.asSequence().map { it.slots }.flatten()
        (categoryTypes + shapedTypes)
            .distinct()
            .forEach { type ->
                val bsdId = ResourcePath.of(ResourceType.BlockStateDefinition, type.fileName)
                val bsd = blockStateContent.getCustom(bsdId)
                    ?: return@forEach

                if (bsd.multipart.isNotEmpty()) {
                    builder.logger.warn(
                        "Block state file ${bsdId.asString()} contains multipart block states, which are not supported. " +
                                "Block states defined in this file will be ignored and potentially overwritten."
                    )
                    return@forEach
                }

                for ([variant, models] in bsd.variants) {
                    if (variant.properties.keys != type.properties) {
                        builder.logger.warn(
                            "Variant '$variant' in block state file ${bsdId.asString()} does not specify all properties explicitly " +
                                    "(got ${variant.properties.keys}, expected ${type.properties}). " +
                                    "This variant will be ignored and potentially overwritten."
                        )
                        continue
                    }

                    if (models.size != 1) {
                        builder.logger.warn(
                            "Variant '$variant' in block state file ${bsdId.asString()} has ${models.size} models, " +
                                    "but only one is supported. This variant will be ignored and potentially overwritten."
                        )
                        continue
                    }

                    val config = type.of(variant.properties)
                    if (config.variantMap != variant.properties)
                        continue
                    variantByConfig[config] = models[0]
                    configsByVariant.getOrPut(models[0], ::ArrayList) += config
                }
            }
    }

    /**
     * Assigns models to all custom block states.
     */
    private fun assignBlockModels() {
        val lookup = HashMap<ProtoBlockState, BlockModelProvider>()

        // 1. Shaped real-first blocks (Slabs, Stairs, Doors, Trapdoors, FenceGates, Lanterns, Panes, Rods)
        // Allocates real unused/masked vanilla slots first; falls back to state stealing only when a pool is exhausted.
        requests.entries
            .mapNotNull { [block, pair] ->
                val [layout, _, blockStates] = pair
                if (layout is BlockModelLayout.ShapedBacked) Triple(block, layout, blockStates) else null
            }
            .sortedWith(
                compareByDescending<Triple<RegistryEntry.Paper<BlockType>, BlockModelLayout.ShapedBacked, List<ProtoBlockState>>> { [_, layout, _] ->
                    layout.priority
                }.thenBy { [block, _, _] -> block.key }
            )
            .forEach { [block, layout, blockStates] ->
                assignShapedBlock(block, layout, blockStates, lookup)
            }

        // 2. State-backed, dynamic state-backed, and hybrid blocks, sort by:
        //    1. state backed priority (descending)
        //    2. amount of available states (ascending)
        //    3. id
        requests.entries
            .mapNotNull { [block, pair] ->
                val [layout, _, blockStates] = pair
                when (layout) {
                    is BlockModelLayout.StateBacked,
                    is BlockModelLayout.DynamicStateBacked,
                    is BlockModelLayout.Hybrid -> Triple(block, layout, blockStates)

                    else -> null
                }
            }
            .sortedWith(
                compareByDescending<Triple<RegistryEntry.Paper<BlockType>, BlockModelLayout, List<ProtoBlockState>>> { [_, layout, _] ->
                    when (layout) {
                        is BlockModelLayout.StateBacked -> layout.priority
                        is BlockModelLayout.DynamicStateBacked -> layout.priority
                        is BlockModelLayout.Hybrid -> layout.priority
                        else -> 0
                    }
                }.thenBy { [_, layout, _] ->
                    val configTypes = when (layout) {
                        is BlockModelLayout.StateBacked -> layout.configTypes
                        is BlockModelLayout.Hybrid -> layout.configTypes
                        else -> emptyList()
                    }
                    if (configTypes.isEmpty()) Int.MAX_VALUE else configTypes.sumOf { it.maxId - it.blockedIds.size }
                }.thenBy { [block, _, _] -> block.key }
            )
            .forEach { [_, layout, blockStates] ->
                for (blockState in blockStates) {
                    try {
                        val scope = BlockModelSelectorScope(blockState, builder, modelContent)
                        when (layout) {
                            is BlockModelLayout.StateBacked -> {
                                val modelBuilder = layout.modelSelector(scope)
                                val cfg = assignModelToVanillaBlockState(
                                    layout.configTypes,
                                    modelBuilder,
                                    blockState[WATERLOGGED] == true
                                )
                                if (cfg != null) {
                                    lookup[blockState] = BackingStateBlockModelProvider(cfg)
                                    soundOverridesContent.useBlockData(cfg.blockType.map { it.createBlockData() })
                                } else {
                                    builder.logger.warn("No more block states for $blockState with layout $layout, falling back to display entity")
                                    if (layout.eraseFallbackVanillaModel)
                                        stolenFallbackProviders += layout.fallbackCollider
                                    val [models, opaqueCube] = assignModelToItem(modelBuilder)
                                    val data = DisplayEntityBlockModelData(
                                        blockState[WATERLOGGED] == true,
                                        models,
                                        layout.fallbackCollider,
                                        emptyList(),
                                        emptyList(),
                                        opaqueCube
                                    )
                                    lookup[blockState] = DisplayEntityBlockModelProvider(data)
                                    soundOverridesContent.useBlockData(data.colliderProvider)
                                }
                            }

                            is BlockModelLayout.DynamicStateBacked -> {
                                val categories = layout.categorySelector(scope)
                                val configTypes = categories.flatMap { it.backingStateConfigTypes }
                                val modelBuilder = layout.modelSelector(scope)
                                val cfg = assignModelToVanillaBlockState(
                                    configTypes,
                                    modelBuilder,
                                    blockState[WATERLOGGED] == true
                                )
                                if (cfg != null) {
                                    lookup[blockState] = BackingStateBlockModelProvider(cfg)
                                    soundOverridesContent.useBlockData(cfg.blockType.map { it.createBlockData() })
                                } else {
                                    val fallbackCategory = categories.firstOrNull() ?: BackingStateCategory.NOTE_BLOCK
                                    builder.logger.warn("No more block states for $blockState in categories $categories, falling back to display entity")
                                    if (fallbackCategory.eraseFallbackVanillaModel)
                                        stolenFallbackProviders += fallbackCategory.fallbackCollider
                                    val [models, opaqueCube] = assignModelToItem(modelBuilder)
                                    val data = DisplayEntityBlockModelData(
                                        blockState[WATERLOGGED] == true,
                                        models,
                                        fallbackCategory.fallbackCollider,
                                        emptyList(),
                                        emptyList(),
                                        opaqueCube
                                    )
                                    lookup[blockState] = DisplayEntityBlockModelProvider(data)
                                    soundOverridesContent.useBlockData(data.colliderProvider)
                                }
                            }

                            is BlockModelLayout.Hybrid -> {
                                val modelBuilder = layout.modelSelector(scope)
                                if (layout.useStateBacked(scope)) {
                                    val cfg = assignModelToVanillaBlockState(
                                        layout.configTypes,
                                        modelBuilder,
                                        blockState[WATERLOGGED] == true
                                    )
                                    if (cfg != null) {
                                        lookup[blockState] = BackingStateBlockModelProvider(cfg)
                                        soundOverridesContent.useBlockData(cfg.blockType.map { it.createBlockData() })
                                    } else {
                                        builder.logger.warn("No more block states for $blockState with layout $layout, falling back to display entity")
                                        if (layout.eraseFallbackVanillaModel)
                                            stolenFallbackProviders += layout.fallbackCollider
                                        val [models, opaqueCube] = assignModelToItem(modelBuilder)
                                        val data = DisplayEntityBlockModelData(
                                            blockState[WATERLOGGED] == true,
                                            models,
                                            layout.fallbackCollider,
                                            layout.extraColliderSelector(scope),
                                            layout.extraHitboxSelector(scope),
                                            opaqueCube
                                        )
                                        lookup[blockState] = DisplayEntityBlockModelProvider(data)
                                        soundOverridesContent.useBlockData(data.colliderProvider)
                                    }
                                } else {
                                    val [models, opaqueCube] = assignModelToItem(modelBuilder)
                                    val data = DisplayEntityBlockModelData(
                                        blockState[WATERLOGGED] == true,
                                        models,
                                        provider { layout.stateSelector(scope) },
                                        layout.extraColliderSelector(scope),
                                        layout.extraHitboxSelector(scope),
                                        opaqueCube
                                    )
                                    lookup[blockState] = DisplayEntityBlockModelProvider(data)
                                    soundOverridesContent.useBlockData(data.colliderProvider)
                                }
                            }

                            else -> Unit
                        }
                    } catch (e: Exception) {
                        throw Exception("Failed to assign model to $blockState", e)
                    }
                }
            }

        // 3. Entity-backed blocks
        assignBlockModels<BlockModelLayout.EntityBacked> { blockState, layout, scope ->
            val [models, opaqueCube] = when (layout) {
                is BlockModelLayout.SimpleEntityBacked -> assignModelToItem(layout.modelSelector(scope))
                is BlockModelLayout.ItemEntityBacked -> listOf(
                    assignModelToItem(
                        scope,
                        layout.definitionConfigurator
                    )
                ) to false
            }
            val data = DisplayEntityBlockModelData(
                blockState[WATERLOGGED] == true,
                models,
                provider { layout.stateSelector(scope) },
                layout.extraColliderSelector(scope),
                layout.extraHitboxSelector(scope),
                opaqueCube
            )
            lookup[blockState] = DisplayEntityBlockModelProvider(data)
            soundOverridesContent.useBlockData(data.colliderProvider)
        }

        // 4. Model-less blocks
        assignBlockModels<BlockModelLayout.ModelLess> { blockState, layout, scope ->
            val modelProvider = ModelLessBlockModelProvider(provider { layout.stateSelector(scope) })
            lookup[blockState] = modelProvider
            soundOverridesContent.useBlockData(modelProvider.infoProvider)
        }

        ResourceLookups.blockModel = lookup
    }

    /**
     * Attempts to assign all [blockStates] of a [BlockModelLayout.ShapedBacked] block to a single
     * unused real vanilla slot from [BlockModelLayout.ShapedBacked.pool]. If all real slots are exhausted (or the block has
     * extra states whose models collide inside one slot), falls back to state-stealing display entities.
     */
    private fun assignShapedBlock(
        block: RegistryEntry.Paper<BlockType>,
        layout: BlockModelLayout.ShapedBacked,
        blockStates: List<ProtoBlockState>,
        lookup: HashMap<ProtoBlockState, BlockModelProvider>
    ) {
        val prepared = blockStates.map { blockState ->
            try {
                val scope = BlockModelSelectorScope(blockState, builder, modelContent)
                val modelBuilder = layout.modelSelector(scope)
                val [model, rotations] = modelBuilder.buildBlockStateVariant(modelContent)
                val variant =
                    BlockStateDefinition.Model(modelContent.getOrPutGenerated(model), rotations.x(), rotations.y())
                Triple(blockState, scope, modelBuilder to variant)
            } catch (e: Exception) {
                throw Exception("Failed to build model for $blockState", e)
            }
        }

        val slot = layout.pool.slots.firstOrNull { candidate ->
            if (candidate in usedShapedSlots)
                return@firstOrNull false

            // Verify no two block states map to the same backing state with conflicting models
            val seen = HashMap<BackingStateConfig, BlockStateDefinition.Model>()
            for ([blockState, _, pair] in prepared) {
                val variant = pair.second
                val cfg = candidate.fromProtoState(blockState)
                val existing = seen[cfg]
                if (existing != null && existing != variant)
                    return@firstOrNull false
                seen[cfg] = variant
            }
            true
        }

        if (slot != null) {
            usedShapedSlots += slot
            for ([blockState, _, pair] in prepared) {
                val variant = pair.second
                val cfg = slot.fromProtoState(blockState)
                modelContent.rememberUsage(variant.model)
                variantByConfig[cfg] = variant
                configsByVariant.getOrPut(variant, ::ArrayList) += cfg
                lookup[blockState] = BackingStateBlockModelProvider(cfg)
                soundOverridesContent.useBlockData(cfg.blockType.map { it.createBlockData() })
            }
            return
        }

        // Route to shared audited collider (and optional full-cube state-backed category, e.g. double slabs -> NOTE_BLOCK)
        if (layout.pool.slots.isNotEmpty()) {
            builder.logger.info("Real shaped backing slots exhausted for ${block.key.asString()} (${layout.pool}), falling back to state-stealing display entity")
        }
        val pool = layout.pool
        for ([blockState, scope, pair] in prepared) {
            val modelBuilder = pair.first
            if (pool.fallbackStateBackedPredicate?.invoke(scope) == true && pool.fallbackStateBackedCategory != null) {
                val cfg = assignModelToVanillaBlockState(
                    pool.fallbackStateBackedCategory.backingStateConfigTypes.toList(),
                    modelBuilder,
                    blockState[WATERLOGGED] == true
                )
                if (cfg != null) {
                    lookup[blockState] = BackingStateBlockModelProvider(cfg)
                    soundOverridesContent.useBlockData(cfg.blockType.map { it.createBlockData() })
                    continue
                }
            }

            val colliderProvider = provider { layout.fallbackStateSelector(scope) }
            stolenFallbackProviders += colliderProvider
            val [models, opaqueCube] = assignModelToItem(modelBuilder)
            val data = DisplayEntityBlockModelData(
                blockState[WATERLOGGED] == true,
                models,
                colliderProvider,
                layout.extraColliderSelector(scope),
                layout.extraHitboxSelector(scope),
                opaqueCube
            )
            lookup[blockState] = DisplayEntityBlockModelProvider(data)
            soundOverridesContent.useBlockData(colliderProvider)
        }
    }

    private inline fun <reified L : BlockModelLayout> assignBlockModels(
        comparator: Comparator<Pair<RegistryEntry.Paper<BlockType>, L>> = compareBy { [block, _] -> block.key },
        assigner: (blockState: ProtoBlockState, layout: L, scope: BlockModelSelectorScope) -> Unit
    ) {
        requests.entries
            .mapNotNull { [block, pair] ->
                val [layout, _, blockStates] = pair
                if (layout is L) Triple(block, layout, blockStates) else null
            }
            .sortedWith(compareBy(comparator) { [block, layout, _] -> block to layout })
            .forEach { [_, layout, blockStates] ->
                for (blockState in blockStates) {
                    try {
                        val scope = BlockModelSelectorScope(blockState, builder, modelContent)
                        assigner(blockState, layout, scope)
                    } catch (e: Exception) {
                        throw Exception("Failed to assign model to $blockState", e)
                    }
                }
            }
    }

    /**
     * Tries to assign the block model generated by [modelBuilder] to a vanilla block state using the given [configTypes],
     * potentially re-using existing block state variants.
     * Then returns the [BackingStateConfig] the model was assigned to, or null if it wasn't assigned to any.
     */
    private fun assignModelToVanillaBlockState(
        configTypes: List<BackingStateConfigType<*>>,
        modelBuilder: ModelBuilder,
        waterlogged: Boolean
    ): BackingStateConfig? {
        val [model, rotations] = modelBuilder.buildBlockStateVariant(modelContent)
        val variant = BlockStateDefinition.Model(modelContent.getOrPutGenerated(model), rotations.x(), rotations.y())

        var cfg: BackingStateConfig? = null
        for (configType in configTypes) {
            if (DISABLED_BACKING_STATE_CATEGORIES.any { configType in it.backingStateConfigTypes })
                continue
            if (waterlogged && !configType.isWaterloggable)
                continue

            val match = configsByVariant[variant]?.firstOrNull { it.type == configType }
            if (match != null) {
                cfg = if (match.waterlogged != waterlogged) configType.of(match.id, waterlogged) else match
                break
            }

            val next = nextBackingStateConfig(configType, waterlogged)
            if (next != null) {
                cfg = next
                break
            }
        }

        if (cfg == null)
            return null

        modelContent.rememberUsage(variant.model)
        variantByConfig[cfg] = variant
        configsByVariant.getOrPut(variant, ::ArrayList) += cfg

        return cfg
    }

    /**
     * Gets the next available [BackingStateConfig] of the given [type] or null if no more are available.
     */
    private fun nextBackingStateConfig(type: BackingStateConfigType<*>, waterlogged: Boolean): BackingStateConfig? {
        var pos = blockStatePosition.getOrPut(type) { -1 } + 1

        val occupiedSet = basePacks.occupiedSolidIds[type]
        val blockedSet = type.blockedIds

        while (pos in blockedSet || (occupiedSet != null && pos in occupiedSet))
            pos++

        blockStatePosition[type] = pos

        return if (pos <= type.maxId) type.of(pos, waterlogged) else null
    }

    /**
     * Generates the item model definition using [scope] and [configureDefinition] and returns
     * the display entity configuration used to display it.
     */
    private fun assignModelToItem(
        scope: BlockModelSelectorScope,
        configureDefinition: ItemModelDefinitionBuilder<BlockModelSelectorScope>.() -> Unit
    ): DisplayEntityBlockModelData.Model {
        val referencedModels = ArrayList<Pair<Model, Matrix4d>>()
        val itemDefinition = ItemModelDefinitionBuilder(builder) { modelSelector ->
            val builder = modelSelector(scope)
            val built = builder.build(modelContent)
            referencedModels += built to Matrix4d()
            val id = modelContent.getOrPutGenerated(built)
            modelContent.rememberUsage(id)
            id
        }.apply(configureDefinition).build()

        val itemId = itemModelContent.getOrPutGenerated(itemDefinition)
        val breakOverlay = BreakOverlayModelGenerator.createBreakOverlay(itemDefinition, modelContent, itemModelContent)
        val bounds = DisplayEntityModelAnalyzer.computeBounds(referencedModels, modelContent::get)
        return DisplayEntityBlockModelData.Model(
            itemId,
            Matrix4f(),
            bounds.withinUnitBlock,
            breakOverlay?.itemModel,
            breakOverlay?.compensationScale ?: 1f,
            bounds.cullingWidth,
            bounds.cullingHeight
        )
    }

    /**
     * Assigns the block models generated by [modelBuilder] to generated item definitions and returns
     * all display entity configurations required to display the given [modelBuilder] using an item display entity.
     */
    private fun assignModelToItem(modelBuilder: ModelBuilder): Pair<List<DisplayEntityBlockModelData.Model>, Boolean> {
        val builtEntries = modelBuilder.buildDisplayEntity(modelContent).filterNot { [model, _] ->
            model.parent == null && model.elements.isNullOrEmpty()
        }
        val models = builtEntries.map { [rawModel, transform] ->
            val model = normalizeModelForItemDisplay(rawModel)
            val modelId = modelContent.getOrPutGenerated(model)
            modelContent.rememberUsage(modelId)

            val itemDef = ItemModelDefinition(ItemModel.Default(modelId))
            val itemId = itemModelContent.getOrPutGenerated(itemDef)

            val bounds = DisplayEntityModelAnalyzer.computeBounds(model, transform, modelContent::get)
            val breakOverlay = BreakOverlayModelGenerator.createBreakOverlay(model, modelContent, itemModelContent)
            DisplayEntityBlockModelData.Model(
                itemId,
                Matrix4f(transform),
                bounds.withinUnitBlock,
                breakOverlay?.itemModel,
                breakOverlay?.compensationScale ?: 1f,
                bounds.cullingWidth,
                bounds.cullingHeight
            )
        }
        val opaqueCube =
            DisplayEntityModelAnalyzer.isOpaqueFullCube(builtEntries, modelContent::get, resolveTextureOpacity)
        return models to opaqueCube
    }

    /**
     * Writes all block state files to the resource pack, preserving untouched vanilla states
     * (and multipart fallbacks) so non-assigned vanilla variants continue rendering normally.
     */
    private fun writeBlockStateFiles() {
        variantByConfig.entries
            // group by file id, because some backing state config types share the same file
            .groupBy { [cfg, _] -> ResourcePath.of(ResourceType.BlockStateDefinition, cfg.type.fileName) }
            .forEach { [bsdId, cfgModelEntries] ->
                val baseDef = blockStateContent[bsdId]
                val sampleBlock = cfgModelEntries.first().key.blockType
                // Resolve directly via BuiltInRegistries.BLOCK (already populated during PRE_WORLD / BOOTSTRAP,
                // unlike Paper RegistryEntry.get() which cannot resolve before POST_WORLD).
                val nmsBlock = runCatching {
                    BuiltInRegistries.BLOCK.getOptional(sampleBlock.key.toIdentifier()).orElse(null)
                }.getOrNull()
                if (nmsBlock == null && baseDef != null && baseDef.multipart.isEmpty() && baseDef.variants.isNotEmpty()) {
                    builder.logger.warn("Could not resolve vanilla NMS block ${sampleBlock.key.asString()} while writing ${bsdId.asString()}; partial vanilla variants will be dropped to avoid overlaps")
                }
                val allStates = nmsBlock?.stateDefinition?.possibleStates
                    ?.map { it.toPropertyStringMap() }
                    ?: emptyList()
                val assignedVariants =
                    LinkedHashMap<BlockStateDefinition.Variant, BlockStateDefinition.Model>(cfgModelEntries.size)
                for ([cfg, model] in cfgModelEntries) {
                    assignedVariants[BlockStateDefinition.Variant(cfg.variantMap)] = model
                }

                blockStateContent[bsdId] = mergeBlockStateDefinition(baseDef, allStates, assignedVariants)
            }

        // disable leaf particles if leaves backing state configs are used
        val particles =
            variantByConfig.keys.mapNotNullTo(HashSet()) { (it.type as? LeavesBackingStateConfigType<*>)?.particleType }
        for (particle in particles) {
            builder.logger.info("Disabling $particle particles because their leaves are used as backing states")
            builder.writeJson(
                ResourcePath.of(ResourceType.ParticleDefinition, particle),
                ParticleDefinition(listOf(ResourcePath(ResourceType.ParticleTexture, "nova", "empty")))
            )
        }
    }

    internal companion object {

        private val VANILLA_CROSS_MODEL = ResourcePath(ResourceType.Model, "minecraft", "block/cross")
        private val VANILLA_TINTED_CROSS_MODEL = ResourcePath(ResourceType.Model, "minecraft", "block/tinted_cross")

        /**
         * Normalizes `minecraft:block/cross` and `minecraft:block/tinted_cross` models for `ItemDisplay` rendering.
         *
         * Vanilla cross models put one plane on `north/south` and the perpendicular plane on `west/east`
         * relying on `shade_direction_override: "up"` (which only applies in chunk block meshing, not in
         * `ItemFeatureRenderer` entity diffuse shading). In the entity shader, `west/east` normals receive
         * ~50% brightness while `north/south` receive ~74%, causing one half of every entity-backed cross
         * plant to appear darkly shadowed. Rotating both planes by `±44.9°` around Y using `north/south`
         * faces gives identical, even diffuse lighting across both planes.
         */
        internal fun normalizeModelForItemDisplay(model: Model): Model {
            if (model.elements != null)
                return model
            val tintIndex = when (model.parent) {
                VANILLA_CROSS_MODEL -> -1
                VANILLA_TINTED_CROSS_MODEL -> 0
                else -> return model
            }

            val textures = if ("particle" in model.textures) {
                model.textures
            } else {
                model.textures + ("particle" to Model.Texture("#cross"))
            }
            val fullUv = Vector4d(0.0, 0.0, 16.0, 16.0)
            val crossFaces = mapOf(
                Model.Direction.NORTH to Model.Element.Face(uv = fullUv, texture = "#cross", tintIndex = tintIndex),
                Model.Direction.SOUTH to Model.Element.Face(uv = fullUv, texture = "#cross", tintIndex = tintIndex)
            )
            val from = Vector3d(0.8, 0.0, 8.0)
            val to = Vector3d(15.2, 16.0, 8.0)
            val origin = Vector3d(8.0, 8.0, 8.0)
            return model.copy(
                parent = null,
                textures = textures,
                ambientOcclusion = false,
                elements = listOf(
                    Model.Element(
                        from = from,
                        to = to,
                        rotation = Model.Element.Rotation(y = 44.9, origin = origin, rescale = true),
                        faces = crossFaces,
                        shadeDirectionOverride = Model.Direction.UP
                    ),
                    Model.Element(
                        from = from,
                        to = to,
                        rotation = Model.Element.Rotation(y = -44.9, origin = origin, rescale = true),
                        faces = crossFaces,
                        shadeDirectionOverride = Model.Direction.UP
                    )
                )
            )
        }

        val requests: Map<RegistryEntry.Paper<BlockType>, Triple<BlockModelLayout, ProtoBlockState, List<ProtoBlockState>>>
            field = HashMap()

        /**
         * Lazy fallback collider providers used by state-backed / shaped-backed blocks whose real
         * slots were exhausted and therefore fell back to state-stealing display entities.
         * Consumed by [VanillaBlockModelOverrideTask] during `POST_WORLD`.
         */
        val stolenFallbackProviders = ArrayList<Provider<BlockData>>()

        /**
         * Requests the generation and assignment of models for all [states] of [entry] using [layout].
         * Results will be written to [ResourceLookups.blockModel].
         */
        fun request(
            entry: RegistryEntry.Paper<BlockType>,
            layout: BlockModelLayout,
            defaultState: ProtoBlockState,
            states: List<ProtoBlockState>,
        ) {
            requests[entry] = Triple(layout, defaultState, states)
        }

        /**
         * Merges Nova's [assignedVariants] onto a vanilla [baseDef], expanding partial vanilla variant selectors
         * across [allStates] so untouched vanilla states keep rendering while never emitting overlapping selectors.
         */
        internal fun mergeBlockStateDefinition(
            baseDef: BlockStateDefinition?,
            allStates: List<Map<String, String>>,
            assignedVariants: Map<BlockStateDefinition.Variant, BlockStateDefinition.Model>
        ): BlockStateDefinition {
            val mergedVariants = LinkedHashMap<BlockStateDefinition.Variant, List<BlockStateDefinition.Model>>()

            // Preserve untouched vanilla variants for non-multipart definitions without ever emitting overlapping selectors
            if (baseDef != null && baseDef.multipart.isEmpty() && baseDef.variants.isNotEmpty()) {
                if (allStates.isNotEmpty()) {
                    for (props in allStates) {
                        val matched = baseDef.variants.entries.firstOrNull { [variant, _] ->
                            variant.properties.all { [k, v] -> props[k] == v }
                        }?.value
                        if (matched != null) {
                            mergedVariants[BlockStateDefinition.Variant(props)] = matched
                        }
                    }
                } else {
                    // Fallback when NMS possibleStates are unavailable: keep only non-overlapping base variants
                    // whose property key set matches the assigned variants so Minecraft never sees overlapping selectors.
                    val assignedKeys = assignedVariants.keys
                    val expectedPropertyKeys = assignedKeys.firstOrNull()?.properties?.keys
                    for ([variant, models] in baseDef.variants) {
                        if (expectedPropertyKeys != null && variant.properties.keys != expectedPropertyKeys)
                            continue
                        val overlaps =
                            assignedKeys.any { assigned -> variantsOverlap(variant.properties, assigned.properties) }
                        if (!overlaps) {
                            mergedVariants[variant] = models
                        }
                    }
                }
            }

            // Overlay Nova's assigned custom block models
            for ([variant, model] in assignedVariants) {
                mergedVariants[variant] = listOf(model)
            }

            return BlockStateDefinition(
                variants = mergedVariants,
                multipart = baseDef?.multipart ?: emptyList()
            )
        }

        private fun variantsOverlap(a: Map<String, String>, b: Map<String, String>): Boolean {
            for ([key, valueA] in a) {
                val valueB = b[key]
                if (valueB != null && valueA != valueB)
                    return false
            }
            return true
        }

    }

}
