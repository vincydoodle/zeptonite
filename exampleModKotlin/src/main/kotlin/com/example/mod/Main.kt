package com.example.mod

import com.example.mod.ModBlocks.coolBlock
import dev.vincydoodle.zeptonite.Manipulators
import dev.vincydoodle.zeptonite.api.manipulation.ResourceManipulator

const val MODID: String = "examplemodk"

class Main {
    init {
        Manipulators.register(coolBlock)
        Manipulators.register(ResourceManipulator("examplemod", "ExampleMod Resources"))
    }
}