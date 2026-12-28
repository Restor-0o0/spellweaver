package com.restor.magicka.compat.event;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

public final class EventBus {
    private record Handler(Class<?> eventType, EventPriority priority, Consumer<Event> consumer) {}

    private final List<Handler> handlers = new ArrayList<>();
    private final List<Handler> sorted = new ArrayList<>();
    private boolean dirty;

    public void register(Object target) {
        for (Method method : target.getClass().getDeclaredMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null || method.getParameterCount() != 1) continue;
            method.setAccessible(true);
            Class<?> type = method.getParameterTypes()[0];
            add(new Handler(type, annotation.priority(), event -> {
                try {
                    method.invoke(target, event);
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new RuntimeException(cause);
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }));
        }
        for (Method method : target.getClass().getDeclaredMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null || !java.lang.reflect.Modifier.isStatic(method.getModifiers())) continue;
            if (target instanceof Class<?> || staticRegistered.contains(method)) continue;
        }
    }

    private final java.util.Set<Method> staticRegistered = new java.util.HashSet<>();

    public void registerClass(Class<?> type) {
        for (Method method : type.getDeclaredMethods()) {
            SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
            if (annotation == null || !java.lang.reflect.Modifier.isStatic(method.getModifiers())) continue;
            if (!staticRegistered.add(method)) return;
            method.setAccessible(true);
            Class<?> eventType = method.getParameterTypes()[0];
            add(new Handler(eventType, annotation.priority(), event -> {
                try {
                    method.invoke(null, event);
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new RuntimeException(cause);
                } catch (IllegalAccessException e) {
                    throw new RuntimeException(e);
                }
            }));
        }
    }

    public <T extends Event> void on(Class<T> type, Consumer<T> consumer) {
        add(new Handler(type, EventPriority.NORMAL, event -> consumer.accept(type.cast(event))));
    }

    private void add(Handler handler) {
        handlers.add(handler);
        sorted.add(handler);
        dirty = true;
    }

    @SuppressWarnings("unchecked")
    public <T extends Event> T post(T event) {
        if (dirty) {
            sorted.sort(Comparator.comparingInt(h -> h.priority.ordinal()));
            dirty = false;
        }
        for (Handler handler : sorted)
            if (handler.eventType.isInstance(event)) handler.consumer.accept(event);
        return event;
    }
}
