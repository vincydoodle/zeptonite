package com.example.mod

import dev.vincydoodle.zeptonite.api.BlockManipulator
import dev.vincydoodle.zeptonite.api.EntangleBlockClass
import dev.vincydoodle.zeptonite.api.EntangleBlockProperties
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.sounds.BlockSoundSets
import net.minecraft.world.level.block.state.BlockBehaviour

object ModBlocks {
    val coolBlock: BlockManipulator = BlockManipulator(MODID, "cool_block")

    @EntangleBlockProperties(namespace = MODID, name = "cool_block")
    fun coolBlockProperties(): BlockBehaviour.Properties {
        return BlockBehaviour.Properties.of()
            .bounceRestitution(0.4f)
            .strength(0.8f)
            .sound(BlockSoundSets.BONE_BLOCK)
    }

    @EntangleBlockClass(namespace = MODID, name = "cool_block")
    class CoolBlock(properties: Properties): Block(properties)
}