package com.example.mod

import dev.vincydoodle.zeptonite.Multiplexers.register
import dev.vincydoodle.zeptonite.api.multiplexing.ResourceMultiplexer
import java.security.SecureRandom

const val MODID: String = "examplemod"

class Main {
    init {
        register(ModBlocks.coolBlock)
        register(ModItems.coolItem)
        register(ResourceMultiplexer("examplemod", "ExampleMod Resources"))
    }
}