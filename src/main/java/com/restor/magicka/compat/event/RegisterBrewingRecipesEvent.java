package com.restor.magicka.compat.event;

import net.minecraft.world.item.alchemy.PotionBrewing;

public class RegisterBrewingRecipesEvent extends Event {
    private final PotionBrewing.Builder builder;

    public RegisterBrewingRecipesEvent(PotionBrewing.Builder builder) {
        this.builder = builder;
    }

    public PotionBrewing.Builder getBuilder() {
        return builder;
    }
}
