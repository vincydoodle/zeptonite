package com.example.mod

import dev.vincydoodle.zeptonite.api.AsClass
import dev.vincydoodle.zeptonite.api.WithProperties
import dev.vincydoodle.zeptonite.api.multiplexing.BlockMultiplexer
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.sounds.BlockSoundSets
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders

object ModBlocks {
    val coolBlock: BlockMultiplexer = BlockMultiplexer(MODID, "cool_block")

    @WithProperties(namespace = MODID, name = "cool_block")
    fun coolBlockProperties(): BlockBehaviour.Properties {
        return BlockBehaviour.Properties.of()
            .bounceRestitution(2.0f)
            .strength(0.8f)
            .sound(BlockSoundSets.BONE_BLOCK)
    }


    @WithProperties(namespace = MODID, name = "cool_block")
    fun coolBlockItemProperties(): Item.Properties {
        return Item.Properties()
            .cookingFuel(ContextIntProviders.COOKING_TIME_WOOD_BLOCKS)
    }

    @AsClass(namespace = MODID, name = "cool_block")
    class CoolBlock(properties: Properties) : Block(properties)
}