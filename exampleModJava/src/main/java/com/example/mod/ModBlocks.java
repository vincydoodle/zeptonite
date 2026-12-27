package com.example.mod;

import dev.vincydoodle.zeptonite.api.AsClass;
import dev.vincydoodle.zeptonite.api.WithProperties;
import dev.vincydoodle.zeptonite.api.manipulation.BlockManipulator;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

public class ModBlocks {
    public static final BlockManipulator coolBlock = new BlockManipulator(Main.MODID, "cool_block");

    @WithProperties(namespace = Main.MODID, name = "cool_block")
    public static BlockBehaviour.Properties coolBlockProperties() {
        return BlockBehaviour.Properties.of()
                .bounceRestitution(0.4f)
                .strength(0.8f)
                .sound(BlockSoundSets.BONE_BLOCK);
    }


    @WithProperties(namespace = Main.MODID, name = "cool_block")
    public static Item.Properties coolBlockItemProperties() {
        return new Item.Properties()
                .cookingFuel(ContextIntProviders.COOKING_TIME_WOOD_BLOCKS);
    }

    @AsClass(namespace = Main.MODID, name = "cool_block")
    public static class CoolBlock extends Block {
        public CoolBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }
    }
}
