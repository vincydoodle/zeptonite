package com.example.mod;

import com.example.mod.ModBlocks;
import dev.vincydoodle.zeptonite.Manipulators;
import dev.vincydoodle.zeptonite.api.ResourceManipulator;

public class Main {
    public static final String MODID = "examplemod";

    public Main() {
        Manipulators.register(ModBlocks.coolBlock);
        Manipulators.register(new ResourceManipulator("examplemod", "ExampleMod Resources"));
    }
}