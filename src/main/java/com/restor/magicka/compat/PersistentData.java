package com.restor.magicka.compat;

import net.minecraft.nbt.CompoundTag;

public final class PersistentData {
    public static CompoundTag of(Object entity) {
        return ((PersistentDataHolder) entity).magicka$getPersistentData();
    }

    private PersistentData() {}
}
