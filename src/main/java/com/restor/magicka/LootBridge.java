package com.restor.magicka;

import net.fabricmc.fabric.api.loot.v2.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootDataId;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class LootBridge {
    private static final Map<LootTable, ResourceLocation> TABLES = new IdentityHashMap<>();

    public static void register() {
        LootTableEvents.ALL_LOADED.register(
                (resourceManager, lootRegistry) -> {
                    synchronized (TABLES) {
                        TABLES.clear();
                        for (ResourceLocation id : lootRegistry.getKeys(LootDataType.TABLE)) {
                            LootTable table =
                                    lootRegistry.getElement(
                                            new LootDataId<>(LootDataType.TABLE, id));
                            if (table != null) TABLES.put(table, id);
                        }
                    }
                });
    }

    public static boolean applyChest(
            LootTable table, LootContext context, Consumer<ItemStack> consumer) {
        ResourceLocation id;
        synchronized (TABLES) {
            id = TABLES.get(table);
        }
        if (id == null) return false;
        String path = id.getPath();
        if (!SpellScrollLoot.chest(path)) return false;
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : BlockPos.containing(origin);
        ServerLevel level = context.getLevel();
        Consumer<ItemStack> stamped =
                stack -> {
                    EquipmentStats.stamp(stack, context.getRandom(), level, pos);
                    consumer.accept(stack);
                };
        table.getRandomItemsRaw(context, LootTable.createStackSplitter(level, stamped));
        if (context.getRandom().nextDouble() < GearLootModifier.CHANCE) {
            ItemStack gear = GearLoot.find(context.getRandom(), level, pos);
            if (!gear.isEmpty()) consumer.accept(gear);
        }
        if (context.getRandom().nextDouble()
                < SpellScrollLoot.CHANCE * MagicConfig.CHEST_SCROLLS.get()) {
            SpellDefinition spell =
                    ScrollDrops.pick(
                            context.getRandom(),
                            Set.of(),
                            SpellScrollLoot.ULTIMATE_WEIGHT,
                            SpellScrollLoot.WEIGHT,
                            level);
            if (spell != null) consumer.accept(SpellScrollItem.of(spell));
        }
        return true;
    }

    private LootBridge() {}
}
