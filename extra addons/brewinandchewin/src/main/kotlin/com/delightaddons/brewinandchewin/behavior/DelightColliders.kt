package com.delightaddons.brewinandchewin.behavior

import org.bukkit.block.BlockFace
import org.bukkit.block.data.AnaloguePowerable
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Hatchable
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Cake
import org.bukkit.block.data.type.Repeater
import org.bukkit.block.data.type.SeaPickle
import org.bukkit.block.data.type.Slab
import org.bukkit.block.data.type.TrapDoor
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries

/**
 * Closest-matching, zero-worldgen, zero-BlockEntityRenderer vanilla colliders for Brewin' And Chewin' blocks.
 */
object DelightColliders {

    /** 1px thin non-solid plate (`1..15 x 0..0.5 x 1..15`) for coasters. */
    fun flatOnePx(): BlockData =
        BlockTypeEntries.HEAVY_WEIGHTED_PRESSURE_PLATE.get().createBlockData().apply {
            (this as AnaloguePowerable).power = 15
        }

    /** 2px thin non-solid slab (`0..16 x 0..2 x 0..16`) for pizza. */
    fun flatTwoPx(): BlockData =
        BlockTypeEntries.REPEATER.get().createBlockData().apply {
            (this as Repeater).apply {
                delay = 4
                facing = BlockFace.NORTH
                isLocked = true
                isPowered = false
            }
        }

    /** 3px solid low pad (`0..16 x 0..3 x 0..16`) for quiche (impossible iron_trapdoor state). */
    fun lowPad3Px(): BlockData =
        BlockTypeEntries.IRON_TRAPDOOR.get().createBlockData().apply {
            (this as TrapDoor).apply {
                facing = BlockFace.NORTH
                half = Bisected.Half.BOTTOM
                isOpen = false
                isPowered = true
                isWaterlogged = false
            }
        }

    /** 6px solid centered wheel (`2..14 x 0..6 x 2..14`) for cheese wheels (never spawns dry in worldgen). */
    fun mediumRound6Px(): BlockData =
        BlockTypeEntries.SEA_PICKLE.get().createBlockData().apply {
            (this as SeaPickle).apply {
                pickles = 4
                isWaterlogged = false
            }
        }

    /** 8px solid cake box (`1..15 x 0..8 x 1..15`) for mid-height dishes. */
    fun cake8Px(): BlockData =
        BlockTypeEntries.CAKE.get().createBlockData().apply {
            (this as Cake).bites = 0
        }

    /** 8px solid bottom slab (`0..16 x 0..8 x 0..16`). */
    fun slabBottom8Px(): BlockData =
        BlockTypeEntries.PETRIFIED_OAK_SLAB.get().createBlockData().apply {
            (this as Slab).type = Slab.Type.BOTTOM
            (this as Waterlogged).isWaterlogged = false
        }

    /** Tall narrow solid pot/barrel (`1..15 x 0..16 x 2..14`) for kegs and fondue pots (never spawns in worldgen). */
    fun tallNarrowPot(): BlockData =
        BlockTypeEntries.SNIFFER_EGG.get().createBlockData().apply {
            (this as Hatchable).hatch = 2
        }

    /** Full 16x16x16 invisible solid collider. */
    fun barrier(): BlockData =
        BlockTypeEntries.BARRIER.get().createBlockData()

}
