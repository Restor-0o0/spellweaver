package com.restor.magicka.compat.event;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

public class TickEvent extends Event {
    public enum Phase {
        START,
        END
    }

    public static class PlayerTickEvent extends TickEvent {
        public final Player player;
        public final Phase phase;

        public PlayerTickEvent(Player player, Phase phase) {
            this.player = player;
            this.phase = phase;
        }

        @Override
        public boolean isCanceled() {
            return super.isCanceled();
        }
    }

    public static class ServerTickEvent extends TickEvent {
        private final MinecraftServer server;
        public final Phase phase;

        public ServerTickEvent(MinecraftServer server, Phase phase) {
            this.server = server;
            this.phase = phase;
        }

        public MinecraftServer getServer() {
            return server;
        }
    }

    public static class LevelTickEvent extends TickEvent {
        public final Level level;
        public final Phase phase;

        public LevelTickEvent(Level level, Phase phase) {
            this.level = level;
            this.phase = phase;
        }

        public Level getLevel() {
            return level;
        }
    }

    public static class ClientTickEvent extends TickEvent {
        public final Phase phase;

        public ClientTickEvent(Phase phase) {
            this.phase = phase;
        }
    }
}
