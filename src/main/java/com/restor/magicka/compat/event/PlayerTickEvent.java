package com.restor.magicka.compat.event;

import net.minecraft.world.entity.player.Player;

public class PlayerTickEvent extends Event {
    private final Player entity;

    public PlayerTickEvent(Player entity) {
        this.entity = entity;
    }

    public Player getEntity() {
        return entity;
    }

    public static class Pre extends PlayerTickEvent {
        public Pre(Player entity) {
            super(entity);
        }
    }

    public static class Post extends PlayerTickEvent {
        public Post(Player entity) {
            super(entity);
        }
    }
}
