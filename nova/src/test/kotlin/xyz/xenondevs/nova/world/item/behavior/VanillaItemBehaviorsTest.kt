package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation
import io.papermc.paper.registry.keys.SoundEventKeys
import kotlinx.serialization.json.Json
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.apache.commons.lang3.math.Fraction
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.registry.entries.JukeboxSongEntries
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect.ApplyStatusEffects
import xyz.xenondevs.nova.world.item.behavior.Consumable.ConsumeEffect.ClearAllStatusEffects

class VanillaItemBehaviorsTest {

    @Test
    fun `mace base fall damage bonus matches vanilla piecewise formula`() {
        val mace = Mace(
            smashFallThreshold = provider(1.5),
            heavySmashThreshold = provider(5.0),
            firstStageBlocks = provider(3.0),
            secondStageBlocks = provider(8.0),
            firstStageDamagePerBlock = provider(4.0),
            secondStageDamagePerBlock = provider(2.0),
            extraDamagePerBlock = provider(1.0),
            knockbackRadius = provider(3.5),
            knockbackPower = provider(0.7),
            resetFallDamage = provider(true),
            smashGroundSound = provider(Key.key("minecraft", "item.mace.smash_ground")),
            smashGroundHeavySound = provider(Key.key("minecraft", "item.mace.smash_ground_heavy")),
            smashAirSound = provider(Key.key("minecraft", "item.mace.smash_air"))
        )

        // At or below threshold -> 0 bonus
        assertEquals(0.0, mace.calculateBaseFallDamageBonus(0.0), 1e-6)
        assertEquals(0.0, mace.calculateBaseFallDamageBonus(1.5), 1e-6)

        // Stage 1: <= 3.0 blocks -> 4 * fallDistance
        assertEquals(8.0, mace.calculateBaseFallDamageBonus(2.0), 1e-6)
        assertEquals(12.0, mace.calculateBaseFallDamageBonus(3.0), 1e-6)

        // Stage 2: 3.0 < d <= 8.0 -> 12 + 2 * (d - 3)
        assertEquals(16.0, mace.calculateBaseFallDamageBonus(5.0), 1e-6)
        assertEquals(22.0, mace.calculateBaseFallDamageBonus(8.0), 1e-6)

        // Stage 3: > 8.0 -> 22 + 1 * (d - 8)
        assertEquals(24.0, mace.calculateBaseFallDamageBonus(10.0), 1e-6)
        assertEquals(34.0, mace.calculateBaseFallDamageBonus(20.0), 1e-6)

        assertTrue(ItemTypeTags.ENCHANTABLE_MACE in mace.tags.get())
        assertTrue(ItemTypeTags.ENCHANTABLE_WEAPON in mace.tags.get())
    }

    @Test
    fun `mace supports custom fall curve parameters`() {
        val customMace = Mace(
            smashFallThreshold = provider(2.0),
            heavySmashThreshold = provider(6.0),
            firstStageBlocks = provider(4.0),
            secondStageBlocks = provider(10.0),
            firstStageDamagePerBlock = provider(5.0),
            secondStageDamagePerBlock = provider(3.0),
            extraDamagePerBlock = provider(0.5),
            knockbackRadius = provider(5.0),
            knockbackPower = provider(1.0),
            resetFallDamage = provider(false),
            smashGroundSound = provider(null),
            smashGroundHeavySound = provider(null),
            smashAirSound = provider(null)
        )

        assertEquals(0.0, customMace.calculateBaseFallDamageBonus(2.0), 1e-6)
        assertEquals(20.0, customMace.calculateBaseFallDamageBonus(4.0), 1e-6)
        assertEquals(38.0, customMace.calculateBaseFallDamageBonus(10.0), 1e-6)
        assertEquals(43.0, customMace.calculateBaseFallDamageBonus(20.0), 1e-6)
        assertFalse(customMace.resetFallDamage)
    }

    @Test
    fun `spear kinetic condition serializes and converts to NMS condition`() {
        val cond = Spear.KineticCondition(maxDuration = 60, minSpeed = 7.5f, minRelativeSpeed = 0f)
        val json = Json.encodeToString(Spear.KineticCondition.serializer(), cond)
        val decoded = Json.decodeFromString(Spear.KineticCondition.serializer(), json)
        assertEquals(cond, decoded)

        val nmsCond = cond.toNms()
        assertEquals(60, nmsCond.maxDurationTicks())
        assertEquals(7.5f, nmsCond.minSpeed())
        assertEquals(0f, nmsCond.minRelativeSpeed())
    }

    @Test
    fun `spear registers expected spear and lunge enchantment tags`() {
        val spear = Spear(
            contactCooldown = provider(10),
            delay = provider(10),
            dismountCondition = provider(Spear.KineticCondition(60, minSpeed = 7.5f)),
            knockbackCondition = provider(Spear.KineticCondition(110, minSpeed = 5.1f)),
            damageCondition = provider(Spear.KineticCondition(175, minRelativeSpeed = 4.6f)),
            forwardMovement = provider(0.38f),
            damageMultiplier = provider(1.075f),
            kineticUseSound = provider(SoundEventKeys.ITEM_SPEAR_USE.key()),
            kineticHitSound = provider(SoundEventKeys.ITEM_SPEAR_HIT.key()),
            piercingDealsKnockback = provider(true),
            piercingDismounts = provider(false),
            piercingAttackSound = provider(SoundEventKeys.ITEM_SPEAR_ATTACK.key()),
            piercingHitSound = provider(SoundEventKeys.ITEM_SPEAR_HIT.key()),
            minReach = provider(2.0f),
            maxReach = provider(4.5f),
            minCreativeReach = provider(2.0f),
            maxCreativeReach = provider(6.5f),
            hitboxMargin = provider(0.125f),
            mobFactor = provider(0.5f),
            minimumAttackCharge = provider(1.0f),
            swingDuration = provider(19)
        )

        val tags = spear.tags.get()
        assertTrue(ItemTypeTags.SPEARS in tags)
        assertTrue(ItemTypeTags.ENCHANTABLE_LUNGE in tags)
        assertTrue(ItemTypeTags.ENCHANTABLE_MELEE_WEAPON in tags)
        assertTrue(ItemTypeTags.ENCHANTABLE_WEAPON in tags)
        assertEquals(4.5f, spear.maxReach)
        assertEquals(1.075f, spear.damageMultiplier)
        assertEquals(19, spear.swingDuration)
    }

    @Test
    fun `totem of undying default death effects match vanilla`() {
        assertEquals(2, DeathProtection.DEFAULT_EFFECTS.size)
        assertTrue(DeathProtection.DEFAULT_EFFECTS[0] is ClearAllStatusEffects)
        val apply = DeathProtection.DEFAULT_EFFECTS[1] as ApplyStatusEffects
        assertEquals(3, apply.effects.size)
        assertEquals(900, apply.effects[0].duration)
        assertEquals(1, apply.effects[0].amplifier)
        assertEquals(100, apply.effects[1].duration)
        assertEquals(1, apply.effects[1].amplifier)
        assertEquals(800, apply.effects[2].duration)
        assertEquals(0, apply.effects[2].amplifier)
    }

    @Test
    fun `spyglass, instrument, brush, fishing rod, and bundle use expected animations and tags`() {
        val dummyStack = object : ItemStack() {}

        val spyglass = Spyglass(
            useDuration = provider(1200),
            useSound = provider(SoundEventKeys.ITEM_SPYGLASS_USE.key()),
            stopUsingSound = provider(SoundEventKeys.ITEM_SPYGLASS_STOP_USING.key())
        )
        assertEquals(1200, spyglass.useDuration)
        assertEquals(
            ItemUseAnimation.SPYGLASS,
            spyglass.modifyUseAnimation(dummyStack, ItemUseAnimation.NONE)
        )

        val horn = Instrument(
            sound = provider(SoundEventKeys.ITEM_GOAT_HORN_SOUND_0.key()),
            useDuration = provider(140),
            range = provider(256.0f),
            durabilityDamage = provider(0),
            description = provider(Component.text("Ponder"))
        )
        assertEquals(140, horn.useDuration)
        assertEquals(
            ItemUseAnimation.TOOT_HORN,
            horn.modifyUseAnimation(dummyStack, ItemUseAnimation.NONE)
        )

        val brush = Brush(
            useDuration = provider(200),
            brushInterval = provider(10),
            durabilityDamage = provider(1)
        )
        assertEquals(
            ItemUseAnimation.BRUSH,
            brush.modifyUseAnimation(dummyStack, ItemUseAnimation.NONE)
        )
        assertTrue(ItemTypeTags.ENCHANTABLE_DURABILITY in brush.tags.get())

        val rod = FishingRod(
            luckBonus = provider(2),
            lureSpeedBonus = provider(20),
            castSound = provider(SoundEventKeys.ENTITY_FISHING_BOBBER_THROW.key()),
            retrieveSound = provider(SoundEventKeys.ENTITY_FISHING_BOBBER_RETRIEVE.key())
        )
        assertEquals(2, rod.luckBonus)
        assertEquals(20, rod.lureSpeedBonus)
        assertTrue(ItemTypeTags.ENCHANTABLE_FISHING in rod.tags.get())
        assertTrue(ItemTypeTags.ENCHANTABLE_DURABILITY in rod.tags.get())

        val defaultBundle = Bundle(capacity = provider(Bundle.DEFAULT_CAPACITY))
        assertEquals(
            ItemUseAnimation.BUNDLE,
            defaultBundle.modifyUseAnimation(dummyStack, ItemUseAnimation.NONE)
        )
    }

    @Test
    fun `elytra booster, jukebox playable, fertilizing, igniting, shearing, and death protection expose configured properties`() {
        val booster = ElytraBooster(
            flightDuration = provider(3),
            consume = provider(false),
            durabilityDamage = provider(2),
            breakLeads = provider(true)
        )
        assertEquals(3, booster.flightDuration)
        assertFalse(booster.consume)
        assertEquals(2, booster.durabilityDamage)
        assertTrue(booster.breakLeads)

        val disc = JukeboxPlayable(provider(JukeboxSongEntries.PIGSTEP))
        assertEquals(JukeboxSongEntries.PIGSTEP, disc.songEntry)

        val wateringCan = Fertilizing(
            consume = provider(false),
            durabilityDamage = provider(1),
            radius = provider(1),
            passes = provider(2)
        )
        assertFalse(wateringCan.consume)
        assertEquals(1, wateringCan.durabilityDamage)
        assertEquals(1, wateringCan.radius)
        assertEquals(2, wateringCan.passes)

        val fireCharge = Igniting(consume = provider(true), durabilityDamage = provider(0))
        assertTrue(fireCharge.consume)
        assertTrue(fireCharge.tags.get().isEmpty())
        val flintAndSteel = Igniting(consume = provider(false), durabilityDamage = provider(2))
        assertFalse(flintAndSteel.consume)
        assertEquals(2, flintAndSteel.durabilityDamage)
        assertTrue(ItemTypeTags.ENCHANTABLE_DURABILITY in flintAndSteel.tags.get())

        val shears = Shearing(
            durabilityDamage = provider(2),
            canShearBlocks = provider(true),
            canShearEntities = provider(false)
        )
        assertEquals(2, shears.durabilityDamage)
        assertTrue(shears.canShearBlocks)
        assertFalse(shears.canShearEntities)
        assertTrue(ItemTypeTags.ENCHANTABLE_DURABILITY in shears.tags.get())

        val defaultTotem = DeathProtection(deathEffects = provider(DeathProtection.DEFAULT_EFFECTS))
        assertTrue(defaultTotem.consume)
        assertEquals(0, defaultTotem.durabilityDamage)

        val reusableTotem = DeathProtection(
            deathEffects = provider(DeathProtection.DEFAULT_EFFECTS),
            consume = provider(false),
            durabilityDamage = provider(2)
        )
        assertFalse(reusableTotem.consume)
        assertEquals(2, reusableTotem.durabilityDamage)

        val fastTrident = Trident(chargeThreshold = provider(5))
        assertEquals(5, fastTrident.chargeThreshold)

        // Companion objects double as ItemBehaviorFactory<T> so zero-arg behaviors(Foo) stays config-driven
        val factories: List<ItemBehaviorFactory<*>> = listOf(
            Boat, Brush, Bundle, DeathProtection, ElytraBooster, Fertilizing,
            FishingRod, Igniting, Instrument, JukeboxPlayable, Mace,
            Shearing, Spear, Spyglass, Trident
        )
        assertEquals(15, factories.size)

        // Boat & ChestBoat tags and entity type resolution
        val mapleBoat = Boat(baseBoatType = provider("ACACIA_BOAT"), chest = provider(false))
        assertEquals(org.bukkit.entity.EntityType.ACACIA_BOAT, mapleBoat.resolvedEntityType)
        assertTrue(ItemTypeTags.BOATS in mapleBoat.tags.get())
        assertFalse(ItemTypeTags.CHEST_BOATS in mapleBoat.tags.get())

        val mapleChestBoat = Boat(baseBoatType = provider("ACACIA_CHEST_BOAT"), chest = provider(true))
        assertEquals(org.bukkit.entity.EntityType.ACACIA_CHEST_BOAT, mapleChestBoat.resolvedEntityType)
        assertTrue(ItemTypeTags.BOATS in mapleChestBoat.tags.get())
        assertTrue(ItemTypeTags.CHEST_BOATS in mapleChestBoat.tags.get())

        // Void Totem config properties
        val voidTotem = DeathProtection(
            deathEffects = provider(DeathProtection.DEFAULT_EFFECTS),
            protectFromVoid = provider(true),
            allowFromInventory = provider(true),
            voidTeleportOffset = provider(48.0)
        )
        assertTrue(voidTotem.protectFromVoid)
        assertTrue(voidTotem.allowFromInventory)
        assertEquals(48.0, voidTotem.voidTeleportOffset)
    }

    @Test
    fun `bundle companion and custom capacity compute expected weights and limits`() {
        val defaultBundle = Bundle(capacity = provider(Bundle.DEFAULT_CAPACITY))
        assertEquals(64, defaultBundle.capacity)
        assertTrue(defaultBundle.showCapacityLore)
        assertFalse(defaultBundle.useDurabilityBar)
        assertEquals(Fraction.ONE, defaultBundle.maxWeight())

        val largeBundle = Bundle(
            capacity = provider(256),
            showCapacityLore = provider(false),
            useDurabilityBar = provider(true),
            allowedItems = provider(ItemTypeTags.ARROWS)
        )
        assertEquals(256, largeBundle.capacity)
        assertFalse(largeBundle.showCapacityLore)
        assertTrue(largeBundle.useDurabilityBar)
        assertEquals(ItemTypeTags.ARROWS, largeBundle.allowedItems)
        assertEquals(Fraction.getFraction(4, 1), largeBundle.maxWeight())
        assertEquals(0, Bundle.computeDurabilityBarDamage(Fraction.ZERO, largeBundle.maxWeight()))
        assertEquals(750, Bundle.computeDurabilityBarDamage(Fraction.ONE, largeBundle.maxWeight()))
        assertEquals(500, Bundle.computeDurabilityBarDamage(Fraction.getFraction(2, 1), largeBundle.maxWeight()))
        assertEquals(1, Bundle.computeDurabilityBarDamage(Fraction.getFraction(4, 1), largeBundle.maxWeight()))

        // 64-stackable items (weight 1/64): 4 stacks fit in capacity 256
        val unit64 = Fraction.getFraction(1, 64)
        assertEquals(256, Bundle.computeMaxAmountToAdd(Fraction.ZERO, unit64, largeBundle.maxWeight()))
        assertEquals(192, Bundle.computeMaxAmountToAdd(Fraction.ONE, unit64, largeBundle.maxWeight()))
        assertEquals(0, Bundle.computeMaxAmountToAdd(Fraction.getFraction(4, 1), unit64, largeBundle.maxWeight()))

        // 16-stackable items (weight 1/16): 64 pearls fit in capacity 256
        val unit16 = Fraction.getFraction(1, 16)
        assertEquals(64, Bundle.computeMaxAmountToAdd(Fraction.ZERO, unit16, largeBundle.maxWeight()))

        // Unstackable items (weight 1): 4 swords fit in capacity 256
        assertEquals(4, Bundle.computeMaxAmountToAdd(Fraction.ZERO, Fraction.ONE, largeBundle.maxWeight()))
    }

    @Test
    fun `spyglass zoom math matches minecraft fov formula across zoom levels and flight`() {
        val defaultSpyglass = Spyglass(
            useDuration = provider(1200),
            useSound = provider(Key.key("minecraft", "item.spyglass.use")),
            stopUsingSound = provider(Key.key("minecraft", "item.spyglass.stop_using"))
        )
        assertTrue(defaultSpyglass.usesVanillaClientItem)
        assertEquals(null, defaultSpyglass.zoom)
        assertEquals(Spyglass.VANILLA_OVERLAY, defaultSpyglass.overlay)

        val customZoomOnly = Spyglass(
            useDuration = provider(1200),
            useSound = provider(null),
            stopUsingSound = provider(null),
            zoom = provider(15.0f),
            overlay = provider(null)
        )
        assertFalse(customZoomOnly.usesVanillaClientItem)
        assertEquals(15.0f, customZoomOnly.zoom)
        assertEquals(null, customZoomOnly.overlay)

        val customOverlayOnly = Spyglass(
            useDuration = provider(1200),
            useSound = provider(null),
            stopUsingSound = provider(null),
            overlay = provider(Key.key("novashowcase", "misc/eagle_scope"))
        )
        assertFalse(customOverlayOnly.usesVanillaClientItem)

        // Verify Minecraft's AbstractClientPlayer.getFieldOfViewModifier formula reproduces 1 / zoom
        val movementSpeed = 0.1
        for (flying in listOf(false, true)) {
            for (zoom in listOf(1.5f, 2.0f, 4.0f, 10.0f, 15.0f, 20.0f)) {
                val walkingSpeed = Spyglass.calculateZoomWalkingSpeed(movementSpeed, flying, zoom)
                assertTrue(walkingSpeed.isFinite() && walkingSpeed != 0.0f)
                val flyMult = if (flying) 1.1f else 1.0f
                val simulatedFov = flyMult * (((movementSpeed.toFloat() / walkingSpeed) + 1.0f) / 2.0f)
                assertEquals(1.0f / zoom, simulatedFov, 1e-3f, "zoom=$zoom flying=$flying")
            }
        }
    }

}
