package com.delightaddons.brewinandchewin.registry

import com.delightaddons.brewinandchewin.BrewinAndChewin
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage

@Init(stage = InitStage.PRE_PACK)
object Items {

    // --- Block Items ---
    val COASTER = BrewinAndChewin.item(Blocks.COASTER) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/coaster") } }
    }
    val FIERY_FONDUE_POT = BrewinAndChewin.item(Blocks.FIERY_FONDUE_POT) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/fiery_fondue_pot") } }
    }
    val FLAXEN_CHEESE_WHEEL = BrewinAndChewin.item(Blocks.FLAXEN_CHEESE_WHEEL) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/flaxen_cheese_wheel") } }
    }
    val HEATING_CASK = BrewinAndChewin.item(Blocks.HEATING_CASK) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/heating_cask") } }
    }
    val ICE_CRATE = BrewinAndChewin.item(Blocks.ICE_CRATE) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/ice_crate") } }
    }
    val KEG = BrewinAndChewin.item(Blocks.KEG) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/keg") } }
    }
    val PIZZA = BrewinAndChewin.item(Blocks.PIZZA) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/pizza") } }
    }
    val QUICHE = BrewinAndChewin.item(Blocks.QUICHE) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/quiche") } }
    }
    val SCARLET_CHEESE_WHEEL = BrewinAndChewin.item(Blocks.SCARLET_CHEESE_WHEEL) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/scarlet_cheese_wheel") } }
    }
    val UNRIPE_FLAXEN_CHEESE_WHEEL = BrewinAndChewin.item(Blocks.UNRIPE_FLAXEN_CHEESE_WHEEL) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/unripe_flaxen_cheese_wheel") } }
    }
    val UNRIPE_SCARLET_CHEESE_WHEEL = BrewinAndChewin.item(Blocks.UNRIPE_SCARLET_CHEESE_WHEEL) {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/unripe_scarlet_cheese_wheel") } }
    }

    // --- Standalone Items ---
    val APPLE_JELLY = BrewinAndChewin.item("apple_jelly") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/apple_jelly") } }
    }
    val BEER = BrewinAndChewin.item("beer") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/beer") } }
    }
    val BLOODY_MARY = BrewinAndChewin.item("bloody_mary") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/bloody_mary") } }
    }
    val CHEESY_PASTA = BrewinAndChewin.item("cheesy_pasta") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/cheesy_pasta") } }
    }
    val COCOA_FUDGE = BrewinAndChewin.item("cocoa_fudge") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/cocoa_fudge") } }
    }
    val CREAMY_ONION_SOUP = BrewinAndChewin.item("creamy_onion_soup") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/creamy_onion_soup") } }
    }
    val DREAD_NOG = BrewinAndChewin.item("dread_nog") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/dread_nog") } }
    }
    val EGG_GROG = BrewinAndChewin.item("egg_grog") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/egg_grog") } }
    }
    val FIERY_FONDUE = BrewinAndChewin.item("fiery_fondue") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/fiery_fondue") } }
    }
    val FLAXEN_CHEESE_WEDGE = BrewinAndChewin.item("flaxen_cheese_wedge") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/flaxen_cheese_wedge") } }
    }
    val GLITTERING_GRENADINE = BrewinAndChewin.item("glittering_grenadine") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/glittering_grenadine") } }
    }
    val GLOW_BERRY_MARMALADE = BrewinAndChewin.item("glow_berry_marmalade") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/glow_berry_marmalade") } }
    }
    val HAM_AND_CHEESE_SANDWICH = BrewinAndChewin.item("ham_and_cheese_sandwich") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/ham_and_cheese_sandwich") } }
    }
    val HORROR_LASAGNA = BrewinAndChewin.item("horror_lasagna") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/horror_lasagna") } }
    }
    val JERKY = BrewinAndChewin.item("jerky") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/jerky") } }
    }
    val KIMCHI = BrewinAndChewin.item("kimchi") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/kimchi") } }
    }
    val KIPPERS = BrewinAndChewin.item("kippers") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/kippers") } }
    }
    val KOMBUCHA = BrewinAndChewin.item("kombucha") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/kombucha") } }
    }
    val MEAD = BrewinAndChewin.item("mead") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/mead") } }
    }
    val PALE_JANE = BrewinAndChewin.item("pale_jane") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/pale_jane") } }
    }
    val PICKLED_PICKLES = BrewinAndChewin.item("pickled_pickles") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/pickled_pickles") } }
    }
    val PIZZA_SLICE = BrewinAndChewin.item("pizza_slice") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/pizza_slice") } }
    }
    val QUICHE_SLICE = BrewinAndChewin.item("quiche_slice") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/quiche_slice") } }
    }
    val RED_RUM = BrewinAndChewin.item("red_rum") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/red_rum") } }
    }
    val RICE_WINE = BrewinAndChewin.item("rice_wine") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/rice_wine") } }
    }
    val SACCHARINE_RUM = BrewinAndChewin.item("saccharine_rum") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/saccharine_rum") } }
    }
    val SALTY_FOLLY = BrewinAndChewin.item("salty_folly") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/salty_folly") } }
    }
    val SCARLET_CHEESE_WEDGE = BrewinAndChewin.item("scarlet_cheese_wedge") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/scarlet_cheese_wedge") } }
    }
    val SCARLET_PIEROGI = BrewinAndChewin.item("scarlet_pierogi") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/scarlet_pierogi") } }
    }
    val STEEL_TOE_STOUT = BrewinAndChewin.item("steel_toe_stout") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/steel_toe_stout") } }
    }
    val STRONGROOT_ALE = BrewinAndChewin.item("strongroot_ale") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/strongroot_ale") } }
    }
    val SWEET_BERRY_JAM = BrewinAndChewin.item("sweet_berry_jam") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/sweet_berry_jam") } }
    }
    val TANKARD = BrewinAndChewin.item("tankard") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/tankard") } }
    }
    val VEGETABLE_OMELET = BrewinAndChewin.item("vegetable_omelet") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/vegetable_omelet") } }
    }
    val VODKA = BrewinAndChewin.item("vodka") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/vodka") } }
    }
    val WITHERING_DROSS = BrewinAndChewin.item("withering_dross") {
        modelDefinition { model = buildModel { getModel("brewinandchewin:item/withering_dross") } }
    }

}
