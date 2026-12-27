package com.example.mod;

import dev.vincydoodle.zeptonite.Manipulators;
import dev.vincydoodle.zeptonite.api.manipulation.ResourceManipulator;

public class Main {
    public static final String MODID = "examplemod";

    public Main() {
        Manipulators.register(ModBlocks.coolBlock);
        Manipulators.register(new ResourceManipulator("examplemod", "ExampleMod Resources"));
    }
}