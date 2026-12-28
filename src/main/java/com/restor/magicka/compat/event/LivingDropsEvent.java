package com.restor.magicka.compat.event;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class LivingDropsEvent extends LivingEvent {
    private final DamageSource source;
    private final List<ItemStack> drops;

    public LivingDropsEvent(LivingEntity entity, DamageSource source, List<ItemStack> drops) {
        super(entity);
        this.source = source;
        this.drops = drops;
    }

    public DamageSource getSource() {
        return source;
    }

    public List<ItemStack> getDrops() {
        return drops;
    }
}
