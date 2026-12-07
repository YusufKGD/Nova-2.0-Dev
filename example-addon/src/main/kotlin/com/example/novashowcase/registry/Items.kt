package com.example.novashowcase.registry

import com.example.novashowcase.NovaShowcase
import org.bukkit.Particle
import org.bukkit.entity.LivingEntity
import org.joml.Vector3f
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage
import xyz.xenondevs.nova.registry.registryEntrySetOf
import xyz.xenondevs.nova.registry.tags.EnchantmentTags
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.data.TintSource
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.entity.projectile.ProjectileDisplay
import xyz.xenondevs.nova.world.entity.projectile.ProjectileSound
import xyz.xenondevs.nova.world.entity.projectile.ProjectileSounds
import xyz.xenondevs.nova.world.entity.projectile.ProjectileTrail
import xyz.xenondevs.nova.world.entity.projectile.ProjectileType
import xyz.xenondevs.nova.world.item.behavior.Consumable
import xyz.xenondevs.nova.world.item.behavior.Damageable
import xyz.xenondevs.nova.world.item.behavior.Enchantable
import xyz.xenondevs.nova.world.item.behavior.PlaceOnLiquid
import xyz.xenondevs.nova.world.item.behavior.Stripping
import xyz.xenondevs.nova.world.item.behavior.ThrowableProjectile
import xyz.xenondevs.nova.world.item.behavior.Tool
import xyz.xenondevs.nova.world.item.behavior.Trident
import xyz.xenondevs.nova.world.item.behavior.Weapon
import xyz.xenondevs.nova.world.item.tool.VanillaToolCategories
import xyz.xenondevs.nova.world.item.tool.VanillaToolTiers
import java.awt.Color

@Init(stage = InitStage.PRE_PACK)
object Items {

    // --- Palm Wood Block Items ---
    val PALM_PLANKS = NovaShowcase.registerItem(Blocks.PALM_PLANKS)
    val PALM_LOG = NovaShowcase.registerItem(Blocks.PALM_LOG)
    val STRIPPED_PALM_LOG = NovaShowcase.registerItem(Blocks.STRIPPED_PALM_LOG)
    val PALM_SLAB = NovaShowcase.registerItem(Blocks.PALM_SLAB)
    val PALM_FENCE_GATE = NovaShowcase.registerItem(Blocks.PALM_FENCE_GATE)
    val PALM_TRAPDOOR = NovaShowcase.registerItem(Blocks.PALM_TRAPDOOR)
    val PALM_PRESSURE_PLATE = NovaShowcase.registerItem(Blocks.PALM_PRESSURE_PLATE)
    val PALM_LEAVES = NovaShowcase.item(Blocks.PALM_LEAVES) {
        modelDefinition {
            model = model {
                model = {
                    ModelBuilder(
                        Model(
                            parent = ResourcePath(ResourceType.Model, "minecraft", "block/leaves"),
                            textures = mapOf("all" to Model.Texture("novashowcase:block/palm_leaves"))
                        )
                    )
                }
                tintSource[0] = TintSource.Constant(Color(0x48B518))
            }
        }
    }

    val PALM_SAPLING: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.inventory.ItemType> =
        NovaShowcase.item(Blocks.PALM_SAPLING) {
            modelDefinition {
                model = buildModel { createLayeredModel("block/palm_sapling") }
            }
        }

    val PALM_STAIRS = NovaShowcase.item(Blocks.PALM_STAIRS) {
        modelDefinition {
            model = buildModel { createStairsModel("block/palm_planks") }
        }
    }

    val PALM_FENCE = NovaShowcase.item(Blocks.PALM_FENCE) {
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/fence_inventory"),
                        textures = mapOf("texture" to Model.Texture("novashowcase:block/palm_planks"))
                    )
                )
            }
        }
    }

    val PALM_DOOR = NovaShowcase.item(Blocks.PALM_DOOR) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/palm_door") }
        }
    }

    val PALM_BUTTON = NovaShowcase.item(Blocks.PALM_BUTTON) {
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/button_inventory"),
                        textures = mapOf("texture" to Model.Texture("novashowcase:block/palm_planks"))
                    )
                )
            }
        }
    }

    // --- Stone, Ore, Crystal, Pane, Lantern & Soil Items ---
    val TOPAZ_ORE = NovaShowcase.registerItem(Blocks.TOPAZ_ORE)
    val DEEPSLATE_TOPAZ_ORE = NovaShowcase.registerItem(Blocks.DEEPSLATE_TOPAZ_ORE)
    val BLACK_SAND = NovaShowcase.registerItem(Blocks.BLACK_SAND)
    val BLACK_SANDSTONE = NovaShowcase.registerItem(Blocks.BLACK_SANDSTONE)
    val ROSE_QUARTZ_BLOCK = NovaShowcase.registerItem(Blocks.ROSE_QUARTZ_BLOCK)
    val SPHALERITE_LAMP = NovaShowcase.registerItem(Blocks.SPHALERITE_LAMP)
    val ORIGIN_GRASS = NovaShowcase.registerItem(Blocks.ORIGIN_GRASS)

    val BLACK_SANDSTONE_WALL = NovaShowcase.item(Blocks.BLACK_SANDSTONE_WALL) {
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/wall_inventory"),
                        textures = mapOf("wall" to Model.Texture("novashowcase:block/black_sandstone"))
                    )
                )
            }
        }
    }

    val ROSE_QUARTZ_CLUSTER = NovaShowcase.item(Blocks.ROSE_QUARTZ_CLUSTER) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/rose_quartz_chunk") }
        }
    }

    val REDWOOD_PANE = NovaShowcase.item(Blocks.REDWOOD_PANE) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/redwood_planks") }
        }
    }

    val GLOWING_LANTERN = NovaShowcase.item(Blocks.GLOWING_LANTERN) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/blackstone_bulb") }
        }
    }

    // --- Materials, Tools, Custom Trident & Throwable Projectile (Untouched!) ---
    val TOPAZ = NovaShowcase.item("topaz") {
        modelDefinition {
            model = buildModel { createLayeredModel("item/topaz") }
        }
    }

    val TOPAZ_SWORD = NovaShowcase.item("topaz_sword") {
        maxStackSize(1)
        behaviors(
            Weapon(attackDamage = 7.5, attackSpeed = 1.6, canSweepAttack = true),
            Tool(toolTier = VanillaToolTiers.DIAMOND, toolCategories = setOf(VanillaToolCategories.SWORD)),
            Damageable(maxDurability = 1200, repairIngredient = registryEntrySetOf(TOPAZ)),
            Enchantable(enchantmentValue = 16, supportedEnchantments = EnchantmentTags.IN_ENCHANTING_TABLE)
        )
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "item/handheld"),
                        textures = mapOf("layer0" to Model.Texture("novashowcase:item/topaz_sword"))
                    )
                )
            }
        }
    }

    val TOPAZ_PICKAXE = NovaShowcase.item("topaz_pickaxe") {
        maxStackSize(1)
        behaviors(
            Weapon(attackDamage = 5.0, attackSpeed = 1.2),
            Tool(
                toolTier = VanillaToolTiers.DIAMOND,
                toolCategories = setOf(VanillaToolCategories.PICKAXE),
                breakSpeed = 8.5f
            ),
            Damageable(maxDurability = 1200, repairIngredient = registryEntrySetOf(TOPAZ)),
            Enchantable(enchantmentValue = 16, supportedEnchantments = EnchantmentTags.IN_ENCHANTING_TABLE)
        )
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "item/handheld"),
                        textures = mapOf("layer0" to Model.Texture("novashowcase:item/topaz_pickaxe"))
                    )
                )
            }
        }
    }

    val TOPAZ_AXE = NovaShowcase.item("topaz_axe") {
        maxStackSize(1)
        behaviors(
            Weapon(attackDamage = 9.0, attackSpeed = 1.0),
            Tool(
                toolTier = VanillaToolTiers.DIAMOND,
                toolCategories = setOf(VanillaToolCategories.AXE),
                breakSpeed = 8.5f
            ),
            Stripping,
            Damageable(maxDurability = 1200, repairIngredient = registryEntrySetOf(TOPAZ)),
            Enchantable(enchantmentValue = 16, supportedEnchantments = EnchantmentTags.IN_ENCHANTING_TABLE)
        )
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "item/handheld"),
                        textures = mapOf("layer0" to Model.Texture("novashowcase:item/topaz_axe"))
                    )
                )
            }
        }
    }

    val TOPAZ_TRIDENT = NovaShowcase.item("topaz_trident") {
        maxStackSize(1)
        behaviors(
            Weapon(attackDamage = 9.0, attackSpeed = 1.1),
            Damageable(maxDurability = 500, repairIngredient = registryEntrySetOf(TOPAZ)),
            Enchantable(enchantmentValue = 15, supportedEnchantments = EnchantmentTags.IN_ENCHANTING_TABLE),
            Trident {
                display = ProjectileDisplay.trident(scale = Vector3f(2.0f, 2.0f, 2.0f))
                sounds = ProjectileSounds(
                    returnSound = ProjectileSound("minecraft:item.trident.return")
                )
                trail = ProjectileTrail(
                    particle = Particle.ELECTRIC_SPARK,
                    count = 1,
                    intervalTicks = 1
                )
                events {
                    onHitEntity { _, target, _ ->
                        target.world.spawnParticle(
                            Particle.CRIT,
                            target.location.add(0.0, 1.0, 0.0),
                            10, 0.25, 0.25, 0.25, 0.05
                        )
                    }
                    onReturn { custom ->
                        custom.entity.world.spawnParticle(
                            Particle.ENCHANT,
                            custom.entity.location,
                            12, 0.2, 0.2, 0.2, 0.1
                        )
                    }
                }
            }
        )
        modelDefinition {
            model = tridentModel(
                inventoryModel = { createLayeredModel("item/topaz_trident") },
                inHandModel = { getModel("novashowcase:item/topaz_trident_in_hand") },
                throwingModel = { getModel("novashowcase:item/topaz_trident_throwing") }
            )
        }
    }

    val THROWING_PEBBLE = NovaShowcase.item("throwing_pebble") {
        maxStackSize(16)
        behaviors(
            ThrowableProjectile(
                projectileType = ProjectileType.SNOWBALL,
                baseSpeed = 1.65,
                consume = true,
                cooldownTicks = 8
            ) {
                display = ProjectileDisplay(
                    scale = Vector3f(0.6f, 0.6f, 0.6f)
                )
                sounds = ProjectileSounds(
                    launchSound = ProjectileSound("minecraft:entity.snowball.throw", volume = 0.7f, pitch = 0.8f),
                    hitEntitySound = ProjectileSound("minecraft:block.stone.hit", volume = 1.0f, pitch = 1.1f),
                    hitBlockSound = ProjectileSound("minecraft:block.stone.break", volume = 0.8f, pitch = 1.2f)
                )
                trail = ProjectileTrail(Particle.CRIT, count = 1, intervalTicks = 2)
                events {
                    onHitEntity { custom, target, _ ->
                        val living = target as? LivingEntity ?: return@onHitEntity
                        val shooter = custom.entity.shooter as? LivingEntity
                        living.damage(3.0, shooter)
                        living.world.spawnParticle(Particle.CRIT, custom.entity.location, 6, 0.15, 0.15, 0.15, 0.05)
                    }
                    onHitBlock { custom, _, _, _ ->
                        custom.entity.world.spawnParticle(
                            Particle.SMOKE,
                            custom.entity.location,
                            4,
                            0.1,
                            0.1,
                            0.1,
                            0.02
                        )
                    }
                }
            }
        )
        modelDefinition {
            model = buildModel { createLayeredModel("item/pebble") }
        }
    }

    // --- Plant, Crop & Water Plant Items (Biomes O' Plenty & Flora) ---
    val GLOWFLOWER = NovaShowcase.item(Blocks.GLOWFLOWER) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/glowflower") }
        }
    }

    val ORANGE_COSMOS = NovaShowcase.item(Blocks.ORANGE_COSMOS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/orange_cosmos") }
        }
    }

    val BLUE_HYDRANGEA = NovaShowcase.item(Blocks.BLUE_HYDRANGEA) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/blue_hydrangea_top") }
        }
    }

    val ICY_IRIS = NovaShowcase.item(Blocks.ICY_IRIS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/icy_iris_top") }
        }
    }

    val PINEAPPLE = NovaShowcase.item(Blocks.PINEAPPLE_CROP, "pineapple") {
        behaviors(Consumable(nutrition = 4, saturation = 3.0f))
        modelDefinition {
            model = buildModel { createLayeredModel("item/pineapple") }
        }
    }

    val STRAWBERRY: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.inventory.ItemType> =
        NovaShowcase.item(Blocks.STRAWBERRY_BUSH, "strawberry") {
            behaviors(Consumable(nutrition = 3, saturation = 2.4f))
            modelDefinition {
                model = buildModel { createLayeredModel("item/strawberry") }
            }
        }

    val WATERGRASS = NovaShowcase.item(Blocks.WATERGRASS) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/watergrass") }
        }
    }

    val TALL_WATERGRASS = NovaShowcase.item(Blocks.TALL_WATERGRASS) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/watergrass") }
        }
    }

    val WATERLILY = NovaShowcase.item(Blocks.WATERLILY) {
        behaviors(PlaceOnLiquid(Blocks.WATERLILY, onWater = true, onLava = false))
        modelDefinition {
            model = buildModel { createLayeredModel("item/waterlily") }
        }
    }

    val BURNING_LOTUS = NovaShowcase.item(Blocks.BURNING_LOTUS) {
        behaviors(PlaceOnLiquid(Blocks.BURNING_LOTUS, onWater = false, onLava = true))
        modelDefinition {
            model = buildModel { createLayeredModel("block/burning_blossom") }
        }
    }

    val CATTAIL_REED = NovaShowcase.item(Blocks.CATTAIL_REED) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/cattail") }
        }
    }

    val TINY_DESERT_CACTUS = NovaShowcase.item(Blocks.TINY_DESERT_CACTUS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/tiny_cactus") }
        }
    }

    val SEA_OATS_KELP = NovaShowcase.item(Blocks.SEA_OATS_KELP) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/sea_oats") }
        }
    }

    val LUMALOOP_VINE = NovaShowcase.item(Blocks.LUMALOOP_VINE) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/lumaloop_lit") }
        }
    }

    val SPANISH_MOSS = NovaShowcase.item(Blocks.SPANISH_MOSS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/spanish_moss") }
        }
    }

    val BARNACLES = NovaShowcase.item(Blocks.BARNACLES) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/barnacles") }
        }
    }

    val CLOVER_PATCH = NovaShowcase.item(Blocks.CLOVER_PATCH) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/clover") }
        }
    }

    // --- Real Block-Based Seating ---
    val WOODEN_CHAIR = NovaShowcase.item(Blocks.WOODEN_CHAIR) {
        modelDefinition {
            model = buildModel { getModel("novashowcase:block/wooden_chair") }
        }
    }

    val COZY_SOFA = NovaShowcase.item(Blocks.COZY_SOFA) {
        modelDefinition {
            model = buildModel { getModel("novashowcase:block/sofa") }
        }
    }

}
