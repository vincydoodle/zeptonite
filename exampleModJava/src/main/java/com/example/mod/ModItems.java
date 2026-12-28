package com.example.mod;

import dev.vincydoodle.zeptonite.api.AsClass;
import dev.vincydoodle.zeptonite.api.WithProperties;
import dev.vincydoodle.zeptonite.api.multiplexing.ItemMultiplexer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;

public class ModItems {
    public static final ItemMultiplexer coolItem = new ItemMultiplexer(Main.MODID, "cool_item");

    @WithProperties(namespace = Main.MODID, name = "cool_item")
    public static Item.Properties coolItemProperties() {
        FoodProperties food = new FoodProperties.Builder()
                .alwaysEdible()
                .nutrition(40)
                .saturationModifier(10)
                .build();

        return new Item.Properties().food(food);
    }

    @AsClass(namespace = Main.MODID, name = "cool_item")
    public static class CoolItem extends Item {
        public CoolItem(Item.Properties properties) {
            super(properties);
        }
    }
}
