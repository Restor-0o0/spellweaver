package com.restor.magicka.mixin;

import com.restor.magicka.compat.PersistentDataHolder;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityDataMixin implements PersistentDataHolder {
    @Unique private CompoundTag magicka$data;

    @Override
    public CompoundTag magicka$getPersistentData() {
        if (magicka$data == null) magicka$data = new CompoundTag();
        return magicka$data;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"))
    private void magicka$saveData(CompoundTag tag, CallbackInfoReturnable<CompoundTag> cir) {
        if (magicka$data != null && !magicka$data.isEmpty()) tag.put("MagickaData", magicka$data);
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void magicka$readData(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("MagickaData", Tag.TAG_COMPOUND))
            magicka$data = tag.getCompound("MagickaData");
    }
}
