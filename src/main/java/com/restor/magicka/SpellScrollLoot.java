package com.restor.magicka;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.Set;

/** Loot injection for spell scrolls in world containers. */
public final class SpellScrollLoot {
    public static final double CHANCE = 0.06;
    public static final int ULTIMATE_WEIGHT = 1;
    public static final int WEIGHT = 4;

    public static void applyChest(LootContext context, String path, java.util.List<ItemStack> loot) {
        if (!chest(path)
                || context.getRandom().nextDouble()
                        >= CHANCE * MagicConfig.CHEST_SCROLLS.get()) return;
        SpellDefinition spell =
                ScrollDrops.pick(
                        context.getRandom(), Set.of(), ULTIMATE_WEIGHT, WEIGHT, context.getLevel());
        if (spell != null) loot.add(SpellScrollItem.of(spell));
    }

    public static boolean chest(String path) {
        if (path.startsWith("blocks/")
                || path.startsWith("entities/")
                || path.startsWith("gameplay/")
                || path.startsWith("archaeology/")) return false;
        for (String part : path.split("/"))
            if (part.startsWith("chest") || part.endsWith("_chest") || part.endsWith("_chests"))
                return true;
        return false;
    }

    private SpellScrollLoot() {}
}
