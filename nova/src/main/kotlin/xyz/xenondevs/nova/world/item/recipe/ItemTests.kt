package xyz.xenondevs.nova.world.item.recipe

import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey as NmsTagKey
import net.minecraft.world.item.Item as NmsItem
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.inventory.RecipeChoice
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.identifier
import xyz.xenondevs.nova.util.item.namelessCopyOrSelf
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.item.itemType
import xyz.xenondevs.nova.world.item.novaItem

interface ItemTest {
    fun test(item: ItemStack): Boolean
}

interface SingleItemTest : ItemTest {
    val example: ItemStack
}

interface MultiItemTest : ItemTest {
    val examples: List<ItemStack>
}

class ItemTypeTest(private val type: ItemType, override val example: ItemStack = type.createItemStack()) : SingleItemTest {
    
    override fun test(item: ItemStack): Boolean {
        return item.itemType == type
    }
    
}

class TagTest(private val tag: Tag<Material>, override val examples: List<ItemStack> = tag.values.map(::ItemStack)) : MultiItemTest {
    
    private val nmsTagKey: NmsTagKey<NmsItem> = NmsTagKey.create(Registries.ITEM, tag.key.identifier)
    
    override fun test(item: ItemStack): Boolean {
        return item.unwrap().`is`(nmsTagKey)
    }
    
}

class ItemTagTest(
    private val tagKey: NmsTagKey<NmsItem>,
    override val examples: List<ItemStack> = BuiltInRegistries.ITEM.get(tagKey)
        .map { holderSet -> holderSet.map { it.value().defaultInstance.asBukkitCopy() } }
        .orElse(emptyList())
) : MultiItemTest {
    
    override fun test(item: ItemStack): Boolean {
        return item.unwrap().`is`(tagKey)
    }
    
}

class NovaIdTest(private val id: String, override val example: ItemStack) : SingleItemTest {
    
    override fun test(item: ItemStack): Boolean {
        return item.novaItem?.key?.asString() == id
    }
    
}

class NovaNameTest(private val name: String, override val examples: List<ItemStack>) : MultiItemTest {
    
    override fun test(item: ItemStack): Boolean {
        return item.novaItem?.key?.value() == name
    }
    
}

class ComplexTest(override val example: ItemStack) : SingleItemTest {
    
    override fun test(item: ItemStack): Boolean {
        val testStack = item.namelessCopyOrSelf
        return example.isSimilar(testStack)
    }
    
}

@Suppress("NonExtendableApiUsage")
class CustomRecipeChoice(internal val tests: List<ItemTest>) : RecipeChoice {
    
    private val _itemStacks: List<ItemStack> = tests.flatMap {
        when (it) {
            is SingleItemTest -> listOf(it.example)
            is MultiItemTest -> it.examples
            else -> throw UnsupportedOperationException()
        }
    }
    
    internal val itemStacks: List<ItemStack>
        get() = _itemStacks.map(ItemStack::clone)
    
    @Deprecated("Deprecated in RecipeChoice")
    override fun getItemStack(): ItemStack {
        return itemStacks.getOrNull(0) ?: ItemStack.empty()
    }
    
    override fun clone(): RecipeChoice = this
    
    override fun test(item: ItemStack): Boolean {
        return tests.any { it.test(item) }
    }
    
}