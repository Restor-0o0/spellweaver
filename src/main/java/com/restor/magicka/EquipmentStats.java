package com.restor.magicka;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraftforge.common.Tags;
import java.util.*;

public final class EquipmentStats {
    private static volatile List<Item> pool;

    public static Map<MagicStats.Stat, Integer> defaults(ItemStack stack) {
        EnumMap<MagicStats.Stat, Integer> stats = new EnumMap<>(MagicStats.Stat.class);
        if (stack.isEmpty()) return stats;
        armor(stack, stats);
        if (stack.is(ItemTags.SWORDS) || stack.getItem() instanceof SwordItem) add(stats, MagicStats.Stat.DAMAGE, attack(stack));
        else if (stack.is(ItemTags.AXES) || stack.getItem() instanceof AxeItem) {
            int hit = attack(stack);
            add(stats, MagicStats.Stat.DESTRUCTION, hit);
            add(stats, MagicStats.Stat.DAMAGE, Math.max(1, hit / 2));
        } else if (stack.is(Tags.Items.TOOLS_TRIDENTS) || stack.getItem() instanceof TridentItem) {
            add(stats, MagicStats.Stat.WATER, 3);
            add(stats, MagicStats.Stat.LIGHTNING, 2);
            add(stats, MagicStats.Stat.DAMAGE, Math.max(1, attack(stack) / 2));
        } else if (stack.is(Tags.Items.TOOLS_BOWS) || stack.getItem() instanceof BowItem) add(stats, MagicStats.Stat.DAMAGE, 3);
        else if (stack.is(Tags.Items.TOOLS_CROSSBOWS) || stack.getItem() instanceof CrossbowItem) {
            add(stats, MagicStats.Stat.DAMAGE, 3);
            add(stats, MagicStats.Stat.FORCE, 1);
        }
        if (stack.getItem() instanceof ShieldItem || stack.is(Tags.Items.TOOLS_SHIELDS)) add(stats, MagicStats.Stat.FORCE, 2);
        return stats;
    }

    public static void collect(ItemStack stack, int[] deltas, Set<MagicGear.Trait> traits, List<GearRule> rules) {
        defaults(stack).forEach((stat, delta) -> deltas[stat.ordinal()] += delta);
        GearBonus.of(stack).collect(deltas, traits, rules);
    }

    public static boolean equipment(ItemStack stack) {
        return !defaults(stack).isEmpty();
    }

    public static GearItem.Grade grade(ItemStack stack) {
        return switch (stack.getRarity()) {
            case UNCOMMON -> GearItem.Grade.UNCOMMON;
            case RARE -> GearItem.Grade.RARE;
            case EPIC -> GearItem.Grade.LEGENDARY;
            default -> GearItem.Grade.COMMON;
        };
    }

    public static List<Item> equipmentPool() {
        List<Item> cached = pool;
        if (cached != null) return cached;
        List<Item> found = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof GearItem || item instanceof CharmItem) continue;
            ItemStack stack = new ItemStack(item);
            if (!defaults(stack).isEmpty()) found.add(item);
        }
        pool = List.copyOf(found);
        return pool;
    }

    public static void describe(ItemStack stack, List<Component> lines) {
        if (stack.isEmpty() || stack.getItem() instanceof GearItem) return;
        Map<MagicStats.Stat, Integer> total = new EnumMap<>(MagicStats.Stat.class);
        total.putAll(defaults(stack));
        GearBonus.of(stack).statMap().forEach((stat, delta) -> total.merge(stat, delta, Integer::sum));
        total.entrySet().stream().filter(e -> e.getValue() != 0).sorted(Comparator.comparingInt(e -> e.getKey().ordinal())).forEach(e -> lines.add(
                Component.literal(e.getValue() > 0 ? "+" + e.getValue() + "% " : e.getValue() + "% ")
                        .append(Component.translatable("book.magicka.stat." + e.getKey().key()))
                        .withStyle(e.getValue() > 0 ? ChatFormatting.GREEN : ChatFormatting.RED)));
    }

    private static void armor(ItemStack stack, EnumMap<MagicStats.Stat, Integer> stats) {
        EquipmentSlot slot = null;
        if (stack.is(Tags.Items.ARMORS_HELMETS)) slot = EquipmentSlot.HEAD;
        else if (stack.is(Tags.Items.ARMORS_CHESTPLATES)) slot = EquipmentSlot.CHEST;
        else if (stack.is(Tags.Items.ARMORS_LEGGINGS)) slot = EquipmentSlot.LEGS;
        else if (stack.is(Tags.Items.ARMORS_BOOTS)) slot = EquipmentSlot.FEET;
        else if (stack.getItem() instanceof ArmorItem armor) slot = armor.getEquipmentSlot();
        if (slot == null) return;
        int power = armorPower(stack, slot);
        switch (slot) {
            case HEAD -> add(stats, MagicStats.Stat.ARCANE, power);
            case CHEST -> add(stats, MagicStats.Stat.LIFE, power);
            case LEGS -> add(stats, MagicStats.Stat.EARTH, power);
            case FEET -> add(stats, MagicStats.Stat.CAST_SPEED, power);
            default -> {}
        }
    }

    private static int armorPower(ItemStack stack, EquipmentSlot slot) {
        double total = 0;
        if (stack.getItem() instanceof ArmorItem armor) total = armor.getDefense() + armor.getToughness() * .5;
        else for (var entry : stack.getAttributeModifiers(slot).entries()) {
            if (entry.getKey() == Attributes.ARMOR) total += entry.getValue().getAmount();
            else if (entry.getKey() == Attributes.ARMOR_TOUGHNESS) total += entry.getValue().getAmount() * .5;
        }
        return Mth.clamp((int)Math.round(Math.max(1, total)), 1, 16);
    }

    private static int attack(ItemStack stack) {
        double total = 0;
        for (var entry : stack.getAttributeModifiers(EquipmentSlot.MAINHAND).entries()) {
            if (entry.getKey() == Attributes.ATTACK_DAMAGE) total += entry.getValue().getAmount();
        }
        return Mth.clamp((int)Math.round(Math.max(1, total)), 1, 20);
    }

    private static void add(EnumMap<MagicStats.Stat, Integer> stats, MagicStats.Stat stat, int amount) {
        if (amount > 0) stats.merge(stat, amount, Integer::sum);
    }

    private EquipmentStats() {}
}
