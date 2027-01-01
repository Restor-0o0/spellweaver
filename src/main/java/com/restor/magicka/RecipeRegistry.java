package com.restor.magicka;

import com.google.gson.*;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraft.util.profiling.ProfilerFiller;
import com.restor.magicka.compat.event.SubscribeEvent;
import com.restor.magicka.compat.event.AddReloadListenerEvent;
import com.restor.magicka.compat.event.OnDatapackSyncEvent;
import com.restor.magicka.compat.network.PacketDistributor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Loads spell definitions from datapacks and resolves formulas. */
public final class RecipeRegistry {
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    public static final int CATALOG_SIZE = 371;
    private static final List<ResourceLocation> INDEX = readIndex();
    private static final Map<ResourceLocation, Integer> POSITIONS = positions();
    private static final Loaded BASE = loadBase();
    private static volatile Loaded server = BASE;
    private static volatile Loaded client = BASE;
    private static volatile Map<ResourceLocation, SpellDefinition> serverIds = ids(BASE);
    private static volatile Map<ResourceLocation, SpellDefinition> clientIds = serverIds;
    private static int clientRevision;
    private static volatile List<SpellDefinition> clientSorted = sortClient(BASE.all());

    private record Loaded(
            Map<SpellFormula, SpellDefinition> formulas,
            Map<Integer, SpellDefinition> ordered,
            List<SpellDefinition> all) {}

    public static int clientRevision() {
        return clientRevision;
    }

    public static int catalogPosition(ResourceLocation id) {
        return POSITIONS.getOrDefault(id, Integer.MAX_VALUE);
    }

    public static Collection<SpellDefinition> baseRecipes() {
        return BASE.all();
    }

    public static Collection<SpellDefinition> recipes() {
        return server.all();
    }

    public static List<SpellDefinition> clientRecipes() { return clientSorted; }
    private static List<SpellDefinition> sortClient(Collection<SpellDefinition> all) {
        return all.stream().sorted(Comparator.comparingInt((SpellDefinition d) -> d.formula().size()).thenComparing(d -> d.id().toString())).toList();
    }

    public static SpellDefinition resolve(SpellFormula formula) {
        var value = server.formulas().get(formula);
        return value == null ? fallback(formula) : value;
    }

    public static SpellDefinition clientResolve(SpellFormula formula) {
        var value = client.formulas().get(formula);
        return value == null ? fallback(formula) : value;
    }

    public static SpellDefinition resolveOrdered(Formula formula) {
        var def = server.ordered().get(formula.packed());
        return def != null
                        && def.formula().equals(formula.key())
                        && def.spoken().equals(formula.elements())
                ? def
                : null;
    }

    public static SpellDefinition clientResolveOrdered(Formula formula) {
        var def = client.ordered().get(formula.packed());
        return def != null
                        && def.formula().equals(formula.key())
                        && def.spoken().equals(formula.elements())
                ? def
                : null;
    }

    private static final Map<SpellFormula, SpellDefinition> FUSIONS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * What a set of elements casts when it misses every named sequence; see {@link FusionRules}.
     */
    public static SpellDefinition fusion(SpellFormula formula) {
        return FUSIONS.computeIfAbsent(formula, RecipeRegistry::fuse);
    }

    private static SpellDefinition fuse(SpellFormula formula) {
        var digits = new StringBuilder();
        for (Element e : Element.values()) digits.append(formula.count(e));
        return SpellDefinition.parse(
                ResourceLocation.fromNamespaceAndPath(Magicka.ID, "fusion_" + digits),
                FusionRules.build(formula));
    }

    public static SpellDefinition byId(ResourceLocation id) {
        return serverIds.get(id);
    }

    public static SpellDefinition clientById(ResourceLocation id) {
        return clientIds.get(id);
    }

    private static Map<ResourceLocation, SpellDefinition> ids(Loaded loaded) {
        var result = new HashMap<ResourceLocation, SpellDefinition>();
        for (var def : loaded.all()) result.put(def.id(), def);
        return Map.copyOf(result);
    }

    public static void resetClient() {
        client = BASE;
        clientIds = ids(BASE);
        clientSorted = sortClient(client.all());clientRevision++;
    }

    public static void acceptClient(List<String> definitions) {
        Map<SpellFormula, SpellDefinition> formulas = new HashMap<>();
        Map<Integer, SpellDefinition> ordered = new HashMap<>();
        List<SpellDefinition> all = new ArrayList<>();
        for (String text : definitions) {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            var def =
                    SpellDefinition.parse(
                            ResourceLocation.parse(json.get("id").getAsString()), json);
            int order = def.spokenFormula().packed();
            if (ordered.put(order, def) != null)
                throw new IllegalArgumentException("Duplicate synced ordered formula");
            formulas.putIfAbsent(def.formula(), def);
            all.add(def);
        }
        client = new Loaded(Map.copyOf(formulas), Map.copyOf(ordered), List.copyOf(all));
        clientIds = ids(client);
        clientSorted = sortClient(client.all());clientRevision++;
    }

    private static List<ResourceLocation> readIndex() {
        try (var stream =
                RecipeRegistry.class.getResourceAsStream("/assets/magicka/spell_index.json")) {
            if (stream == null) throw new IllegalStateException("Missing spell catalog index");
            List<ResourceLocation> ids = new ArrayList<>();
            for (JsonElement e :
                    JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                            .getAsJsonArray()) ids.add(ResourceLocation.parse(e.getAsString()));
            return List.copyOf(ids);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<ResourceLocation, Integer> positions() {
        Map<ResourceLocation, Integer> positions = new HashMap<>();
        for (int i = 0; i < INDEX.size(); i++) positions.put(INDEX.get(i), i);
        return Map.copyOf(positions);
    }

    private static void addLoaded(
            Map<SpellFormula, SpellDefinition> formulas,
            Map<Integer, SpellDefinition> ordered,
            List<SpellDefinition> all,
            SpellDefinition def,
            ResourceLocation id) {
        int order = def.spokenFormula().packed();
        if (ordered.put(order, def) != null)
            throw new IllegalStateException("Duplicate ordered formula " + id);
        formulas.putIfAbsent(def.formula(), def);
        all.add(def);
    }

    private static Loaded loadBase() {
        Map<SpellFormula, SpellDefinition> formulas = new HashMap<>();
        Map<Integer, SpellDefinition> ordered = new HashMap<>();
        List<SpellDefinition> all = new ArrayList<>();
        for (ResourceLocation id : INDEX) {
            try (var data =
                    RecipeRegistry.class.getResourceAsStream(
                            "/data/"
                                    + id.getNamespace()
                                    + "/magicka_spell/"
                                    + id.getPath()
                                    + ".json")) {
                if (data == null) throw new IllegalStateException("Missing " + id);
                var def =
                        SpellDefinition.parse(
                                id,
                                JsonParser.parseReader(
                                                new InputStreamReader(data, StandardCharsets.UTF_8))
                                        .getAsJsonObject());
                addLoaded(formulas, ordered, all, def, id);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        if (all.size() != CATALOG_SIZE)
            throw new IllegalStateException(
                    "Expected " + CATALOG_SIZE + " base spells, got " + all.size());
        return new Loaded(Map.copyOf(formulas), Map.copyOf(ordered), List.copyOf(all));
    }

    public static SpellDefinition fallback(SpellFormula formula) {
        if (formula.size() == 0) throw new IllegalArgumentException("No spell for empty formula");
        SpellDefinition base = BASE == null ? null : BASE.formulas().get(formula);
        return base != null ? base : fusion(formula);
    }

    @SubscribeEvent
    public void reload(AddReloadListenerEvent event) {
        event.addListener(
                new SimpleJsonResourceReloadListener(GSON, "magicka_spell") {
                    @Override
                    protected void apply(
                            Map<ResourceLocation, JsonElement> entries,
                            ResourceManager resources,
                            ProfilerFiller profiler) {
                        Map<SpellFormula, SpellDefinition> formulas = new HashMap<>();
                        Map<Integer, SpellDefinition> ordered = new HashMap<>();
                        List<SpellDefinition> all = new ArrayList<>();
                        var custom = new HashSet<SpellFormula>();
                        // Base recipes are replaced by formula. This permits a custom namespace to
                        // override one
                        // base formula.
                        entries.entrySet().stream()
                                .sorted(
                                        Comparator
                                                .<Map.Entry<ResourceLocation, JsonElement>, Boolean>
                                                        comparing(
                                                                e ->
                                                                        !e.getKey()
                                                                                .getNamespace()
                                                                                .equals(Magicka.ID))
                                                .thenComparingInt(
                                                        e ->
                                                                e.getKey()
                                                                                .getNamespace()
                                                                                .equals(Magicka.ID)
                                                                        ? POSITIONS.getOrDefault(
                                                                                e.getKey(),
                                                                                Integer.MAX_VALUE)
                                                                        : 0)
                                                .thenComparing(e -> e.getKey().toString()))
                                .forEach(
                                        e -> {
                                            SpellDefinition def =
                                                    SpellDefinition.parse(
                                                            e.getKey(),
                                                            e.getValue().getAsJsonObject());
                                            if (!e.getKey().getNamespace().equals(Magicka.ID)) {
                                                if (!custom.add(def.formula()))
                                                    throw new IllegalArgumentException(
                                                            "Multiple custom recipes for "
                                                                    + def.formula());
                                                formulas.remove(def.formula());
                                                ordered.values()
                                                        .removeIf(
                                                                d ->
                                                                        d.formula()
                                                                                .equals(
                                                                                        def
                                                                                                .formula()));
                                                all.removeIf(
                                                        d -> d.formula().equals(def.formula()));
                                            }
                                            addLoaded(formulas, ordered, all, def, e.getKey());
                                        });
                        server =
                                new Loaded(
                                        Map.copyOf(formulas),
                                        Map.copyOf(ordered),
                                        List.copyOf(all));
                        serverIds = ids(server);
                        org.slf4j.LoggerFactory.getLogger(Magicka.ID)
                                .info("Loaded {} data-driven spell recipes", all.size());
                    }
                });
    }

    @SubscribeEvent
    public void sync(OnDatapackSyncEvent event) {
        var packets =
                server.all().stream()
                        .map(
                                d -> {
                                    JsonObject json = d.source().deepCopy();
                                    json.addProperty("id", d.id().toString());
                                    return GSON.toJson(json);
                                })
                        .toList();
        // Small chunks stay far below Minecraft's 1 MiB clientbound limit.
        for (int i = 0; i < packets.size(); i += 12) {
            var packet =
                    new MagicNetwork.Catalog(
                            i == 0,
                            i + 12 >= packets.size(),
                            packets.subList(i, Math.min(i + 12, packets.size())));
            if (event.getPlayer() == null)
                event.getPlayerList()
                        .getPlayers()
                        .forEach(p -> PacketDistributor.sendToPlayer(p, packet));
            else PacketDistributor.sendToPlayer(event.getPlayer(), packet);
        }
    }
}
