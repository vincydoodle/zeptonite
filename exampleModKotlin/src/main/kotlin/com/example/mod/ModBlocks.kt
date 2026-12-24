package com.example.mod

import dev.vincydoodle.zeptonite.api.BlockManipulator
import dev.vincydoodle.zeptonite.api.EntangleBlockProperties
import net.minecraft.world.level.block.sounds.BlockSoundSets
import net.minecraft.world.level.block.state.BlockBehaviour

object ModBlocks {
    val coolBlock = BlockManipulator(MODID, "cool_block")

    @EntangleBlockProperties(MODID, "cool_block")
    fun coolBlockProperties(): BlockBehaviour.Properties = BlockBehaviour.Properties.of()
        .bounceRestitution(0.4f)
        .strength(0.8f)
        .sound(BlockSoundSets.BONE_BLOCK)
}