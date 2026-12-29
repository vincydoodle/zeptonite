package com.example.mod;

import dev.vincydoodle.zeptonite.Multiplexers;
import dev.vincydoodle.zeptonite.api.multiplexing.BlockMultiplexer;
import dev.vincydoodle.zeptonite.api.multiplexing.ItemMultiplexer;
import dev.vincydoodle.zeptonite.api.multiplexing.ResourceMultiplexer;

public class Main {
    public static final String MODID = "examplemod";

    public Main() {
        long start = System.nanoTime();

        for (int i = 0; i < 500000; i++) {
            Multiplexers.register(new BlockMultiplexer(MODID, "bench_block_" + i, i % 2 == 0));
        }
        for (int i = 0; i < 500000; i++) {
            Multiplexers.register(new ItemMultiplexer(MODID, "bench_item_" + i));
        }

        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        System.out.println("[Zeptonite(BENCH)]: Queued 500000 blocks + 500000 items in " + elapsedMs + " ms");
//        Multiplexers.register(ModBlocks.coolBlock);
//        Multiplexers.register(ModItems.coolItem);
        Multiplexers.register(new ResourceMultiplexer("examplemod", "ExampleMod Resources"));
    }
}