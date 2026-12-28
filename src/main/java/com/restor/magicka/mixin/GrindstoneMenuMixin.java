package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.GrindstoneEvent;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneMenuMixin {
    @Inject(method = "computeResult", at = @At("HEAD"), cancellable = true)
    private void magicka$grindstone(
            ItemStack top, ItemStack bottom, CallbackInfoReturnable<ItemStack> cir) {
        GrindstoneEvent.OnPlaceItem event = new GrindstoneEvent.OnPlaceItem(top, bottom);
        NeoForge.EVENT_BUS.post(event);
        if (!event.getOutput().isEmpty()) cir.setReturnValue(event.getOutput());
    }
}
