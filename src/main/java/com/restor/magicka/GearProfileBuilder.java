package com.restor.magicka;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Mutable accumulator used once while building an immutable player gear profile. */
public final class GearProfileBuilder {
    final List<GearItem> items = new ArrayList<>();
    final int[] deltas = new int[MagicStats.COUNT];
    final Set<MagicGear.Trait> traits = EnumSet.noneOf(MagicGear.Trait.class);
    final List<GearRule> rules = new ArrayList<>();
    final Map<SpellFormula, JsonObject> patches = new HashMap<>();
    final double[] bias = {1, 1, 1, 1, 1};
    final Map<Element, Element> swaps = new EnumMap<>(Element.class);
    final Set<Element> infusions = EnumSet.noneOf(Element.class);

    public GearProfileBuilder addItem(GearItem item) {
        items.add(item);
        return this;
    }

    public GearProfileBuilder stats(Map<MagicStats.Stat, Integer> stats) {
        stats.forEach((stat, delta) -> deltas[stat.ordinal()] += delta);
        return this;
    }

    public GearProfileBuilder traits(Set<MagicGear.Trait> traits) {
        this.traits.addAll(traits);
        return this;
    }

    public GearProfileBuilder rules(List<GearRule> rules) {
        this.rules.addAll(rules);
        return this;
    }

    public GearProfileBuilder patches(Map<SpellFormula, JsonObject> patches) {
        patches.forEach(
                (formula, patch) ->
                        merge(
                                this.patches.computeIfAbsent(formula, key -> new JsonObject()),
                                patch));
        return this;
    }

    public GearProfileBuilder swaps(Map<Element, Element> swaps) {
        this.swaps.putAll(swaps);
        return this;
    }

    public GearProfileBuilder infusions(Set<Element> infusions) {
        this.infusions.addAll(infusions);
        return this;
    }

    public GearProfileBuilder bias(int index, double multiplier) {
        bias[index] *= multiplier;
        return this;
    }

    static void merge(JsonObject target, JsonObject patch) {
        for (Map.Entry<String, JsonElement> field : patch.entrySet()) {
            JsonElement value = field.getValue();
            if (value.isJsonNull()) target.remove(field.getKey());
            else if (value.isJsonObject()
                    && target.has(field.getKey())
                    && target.get(field.getKey()).isJsonObject())
                merge(target.getAsJsonObject(field.getKey()), value.getAsJsonObject());
            else target.add(field.getKey(), value.deepCopy());
        }
    }
}
