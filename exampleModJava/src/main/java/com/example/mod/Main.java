package com.example.mod;

import dev.vincydoodle.zeptonite.Multiplexers;
import dev.vincydoodle.zeptonite.api.multiplexing.ResourceMultiplexer;

public class Main {
    public static final String MODID = "examplemod";

    public Main() {
        Multiplexers.register(ModBlocks.coolBlock);
        Multiplexers.register(ModItems.coolItem);
        Multiplexers.register(new ResourceMultiplexer("examplemod", "ExampleMod Resources"));
    }
}