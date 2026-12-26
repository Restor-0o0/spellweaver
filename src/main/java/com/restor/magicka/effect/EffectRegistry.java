package com.restor.magicka.effect;

import com.google.gson.JsonObject;
import com.restor.magicka.EffectGraph;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Type-to-implementation registry for effect graph nodes. */
public final class EffectRegistry {
    private static final Map<String, Effect> EFFECTS = new LinkedHashMap<>();

    static {
        EntityEffects.all().forEach(EffectRegistry::register);
        WorldEffects.all().forEach(EffectRegistry::register);
    }

    public static void register(Effect effect) {
        EFFECTS.put(effect.type(), effect);
    }

    public static Effect get(String type) {
        return EFFECTS.get(type);
    }

    public static boolean contains(String type) {
        return EFFECTS.containsKey(type);
    }

    public static Collection<String> types() {
        return Collections.unmodifiableSet(EFFECTS.keySet());
    }

    public static float affectEntity(EffectContext.Entity context, List<JsonObject> graph) {
        float damage = 0;
        for (JsonObject node : graph) {
            Effect effect = EFFECTS.get(EffectGraph.text(node, "type", ""));
            if (effect != null) damage += effect.entity(context, node);
        }
        return damage;
    }

    public static void affectWorld(EffectContext.World context, List<JsonObject> graph) {
        for (JsonObject node : graph) {
            Effect effect = EFFECTS.get(EffectGraph.text(node, "type", ""));
            if (effect != null) effect.world(context, node);
        }
    }

    private EffectRegistry() {}
}
