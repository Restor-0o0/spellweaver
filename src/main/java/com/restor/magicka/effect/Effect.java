package com.restor.magicka.effect;

import com.google.gson.JsonObject;

/** One JSON effect node; registry dispatches entity and world behavior by type. */
public interface Effect {
    String type();

    default void validate(JsonObject node) {}

    default float entity(EffectContext.Entity context, JsonObject node) {
        return 0;
    }

    default void world(EffectContext.World context, JsonObject node) {}
}
