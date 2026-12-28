package com.example.mod

import dev.vincydoodle.zeptonite.api.AsClass
import dev.vincydoodle.zeptonite.api.WithProperties
import dev.vincydoodle.zeptonite.api.multiplexing.ItemMultiplexer
import net.minecraft.world.food.FoodProperties
import net.minecraft.world.item.Item

object ModItems {
    val coolItem: ItemMultiplexer = ItemMultiplexer(MODID, "cool_item")

    @WithProperties(namespace = MODID, name = "cool_item")
    fun coolItemProperties(): Item.Properties {
        val food = FoodProperties.Builder()
            .alwaysEdible()
            .nutrition(40)
            .saturationModifier(10f)
            .build()

        return Item.Properties().food(food)
    }

    @AsClass(namespace = MODID, name = "cool_item")
    class CoolItem(properties: Properties) : Item(properties)
}