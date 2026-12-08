package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Axis
import org.bukkit.DyeColor
import org.bukkit.TreeType
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Door as BukkitDoor
import org.bukkit.block.data.type.Slab as BukkitSlab
import org.bukkit.block.data.type.Wall as BukkitWall
import org.bukkit.block.sign.Side
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.entries.ItemTypeEntries
import xyz.xenondevs.nova.world.block.tileentity.SignTileEntity
import xyz.xenondevs.nova.world.item.behavior.PlaceOnLiquid
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.ShapedBackingPool
import kotlin.random.Random

class VanillaBlockBehaviorsTest {

    @Test
    fun `slab placement type follows vanilla click face and click Y rules`() {
        assertEquals(BukkitSlab.Type.BOTTOM, Slab.computePlacementType(BlockFace.UP, 64.9, 64))
        assertEquals(BukkitSlab.Type.TOP, Slab.computePlacementType(BlockFace.DOWN, 64.1, 64))
        assertEquals(BukkitSlab.Type.BOTTOM, Slab.computePlacementType(BlockFace.NORTH, 64.5, 64))
        assertEquals(BukkitSlab.Type.TOP, Slab.computePlacementType(BlockFace.NORTH, 64.51, 64))
    }

    @Test
    fun `slab double merge rules match vanilla SlabBlock canBeReplaced`() {
        // Clicking UP on a bottom slab merges
        assertTrue(Slab.canMergeIntoDouble(BukkitSlab.Type.BOTTOM, BlockFace.UP, 64.5, 64))
        // Clicking DOWN on a bottom slab does not merge
        assertFalse(Slab.canMergeIntoDouble(BukkitSlab.Type.BOTTOM, BlockFace.DOWN, 64.0, 64))
        // Clicking upper half of horizontal face of bottom slab merges; lower half does not
        assertTrue(Slab.canMergeIntoDouble(BukkitSlab.Type.BOTTOM, BlockFace.EAST, 64.75, 64))
        assertFalse(Slab.canMergeIntoDouble(BukkitSlab.Type.BOTTOM, BlockFace.EAST, 64.25, 64))

        // Clicking DOWN on a top slab merges
        assertTrue(Slab.canMergeIntoDouble(BukkitSlab.Type.TOP, BlockFace.DOWN, 64.5, 64))
        assertFalse(Slab.canMergeIntoDouble(BukkitSlab.Type.TOP, BlockFace.UP, 65.0, 64))
        // Clicking lower half of horizontal face of top slab merges; upper half does not
        assertTrue(Slab.canMergeIntoDouble(BukkitSlab.Type.TOP, BlockFace.WEST, 64.25, 64))
        assertFalse(Slab.canMergeIntoDouble(BukkitSlab.Type.TOP, BlockFace.WEST, 64.75, 64))

        // Double slabs never merge
        assertFalse(Slab.canMergeIntoDouble(BukkitSlab.Type.DOUBLE, BlockFace.UP, 64.5, 64))
    }

    @Test
    fun `wall center post lowers only for straight uncovered walls`() {
        // Straight N-S wall without overhead post or coverage -> no center post
        assertFalse(
            Wall.shouldRaisePost(
                north = BukkitWall.Height.LOW,
                east = BukkitWall.Height.NONE,
                south = BukkitWall.Height.LOW,
                west = BukkitWall.Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // Straight E-W wall with overhead wall post -> raises post
        assertTrue(
            Wall.shouldRaisePost(
                north = BukkitWall.Height.NONE,
                east = BukkitWall.Height.TALL,
                south = BukkitWall.Height.NONE,
                west = BukkitWall.Height.TALL,
                aboveIsWallWithPost = true,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // Corner N-E wall -> always raises post
        assertTrue(
            Wall.shouldRaisePost(
                north = BukkitWall.Height.LOW,
                east = BukkitWall.Height.LOW,
                south = BukkitWall.Height.NONE,
                west = BukkitWall.Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
        // Standalone wall -> raises post
        assertTrue(
            Wall.shouldRaisePost(
                north = BukkitWall.Height.NONE,
                east = BukkitWall.Height.NONE,
                south = BukkitWall.Height.NONE,
                west = BukkitWall.Height.NONE,
                aboveIsWallWithPost = false,
                aboveCoversPost = false,
                aboveIsWallPostOverride = false
            )
        )
    }

    @Test
    fun `fence gate connects perpendicularly to fences and walls`() {
        // Gate facing NORTH/SOUTH spans East-West, so it connects to EAST and WEST
        assertTrue(FenceGate.connectsToDirection(BlockFace.NORTH, BlockFace.EAST))
        assertTrue(FenceGate.connectsToDirection(BlockFace.NORTH, BlockFace.WEST))
        assertFalse(FenceGate.connectsToDirection(BlockFace.NORTH, BlockFace.NORTH))
        assertFalse(FenceGate.connectsToDirection(BlockFace.NORTH, BlockFace.SOUTH))

        // Gate facing EAST/WEST spans North-South, so it connects to NORTH and SOUTH
        assertTrue(FenceGate.connectsToDirection(BlockFace.EAST, BlockFace.NORTH))
        assertTrue(FenceGate.connectsToDirection(BlockFace.EAST, BlockFace.SOUTH))
        assertFalse(FenceGate.connectsToDirection(BlockFace.EAST, BlockFace.EAST))
        assertFalse(FenceGate.connectsToDirection(BlockFace.EAST, BlockFace.WEST))
    }

    @Test
    fun `door hinge respects solid bias, adjacent double doors, and click quadrant`() {
        // Solid wall on right side -> RIGHT hinge
        assertEquals(
            BukkitDoor.Hinge.RIGHT,
            Door.computeHinge(BlockFace.NORTH, solidBias = 1, leftIsDoor = false, rightIsDoor = false, 0.2, 0.5)
        )
        // Solid wall on left side -> LEFT hinge
        assertEquals(
            BukkitDoor.Hinge.LEFT,
            Door.computeHinge(BlockFace.NORTH, solidBias = -1, leftIsDoor = false, rightIsDoor = false, 0.8, 0.5)
        )
        // Adjacent door on left -> RIGHT hinge (double door)
        assertEquals(
            BukkitDoor.Hinge.RIGHT,
            Door.computeHinge(BlockFace.NORTH, solidBias = 0, leftIsDoor = true, rightIsDoor = false, 0.2, 0.5)
        )
        // Adjacent door on right -> LEFT hinge (double door)
        assertEquals(
            BukkitDoor.Hinge.LEFT,
            Door.computeHinge(BlockFace.NORTH, solidBias = 0, leftIsDoor = false, rightIsDoor = true, 0.8, 0.5)
        )
        // Neutral surroundings facing NORTH (stepZ = -1): clicking right half (x > 0.5) -> RIGHT, left half -> LEFT
        assertEquals(
            BukkitDoor.Hinge.RIGHT,
            Door.computeHinge(BlockFace.NORTH, solidBias = 0, leftIsDoor = false, rightIsDoor = false, 0.75, 0.5)
        )
        assertEquals(
            BukkitDoor.Hinge.LEFT,
            Door.computeHinge(BlockFace.NORTH, solidBias = 0, leftIsDoor = false, rightIsDoor = false, 0.25, 0.5)
        )
        // Facing SOUTH (stepZ = +1): clicking left X (x < 0.5) -> RIGHT
        assertEquals(
            BukkitDoor.Hinge.RIGHT,
            Door.computeHinge(BlockFace.SOUTH, solidBias = 0, leftIsDoor = false, rightIsDoor = false, 0.25, 0.5)
        )
    }

    @Test
    fun `trapdoor placement selects face and half like vanilla`() {
        // Clicking horizontal face (not replacing): faces clicked face, half from click Y
        assertEquals(
            BlockFace.EAST to Bisected.Half.TOP,
            Trapdoor.computePlacement(BlockFace.EAST, 64.8, 64, false, BlockFace.NORTH)
        )
        assertEquals(
            BlockFace.EAST to Bisected.Half.BOTTOM,
            Trapdoor.computePlacement(BlockFace.EAST, 64.2, 64, false, BlockFace.NORTH)
        )
        // Clicking UP: faces opposite of player, bottom half
        assertEquals(
            BlockFace.SOUTH to Bisected.Half.BOTTOM,
            Trapdoor.computePlacement(BlockFace.UP, 64.0, 64, false, BlockFace.NORTH)
        )
        // Clicking DOWN: faces opposite of player, top half
        assertEquals(
            BlockFace.SOUTH to Bisected.Half.TOP,
            Trapdoor.computePlacement(BlockFace.DOWN, 64.0, 64, false, BlockFace.NORTH)
        )
    }

    @Test
    fun `face attached computes connected direction and clicked face state`() {
        assertEquals(
            BlockFace.UP,
            FaceAttached.getConnectedDirection(FaceAttachable.AttachedFace.FLOOR, BlockFace.EAST)
        )
        assertEquals(
            BlockFace.DOWN,
            FaceAttached.getConnectedDirection(FaceAttachable.AttachedFace.CEILING, BlockFace.EAST)
        )
        assertEquals(
            BlockFace.EAST,
            FaceAttached.getConnectedDirection(FaceAttachable.AttachedFace.WALL, BlockFace.EAST)
        )

        assertEquals(
            FaceAttachable.AttachedFace.FLOOR to BlockFace.SOUTH,
            FaceAttached.stateForClickedFace(BlockFace.UP, BlockFace.SOUTH)
        )
        assertEquals(
            FaceAttachable.AttachedFace.CEILING to BlockFace.SOUTH,
            FaceAttached.stateForClickedFace(BlockFace.DOWN, BlockFace.SOUTH)
        )
        assertEquals(
            FaceAttachable.AttachedFace.WALL to BlockFace.WEST,
            FaceAttached.stateForClickedFace(BlockFace.WEST, BlockFace.SOUTH)
        )
    }

    @Test
    fun `button and pressure plate emit vanilla redstone signal strengths`() {
        assertEquals(0, Button.computeSignal(false))
        assertEquals(15, Button.computeSignal(true))
        assertEquals(15, Button.computeDirectSignal(true, BlockFace.UP, BlockFace.UP))
        assertEquals(0, Button.computeDirectSignal(true, BlockFace.UP, BlockFace.NORTH))
        assertEquals(0, Button.computeDirectSignal(false, BlockFace.UP, BlockFace.UP))

        assertEquals(0, PressurePlate.computeSignal(false))
        assertEquals(15, PressurePlate.computeSignal(true))
        assertEquals(15, PressurePlate.computeDirectSignal(true, BlockFace.UP))
        assertEquals(0, PressurePlate.computeDirectSignal(true, BlockFace.DOWN))
        assertEquals(0, PressurePlate.computeDirectSignal(false, BlockFace.UP))
    }

    @Test
    fun `pillar computes axis from clicked face`() {
        assertEquals(Axis.Y, Pillar.computeAxis(BlockFace.UP))
        assertEquals(Axis.Y, Pillar.computeAxis(BlockFace.DOWN))
        assertEquals(Axis.X, Pillar.computeAxis(BlockFace.EAST))
        assertEquals(Axis.X, Pillar.computeAxis(BlockFace.WEST))
        assertEquals(Axis.Z, Pillar.computeAxis(BlockFace.NORTH))
        assertEquals(Axis.Z, Pillar.computeAxis(BlockFace.SOUTH))
        assertEquals(Axis.Y, Pillar.computeAxis(null))
    }

    @Test
    fun `ladder prioritizes horizontal clicked face then opposite player facing`() {
        val fromEastWall = Ladder.candidateFacings(BlockFace.EAST, BlockFace.NORTH)
        assertEquals(BlockFace.EAST, fromEastWall[0])
        assertEquals(BlockFace.SOUTH, fromEastWall[1])

        val fromTopClick = Ladder.candidateFacings(BlockFace.UP, BlockFace.WEST)
        assertEquals(BlockFace.EAST, fromTopClick[0])
    }

    @Test
    fun `all collider factories are bootstrap-safe and do not touch Bukkit block registry eagerly`() {
        // Calling these in plain JUnit (without Bukkit/NMS bootstrap) verifies no eager BlockType access occurs
        Stairs.collider()
        Slab.collider()
        Fence.collider()
        Wall.collider()
        FenceGate.collider()
        Door.collider()
        Trapdoor.collider()
        Button.collider()
        PressurePlate.collider()
        Ladder.collider()
        Bush.collider()
        Crop.collider()
        Sapling.collider()
        Leaves.collider()
        Pane.collider()
        Lantern.collider()
        Carpet.collider()
        DoublePlant.collider()
        Strippable(BlockTypeEntries.STRIPPED_OAK_LOG)
        Strippable(
            BlockTypeEntries.STRIPPED_OAK_LOG,
            preserveProperties = false,
            damageTool = 0,
            fireChangeEvent = false
        )
        Sapling.ofTreeType(TreeType.JUNGLE)
        Sapling.ofCustomTree(eventTreeType = TreeType.JUNGLE) { true }
        Leaves.withDrops(sapling = ItemTypeEntries.OAK_SAPLING, extraDrop = ItemTypeEntries.APPLE)
        Pane(connectToVanillaPanes = true, connectToWalls = false, connectToCustomPanes = true)
        Crop(fireGrowEvent = true)
        assertNotNull(Slab.isDouble)
        RedstoneLamp()
        // New plant & general block behaviors
        MultiHighBlock(height = 3)
        WaterPlant.collider()
        DoubleWaterPlant.collider()
        FloatingPlant.collider()
        NearLiquid(onWater = true, onLava = true)
        VerticalCrop.collider()
        GrowingPlantHead(bodyBlock = BlockTypeEntries.KELP_PLANT, direction = BlockFace.UP, underwaterOnly = true)
        GrowingPlantBody(headBlock = BlockTypeEntries.KELP, direction = BlockFace.UP, underwaterOnly = true)
        GrowingPlantHead.collider()
        GrowingPlantBody.collider()
        Stem(fruitBlock = BlockTypeEntries.MELON, attachedStemBlock = BlockTypeEntries.ATTACHED_MELON_STEM)
        AttachedStem(fruitBlock = BlockTypeEntries.MELON, stemBlock = BlockTypeEntries.MELON_STEM)
        Stem.collider()
        AttachedStem.collider()
        BerryBush { _, _ -> emptyList() }
        BerryBush.collider()
        Multiface.collider()
        Hanging.collider()
        DirectionalAttached.collider()
        Stackable.collider()
        SpreadingSoil()
        Budding(listOf(BlockTypeEntries.SMALL_AMETHYST_BUD, BlockTypeEntries.AMETHYST_CLUSTER))
        LiquidSolidifiable(BlockTypeEntries.STONE)
        AgeableTransform(BlockTypeEntries.OXIDIZED_COPPER)
        Toggleable(canToggleWithHand = true, toggleWithRedstone = true)
        Bouncy(bounceStrength = 0.8)
        ExperienceDrops(3..7)
        Sittable(seatHeight = 0.5)
        Sofa.collider()
        Sign.collider()
        HangingSign.collider()
        Shelf.collider()
        PlaceOnLiquid(BlockTypeEntries.LILY_PAD, onWater = true, onLava = true)
    }

    @Test
    fun `waterloggable and plant behaviors provide default fluid flow modes`() {
        assertNotNull(Stairs.defaultFluidFlowMode)
        assertNotNull(Slab.defaultFluidFlowMode)
        assertNotNull(Fence.defaultFluidFlowMode)
        assertNotNull(Wall.defaultFluidFlowMode)
        assertNotNull(Trapdoor.defaultFluidFlowMode)
        assertNotNull(Ladder.defaultFluidFlowMode)
        assertNotNull(Leaves.defaultFluidFlowMode)
        assertNotNull(Pane.defaultFluidFlowMode)
        assertNotNull(Lantern.defaultFluidFlowMode)
        assertNotNull(Bush.defaultFluidFlowMode)
        assertNotNull(Crop.defaultFluidFlowMode)
        assertNotNull(DoublePlant.defaultFluidFlowMode)
        assertNull(Door.defaultFluidFlowMode)
        assertNull(FenceGate.defaultFluidFlowMode)
        assertNull(Button.defaultFluidFlowMode)
        assertNull(PressurePlate.defaultFluidFlowMode)
        assertNull(Carpet.defaultFluidFlowMode)
        assertNull(RedstoneLamp.defaultFluidFlowMode)
    }

    @Test
    fun `crop growth speed follows vanilla moisture and crowding math`() {
        // Hydrated farmland center alone: 1.0 + 3.0 = 4.0
        assertEquals(4.0, Crop.computeGrowthSpeedFromInputs(true, true, 0, 0, false))
        // Dry farmland center alone: 1.0 + 1.0 = 2.0
        assertEquals(2.0, Crop.computeGrowthSpeedFromInputs(false, true, 0, 0, false))
        // Full 3x3 hydrated farmland without crowding: 1.0 + 3.0 + 8 * 0.75 = 10.0
        assertEquals(10.0, Crop.computeGrowthSpeedFromInputs(true, true, 0, 8, false))
        // Crowded penalty halves growth speed
        assertEquals(5.0, Crop.computeGrowthSpeedFromInputs(true, true, 0, 8, true))
    }

    @Test
    fun `leaves decay and distance calculation follow vanilla rules`() {
        assertFalse(Leaves.shouldDecay(persistent = true, distance = 7))
        assertFalse(Leaves.shouldDecay(persistent = false, distance = 6))
        assertTrue(Leaves.shouldDecay(persistent = false, distance = 7))
        assertEquals(1, Leaves.computeDistance(listOf(1, 5, 7)))
        assertEquals(4, Leaves.computeDistance(listOf(4, 6)))
        assertEquals(7, Leaves.computeDistance(emptyList()))
    }

    @Test
    fun `leaves fortune scaling and loot rolls behave like vanilla`() {
        assertEquals(0.0, Leaves.scaleFortuneChance(0.0, 3))
        assertEquals(0.05, Leaves.scaleFortuneChance(0.05, 0), 1e-6)
        assertEquals(0.0625, Leaves.scaleFortuneChance(0.05, 1), 1e-6)
        assertEquals(0.083333335, Leaves.scaleFortuneChance(0.05, 2), 1e-6)
        assertEquals(0.1, Leaves.scaleFortuneChance(0.05, 3), 1e-6)
        assertEquals(1.0, Leaves.scaleFortuneChance(0.8, 3), 1e-6)

        // Guaranteed drops produce sapling, 1..2 sticks, and extra drop
        val guaranteed = Leaves.computeLootRolls(
            fortuneLevel = 0,
            saplingChance = 1.0,
            stickChance = 1.0,
            extraDropChance = 1.0,
            random = Random(42)
        )
        assertTrue(guaranteed.dropSapling)
        assertTrue(guaranteed.stickCount in 1..2)
        assertTrue(guaranteed.dropExtra)

        // Zero chances never drop
        val none = Leaves.computeLootRolls(
            fortuneLevel = 3,
            saplingChance = 0.0,
            stickChance = 0.0,
            extraDropChance = 0.0,
            random = Random(42)
        )
        assertFalse(none.dropSapling)
        assertEquals(0, none.stickCount)
        assertFalse(none.dropExtra)
    }

    @Test
    fun `floating plant surface validation supports water, ice, and lava modes`() {
        assertTrue(
            FloatingPlant.isValidLiquidSurface(
                true,
                false,
                false,
                onWater = true,
                onLava = false,
                allowIce = true
            )
        )
        assertTrue(
            FloatingPlant.isValidLiquidSurface(
                false,
                false,
                true,
                onWater = true,
                onLava = false,
                allowIce = true
            )
        )
        assertFalse(
            FloatingPlant.isValidLiquidSurface(
                false,
                false,
                true,
                onWater = true,
                onLava = false,
                allowIce = false
            )
        )
        assertFalse(
            FloatingPlant.isValidLiquidSurface(
                false,
                true,
                false,
                onWater = true,
                onLava = false,
                allowIce = true
            )
        )
        assertTrue(
            FloatingPlant.isValidLiquidSurface(
                false,
                true,
                false,
                onWater = false,
                onLava = true,
                allowIce = false
            )
        )
    }

    @Test
    fun `vertical crop age progression handles integer and fractional growth speeds`() {
        assertEquals(6, VerticalCrop.computeNextAge(5, 1.0, 15, Random(1)))
        assertEquals(8, VerticalCrop.computeNextAge(5, 3.0, 15, Random(1)))
        val samples = (1..100).map { VerticalCrop.computeNextAge(0, 0.5, 15, Random(it)) }
        assertTrue(samples.any { it == 0 })
        assertTrue(samples.any { it == 1 })
    }

    @Test
    fun `stackable drop math, bouncy velocity, and XP rolls behave as configured`() {
        assertEquals(0, Stackable.computeDropAmount(1, includeBaseDrop = false))
        assertEquals(2, Stackable.computeDropAmount(3, includeBaseDrop = false))
        assertEquals(3, Stackable.computeDropAmount(3, includeBaseDrop = true))

        assertEquals(0.0, Bouncy.computeBounceVelocity(0.0, 1.0, true, 2.5))
        val livingBounce = Bouncy.computeBounceVelocity(5.0, 1.0, true, 2.5)
        val itemBounce = Bouncy.computeBounceVelocity(5.0, 1.0, false, 2.5)
        assertTrue(livingBounce > itemBounce && itemBounce > 0.0)
        assertEquals(1.0, Bouncy.computeBounceVelocity(500.0, 2.0, true, 1.0))

        assertEquals(5, ExperienceDrops.rollExp(5..5, Random(1)))
        repeat(20) {
            assertTrue(ExperienceDrops.rollExp(3..7, Random(it)) in 3..7)
        }
    }

    @Test
    fun `sittable rotation and sofa corner shape calculation match horizontal facings`() {
        val [northVec, northYaw] = Sittable.resolveWorldOffset(SeatOffset(0.25, 0.5, 0.1), BlockFace.NORTH)
        assertEquals(0.25, northVec.x, 1e-6)
        assertEquals(0.5, northVec.y, 1e-6)
        assertEquals(0.1, northVec.z, 1e-6)
        assertEquals(180f, northYaw)

        val [southVec, southYaw] = Sittable.resolveWorldOffset(SeatOffset(0.25, 0.5, 0.1), BlockFace.SOUTH)
        assertEquals(-0.25, southVec.x, 1e-6)
        assertEquals(-0.1, southVec.z, 1e-6)
        assertEquals(0f, southYaw)

        assertEquals(SofaShape.INNER_LEFT, Sofa.resolveCornerShape(BlockFace.NORTH, BlockFace.WEST))
        assertEquals(SofaShape.INNER_RIGHT, Sofa.resolveCornerShape(BlockFace.NORTH, BlockFace.EAST))
        assertEquals(SofaShape.STRAIGHT, Sofa.resolveCornerShape(BlockFace.NORTH, BlockFace.SOUTH))
        assertTrue(MultiHighBlock.isValidPartIndex(1, 0, 2))
        assertFalse(MultiHighBlock.isValidPartIndex(3, 0, 2))
    }

    @Test
    fun `audited backing pools, wall degenerate-state guard, and plant categories are bootstrap-safe`() {
        // Shaped pools route cleanly to audited shared colliders without risky unwaxed-copper or wooden door real slots
        assertEquals(21, ShapedBackingPool.entries.size)
        for (pool in ShapedBackingPool.entries) {
            assertTrue(pool.slots.isEmpty(), "Expected no risky real slots in ${pool.name}")
        }
        assertEquals(BackingStateCategory.NOTE_BLOCK, ShapedBackingPool.SLAB.fallbackStateBackedCategory)
        assertTrue(ShapedBackingPool.SLAB.fallbackStateBackedPredicate != null)

        // Wall collider guard must never allow degenerate up=false with all sides NONE
        assertTrue(
            Wall.sanitizeWallUp(
                BukkitWall.Height.NONE, BukkitWall.Height.NONE,
                BukkitWall.Height.NONE, BukkitWall.Height.NONE,
                up = false
            )
        )
        assertFalse(
            Wall.sanitizeWallUp(
                BukkitWall.Height.LOW, BukkitWall.Height.NONE,
                BukkitWall.Height.LOW, BukkitWall.Height.NONE,
                up = false
            )
        )

        // Verify plant categories & fallback flags
        assertTrue(BackingStateCategory.SAPLING.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.SUGAR_CANE.eraseFallbackVanillaModel)
        assertFalse(BackingStateCategory.CACTUS.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.KELP.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.CAVE_VINES.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.WEEPING_VINES.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.TWISTING_VINES.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.TRIPWIRE_ATTACHED.eraseFallbackVanillaModel)
        assertTrue(BackingStateCategory.TRIPWIRE_UNATTACHED.eraseFallbackVanillaModel)
        assertEquals(8, BackingStateCategory.SAPLING.backingStateConfigTypes.size)

        // Cave vines must only use non-luminous berries=false states (ages 1..24)
        val caveVinesType = BackingStateCategory.CAVE_VINES.backingStateConfigTypes.single()
        assertEquals(24, caveVinesType.maxId)
        assertEquals(setOf(0), caveVinesType.blockedIds)
        for (age in 1..24) {
            val cfg = caveVinesType.of(age, false)
            assertEquals(age, cfg.id)
            assertEquals("false", cfg.variantMap["berries"])
            assertEquals("$age", cfg.variantMap["age"])
            assertEquals(cfg, caveVinesType.of(cfg.variantMap))
        }

        // FloatingPlant and Multiface zero-arg colliders are bootstrap-safe (do not touch server registries)
        assertNotNull(FloatingPlant.collider())
        assertNotNull(Multiface.collider())
    }

    @Test
    fun `sign and hanging sign resolve front-back side, text yaw, layouts, and dye mappings`() {
        // Front / back dot product check
        assertEquals(Side.FRONT, Sign.resolveSideFromDelta(BlockFace.SOUTH, 0.0, 2.0))
        assertEquals(Side.BACK, Sign.resolveSideFromDelta(BlockFace.SOUTH, 0.0, -2.0))
        assertEquals(Side.FRONT, Sign.resolveSideFromDelta(BlockFace.NORTH, 0.0, -1.5))
        assertEquals(Side.BACK, Sign.resolveSideFromDelta(BlockFace.NORTH, 0.0, 1.5))
        assertEquals(Side.FRONT, Sign.resolveSideFromDelta(BlockFace.EAST, 1.0, 0.0))
        assertEquals(Side.BACK, Sign.resolveSideFromDelta(BlockFace.EAST, -1.0, 0.0))
        assertEquals(Side.FRONT, Sign.resolveSideFromDelta(BlockFace.WEST, -1.0, 0.0))
        assertEquals(Side.BACK, Sign.resolveSideFromDelta(BlockFace.WEST, 1.0, 0.0))

        // TextDisplay yaw mapping
        assertEquals(0f, Sign.facingToTextYaw(BlockFace.SOUTH))
        assertEquals(90f, Sign.facingToTextYaw(BlockFace.WEST))
        assertEquals(180f, Sign.facingToTextYaw(BlockFace.NORTH))
        assertEquals(-90f, Sign.facingToTextYaw(BlockFace.EAST))

        // HangingSign perpendicular rotation helpers
        assertEquals(BlockFace.EAST, HangingSign.rotateCW(BlockFace.NORTH))
        assertEquals(BlockFace.SOUTH, HangingSign.rotateCW(BlockFace.EAST))
        assertEquals(BlockFace.WEST, HangingSign.rotateCW(BlockFace.SOUTH))
        assertEquals(BlockFace.NORTH, HangingSign.rotateCW(BlockFace.WEST))
        assertEquals(BlockFace.WEST, HangingSign.rotateCCW(BlockFace.NORTH))
        assertEquals(BlockFace.SOUTH, HangingSign.rotateCCW(BlockFace.WEST))
        assertEquals(BlockFace.EAST, HangingSign.rotateCCW(BlockFace.SOUTH))
        assertEquals(BlockFace.NORTH, HangingSign.rotateCCW(BlockFace.EAST))

        // Layouts match vanilla standing/wall/hanging coordinates
        assertEquals(
            SignTextLayout.VANILLA_SIGN.primaryLayout,
            SignTextLayout.VANILLA_SIGN.forAttachFace(FaceAttachable.AttachedFace.FLOOR)
        )
        assertEquals(
            SignTextLayout.VANILLA_SIGN.wallLayout,
            SignTextLayout.VANILLA_SIGN.forAttachFace(FaceAttachable.AttachedFace.WALL)
        )
        assertEquals(
            SignTextLayout.VANILLA_HANGING_SIGN.primaryLayout,
            SignTextLayout.VANILLA_HANGING_SIGN.forAttachFace(FaceAttachable.AttachedFace.CEILING)
        )
        assertEquals(
            SignTextLayout.VANILLA_HANGING_SIGN.wallLayout,
            SignTextLayout.VANILLA_HANGING_SIGN.forAttachFace(FaceAttachable.AttachedFace.WALL)
        )
        assertTrue(SignTextLayout.VANILLA_SIGN.primaryLayout.frontOffset > 0.0)
        assertTrue(SignTextLayout.VANILLA_SIGN.primaryLayout.backOffset < 0.0)
        assertTrue(SignTextLayout.VANILLA_HANGING_SIGN.primaryLayout.frontOffset > 0.0)
        assertTrue(SignTextLayout.VANILLA_HANGING_SIGN.primaryLayout.backOffset < 0.0)

        // SignTileEntity component formatting (4 lines joined)
        val comp = SignTileEntity.buildSideComponent(listOf("Hello", "World"), DyeColor.RED)
        assertEquals(
            "Hello\nWorld\n\n",
            net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(comp)
        )
        assertNotNull(comp.color())

        // 16-angle sign rotation mapping & Shelf slot resolution
        assertEquals(0, Sign.faceToRotation16(BlockFace.SOUTH))
        assertEquals(4, Sign.faceToRotation16(BlockFace.WEST))
        assertEquals(8, Sign.faceToRotation16(BlockFace.NORTH))
        assertEquals(12, Sign.faceToRotation16(BlockFace.EAST))
        assertEquals(2, Sign.faceToRotation16(BlockFace.SOUTH_WEST))
        assertEquals(45f, Sign.facingToTextYaw(BlockFace.SOUTH_WEST))

        // Shelf slot resolution (facing NORTH: viewer looks SOUTH, so left = +X (slot 0), right = -X (slot 2))
        assertEquals(0, Shelf.resolveClickedSlot(BlockFace.NORTH, 0.35, 0.0))
        assertEquals(1, Shelf.resolveClickedSlot(BlockFace.NORTH, 0.0, 0.0))
        assertEquals(2, Shelf.resolveClickedSlot(BlockFace.NORTH, -0.35, 0.0))
        assertEquals(BlockFace.WEST, Shelf.viewerLeft(BlockFace.SOUTH))
        assertEquals(BlockFace.EAST, Shelf.viewerRight(BlockFace.SOUTH))
    }

}
