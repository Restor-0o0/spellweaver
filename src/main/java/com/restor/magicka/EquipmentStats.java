package com.restor.magicka;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.Level;

import java.util.*;

/** Detects equipment, rolls first-found affixes and renders gear stat tooltips. */
public final class EquipmentStats {
    private static volatile List<Item> pool;

    public static boolean equipment(ItemStack stack) {
        return !stack.isEmpty()
                && (armorSlot(stack) != null
                        || weapon(stack)
                        || stack.getItem() instanceof ShieldItem);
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
            if (equipment(new ItemStack(item))) found.add(item);
        }
        pool = List.copyOf(found);
        return pool;
    }

    public static boolean stamp(ItemStack stack, RandomSource random, Level level, BlockPos pos) {
        if (!equipment(stack)
                || stack.getItem() instanceof GearItem
                || stack.getItem() instanceof CharmItem) return false;
        if (!GearBonus.of(stack).isEmpty()) return false;
        GearBonus.set(
                stack, GearLoot.roll(random, grade(stack), GearLoot.theme(random, level, pos)));
        return true;
    }

    public static void stampInventory(ServerPlayer player) {
        if (player == null || !player.isAlive()) return;
        boolean changed = false;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (stamp(
                    inventory.getItem(i),
                    player.getRandom(),
                    player.level(),
                    player.blockPosition())) changed = true;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (stamp(
                    player.getItemBySlot(slot),
                    player.getRandom(),
                    player.level(),
                    player.blockPosition())) changed = true;
        }
        if (!changed) return;
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
        MagicGear.invalidate(player);
    }

    public static void describe(ItemStack stack, List<Component> lines) {
        if (stack.isEmpty() || stack.getItem() instanceof GearItem) return;
        GearBonus.of(stack).statMap().entrySet().stream()
                .filter(e -> e.getValue() != 0)
                .sorted(Comparator.comparingInt(e -> e.getKey().ordinal()))
                .forEach(
                        e ->
                                lines.add(
                                        Component.literal(
                                                        e.getValue() > 0
                                                                ? "+" + e.getValue() + "% "
                                                                : e.getValue() + "% ")
                                                .append(
                                                        Component.translatable(
                                                                "book.magicka.stat."
                                                                        + e.getKey().key()))
                                                .withStyle(
                                                        e.getValue() > 0
                                                                ? ChatFormatting.GREEN
                                                                : ChatFormatting.RED)));
    }

    private static EquipmentSlot armorSlot(ItemStack stack) {
        if (stack.is(ItemTags.HEAD_ARMOR)) return EquipmentSlot.HEAD;
        if (stack.is(ItemTags.CHEST_ARMOR)) return EquipmentSlot.CHEST;
        if (stack.is(ItemTags.LEG_ARMOR)) return EquipmentSlot.LEGS;
        if (stack.is(ItemTags.FOOT_ARMOR)) return EquipmentSlot.FEET;
        return stack.getItem() instanceof ArmorItem armor ? armor.getEquipmentSlot() : null;
    }

    private static boolean weapon(ItemStack stack) {
        return stack.is(ItemTags.SWORDS)
                || stack.is(ItemTags.AXES)
                || stack.is(ItemTags.TRIDENT_ENCHANTABLE)
                || stack.is(ItemTags.BOW_ENCHANTABLE)
                || stack.is(ItemTags.CROSSBOW_ENCHANTABLE)
                || stack.is(ItemTags.WEAPON_ENCHANTABLE);
    }

    private EquipmentStats() {}
}
