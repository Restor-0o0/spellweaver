package com.restor.magicka;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.phys.Vec3;

/** Global chest loot modifier that stamps and adds affixed equipment. */
public final class GearLootModifier {
    public static final double CHANCE = 0.08;

    public static void applyChest(LootContext context, String path, java.util.List<ItemStack> loot) {
        if (!SpellScrollLoot.chest(path)) return;
        Vec3 origin =
                context.getOptionalParameter(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : BlockPos.containing(origin);
        for (ItemStack stack : loot)
            EquipmentStats.stamp(stack, context.getRandom(), context.getLevel(), pos);
        if (context.getRandom().nextDouble() >= CHANCE) return;
        ItemStack stack = GearLoot.find(context.getRandom(), context.getLevel(), pos);
        if (!stack.isEmpty()) loot.add(stack);
    }

    private GearLootModifier() {}
}
