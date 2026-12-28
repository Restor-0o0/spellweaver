package com.restor.magicka.compat.event;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.PreparableReloadListener;

import java.util.ArrayList;
import java.util.List;

public class AddReloadListenerEvent extends Event {
    public record Entry(Identifier id, PreparableReloadListener listener) {}

    private final List<Entry> entries = new ArrayList<>();

    public void addListener(Identifier id, PreparableReloadListener listener) {
        entries.add(new Entry(id, listener));
    }

    public void addListener(PreparableReloadListener listener) {
        addListener(Identifier.fromNamespaceAndPath("magicka", "reload_" + entries.size()), listener);
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public List<PreparableReloadListener> getListeners() {
        return entries.stream().map(Entry::listener).toList();
    }
}
