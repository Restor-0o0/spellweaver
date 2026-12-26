package com.restor.magicka;

import com.google.gson.*;

import net.minecraft.resources.ResourceLocation;

import java.util.*;

/** Immutable parsed spell definition with formula, graph and delivery data. */
public record SpellDefinition(
        ResourceLocation id,
        SpellFormula formula,
        String name,
        String tier,
        String tags,
        SpellShape shape,
        OriginMode origin,
        int castTicks,
        List<JsonObject> effects,
        List<JsonObject> selfEffects,
        String selfMode,
        JsonObject delivery,
        JsonObject construction,
        String primaryText,
        String selfText,
        JsonObject source) {
    public static SpellDefinition parse(ResourceLocation id, JsonObject json) {
        JsonObject f = json.getAsJsonObject("formula");
        if (f == null) throw new IllegalArgumentException(id + ": missing formula");
        for (String key : f.keySet()) Element.valueOf(key.toUpperCase(Locale.ROOT));
        SpellFormula formula =
                new SpellFormula(
                        count(f, "fire"),
                        count(f, "water"),
                        count(f, "cold"),
                        count(f, "lightning"),
                        count(f, "earth"),
                        count(f, "life"),
                        count(f, "arcane"),
                        count(f, "death"),
                        count(f, "steam"),
                        count(f, "ice"),
                        count(f, "shield"),
                        count(f, "magma"));
        if (formula.size() == 0) throw new IllegalArgumentException(id + ": empty recipe");
        JsonObject self = object(json, "self");
        List<JsonObject> effects = graph(json, "effects");
        if (effects.isEmpty()) throw new IllegalArgumentException(id + ": empty effect graph");
        List<JsonObject> selfEffects =
                self.has("effects") ? graph(self, "effects") : genericSelf(formula);
        String mode = string(self, "mode", "generic");
        if (!Set.of(
                        "generic",
                        "effects",
                        "nova",
                        "dash",
                        "zone",
                        "summon",
                        "construct",
                        "meteor",
                        "legend")
                .contains(mode)) throw new IllegalArgumentException("Unknown self mode " + mode);
        if (!Set.of("default", "instant", "channel", "epic")
                .contains(string(json, "cast_mode", "default")))
            throw new IllegalArgumentException(
                    "Unknown cast mode " + string(json, "cast_mode", ""));
        String keys = string(json, "incantation", string(json, "keys", ""));
        if (!keys.isEmpty()) {
            SpellFormula spoken = ritual(id, keys);
            if (!spoken.equals(formula))
                throw new IllegalArgumentException(id + ": keys do not spell the formula");
        } else if (formula.derived()
                && !string(json, "tier", "Generic Fusion").equals("Generic Fusion"))
            throw new IllegalArgumentException(
                    id + ": a named spell with derived elements needs its keys");
        JsonObject construction = object(json, "construction");
        String material = string(construction, "material", "earth");
        if (!Set.of("earth", "ice", "root", "arcane", "copper").contains(material))
            throw new IllegalArgumentException("Unknown material " + material);
        return new SpellDefinition(
                id,
                formula,
                string(json, "name", id.getPath()),
                string(json, "tier", "Generic Fusion"),
                string(json, "tags", ""),
                SpellShape.valueOf(string(json, "shape", "projectile").toUpperCase(Locale.ROOT)),
                OriginMode.valueOf(string(json, "origin", "caster_front").toUpperCase(Locale.ROOT)),
                integer(
                        json,
                        "cast_ticks",
                        new int[] {0, 5, 9, 14, 20, 27}[formula.size()],
                        1,
                        200),
                effects,
                selfEffects,
                mode,
                object(json, "delivery"),
                construction,
                string(json, "primary", ""),
                string(json, "self_description", ""),
                json.deepCopy());
    }

    /** Datapacks may omit Self: literal elemental rules still execute. */
    private static List<JsonObject> genericSelf(SpellFormula formula) {
        var result = new ArrayList<JsonObject>();
        int fire = formula.total(Element.FIRE),
                water = formula.total(Element.WATER),
                cold = formula.total(Element.COLD);
        if (water > 0) result.add(node("set_wet", "duration_ticks", 100 + 60 * water));
        if (fire > 0 && water > 0) {
            result.add(status("obscured", 40 + 20 * water, 1));
            var shock = node("thermal_shock", "amount", 2 * fire);
            shock.addProperty("duration_ticks", 80);
            result.add(shock);
        }
        if (fire > 0) {
            var damage = node("deal_damage", "amount", 2 * fire);
            damage.addProperty("element", "fire");
            result.add(damage);
            result.add(node("modify_temperature", "amount", 40 * fire));
        }
        if (cold > 0) {
            result.add(node("modify_temperature", "amount", -40 * cold));
            if (water > 0) result.add(status("chilled", 100 + 40 * cold, cold));
            if (water > 0 && cold >= 2) result.add(status("frozen", 40, 1));
        }
        if (formula.lightning() > 0)
            result.add(node("add_charge", "amount", 35 * formula.lightning()));
        if (formula.earth() > 0) {
            result.add(status("stone_shell", 140, formula.earth()));
            result.add(status("chilled", 110, formula.earth()));
        }
        if (formula.life() > 0) {
            result.add(node("heal", "amount", 2 * formula.life()));
            result.add(status("regenerating", 140, formula.life()));
        }
        if (formula.arcane() > 0) result.add(status("arcane_unstable", 100, formula.arcane()));
        if (formula.death() > 0) result.add(status("withering", 80, formula.death()));
        return List.copyOf(result);
    }

    private static JsonObject node(String type, String key, int value) {
        var n = new JsonObject();
        n.addProperty("type", type);
        n.addProperty(key, value);
        return n;
    }

    private static JsonObject status(String status, int duration, int strength) {
        var n = node("apply_status", "duration_ticks", duration);
        n.addProperty("status", status);
        n.addProperty("strength", strength);
        return n;
    }

    private static int count(JsonObject f, String key) {
        return integer(f, key, 0, 0, Formula.MAX);
    }

    public static JsonObject object(JsonObject json, String key) {
        return json.has(key) ? json.getAsJsonObject(key).deepCopy() : new JsonObject();
    }

    public static String string(JsonObject json, String key, String fallback) {
        return json.has(key) ? json.get(key).getAsString() : fallback;
    }

    public String incantation() {
        return string(source, "incantation", string(source, "keys", ""));
    }

    public boolean ultimate() {
        return source.has("ultimate") && source.get("ultimate").getAsBoolean();
    }

    /**
     * Generic fusions answer to their elements in any order; every named spell is one exact
     * sequence.
     */
    public boolean ordered() {
        return !tier.equals("Generic Fusion");
    }

    /**
     * The keys a named spell is typed with: an authored incantation or key order, otherwise its
     * elements shuffled by id.
     */
    public List<Element> keys() {
        String order = string(source, "incantation", string(source, "keys", ""));
        if (!ordered()) return formula.elements();
        if (order.isEmpty()) {
            var elements = new ArrayList<>(formula.elements());
            java.util.Collections.shuffle(elements, new java.util.Random(id.toString().hashCode()));
            return elements;
        }
        var elements = new ArrayList<Element>();
        for (int i = 0; i < order.length(); i++) elements.add(Element.byCode(order.charAt(i)));
        return elements;
    }

    /** The queue a named spell must leave once its keys have fused. */
    public List<Element> spoken() {
        return ordered() ? Reactions.fused(keys()) : formula.elements();
    }

    public Formula spokenFormula() {
        Formula ordered = new Formula();
        for (Element element : spoken()) ordered.add(element);
        return ordered;
    }

    public int spokenPacked() {
        return spokenFormula().packed();
    }

    private static SpellFormula ritual(ResourceLocation id, String order) {
        var keys = new ArrayList<Element>();
        for (int i = 0; i < order.length(); i++) {
            Element element = Element.byCode(order.charAt(i));
            if (element == null || !element.base())
                throw new IllegalArgumentException(id + ": bad keys " + order);
            keys.add(element);
        }
        Formula formula = new Formula();
        for (Element element : Reactions.fused(keys))
            if (!formula.add(element))
                throw new IllegalArgumentException(id + ": too many elements in " + order);
        return formula.key();
    }

    public static int integer(JsonObject json, String key, int fallback, int min, int max) {
        if (!json.has(key)) return fallback;
        double number = json.get(key).getAsDouble();
        if (!Double.isFinite(number)
                || number != Math.floor(number)
                || number < min
                || number > max)
            throw new IllegalArgumentException("Invalid " + key + ": " + number);
        return (int) number;
    }

    public double number(String key, double fallback) {
        double value = delivery.has(key) ? delivery.get(key).getAsDouble() : fallback;
        if (!Double.isFinite(value)) return fallback;
        return Math.clamp(value, 0, 72000);
    }

    public String langKey() {
        return "spell." + id.getNamespace() + "." + id.getPath();
    }

    public net.minecraft.network.chat.MutableComponent displayName() {
        if (source.has("fusion") && name.equals("Shield"))
            return net.minecraft.network.chat.Component.translatableWithFallback(
                    "spell.magicka.generic_shield", "Shield");
        if (!source.has("fusion")) return text("", name);
        var parts = net.minecraft.network.chat.Component.literal("");
        for (Element e : Element.values()) {
            int n = formula.count(e);
            if (n == 0) continue;
            if (!parts.getSiblings().isEmpty()) parts.append(" · ");
            parts.append(net.minecraft.network.chat.Component.translatable(e.key()));
            if (n > 1) parts.append(" ×" + n);
        }
        return net.minecraft.network.chat.Component.translatable("spell.magicka.fusion", parts);
    }

    public net.minecraft.network.chat.MutableComponent primaryDescription() {
        return text(".desc", primaryText);
    }

    public net.minecraft.network.chat.MutableComponent selfDescription() {
        return text(".self", selfText);
    }

    public net.minecraft.network.chat.MutableComponent primaryBrief() {
        return net.minecraft.network.chat.Component.translatableWithFallback(
                langKey() + ".brief", primaryDescription().getString().replace("%", "%%"));
    }

    public net.minecraft.network.chat.MutableComponent selfBrief() {
        return net.minecraft.network.chat.Component.translatableWithFallback(
                langKey() + ".self_brief", selfDescription().getString().replace("%", "%%"));
    }

    private net.minecraft.network.chat.MutableComponent text(String suffix, String fallback) {
        return net.minecraft.network.chat.Component.translatableWithFallback(
                langKey() + suffix, fallback.replace("%", "%%"));
    }

    public boolean channeled() {
        String mode = string(source, "cast_mode", "default");
        if (!mode.equals("default")) return mode.equals("channel");
        return switch (shape) {
            case BEAM, SPRAY, BRIDGE, STAIR, RAMP, GROWTH -> true;
            case CHAIN -> formula.size() >= 4;
            default -> false;
        };
    }

    public boolean epic() {
        return string(source, "cast_mode", "default").equals("epic");
    }

    public int budget() {
        int budget =
                integer(
                        construction,
                        "budget",
                        new int[] {0, 1, 3, 8, 16, 28}[formula.size()],
                        1,
                        4096);
        return construction.has("uncapped")
                ? budget
                : Math.min(MagicConfig.MAX_BLOCKS.get(), budget);
    }

    public int interval() {
        return integer(construction, "interval_ticks", material().equals("ice") ? 2 : 4, 1, 40);
    }

    public String material() {
        return string(construction, "material", "earth");
    }

    public boolean floating() {
        return construction.has("floating") && construction.get("floating").getAsBoolean();
    }

    public static List<JsonObject> graph(JsonObject json, String field) {
        if (!json.has(field)) return List.of();
        var result = new ArrayList<JsonObject>();
        for (JsonElement e : json.getAsJsonArray(field)) {
            JsonObject node = e.getAsJsonObject().deepCopy();
            EffectGraph.validate(node, 0);
            result.add(node);
        }
        if (result.size() > 64) throw new IllegalArgumentException("Effect graph too large");
        return List.copyOf(result);
    }
}
