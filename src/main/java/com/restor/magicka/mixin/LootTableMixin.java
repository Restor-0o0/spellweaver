package com.restor.magicka.mixin;

import com.restor.magicka.LootBridge;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(LootTable.class)
public abstract class LootTableMixin {
    @Inject(
            method = "getRandomItems(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void magicka$chestLoot(
            LootContext context, Consumer<ItemStack> consumer, CallbackInfo ci) {
        if (LootBridge.applyChest((LootTable) (Object) this, context, consumer)) ci.cancel();
    }
}
