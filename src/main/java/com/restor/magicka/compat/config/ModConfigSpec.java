package com.restor.magicka.compat.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class ModConfigSpec {
    private final Map<String, ConfigValue<?>> values;

    private ModConfigSpec(Map<String, ConfigValue<?>> values) {
        this.values = values;
        for (ConfigValue<?> value : values.values()) value.attach(this);
    }

    public Values getValues() {
        return new Values(values);
    }

    public static final class Values {
        private final Map<String, ConfigValue<?>> map;

        Values(Map<String, ConfigValue<?>> map) {
            this.map = map;
        }

        public Map<String, ConfigValue<?>> valueMap() {
            return map;
        }
    }

    public static final class Range {
        private final double min;
        private final double max;

        Range(double min, double max) {
            this.min = min;
            this.max = max;
        }

        public double getMin() {
            return min;
        }

        public double getMax() {
            return max;
        }
    }

    public static final class Entry {
        private final String comment;
        private final Range range;
        private final Predicate<Object> validator;

        Entry(String comment, Range range, Predicate<Object> validator) {
            this.comment = comment == null ? "" : comment;
            this.range = range;
            this.validator = validator;
        }

        public String getComment() {
            return comment;
        }

        public Range getRange() {
            return range;
        }

        public boolean test(Object value) {
            if (validator != null && !validator.test(value)) return false;
            if (range != null && value instanceof Number n) {
                double d = n.doubleValue();
                if (d < range.min || d > range.max) return false;
            }
            return true;
        }
    }

    public static class ConfigValue<T> {
        private final String name;
        private final T defaultValue;
        private T value;
        private Entry entry;
        private ModConfigSpec spec;

        ConfigValue(String name, T defaultValue) {
            this.name = name;
            this.defaultValue = defaultValue;
            this.value = defaultValue;
        }

        void attach(ModConfigSpec spec) {
            this.spec = spec;
        }

        void entry(Entry entry) {
            this.entry = entry;
        }

        public String getName() {
            return name;
        }

        @SuppressWarnings("unchecked")
        public T get() {
            return (T) value;
        }

        public T getDefault() {
            return defaultValue;
        }

        @SuppressWarnings("unchecked")
        public void set(Object value) {
            this.value = (T) value;
        }

        public void save() {
            if (spec != null) spec.save();
        }

        public Entry getSpec() {
            return entry;
        }

        void reset() {
            value = defaultValue;
        }
    }

    public static class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(String name, Boolean defaultValue) {
            super(name, defaultValue);
        }
    }

    public static class IntValue extends ConfigValue<Integer> {
        IntValue(String name, Integer defaultValue) {
            super(name, defaultValue);
        }
    }

    public static class DoubleValue extends ConfigValue<Double> {
        DoubleValue(String name, Double defaultValue) {
            super(name, defaultValue);
        }
    }

    public static class EnumValue<E extends Enum<E>> extends ConfigValue<E> {
        EnumValue(String name, E defaultValue) {
            super(name, defaultValue);
        }
    }

    public static final class Builder {
        private final Map<String, ConfigValue<?>> values = new LinkedHashMap<>();
        private String comment = "";
        private String translation = "";

        public Builder comment(String comment) {
            this.comment = comment;
            return this;
        }

        public Builder translation(String translation) {
            this.translation = translation;
            return this;
        }

        public BooleanValue define(String name, boolean defaultValue) {
            BooleanValue value = new BooleanValue(name, defaultValue);
            value.entry(new Entry(comment, null, v -> v instanceof Boolean));
            put(name, value);
            return value;
        }

        public IntValue defineInRange(String name, int defaultValue, int min, int max) {
            IntValue value = new IntValue(name, defaultValue);
            value.entry(
                    new Entry(
                            comment,
                            new Range(min, max),
                            v -> v instanceof Integer i && i >= min && i <= max));
            put(name, value);
            return value;
        }

        public DoubleValue defineInRange(String name, double defaultValue, double min, double max) {
            DoubleValue value = new DoubleValue(name, defaultValue);
            value.entry(
                    new Entry(
                            comment,
                            new Range(min, max),
                            v ->
                                    v instanceof Number n
                                            && Double.isFinite(n.doubleValue())
                                            && n.doubleValue() >= min
                                            && n.doubleValue() <= max));
            put(name, value);
            return value;
        }

        public <E extends Enum<E>> EnumValue<E> defineEnum(String name, E defaultValue) {
            EnumValue<E> value = new EnumValue<>(name, defaultValue);
            Class<E> type = defaultValue.getDeclaringClass();
            value.entry(
                    new Entry(
                            comment,
                            null,
                            v -> v != null && type.isInstance(v)));
            put(name, value);
            return value;
        }

        @SuppressWarnings("unchecked")
        public ConfigValue<List<? extends String>> defineListAllowEmpty(
                String name,
                List<String> defaults,
                Predicate<Object> validator) {
            return defineListAllowEmpty(name, defaults, () -> "", validator);
        }

        @SuppressWarnings("unchecked")
        public ConfigValue<List<? extends String>> defineListAllowEmpty(
                String name,
                List<String> defaults,
                Supplier<String> newElement,
                Predicate<Object> validator) {
            ConfigValue<List<? extends String>> value =
                    new ConfigValue<>(name, List.copyOf(defaults));
            value.entry(
                    new Entry(
                            comment,
                            null,
                            v -> {
                                if (!(v instanceof List<?> list)) return false;
                                for (Object item : list)
                                    if (!(item instanceof String) || !validator.test(item))
                                        return false;
                                return true;
                            }));
            put(name, value);
            return value;
        }

        private void put(String name, ConfigValue<?> value) {
            comment = "";
            translation = "";
            values.put(name, value);
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(values);
        }
    }

    public String serialize() {
        StringBuilder out = new StringBuilder();
        for (ConfigValue<?> value : values.values()) {
            Entry entry = value.getSpec();
            if (entry != null && !entry.getComment().isEmpty()) {
                for (String line : entry.getComment().split("\n")) out.append("# ").append(line).append('\n');
            }
            out.append(value.getName()).append(" = ").append(format(value.get())).append('\n');
        }
        return out.toString();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void apply(String text) {
        for (String raw : text.split("\\R")) {
            String line = stripComment(raw).trim();
            if (line.isEmpty() || !line.contains("=")) continue;
            String key = line.substring(0, line.indexOf('=')).trim();
            String rawValue = line.substring(line.indexOf('=') + 1).trim();
            ConfigValue value = values.get(key);
            if (value == null) continue;
            try {
                Object parsed = parse(value.getDefault(), rawValue);
                if (parsed != null && value.getSpec() != null && value.getSpec().test(parsed))
                    value.set(parsed);
            } catch (RuntimeException ignored) {
            }
        }
    }

    public String fileName = "";

    public boolean isLoaded() {
        return true;
    }

    public void load(Path path) {
        fileName = path.getFileName().toString();
        if (Files.isRegularFile(path)) {
            try {
                apply(Files.readString(path, StandardCharsets.UTF_8));
            } catch (IOException ignored) {
            }
        }
        save(path);
    }

    public void save() {
        if (configPath != null) save(configPath);
    }

    private Path configPath;

    public void save(Path path) {
        configPath = path;
        try {
            if (path.getParent() != null) Files.createDirectories(path.getParent());
            Files.writeString(path, serialize(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private static String stripComment(String line) {
        boolean quoted = false;
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && quoted) escaped = true;
            else if (c == '"') quoted = !quoted;
            else if (c == '#' && !quoted) return line.substring(0, i);
        }
        return line;
    }

    private static String format(Object value) {
        if (value instanceof String s) return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        if (value instanceof Enum<?> e) return "\"" + e.name() + "\"";
        if (value instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object item : list) parts.add(format(item));
            return "[" + String.join(", ", parts) + "]";
        }
        return String.valueOf(value);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object parse(Object defaultExample, String raw) {
        if (raw.isEmpty()) return null;
        if (defaultExample instanceof Boolean) {
            if (raw.equalsIgnoreCase("true")) return Boolean.TRUE;
            if (raw.equalsIgnoreCase("false")) return Boolean.FALSE;
            return null;
        }
        if (defaultExample instanceof Integer) return Integer.parseInt(raw);
        if (defaultExample instanceof Double) return Double.parseDouble(raw);
        if (defaultExample instanceof Enum<?> e) {
            String name = unquote(raw);
            for (Object option : e.getDeclaringClass().getEnumConstants())
                if (((Enum<?>) option).name().equalsIgnoreCase(name)) return option;
            return null;
        }
        if (defaultExample instanceof List<?>) {
            String body = raw.trim();
            if (!body.startsWith("[") || !body.endsWith("]")) return null;
            List<String> result = new ArrayList<>();
            String inner = body.substring(1, body.length() - 1).trim();
            if (inner.isEmpty()) return result;
            boolean quoted = false;
            boolean escaped = false;
            StringBuilder current = new StringBuilder();
            for (int i = 0; i < inner.length(); i++) {
                char c = inner.charAt(i);
                if (escaped) {
                    current.append(c);
                    escaped = false;
                } else if (c == '\\' && quoted) escaped = true;
                else if (c == '"') {
                    if (quoted) {
                        result.add(current.toString());
                        current.setLength(0);
                    }
                    quoted = !quoted;
                } else if (c == ',' && !quoted) {
                } else if (quoted) current.append(c);
            }
            return result;
        }
        return null;
    }

    private static String unquote(String raw) {
        String s = raw.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\""))
            return s.substring(1, s.length() - 1);
        return s;
    }
}
