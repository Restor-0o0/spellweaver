package com.restor.magicka;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.LootTables;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class LootBridge {
    private static final Map<LootTable, String> PATHS = new IdentityHashMap<>();

    public static void register() {}

    private static String path(LootContext context, LootTable table) {
        synchronized (PATHS) {
            String cached = PATHS.get(table);
            if (cached != null) return cached;
        }
        MinecraftServer server = context.getLevel().getServer();
        if (server == null) return null;
        LootTables tables = server.getLootTables();
        for (ResourceLocation id : tables.getIds()) {
            if (tables.get(id) == table) {
                synchronized (PATHS) {
                    PATHS.put(table, id.getPath());
                }
                return id.getPath();
            }
        }
        return null;
    }

    public static boolean applyChest(
            LootTable table, LootContext context, Consumer<ItemStack> consumer) {
        String path = path(context, table);
        if (path == null || !SpellScrollLoot.chest(path)) return false;
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : new BlockPos(origin);
        ServerLevel level = context.getLevel();
        Consumer<ItemStack> stamped =
                stack -> {
                    EquipmentStats.stamp(stack, context.getRandom(), level, pos);
                    consumer.accept(stack);
                };
        table.getRandomItemsRaw(context, LootTable.createStackSplitter(stamped));
        if (context.getRandom().nextDouble() < GearLootModifier.CHANCE) {
            ItemStack gear = GearLoot.find(context.getRandom(), level, pos);
            if (!gear.isEmpty()) consumer.accept(gear);
        }
        if (context.getRandom().nextDouble() < SpellScrollLoot.CHANCE * MagicConfig.CHEST_SCROLLS.get()) {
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
