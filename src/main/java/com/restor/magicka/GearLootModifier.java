package com.restor.magicka;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class GearLootModifier extends LootModifier {
    public static final Codec<GearLootModifier> CODEC = RecordCodecBuilder.create(i -> codecStart(i)
            .and(Codec.doubleRange(0, 1).fieldOf("chance").forGetter(m -> m.chance)).apply(i, GearLootModifier::new));
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> MODIFIERS = DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Magicka.ID);
    public static final RegistryObject<Codec<GearLootModifier>> TYPE = MODIFIERS.register("gear_finds", () -> CODEC);

    private final double chance;

    public GearLootModifier(LootItemCondition[] conditions, double chance) {
        super(conditions);
        this.chance = chance;
    }

    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!SpellScrollLoot.chest(context.getQueriedLootTableId().getPath())) return loot;
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        BlockPos pos = origin == null ? null : BlockPos.containing(origin);
        for (ItemStack stack : loot) EquipmentStats.stamp(stack, context.getRandom(), context.getLevel(), pos);
        if (context.getRandom().nextDouble() >= chance) return loot;
        ItemStack stack = GearLoot.find(context.getRandom(), context.getLevel(), pos);
        if (!stack.isEmpty()) loot.add(stack);
        return loot;
    }

    @Override public Codec<? extends IGlobalLootModifier> codec() { return TYPE.get(); }
}
