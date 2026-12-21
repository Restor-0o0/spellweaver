package com.restor.magicka;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class MagicBunItem extends Item {
    public MagicBunItem(Properties properties){super(properties);}
    @Override public boolean isFoil(ItemStack stack){return true;}
}
