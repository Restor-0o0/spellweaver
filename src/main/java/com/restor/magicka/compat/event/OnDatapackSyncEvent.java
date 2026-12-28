package com.restor.magicka.compat.event;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;

public class OnDatapackSyncEvent extends Event {
    private final MinecraftServer server;
    private final ServerPlayer player;

    public OnDatapackSyncEvent(MinecraftServer server, ServerPlayer player) {
        this.server = server;
        this.player = player;
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public PlayerList getPlayerList() {
        return server.getPlayerList();
    }
}
