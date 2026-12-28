package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.GrindstoneEvent;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneMenuMixin {
    @Shadow @Final private Container repairSlots;
    @Shadow @Final private Container resultSlots;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void magicka$grindstone(CallbackInfo ci) {
        ItemStack top = repairSlots.getItem(0);
        ItemStack bottom = repairSlots.getItem(1);
        GrindstoneEvent.OnPlaceItem event = new GrindstoneEvent.OnPlaceItem(top, bottom);
        NeoForge.EVENT_BUS.post(event);
        if (!event.getOutput().isEmpty()) {
            resultSlots.setItem(0, event.getOutput());
            ci.cancel();
        }
    }
}
