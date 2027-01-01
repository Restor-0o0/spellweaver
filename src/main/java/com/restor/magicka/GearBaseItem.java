package com.restor.magicka;

import net.minecraft.world.item.Item;
import java.util.*;

/** Shared static data and builder behavior for equipment and socketable charms. */
public abstract class GearBaseItem extends Item {
    public final String id;
    protected final Map<MagicStats.Stat, Integer> stats;
    protected final Set<MagicGear.Trait> traits;
    protected final List<GearRule> rules;

    protected GearBaseItem(Properties properties, Builder<?> builder) {
        super(properties);
        this.id = builder.id;
        this.stats = Map.copyOf(builder.stats);
        this.traits = Set.copyOf(builder.traits);
        this.rules = List.copyOf(builder.rules);
    }

    public Map<MagicStats.Stat, Integer> stats() { return stats; }
    public Set<MagicGear.Trait> traits() { return traits; }
    public List<GearRule> rules() { return rules; }

    public abstract static class Builder<T extends Builder<T>> {
        protected final String id;
        protected final Map<MagicStats.Stat, Integer> stats = new EnumMap<>(MagicStats.Stat.class);
        protected final Set<MagicGear.Trait> traits = EnumSet.noneOf(MagicGear.Trait.class);
        protected final List<GearRule> rules = new ArrayList<>();

        protected Builder(String id) { this.id = id; }
        @SuppressWarnings("unchecked") protected T self() { return (T)this; }
        public T stat(MagicStats.Stat stat, int delta) { stats.merge(stat, delta, Integer::sum); return self(); }
        public T trait(MagicGear.Trait trait) { traits.add(trait); return self(); }
        public T rule(String json) { rules.add(GearRule.parse(json)); return self(); }
    }
}
