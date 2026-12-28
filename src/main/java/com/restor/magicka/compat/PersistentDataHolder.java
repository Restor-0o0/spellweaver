package com.restor.magicka.compat;

import net.minecraft.nbt.CompoundTag;

public interface PersistentDataHolder {
    CompoundTag magicka$getPersistentData();

    default CompoundTag getPersistentData() {
        return magicka$getPersistentData();
    }
}
