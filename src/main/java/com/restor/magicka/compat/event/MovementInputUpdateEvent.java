package com.restor.magicka.compat.event;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Player;

public class MovementInputUpdateEvent extends Event {
    private final Player entity;
    private final ClientInput input;

    public MovementInputUpdateEvent(Player entity, ClientInput input) {
        this.entity = entity;
        this.input = input;
    }

    public Player getEntity() {
        return entity;
    }

    public ClientInput getInput() {
        return input;
    }
}
