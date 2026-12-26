package com.restor.magicka;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Global chest loot modifier that stamps and adds affixed equipment. */
public class GearLootModifier extends LootModifier {
    public static final MapCodec<GearLootModifier> CODEC =
            RecordCodecBuilder.mapCodec(
                    i ->
                            codecStart(i)
                                    .and(
                                            Codec.doubleRange(0, 1)
                                                    .fieldOf("chance")
                                                    .forGetter(m -> m.chance))
                                    .apply(i, GearLootModifier::new));
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> MODIFIERS =
            DeferredRegister.create(
                    NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Magicka.ID);
    public static final DeferredHolder<
                    MapCodec<? extends IGlobalLootModifier>, MapCodec<GearLootModifier>>
            TYPE = MODIFIERS.register("gear_finds", () -> CODEC);

    private final double chance;

    public GearLootModifier(LootItemCondition[] conditions, double chance) {
        super(conditions);
        this.chance = chance;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(
            ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!SpellScrollLoot.chest(context.getQueriedLootTableId().getPath())) return loot;
        Vec3 origin =
                context.getParamOrNull(
                        net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : BlockPos.containing(origin);
        for (ItemStack stack : loot)
            EquipmentStats.stamp(stack, context.getRandom(), context.getLevel(), pos);
        if (context.getRandom().nextDouble() >= chance) return loot;
        ItemStack stack = GearLoot.find(context.getRandom(), context.getLevel(), pos);
        if (!stack.isEmpty()) loot.add(stack);
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return TYPE.get();
    }
}
