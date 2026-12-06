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

@Init(stage = InitStage.PRE_PACK)
object Items {
    
    // --- Block Items ---
    val PALM_PLANKS = NovaShowcase.registerItem(Blocks.PALM_PLANKS)
    val PALM_LOG = NovaShowcase.registerItem(Blocks.PALM_LOG)
    val STRIPPED_PALM_LOG = NovaShowcase.registerItem(Blocks.STRIPPED_PALM_LOG)
    val PALM_SLAB = NovaShowcase.registerItem(Blocks.PALM_SLAB)
    val PALM_FENCE_GATE = NovaShowcase.registerItem(Blocks.PALM_FENCE_GATE)
    val PALM_TRAPDOOR = NovaShowcase.registerItem(Blocks.PALM_TRAPDOOR)
    val PALM_PRESSURE_PLATE = NovaShowcase.registerItem(Blocks.PALM_PRESSURE_PLATE)
    val TOPAZ_ORE = NovaShowcase.registerItem(Blocks.TOPAZ_ORE)
    val DEEPSLATE_TOPAZ_ORE = NovaShowcase.registerItem(Blocks.DEEPSLATE_TOPAZ_ORE)
    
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
    
    val DEEPSLATE_TOPAZ_WALL = NovaShowcase.item(Blocks.DEEPSLATE_TOPAZ_WALL) {
        modelDefinition {
            model = buildModel {
                ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/wall_inventory"),
                        textures = mapOf("wall" to Model.Texture("novashowcase:block/deepslate_topaz_ore"))
                    )
                )
            }
        }
    }
    
    // --- Materials & Tools ---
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
    
    // --- Custom Trident (Native ThrownTrident + ItemDisplay Wire Rewrite + Loyalty/Riptide/Channeling/Impaling) ---
    val TOPAZ_TRIDENT = NovaShowcase.item("topaz_trident") {
        maxStackSize(1)
        behaviors(
            Weapon(attackDamage = 9.0, attackSpeed = 1.1),
            Damageable(maxDurability = 500, repairIngredient = registryEntrySetOf(TOPAZ)),
            Enchantable(enchantmentValue = 15, supportedEnchantments = EnchantmentTags.IN_ENCHANTING_TABLE),
            Trident {
                // topaz_trident_in_hand.json is authored at 0.5x scale (matching its thirdperson_righthand [2, 2, 2]),
                // so scale = 2.0 matches vanilla thrown trident size 1:1. Physics default to exact vanilla trident values.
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
    
    // --- Custom Throwable Projectile (General-Purpose Projectile Engine) ---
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
                        custom.entity.world.spawnParticle(Particle.SMOKE, custom.entity.location, 4, 0.1, 0.1, 0.1, 0.02)
                    }
                }
            }
        )
        modelDefinition {
            model = buildModel { createLayeredModel("item/pebble") }
        }
    }
    
    // --- Custom Axe (Tests Strippable custom axe detection) ---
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
    
    // --- Palm Tree Items ---
    val PALM_LEAVES = NovaShowcase.registerItem(Blocks.PALM_LEAVES)
    val PALM_SAPLING: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.inventory.ItemType> = NovaShowcase.item(Blocks.PALM_SAPLING) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/palm_sapling") }
        }
    }
    
    // --- Plant, Crop & Water Plant Items ---
    val FAIRY_FLOWER = NovaShowcase.item(Blocks.FAIRY_FLOWER) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/fairy_flower") }
        }
    }
    
    val TALL_FAIRY_FLOWER = NovaShowcase.item(Blocks.TALL_FAIRY_FLOWER) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/fairy_flower_4") }
        }
    }
    
    val MARSH_SEAGRASS = NovaShowcase.item(Blocks.MARSH_SEAGRASS) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/reed") }
        }
    }
    
    val TALL_MARSH_SEAGRASS = NovaShowcase.item(Blocks.TALL_MARSH_SEAGRASS) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/reed") }
        }
    }
    
    val WATER_LOTUS = NovaShowcase.item(Blocks.WATER_LOTUS) {
        behaviors(PlaceOnLiquid(Blocks.WATER_LOTUS, onWater = true, onLava = false))
        modelDefinition {
            model = buildModel { createLayeredModel("block/fairy_flower_3") }
        }
    }
    
    val MAGMA_LOTUS = NovaShowcase.item(Blocks.MAGMA_LOTUS) {
        behaviors(PlaceOnLiquid(Blocks.MAGMA_LOTUS, onWater = false, onLava = true))
        modelDefinition {
            model = buildModel { createLayeredModel("item/magma_fruit") }
        }
    }
    
    val MARSH_REED = NovaShowcase.item(Blocks.MARSH_REED) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/reed") }
        }
    }
    
    val FLAME_CANE = NovaShowcase.item(Blocks.FLAME_CANE) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/flame_cane") }
        }
    }
    
    val GLOW_KELP = NovaShowcase.item(Blocks.GLOW_KELP) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/reed") }
        }
    }
    
    val GLOW_VINE = NovaShowcase.item(Blocks.GLOW_VINE) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/flame_cane") }
        }
    }
    
    val HAMI_MELON = NovaShowcase.registerItem(Blocks.HAMI_MELON)
    
    val HAMI_MELON_SEEDS = NovaShowcase.item(Blocks.HAMI_MELON_STEM, "hami_melon_seeds") {
        modelDefinition {
            model = buildModel { createLayeredModel("item/hami_melon_seeds") }
        }
    }
    
    val HAMI_MELON_SLICE = NovaShowcase.item("hami_melon_slice") {
        behaviors(Consumable(nutrition = 3, saturation = 2.4f))
        modelDefinition {
            model = buildModel { createLayeredModel("item/hami_melon_slice") }
        }
    }
    
    val ENDER_PEARL_FLOWER_SEEDS = NovaShowcase.item(Blocks.ENDER_PEARL_FLOWER, "ender_pearl_flower_seeds") {
        modelDefinition {
            model = buildModel { createLayeredModel("item/ender_pearl_flower_seeds") }
        }
    }
    
    val MAGMA_FRUIT: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.inventory.ItemType> = NovaShowcase.item(Blocks.MAGMA_BUSH, "magma_fruit") {
        behaviors(Consumable(nutrition = 4, saturation = 3.2f))
        modelDefinition {
            model = buildModel { createLayeredModel("item/magma_fruit") }
        }
    }
    
    val FAIRY_MOSS = NovaShowcase.item(Blocks.FAIRY_MOSS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/fairy_flower_3") }
        }
    }
    
    val HANGING_FLAME_MOSS = NovaShowcase.item(Blocks.HANGING_FLAME_MOSS) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/flame_cane_2") }
        }
    }
    
    // --- Stackable, Solidifiable, Toggleable, Directional & Real Block-Based Seating ---
    val GROUND_PEBBLE = NovaShowcase.item(Blocks.GROUND_PEBBLE) {
        modelDefinition {
            model = buildModel { createLayeredModel("item/pebble") }
        }
    }
    
    val WILD_MUSHROOM = NovaShowcase.item(Blocks.WILD_MUSHROOM) {
        modelDefinition {
            model = buildModel { getModel("novashowcase:block/small_mushroom") }
        }
    }
    
    val GUNPOWDER_BLOCK = NovaShowcase.registerItem(Blocks.GUNPOWDER_BLOCK)
    val SOLID_GUNPOWDER_BLOCK = NovaShowcase.registerItem(Blocks.SOLID_GUNPOWDER_BLOCK)
    
    val TABLE_LAMP = NovaShowcase.item(Blocks.TABLE_LAMP) {
        modelDefinition {
            model = buildModel { getModel("novashowcase:block/table_lamp") }
        }
    }
    
    val CHINESE_LANTERN = NovaShowcase.registerItem(Blocks.CHINESE_LANTERN)
    val COPPER_COIL = NovaShowcase.registerItem(Blocks.COPPER_COIL)
    
    val AMETHYST_TORCH = NovaShowcase.item(Blocks.AMETHYST_TORCH) {
        modelDefinition {
            model = buildModel { createLayeredModel("block/amethyst_torch") }
        }
    }
    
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
