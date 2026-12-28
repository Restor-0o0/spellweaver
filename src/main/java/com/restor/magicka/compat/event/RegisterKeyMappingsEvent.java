package com.restor.magicka.compat.event;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public class RegisterKeyMappingsEvent extends Event {
    public void register(KeyMapping key) {
        KeyMappingHelper.registerKeyMapping(key);
    }
}
