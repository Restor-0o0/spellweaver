package com.restor.magicka.mixin;

import com.restor.magicka.compat.NeoForge;
import com.restor.magicka.compat.event.AnvilUpdateEvent;

import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin {
    @Shadow private int repairItemCountCost;
    @Shadow @Final private DataSlot cost;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void magicka$anvil(CallbackInfo ci) {
        ItemCombinerMenuAccessor access = (ItemCombinerMenuAccessor) (Object) this;
        AnvilUpdateEvent event =
                new AnvilUpdateEvent(
                        access.magicka$inputSlots().getItem(0),
                        access.magicka$inputSlots().getItem(1));
        NeoForge.EVENT_BUS.post(event);
        if (!event.getOutput().isEmpty()) {
            access.magicka$resultSlots().setItem(0, event.getOutput());
            cost.set(event.getCost());
            repairItemCountCost = event.getMaterialCost();
            ci.cancel();
        }
    }
}
