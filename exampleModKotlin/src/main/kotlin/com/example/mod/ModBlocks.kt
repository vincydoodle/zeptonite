package com.example.mod

import dev.vincydoodle.zeptonite.api.AsClass
import dev.vincydoodle.zeptonite.api.WithProperties
import dev.vincydoodle.zeptonite.api.manipulation.BlockManipulator
import net.minecraft.world.food.FoodProperties
import net.minecraft.world.item.Item
import net.minecraft.world.item.component.Consumables
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.sounds.BlockSoundSets
import net.minecraft.world.level.block.state.BlockBehaviour


object ModBlocks {
    val coolBlock: BlockManipulator = BlockManipulator(MODID, "cool_block")

    @WithProperties(namespace = MODID, name = "cool_block")
    fun coolBlockProperties(): BlockBehaviour.Properties {
        return BlockBehaviour.Properties.of()
            .bounceRestitution(0.4f)
            .strength(0.8f)
            .sound(BlockSoundSets.BONE_BLOCK)
    }

    @WithProperties(namespace = MODID, name = "cool_block")
    fun edibleCoolBlock(): Item.Properties {
        val food = FoodProperties.Builder()
            .nutrition(4)
            .saturationModifier(0.3f)
            .alwaysEdible()
            .build()


        return Item.Properties().food(food, Consumables.DEFAULT_FOOD)
    }

    @AsClass(namespace = MODID, name = "cool_block")
    class CoolBlock(properties: Properties): Block(properties)
}