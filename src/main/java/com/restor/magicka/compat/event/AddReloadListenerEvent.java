package com.restor.magicka.compat.event;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

import java.util.ArrayList;
import java.util.List;

public class AddReloadListenerEvent extends Event {
    public record Entry(Identifier id, PreparableReloadListener listener) {}

    private final List<Entry> listeners = new ArrayList<>();

    public void addListener(PreparableReloadListener listener) {
        listeners.add(new Entry(null, listener));
    }

    public void addListener(Identifier id, PreparableReloadListener listener) {
        listeners.add(new Entry(id, listener));
    }

    public List<Entry> getEntries() {
        return listeners;
    }

    public List<PreparableReloadListener> getListeners() {
        return listeners.stream().map(Entry::listener).toList();
    }
}
