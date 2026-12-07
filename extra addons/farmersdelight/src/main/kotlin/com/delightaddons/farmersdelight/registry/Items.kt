package com.delightaddons.farmersdelight.registry

import com.delightaddons.farmersdelight.FarmersDelight
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage

@Init(stage = InitStage.PRE_PACK)
object Items {

    // --- Block Items ---
    val ACACIA_CABINET = FarmersDelight.item(Blocks.ACACIA_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/acacia_cabinet") } }
    }
    val APPLE_PIE = FarmersDelight.item(Blocks.APPLE_PIE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/apple_pie") } }
    }
    val BAMBOO_BASKET = FarmersDelight.item(Blocks.BAMBOO_BASKET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bamboo_basket") } }
    }
    val BAMBOO_CABINET = FarmersDelight.item(Blocks.BAMBOO_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bamboo_cabinet") } }
    }
    val BEETROOT_CRATE = FarmersDelight.item(Blocks.BEETROOT_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/beetroot_crate") } }
    }
    val BIRCH_CABINET = FarmersDelight.item(Blocks.BIRCH_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/birch_cabinet") } }
    }
    val BROWN_MUSHROOM_COLONY = FarmersDelight.item(Blocks.BROWN_MUSHROOM_COLONY) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/brown_mushroom_colony") } }
    }
    val CABBAGE_CRATE = FarmersDelight.item(Blocks.CABBAGE_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cabbage_crate") } }
    }
    val CANVAS_RUG = FarmersDelight.item(Blocks.CANVAS_RUG) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/canvas_rug") } }
    }
    val CARROT_CRATE = FarmersDelight.item(Blocks.CARROT_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/carrot_crate") } }
    }
    val CHERRY_CABINET = FarmersDelight.item(Blocks.CHERRY_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cherry_cabinet") } }
    }
    val CHOCOLATE_PIE = FarmersDelight.item(Blocks.CHOCOLATE_PIE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/chocolate_pie") } }
    }
    val COOKING_POT = FarmersDelight.item(Blocks.COOKING_POT) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooking_pot") } }
    }
    val CRIMSON_CABINET = FarmersDelight.item(Blocks.CRIMSON_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/crimson_cabinet") } }
    }
    val CUTTING_BOARD = FarmersDelight.item(Blocks.CUTTING_BOARD) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cutting_board") } }
    }
    val DARK_OAK_CABINET = FarmersDelight.item(Blocks.DARK_OAK_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/dark_oak_cabinet") } }
    }
    val FULL_TATAMI_MAT = FarmersDelight.item(Blocks.FULL_TATAMI_MAT) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/full_tatami_mat") } }
    }
    val GLEAMING_SALAD_BLOCK = FarmersDelight.item(Blocks.GLEAMING_SALAD_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/gleaming_salad_block") } }
    }
    val HALF_TATAMI_MAT = FarmersDelight.item(Blocks.HALF_TATAMI_MAT) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/half_tatami_mat") } }
    }
    val HONEY_GLAZED_HAM_BLOCK = FarmersDelight.item(Blocks.HONEY_GLAZED_HAM_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/honey_glazed_ham_block") } }
    }
    val JUNGLE_CABINET = FarmersDelight.item(Blocks.JUNGLE_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/jungle_cabinet") } }
    }
    val MANGROVE_CABINET = FarmersDelight.item(Blocks.MANGROVE_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mangrove_cabinet") } }
    }
    val OAK_CABINET = FarmersDelight.item(Blocks.OAK_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/oak_cabinet") } }
    }
    val ONION_CRATE = FarmersDelight.item(Blocks.ONION_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/onion_crate") } }
    }
    val ORGANIC_COMPOST = FarmersDelight.item(Blocks.ORGANIC_COMPOST) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/organic_compost") } }
    }
    val POTATO_CRATE = FarmersDelight.item(Blocks.POTATO_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/potato_crate") } }
    }
    val PUMPKIN_PIE = FarmersDelight.registerItem(Blocks.PUMPKIN_PIE)
    val RED_MUSHROOM_COLONY = FarmersDelight.item(Blocks.RED_MUSHROOM_COLONY) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/red_mushroom_colony") } }
    }
    val RICE = FarmersDelight.item(Blocks.RICE) {
        localizedName("item.farmersdelight.rice")
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rice") } }
    }
    val RICE_BAG = FarmersDelight.item(Blocks.RICE_BAG) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rice_bag") } }
    }
    val RICE_BALE = FarmersDelight.item(Blocks.RICE_BALE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rice_bale") } }
    }
    val RICE_PANICLES = FarmersDelight.registerItem(Blocks.RICE_PANICLES)
    val RICE_ROLL_MEDLEY_BLOCK = FarmersDelight.item(Blocks.RICE_ROLL_MEDLEY_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rice_roll_medley_block") } }
    }
    val RICH_SOIL = FarmersDelight.item(Blocks.RICH_SOIL) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rich_soil") } }
    }
    val RICH_SOIL_FARMLAND = FarmersDelight.item(Blocks.RICH_SOIL_FARMLAND) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rich_soil_farmland") } }
    }
    val ROAST_CHICKEN_BLOCK = FarmersDelight.item(Blocks.ROAST_CHICKEN_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/roast_chicken_block") } }
    }
    val ROPE = FarmersDelight.item(Blocks.ROPE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rope") } }
    }
    val ROPE_FENCE = FarmersDelight.item(Blocks.ROPE_FENCE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rope_fence") } }
    }
    val ROPE_FENCE_GATE = FarmersDelight.item(Blocks.ROPE_FENCE_GATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rope_fence_gate") } }
    }
    val SAFETY_NET = FarmersDelight.item(Blocks.SAFETY_NET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/safety_net") } }
    }
    val SANDY_SHRUB = FarmersDelight.item(Blocks.SANDY_SHRUB) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/sandy_shrub") } }
    }
    val SHEPHERDS_PIE_BLOCK = FarmersDelight.item(Blocks.SHEPHERDS_PIE_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/shepherds_pie_block") } }
    }
    val SKILLET = FarmersDelight.item(Blocks.SKILLET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/skillet") } }
    }
    val SPRUCE_CABINET = FarmersDelight.item(Blocks.SPRUCE_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/spruce_cabinet") } }
    }
    val STOVE = FarmersDelight.item(Blocks.STOVE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/stove") } }
    }
    val STRAW_BALE = FarmersDelight.item(Blocks.STRAW_BALE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/straw_bale") } }
    }
    val STUFFED_PUMPKIN_BLOCK = FarmersDelight.item(Blocks.STUFFED_PUMPKIN_BLOCK) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/stuffed_pumpkin_block") } }
    }
    val SWEET_BERRY_CHEESECAKE = FarmersDelight.item(Blocks.SWEET_BERRY_CHEESECAKE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/sweet_berry_cheesecake") } }
    }
    val TATAMI = FarmersDelight.item(Blocks.TATAMI) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tatami") } }
    }
    val TOMATO_CRATE = FarmersDelight.item(Blocks.TOMATO_CRATE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tomato_crate") } }
    }
    val TOMATOES = FarmersDelight.registerItem(Blocks.TOMATOES)
    val TOMATOES_ON_ROPE = FarmersDelight.registerItem(Blocks.TOMATOES_ON_ROPE)
    val WARPED_CABINET = FarmersDelight.item(Blocks.WARPED_CABINET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/warped_cabinet") } }
    }
    val WILD_BEETROOTS = FarmersDelight.item(Blocks.WILD_BEETROOTS) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_beetroots") } }
    }
    val WILD_CABBAGES = FarmersDelight.item(Blocks.WILD_CABBAGES) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_cabbages") } }
    }
    val WILD_CARROTS = FarmersDelight.item(Blocks.WILD_CARROTS) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_carrots") } }
    }
    val WILD_ONIONS = FarmersDelight.item(Blocks.WILD_ONIONS) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_onions") } }
    }
    val WILD_POTATOES = FarmersDelight.item(Blocks.WILD_POTATOES) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_potatoes") } }
    }
    val WILD_RICE = FarmersDelight.item(Blocks.WILD_RICE) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_rice") } }
    }
    val WILD_TOMATOES = FarmersDelight.item(Blocks.WILD_TOMATOES) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wild_tomatoes") } }
    }
    val WOODEN_BASKET = FarmersDelight.item(Blocks.WOODEN_BASKET) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wooden_basket") } }
    }

    // --- Standalone Items ---
    val APPLE_CIDER = FarmersDelight.item("apple_cider") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/apple_cider") } }
    }
    val APPLE_PIE_SLICE = FarmersDelight.item("apple_pie_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/apple_pie_slice") } }
    }
    val BACON = FarmersDelight.item("bacon") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bacon") } }
    }
    val BACON_AND_EGGS = FarmersDelight.item("bacon_and_eggs") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bacon_and_eggs") } }
    }
    val BACON_SANDWICH = FarmersDelight.item("bacon_sandwich") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bacon_sandwich") } }
    }
    val BAKED_COD_STEW = FarmersDelight.item("baked_cod_stew") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/baked_cod_stew") } }
    }
    val BARBECUE_STICK = FarmersDelight.item("barbecue_stick") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/barbecue_stick") } }
    }
    val BEEF_PATTY = FarmersDelight.item("beef_patty") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/beef_patty") } }
    }
    val BEEF_STEW = FarmersDelight.item("beef_stew") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/beef_stew") } }
    }
    val BLACK_CANVAS_SIGN = FarmersDelight.item(Blocks.BLACK_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/black_canvas_sign") } }
    }
    val BLACK_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.BLACK_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/black_hanging_canvas_sign") } }
    }
    val BLUE_CANVAS_SIGN = FarmersDelight.item(Blocks.BLUE_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/blue_canvas_sign") } }
    }
    val BLUE_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.BLUE_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/blue_hanging_canvas_sign") } }
    }
    val BONE_BROTH = FarmersDelight.item("bone_broth") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/bone_broth") } }
    }
    val BROWN_CANVAS_SIGN = FarmersDelight.item(Blocks.BROWN_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/brown_canvas_sign") } }
    }
    val BROWN_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.BROWN_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/brown_hanging_canvas_sign") } }
    }
    val CABBAGE = FarmersDelight.item("cabbage") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cabbage") } }
    }
    val CABBAGE_LEAF = FarmersDelight.item("cabbage_leaf") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cabbage_leaf") } }
    }
    val CABBAGE_ROLLS = FarmersDelight.item("cabbage_rolls") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cabbage_rolls") } }
    }
    val CABBAGE_SEEDS = FarmersDelight.item(Blocks.CABBAGES, "cabbage_seeds") {
        localizedName("item.farmersdelight.cabbage_seeds")
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cabbage_seeds") } }
    }
    val CAKE_SLICE = FarmersDelight.item("cake_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cake_slice") } }
    }
    val CANVAS = FarmersDelight.item("canvas") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/canvas") } }
    }
    val CANVAS_SIGN = FarmersDelight.item(Blocks.CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/canvas_sign") } }
    }
    val CHICKEN_CUTS = FarmersDelight.item("chicken_cuts") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/chicken_cuts") } }
    }
    val CHICKEN_SANDWICH = FarmersDelight.item("chicken_sandwich") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/chicken_sandwich") } }
    }
    val CHICKEN_SOUP = FarmersDelight.item("chicken_soup") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/chicken_soup") } }
    }
    val CHOCOLATE_PIE_SLICE = FarmersDelight.item("chocolate_pie_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/chocolate_pie_slice") } }
    }
    val COD_ROLL = FarmersDelight.item("cod_roll") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cod_roll") } }
    }
    val COD_SLICE = FarmersDelight.item("cod_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cod_slice") } }
    }
    val COOKED_BACON = FarmersDelight.item("cooked_bacon") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_bacon") } }
    }
    val COOKED_CHICKEN_CUTS = FarmersDelight.item("cooked_chicken_cuts") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_chicken_cuts") } }
    }
    val COOKED_COD_SLICE = FarmersDelight.item("cooked_cod_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_cod_slice") } }
    }
    val COOKED_MUTTON_CHOPS = FarmersDelight.item("cooked_mutton_chops") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_mutton_chops") } }
    }
    val COOKED_RICE = FarmersDelight.item("cooked_rice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_rice") } }
    }
    val COOKED_SALMON_SLICE = FarmersDelight.item("cooked_salmon_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cooked_salmon_slice") } }
    }
    val CYAN_CANVAS_SIGN = FarmersDelight.item(Blocks.CYAN_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cyan_canvas_sign") } }
    }
    val CYAN_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.CYAN_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/cyan_hanging_canvas_sign") } }
    }
    val DEBUG_PUMPKIN_PIE = FarmersDelight.item("debug_pumpkin_pie") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/debug_pumpkin_pie") } }
    }
    val DIAMOND_KNIFE = FarmersDelight.item("diamond_knife") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/diamond_knife") } }
    }
    val DOG_FOOD = FarmersDelight.item("dog_food") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/dog_food") } }
    }
    val DUMPLINGS = FarmersDelight.item("dumplings") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/dumplings") } }
    }
    val EGG_SANDWICH = FarmersDelight.item("egg_sandwich") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/egg_sandwich") } }
    }
    val FISH_STEW = FarmersDelight.item("fish_stew") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/fish_stew") } }
    }
    val FLINT_KNIFE = FarmersDelight.item("flint_knife") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/flint_knife") } }
    }
    val FRIED_EGG = FarmersDelight.item("fried_egg") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/fried_egg") } }
    }
    val FRIED_RICE = FarmersDelight.item("fried_rice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/fried_rice") } }
    }
    val FRUIT_SALAD = FarmersDelight.item("fruit_salad") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/fruit_salad") } }
    }
    val GLEAMING_SALAD = FarmersDelight.item("gleaming_salad") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/gleaming_salad") } }
    }
    val GLOW_BERRY_CUSTARD = FarmersDelight.item("glow_berry_custard") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/glow_berry_custard") } }
    }
    val GOLDEN_KNIFE = FarmersDelight.item("golden_knife") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/golden_knife") } }
    }
    val GRAY_CANVAS_SIGN = FarmersDelight.item(Blocks.GRAY_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/gray_canvas_sign") } }
    }
    val GRAY_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.GRAY_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/gray_hanging_canvas_sign") } }
    }
    val GREEN_CANVAS_SIGN = FarmersDelight.item(Blocks.GREEN_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/green_canvas_sign") } }
    }
    val GREEN_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.GREEN_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/green_hanging_canvas_sign") } }
    }
    val GRILLED_SALMON = FarmersDelight.item("grilled_salmon") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/grilled_salmon") } }
    }
    val HAM = FarmersDelight.item("ham") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/ham") } }
    }
    val HAMBURGER = FarmersDelight.item("hamburger") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/hamburger") } }
    }
    val HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/hanging_canvas_sign") } }
    }
    val HONEY_COOKIE = FarmersDelight.item("honey_cookie") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/honey_cookie") } }
    }
    val HONEY_GLAZED_HAM = FarmersDelight.item("honey_glazed_ham") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/honey_glazed_ham") } }
    }
    val HORSE_FEED = FarmersDelight.item("horse_feed") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/horse_feed") } }
    }
    val HOT_COCOA = FarmersDelight.item("hot_cocoa") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/hot_cocoa") } }
    }
    val IRON_KNIFE = FarmersDelight.item("iron_knife") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/iron_knife") } }
    }
    val KELP_ROLL = FarmersDelight.item("kelp_roll") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/kelp_roll") } }
    }
    val KELP_ROLL_SLICE = FarmersDelight.item("kelp_roll_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/kelp_roll_slice") } }
    }
    val LIGHT_BLUE_CANVAS_SIGN = FarmersDelight.item(Blocks.LIGHT_BLUE_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/light_blue_canvas_sign") } }
    }
    val LIGHT_BLUE_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.LIGHT_BLUE_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/light_blue_hanging_canvas_sign") } }
    }
    val LIGHT_GRAY_CANVAS_SIGN = FarmersDelight.item(Blocks.LIGHT_GRAY_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/light_gray_canvas_sign") } }
    }
    val LIGHT_GRAY_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.LIGHT_GRAY_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/light_gray_hanging_canvas_sign") } }
    }
    val LIME_CANVAS_SIGN = FarmersDelight.item(Blocks.LIME_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/lime_canvas_sign") } }
    }
    val LIME_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.LIME_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/lime_hanging_canvas_sign") } }
    }
    val MAGENTA_CANVAS_SIGN = FarmersDelight.item(Blocks.MAGENTA_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/magenta_canvas_sign") } }
    }
    val MAGENTA_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.MAGENTA_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/magenta_hanging_canvas_sign") } }
    }
    val MELON_JUICE = FarmersDelight.item("melon_juice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/melon_juice") } }
    }
    val MELON_POPSICLE = FarmersDelight.item("melon_popsicle") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/melon_popsicle") } }
    }
    val MILK_BOTTLE = FarmersDelight.item("milk_bottle") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/milk_bottle") } }
    }
    val MINCED_BEEF = FarmersDelight.item("minced_beef") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/minced_beef") } }
    }
    val MIXED_SALAD = FarmersDelight.item("mixed_salad") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mixed_salad") } }
    }
    val MUG = FarmersDelight.item("mug") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mug") } }
    }
    val MUSHROOM_RICE = FarmersDelight.item("mushroom_rice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mushroom_rice") } }
    }
    val MUTTON_CHOPS = FarmersDelight.item("mutton_chops") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mutton_chops") } }
    }
    val MUTTON_WRAP = FarmersDelight.item("mutton_wrap") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/mutton_wrap") } }
    }
    val NETHER_SALAD = FarmersDelight.item("nether_salad") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/nether_salad") } }
    }
    val NETHERITE_KNIFE = FarmersDelight.item("netherite_knife") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/netherite_knife") } }
    }
    val NOODLE_SOUP = FarmersDelight.item("noodle_soup") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/noodle_soup") } }
    }
    val ONION = FarmersDelight.item(Blocks.ONIONS, "onion") {
        localizedName("item.farmersdelight.onion")
        modelDefinition { model = buildModel { getModel("farmersdelight:item/onion") } }
    }
    val ONION_SOUP = FarmersDelight.item("onion_soup") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/onion_soup") } }
    }
    val ORANGE_CANVAS_SIGN = FarmersDelight.item(Blocks.ORANGE_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/orange_canvas_sign") } }
    }
    val ORANGE_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.ORANGE_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/orange_hanging_canvas_sign") } }
    }
    val PASTA_WITH_MEATBALLS = FarmersDelight.item("pasta_with_meatballs") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pasta_with_meatballs") } }
    }
    val PASTA_WITH_MUTTON_CHOP = FarmersDelight.item("pasta_with_mutton_chop") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pasta_with_mutton_chop") } }
    }
    val PIE_CRUST = FarmersDelight.item("pie_crust") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pie_crust") } }
    }
    val PINK_CANVAS_SIGN = FarmersDelight.item(Blocks.PINK_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pink_canvas_sign") } }
    }
    val PINK_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.PINK_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pink_hanging_canvas_sign") } }
    }
    val PUMPKIN_PIE_SLICE = FarmersDelight.item("pumpkin_pie_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pumpkin_pie_slice") } }
    }
    val PUMPKIN_SLICE = FarmersDelight.item("pumpkin_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pumpkin_slice") } }
    }
    val PUMPKIN_SOUP = FarmersDelight.item("pumpkin_soup") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/pumpkin_soup") } }
    }
    val PURPLE_CANVAS_SIGN = FarmersDelight.item(Blocks.PURPLE_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/purple_canvas_sign") } }
    }
    val PURPLE_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.PURPLE_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/purple_hanging_canvas_sign") } }
    }
    val RATATOUILLE = FarmersDelight.item("ratatouille") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/ratatouille") } }
    }
    val RAW_PASTA = FarmersDelight.item("raw_pasta") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/raw_pasta") } }
    }
    val RED_CANVAS_SIGN = FarmersDelight.item(Blocks.RED_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/red_canvas_sign") } }
    }
    val RED_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.RED_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/red_hanging_canvas_sign") } }
    }
    val RICE_PANICLE = FarmersDelight.item("rice_panicle") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rice_panicle") } }
    }
    val ROAST_CHICKEN = FarmersDelight.item("roast_chicken") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/roast_chicken") } }
    }
    val ROASTED_MUTTON_CHOPS = FarmersDelight.item("roasted_mutton_chops") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/roasted_mutton_chops") } }
    }
    val ROTTEN_TOMATO = FarmersDelight.item("rotten_tomato") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/rotten_tomato") } }
    }
    val SALMON_ROLL = FarmersDelight.item("salmon_roll") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/salmon_roll") } }
    }
    val SALMON_SLICE = FarmersDelight.item("salmon_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/salmon_slice") } }
    }
    val SHEPHERDS_PIE = FarmersDelight.item("shepherds_pie") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/shepherds_pie") } }
    }
    val SMOKED_HAM = FarmersDelight.item("smoked_ham") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/smoked_ham") } }
    }
    val SQUID_INK_PASTA = FarmersDelight.item("squid_ink_pasta") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/squid_ink_pasta") } }
    }
    val STEAK_AND_POTATOES = FarmersDelight.item("steak_and_potatoes") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/steak_and_potatoes") } }
    }
    val STRAW = FarmersDelight.item("straw") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/straw") } }
    }
    val STUFFED_POTATO = FarmersDelight.item("stuffed_potato") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/stuffed_potato") } }
    }
    val STUFFED_PUMPKIN = FarmersDelight.item("stuffed_pumpkin") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/stuffed_pumpkin") } }
    }
    val SWEET_BERRY_CHEESECAKE_SLICE = FarmersDelight.item("sweet_berry_cheesecake_slice") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/sweet_berry_cheesecake_slice") } }
    }
    val SWEET_BERRY_COOKIE = FarmersDelight.item("sweet_berry_cookie") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/sweet_berry_cookie") } }
    }
    val TOMATO = FarmersDelight.item("tomato") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tomato") } }
    }
    val TOMATO_SAUCE = FarmersDelight.item("tomato_sauce") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tomato_sauce") } }
    }
    val TOMATO_SEEDS = FarmersDelight.item(Blocks.BUDDING_TOMATOES, "tomato_seeds") {
        localizedName("item.farmersdelight.tomato_seeds")
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tomato_seeds") } }
    }
    val TREE_BARK = FarmersDelight.item("tree_bark") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/tree_bark") } }
    }
    val VEGETABLE_NOODLES = FarmersDelight.item("vegetable_noodles") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/vegetable_noodles") } }
    }
    val VEGETABLE_SOUP = FarmersDelight.item("vegetable_soup") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/vegetable_soup") } }
    }
    val WHEAT_DOUGH = FarmersDelight.item("wheat_dough") {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/wheat_dough") } }
    }
    val WHITE_CANVAS_SIGN = FarmersDelight.item(Blocks.WHITE_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/white_canvas_sign") } }
    }
    val WHITE_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.WHITE_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/white_hanging_canvas_sign") } }
    }
    val YELLOW_CANVAS_SIGN = FarmersDelight.item(Blocks.YELLOW_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/yellow_canvas_sign") } }
    }
    val YELLOW_HANGING_CANVAS_SIGN = FarmersDelight.item(Blocks.YELLOW_HANGING_CANVAS_SIGN) {
        modelDefinition { model = buildModel { getModel("farmersdelight:item/yellow_hanging_canvas_sign") } }
    }

}
