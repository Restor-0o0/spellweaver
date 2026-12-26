package com.restor.magicka;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.*;

/** Rolls gear budgets and themes for loot and crafted equipment. */
public final class GearLoot {
    public enum Style {
        UNIVERSAL,
        DUAL,
        FOCUSED
    }

    private static final Element[] BASES = Element.BASE.toArray(new Element[0]);

    public static int budget(GearItem.Grade grade) {
        return switch (grade) {
            case COMMON -> 10;
            case UNCOMMON -> 15;
            case RARE -> 20;
            case LEGENDARY -> 30;
            case WEIRD -> 20;
        };
    }

    public static GearBonus universal(int budget) {
        int each = Math.max(1, budget / 5);
        EnumMap<Element, Integer> stats = new EnumMap<>(Element.class);
        for (Element element : BASES) stats.put(element, each);
        return bonus(stats);
    }

    public static GearBonus focused(Element element, int budget) {
        checkBase(element);
        return bonus(Map.of(element, Math.max(1, budget)));
    }

    public static GearBonus dual(Element primary, Element secondary, int budget) {
        checkBase(primary);
        if (secondary == null || secondary == primary) return focused(primary, budget);
        checkBase(secondary);
        int total = Math.max(2, budget);
        return bonus(Map.of(primary, total - total / 2, secondary, total / 2));
    }

    public static GearBonus roll(RandomSource random, GearItem.Grade grade, Element theme) {
        int budget = budget(grade);
        int style = random.nextInt(9);
        if (style < 2) return universal(budget);
        Element primary =
                theme == null || !theme.base() ? BASES[random.nextInt(BASES.length)] : theme;
        if (style < 5) return dual(primary, secondary(random, primary), budget);
        return focused(primary, budget);
    }

    public static Element theme(RandomSource random, Level level, BlockPos pos) {
        if (level != null && level.dimension() == Level.NETHER)
            return choose(random, Element.FIRE, Element.FIRE, Element.DEATH, Element.EARTH);
        if (level != null && level.dimension() == Level.END)
            return choose(random, Element.ARCANE, Element.ARCANE, Element.DEATH, Element.LIFE);
        if (level != null && pos != null) {
            var biome = level.getBiome(pos);
            if (biome.is(BiomeTags.IS_OCEAN))
                return choose(random, Element.WATER, Element.WATER, Element.COLD, Element.LIFE);
            if (biome.is(BiomeTags.IS_FOREST))
                return choose(random, Element.LIFE, Element.LIFE, Element.EARTH, Element.ARCANE);
            if (biome.is(BiomeTags.IS_MOUNTAIN))
                return choose(
                        random, Element.EARTH, Element.EARTH, Element.LIGHTNING, Element.COLD);
            float temperature = biome.value().getBaseTemperature();
            if (temperature <= .15f)
                return choose(random, Element.COLD, Element.COLD, Element.WATER, Element.EARTH);
            if (temperature >= .85f)
                return choose(random, Element.FIRE, Element.FIRE, Element.EARTH, Element.WATER);
        }
        return BASES[random.nextInt(BASES.length)];
    }

    public static ItemStack find(RandomSource random, Level level, BlockPos pos) {
        Element theme = theme(random, level, pos);
        List<Item> equipment = EquipmentStats.equipmentPool();
        List<GearItem> bases = MagicItems.lootBases();
        if (!equipment.isEmpty() && (bases.isEmpty() || random.nextBoolean())) {
            Item item = equipment.get(random.nextInt(equipment.size()));
            return rollInto(random, new ItemStack(item), theme);
        }
        if (bases.isEmpty()) return ItemStack.EMPTY;
        GearItem base = bases.get(random.nextInt(bases.size()));
        return create(random, base, theme);
    }

    public static ItemStack rollInto(RandomSource random, ItemStack stack, Element theme) {
        GearBonus.set(stack, roll(random, EquipmentStats.grade(stack), theme));
        return stack;
    }

    public static ItemStack create(RandomSource random, GearItem base, Element theme) {
        ItemStack stack = new ItemStack(base);
        GearBonus.set(stack, roll(random, base.grade, theme));
        return stack;
    }

    private static Element secondary(RandomSource random, Element primary) {
        List<Element> options = new ArrayList<>();
        for (Element element : BASES)
            if (element != primary && !Reactions.opposed(primary, element)) options.add(element);
        return options.get(random.nextInt(options.size()));
    }

    private static Element choose(RandomSource random, Element... options) {
        return options[random.nextInt(options.length)];
    }

    private static void checkBase(Element element) {
        if (element == null || !element.base())
            throw new IllegalArgumentException("Elemental affinity needs a base element");
    }

    private static GearBonus bonus(Map<Element, Integer> values) {
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (Element element : BASES) {
            Integer value = values.get(element);
            if (value != null && value != 0)
                stats.put(element.name().toLowerCase(Locale.ROOT), value);
        }
        return new GearBonus(Map.copyOf(stats), List.of(), List.of(), List.of());
    }

    private GearLoot() {}
}
