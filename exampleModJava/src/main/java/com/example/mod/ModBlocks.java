package com.example.mod;

import dev.vincydoodle.zeptonite.api.BlockManipulator;
import dev.vincydoodle.zeptonite.api.EntangleBlockClass;
import dev.vincydoodle.zeptonite.api.EntangleBlockProperties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class ModBlocks {
    public static final BlockManipulator coolBlock = new BlockManipulator(Main.MODID, "cool_block");

    @EntangleBlockProperties(namespace = Main.MODID, name = "cool_block")
    public static BlockBehaviour.Properties coolBlockProperties() {
        return BlockBehaviour.Properties.of()
                .bounceRestitution(0.4f)
                .strength(0.8f)
                .sound(BlockSoundSets.BONE_BLOCK);
    }

    @EntangleBlockClass(namespace = Main.MODID, name = "cool_block")
    public static class CoolBlock extends Block {
        public CoolBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }
}
