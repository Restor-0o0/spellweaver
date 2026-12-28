package com.restor.magicka.mixin;

import com.restor.magicka.compat.PersistentDataHolder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityDataMixin implements PersistentDataHolder {
    @Unique private CompoundTag magicka$data;

    @Override
    public CompoundTag magicka$getPersistentData() {
        if (magicka$data == null) magicka$data = new CompoundTag();
        return magicka$data;
    }

    @Inject(method = "saveWithoutId", at = @At("TAIL"))
    private void magicka$saveData(ValueOutput output, CallbackInfo ci) {
        if (magicka$data != null && !magicka$data.isEmpty())
            output.store("MagickaData", CompoundTag.CODEC, magicka$data);
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void magicka$readData(ValueInput input, CallbackInfo ci) {
        input.read("MagickaData", CompoundTag.CODEC).ifPresent(tag -> magicka$data = tag);
    }
}
