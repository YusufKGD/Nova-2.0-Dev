package com.delightaddons.rusticdelight.registry

import com.delightaddons.rusticdelight.RusticDelight
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage

@Init(stage = InitStage.PRE_PACK)
object Items {

    // --- Block Items ---
    val BELL_PEPPER_BLACK_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_BLACK_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_black_block") } }
    }
    val BELL_PEPPER_BLACK_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_BLACK_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_black_crate") } }
    }
    val BELL_PEPPER_BLUE_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_BLUE_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_blue_block") } }
    }
    val BELL_PEPPER_BLUE_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_BLUE_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_blue_crate") } }
    }
    val BELL_PEPPER_GREEN_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_GREEN_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_green_block") } }
    }
    val BELL_PEPPER_GREEN_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_GREEN_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_green_crate") } }
    }
    val BELL_PEPPER_MEDLEY = RusticDelight.item(Blocks.BELL_PEPPER_MEDLEY) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_medley") } }
    }
    val BELL_PEPPER_ORANGE_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_ORANGE_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_orange_block") } }
    }
    val BELL_PEPPER_ORANGE_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_ORANGE_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_orange_crate") } }
    }
    val BELL_PEPPER_PINK_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_PINK_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_pink_block") } }
    }
    val BELL_PEPPER_PINK_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_PINK_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_pink_crate") } }
    }
    val BELL_PEPPER_PURPLE_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_PURPLE_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_purple_block") } }
    }
    val BELL_PEPPER_PURPLE_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_PURPLE_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_purple_crate") } }
    }
    val BELL_PEPPER_RED_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_RED_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_red_block") } }
    }
    val BELL_PEPPER_RED_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_RED_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_red_crate") } }
    }
    val BELL_PEPPER_SEEDS_BAG = RusticDelight.item(Blocks.BELL_PEPPER_SEEDS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_seeds_bag") } }
    }
    val BELL_PEPPER_WHITE_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_WHITE_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_white_block") } }
    }
    val BELL_PEPPER_WHITE_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_WHITE_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_white_crate") } }
    }
    val BELL_PEPPER_YELLOW_BLOCK = RusticDelight.item(Blocks.BELL_PEPPER_YELLOW_BLOCK) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_yellow_block") } }
    }
    val BELL_PEPPER_YELLOW_CRATE = RusticDelight.item(Blocks.BELL_PEPPER_YELLOW_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/bell_pepper_yellow_crate") } }
    }
    val CALAMARI_CRATE = RusticDelight.item(Blocks.CALAMARI_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/calamari_crate") } }
    }
    val CHERRY_BLOSSOM_CHEESECAKE = RusticDelight.item(Blocks.CHERRY_BLOSSOM_CHEESECAKE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_cheesecake") } }
    }
    val CHERRY_BLOSSOM_PANCAKES = RusticDelight.item(Blocks.CHERRY_BLOSSOM_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_pancakes") } }
    }
    val CHOCOLATE_PANCAKES = RusticDelight.item(Blocks.CHOCOLATE_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/chocolate_pancakes") } }
    }
    val COFFEE = RusticDelight.item("coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee") } }
    }
    val COFFEE_BEANS_BAG = RusticDelight.item(Blocks.COFFEE_BEANS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/coffee_beans_bag") } }
    }
    val COFFEE_CHEESECAKE = RusticDelight.item(Blocks.COFFEE_CHEESECAKE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_cheesecake") } }
    }
    val COFFEE_PANCAKES = RusticDelight.item(Blocks.COFFEE_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_pancakes") } }
    }
    val COTTON_BOLL_CRATE = RusticDelight.item(Blocks.COTTON_BOLL_CRATE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/cotton_boll_crate") } }
    }
    val COTTON_SEEDS_BAG = RusticDelight.item(Blocks.COTTON_SEEDS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/cotton_seeds_bag") } }
    }
    val DARK_BELL_PEPPER_MEDLEY = RusticDelight.item(Blocks.DARK_BELL_PEPPER_MEDLEY) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/dark_bell_pepper_medley") } }
    }
    val DARK_BELL_PEPPER_SEEDS_BAG = RusticDelight.item(Blocks.DARK_BELL_PEPPER_SEEDS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/dark_bell_pepper_seeds_bag") } }
    }
    val HONEY_PANCAKES = RusticDelight.item(Blocks.HONEY_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/honey_pancakes") } }
    }
    val PALE_BELL_PEPPER_MEDLEY = RusticDelight.item(Blocks.PALE_BELL_PEPPER_MEDLEY) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pale_bell_pepper_medley") } }
    }
    val PALE_BELL_PEPPER_SEEDS_BAG = RusticDelight.item(Blocks.PALE_BELL_PEPPER_SEEDS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/pale_bell_pepper_seeds_bag") } }
    }
    val PANCAKES = RusticDelight.item(Blocks.PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pancakes") } }
    }
    val POTTED_WILD_BELL_PEPPERS = RusticDelight.registerItem(Blocks.POTTED_WILD_BELL_PEPPERS)
    val POTTED_WILD_COFFEE = RusticDelight.registerItem(Blocks.POTTED_WILD_COFFEE)
    val POTTED_WILD_COTTON = RusticDelight.registerItem(Blocks.POTTED_WILD_COTTON)
    val POTTED_WILD_DARK_BELL_PEPPERS = RusticDelight.registerItem(Blocks.POTTED_WILD_DARK_BELL_PEPPERS)
    val POTTED_WILD_PALE_BELL_PEPPERS = RusticDelight.registerItem(Blocks.POTTED_WILD_PALE_BELL_PEPPERS)
    val PUMPKIN_PANCAKES = RusticDelight.item(Blocks.PUMPKIN_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pumpkin_pancakes") } }
    }
    val RICE_ROLL_ROYALE = RusticDelight.item(Blocks.RICE_ROLL_ROYALE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/rice_roll_royale") } }
    }
    val ROASTED_COFFEE_BEANS_BAG = RusticDelight.item(Blocks.ROASTED_COFFEE_BEANS_BAG) {
        modelDefinition { model = buildModel { getModel("rusticdelight:block/roasted_coffee_beans_bag") } }
    }
    val SYRUP_CHEESECAKE = RusticDelight.item(Blocks.SYRUP_CHEESECAKE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup_cheesecake") } }
    }
    val VEGETABLE_PANCAKES = RusticDelight.item(Blocks.VEGETABLE_PANCAKES) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/vegetable_pancakes") } }
    }
    val WILD_BELL_PEPPERS = RusticDelight.item(Blocks.WILD_BELL_PEPPERS) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/wild_bell_peppers") } }
    }
    val WILD_COFFEE = RusticDelight.item(Blocks.WILD_COFFEE) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/wild_coffee") } }
    }
    val WILD_COTTON = RusticDelight.item(Blocks.WILD_COTTON) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/wild_cotton") } }
    }
    val WILD_DARK_BELL_PEPPERS = RusticDelight.item(Blocks.WILD_DARK_BELL_PEPPERS) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/wild_dark_bell_peppers") } }
    }
    val WILD_PALE_BELL_PEPPERS = RusticDelight.item(Blocks.WILD_PALE_BELL_PEPPERS) {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/wild_pale_bell_peppers") } }
    }

    // --- Standalone Items ---
    val BAKED_POTATO_SLICES = RusticDelight.item("baked_potato_slices") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/baked_potato_slices") } }
    }
    val BATTER = RusticDelight.item("batter") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/batter") } }
    }
    val BELL_PEPPER_BLACK = RusticDelight.item("bell_pepper_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_black") } }
    }
    val BELL_PEPPER_BLUE = RusticDelight.item("bell_pepper_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_blue") } }
    }
    val BELL_PEPPER_GREEN = RusticDelight.item("bell_pepper_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_green") } }
    }
    val BELL_PEPPER_ORANGE = RusticDelight.item("bell_pepper_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_orange") } }
    }
    val BELL_PEPPER_PASTA = RusticDelight.item("bell_pepper_pasta") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_pasta") } }
    }
    val BELL_PEPPER_PINK = RusticDelight.item("bell_pepper_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_pink") } }
    }
    val BELL_PEPPER_PURPLE = RusticDelight.item("bell_pepper_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_purple") } }
    }
    val BELL_PEPPER_RED = RusticDelight.item("bell_pepper_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_red") } }
    }
    val BELL_PEPPER_ROLL_BLACK = RusticDelight.item("bell_pepper_roll_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_black") } }
    }
    val BELL_PEPPER_ROLL_BLUE = RusticDelight.item("bell_pepper_roll_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_blue") } }
    }
    val BELL_PEPPER_ROLL_GREEN = RusticDelight.item("bell_pepper_roll_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_green") } }
    }
    val BELL_PEPPER_ROLL_ORANGE = RusticDelight.item("bell_pepper_roll_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_orange") } }
    }
    val BELL_PEPPER_ROLL_PINK = RusticDelight.item("bell_pepper_roll_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_pink") } }
    }
    val BELL_PEPPER_ROLL_PURPLE = RusticDelight.item("bell_pepper_roll_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_purple") } }
    }
    val BELL_PEPPER_ROLL_RED = RusticDelight.item("bell_pepper_roll_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_red") } }
    }
    val BELL_PEPPER_ROLL_WHITE = RusticDelight.item("bell_pepper_roll_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_white") } }
    }
    val BELL_PEPPER_ROLL_YELLOW = RusticDelight.item("bell_pepper_roll_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_roll_yellow") } }
    }
    val BELL_PEPPER_SEEDS = RusticDelight.item(Blocks.BELL_PEPPERS, "bell_pepper_seeds") {
        localizedName("item.rusticdelight.bell_pepper_seeds")
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_seeds") } }
    }
    val BELL_PEPPER_SLICE_BLACK = RusticDelight.item("bell_pepper_slice_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_black") } }
    }
    val BELL_PEPPER_SLICE_BLUE = RusticDelight.item("bell_pepper_slice_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_blue") } }
    }
    val BELL_PEPPER_SLICE_GREEN = RusticDelight.item("bell_pepper_slice_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_green") } }
    }
    val BELL_PEPPER_SLICE_ORANGE = RusticDelight.item("bell_pepper_slice_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_orange") } }
    }
    val BELL_PEPPER_SLICE_PINK = RusticDelight.item("bell_pepper_slice_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_pink") } }
    }
    val BELL_PEPPER_SLICE_PURPLE = RusticDelight.item("bell_pepper_slice_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_purple") } }
    }
    val BELL_PEPPER_SLICE_RED = RusticDelight.item("bell_pepper_slice_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_red") } }
    }
    val BELL_PEPPER_SLICE_WHITE = RusticDelight.item("bell_pepper_slice_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_white") } }
    }
    val BELL_PEPPER_SLICE_YELLOW = RusticDelight.item("bell_pepper_slice_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_slice_yellow") } }
    }
    val BELL_PEPPER_SOUP = RusticDelight.item("bell_pepper_soup") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_soup") } }
    }
    val BELL_PEPPER_WHITE = RusticDelight.item("bell_pepper_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_white") } }
    }
    val BELL_PEPPER_YELLOW = RusticDelight.item("bell_pepper_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/bell_pepper_yellow") } }
    }
    val CALAMARI = RusticDelight.item("calamari") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/calamari") } }
    }
    val CALAMARI_ROLL = RusticDelight.item("calamari_roll") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/calamari_roll") } }
    }
    val CALAMARI_SLICE = RusticDelight.item("calamari_slice") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/calamari_slice") } }
    }
    val CALAMARI_SOUP = RusticDelight.item("calamari_soup") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/calamari_soup") } }
    }
    val CHERRY_BLOSSOM_CHEESECAKE_SLICE = RusticDelight.item("cherry_blossom_cheesecake_slice") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_cheesecake_slice") } }
    }
    val CHERRY_BLOSSOM_COFFEE = RusticDelight.item("cherry_blossom_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_coffee") } }
    }
    val CHERRY_BLOSSOM_COOKIE = RusticDelight.item("cherry_blossom_cookie") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_cookie") } }
    }
    val CHERRY_BLOSSOM_PANCAKE = RusticDelight.item("cherry_blossom_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_pancake") } }
    }
    val CHERRY_BLOSSOM_ROLL = RusticDelight.item("cherry_blossom_roll") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cherry_blossom_roll") } }
    }
    val CHOCOLATE_COFFEE = RusticDelight.item("chocolate_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/chocolate_coffee") } }
    }
    val CHOCOLATE_PANCAKE = RusticDelight.item("chocolate_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/chocolate_pancake") } }
    }
    val COFFEE_BEANS = RusticDelight.item(Blocks.COFFEE, "coffee_beans") {
        localizedName("item.rusticdelight.coffee_beans")
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_beans") } }
    }
    val COFFEE_BRAISED_BEEF = RusticDelight.item("coffee_braised_beef") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_braised_beef") } }
    }
    val COFFEE_CHEESECAKE_SLICE = RusticDelight.item("coffee_cheesecake_slice") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_cheesecake_slice") } }
    }
    val COFFEE_COOKIE = RusticDelight.item("coffee_cookie") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_cookie") } }
    }
    val COFFEE_PANCAKE = RusticDelight.item("coffee_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/coffee_pancake") } }
    }
    val COOKED_CALAMARI = RusticDelight.item("cooked_calamari") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cooked_calamari") } }
    }
    val COOKED_CALAMARI_SLICE = RusticDelight.item("cooked_calamari_slice") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cooked_calamari_slice") } }
    }
    val COOKING_OIL = RusticDelight.item("cooking_oil") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cooking_oil") } }
    }
    val COTTON_BOLL = RusticDelight.item("cotton_boll") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cotton_boll") } }
    }
    val COTTON_SEEDS = RusticDelight.item(Blocks.COTTON, "cotton_seeds") {
        localizedName("item.rusticdelight.cotton_seeds")
        modelDefinition { model = buildModel { getModel("rusticdelight:item/cotton_seeds") } }
    }
    val DARK_BELL_PEPPER_SEEDS = RusticDelight.item(Blocks.DARK_BELL_PEPPERS, "dark_bell_pepper_seeds") {
        localizedName("item.rusticdelight.dark_bell_pepper_seeds")
        modelDefinition { model = buildModel { getModel("rusticdelight:item/dark_bell_pepper_seeds") } }
    }
    val DARK_COFFEE = RusticDelight.item("dark_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/dark_coffee") } }
    }
    val FRIED_CALAMARI = RusticDelight.item("fried_calamari") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_calamari") } }
    }
    val FRIED_CHICKEN = RusticDelight.item("fried_chicken") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_chicken") } }
    }
    val FRIED_DOUGH = RusticDelight.item("fried_dough") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_dough") } }
    }
    val FRIED_DUMPLINGS = RusticDelight.item("fried_dumplings") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_dumplings") } }
    }
    val FRIED_FISH = RusticDelight.item("fried_fish") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_fish") } }
    }
    val FRIED_MUSHROOMS = RusticDelight.item("fried_mushrooms") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fried_mushrooms") } }
    }
    val FRUIT_BEIGNET = RusticDelight.item("fruit_beignet") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/fruit_beignet") } }
    }
    val GOLDEN_COFFEE_BEANS = RusticDelight.item("golden_coffee_beans") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/golden_coffee_beans") } }
    }
    val HONEY_COFFEE = RusticDelight.item("honey_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/honey_coffee") } }
    }
    val HONEY_PANCAKE = RusticDelight.item("honey_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/honey_pancake") } }
    }
    val MILK_COFFEE = RusticDelight.item("milk_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/milk_coffee") } }
    }
    val PALE_BELL_PEPPER_SEEDS = RusticDelight.item(Blocks.PALE_BELL_PEPPERS, "pale_bell_pepper_seeds") {
        localizedName("item.rusticdelight.pale_bell_pepper_seeds")
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pale_bell_pepper_seeds") } }
    }
    val PANCAKE = RusticDelight.item("pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pancake") } }
    }
    val POTATO_SALAD = RusticDelight.item("potato_salad") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/potato_salad") } }
    }
    val POTATO_SLICES = RusticDelight.item("potato_slices") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/potato_slices") } }
    }
    val PUMPKIN_COFFEE = RusticDelight.item("pumpkin_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pumpkin_coffee") } }
    }
    val PUMPKIN_PANCAKE = RusticDelight.item("pumpkin_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/pumpkin_pancake") } }
    }
    val ROASTED_BELL_PEPPER_BLACK = RusticDelight.item("roasted_bell_pepper_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_black") } }
    }
    val ROASTED_BELL_PEPPER_BLUE = RusticDelight.item("roasted_bell_pepper_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_blue") } }
    }
    val ROASTED_BELL_PEPPER_GREEN = RusticDelight.item("roasted_bell_pepper_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_green") } }
    }
    val ROASTED_BELL_PEPPER_ORANGE = RusticDelight.item("roasted_bell_pepper_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_orange") } }
    }
    val ROASTED_BELL_PEPPER_PINK = RusticDelight.item("roasted_bell_pepper_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_pink") } }
    }
    val ROASTED_BELL_PEPPER_PURPLE = RusticDelight.item("roasted_bell_pepper_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_purple") } }
    }
    val ROASTED_BELL_PEPPER_RED = RusticDelight.item("roasted_bell_pepper_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_red") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_BLACK = RusticDelight.item("roasted_bell_pepper_slice_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_black") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_BLUE = RusticDelight.item("roasted_bell_pepper_slice_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_blue") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_GREEN = RusticDelight.item("roasted_bell_pepper_slice_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_green") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_ORANGE = RusticDelight.item("roasted_bell_pepper_slice_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_orange") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_PINK = RusticDelight.item("roasted_bell_pepper_slice_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_pink") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_PURPLE = RusticDelight.item("roasted_bell_pepper_slice_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_purple") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_RED = RusticDelight.item("roasted_bell_pepper_slice_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_red") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_WHITE = RusticDelight.item("roasted_bell_pepper_slice_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_white") } }
    }
    val ROASTED_BELL_PEPPER_SLICE_YELLOW = RusticDelight.item("roasted_bell_pepper_slice_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_slice_yellow") } }
    }
    val ROASTED_BELL_PEPPER_WHITE = RusticDelight.item("roasted_bell_pepper_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_white") } }
    }
    val ROASTED_BELL_PEPPER_YELLOW = RusticDelight.item("roasted_bell_pepper_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_bell_pepper_yellow") } }
    }
    val ROASTED_COFFEE_BEANS = RusticDelight.item("roasted_coffee_beans") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/roasted_coffee_beans") } }
    }
    val SPRING_ROLLS = RusticDelight.item("spring_rolls") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/spring_rolls") } }
    }
    val STUFFED_BELL_PEPPER_BLACK = RusticDelight.item("stuffed_bell_pepper_black") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_black") } }
    }
    val STUFFED_BELL_PEPPER_BLUE = RusticDelight.item("stuffed_bell_pepper_blue") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_blue") } }
    }
    val STUFFED_BELL_PEPPER_GREEN = RusticDelight.item("stuffed_bell_pepper_green") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_green") } }
    }
    val STUFFED_BELL_PEPPER_ORANGE = RusticDelight.item("stuffed_bell_pepper_orange") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_orange") } }
    }
    val STUFFED_BELL_PEPPER_PINK = RusticDelight.item("stuffed_bell_pepper_pink") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_pink") } }
    }
    val STUFFED_BELL_PEPPER_PURPLE = RusticDelight.item("stuffed_bell_pepper_purple") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_purple") } }
    }
    val STUFFED_BELL_PEPPER_RED = RusticDelight.item("stuffed_bell_pepper_red") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_red") } }
    }
    val STUFFED_BELL_PEPPER_WHITE = RusticDelight.item("stuffed_bell_pepper_white") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_white") } }
    }
    val STUFFED_BELL_PEPPER_YELLOW = RusticDelight.item("stuffed_bell_pepper_yellow") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/stuffed_bell_pepper_yellow") } }
    }
    val SWEET_SALAD = RusticDelight.item("sweet_salad") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/sweet_salad") } }
    }
    val SYRUP = RusticDelight.item("syrup") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup") } }
    }
    val SYRUP_CHEESECAKE_SLICE = RusticDelight.item("syrup_cheesecake_slice") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup_cheesecake_slice") } }
    }
    val SYRUP_COFFEE = RusticDelight.item("syrup_coffee") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup_coffee") } }
    }
    val SYRUP_COOKIE = RusticDelight.item("syrup_cookie") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup_cookie") } }
    }
    val SYRUP_SANDWICH = RusticDelight.item("syrup_sandwich") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/syrup_sandwich") } }
    }
    val VEGETABLE_PANCAKE = RusticDelight.item("vegetable_pancake") {
        modelDefinition { model = buildModel { getModel("rusticdelight:item/vegetable_pancake") } }
    }

}
