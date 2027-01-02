package tcraft.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Event envelope shared by desktop and Android launchers; data is read-only.
public final class Event {

    public final String name;
    public final String standard;
    public final String platform;
    public final long time;
    private final Map<String, Object> data;

    public Event(String name, Map<String, Object> data) {
        this(name, data, Protocol.VERSION, Protocol.PLATFORM_DESKTOP, System.currentTimeMillis());
    }

    public Event(String name, Map<String, Object> data, String standard, String platform, long time) {
        this.name = name;
        this.standard = standard == null || standard.isBlank() ? Protocol.VERSION : standard;
        this.platform = platform == null || platform.isBlank() ? Protocol.PLATFORM_DESKTOP : platform;
        this.time = time;
        if (data == null || data.isEmpty()) {
            this.data = Collections.emptyMap();
        } else {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : data.entrySet()) {
                copy.put(entry.getKey(), freeze(entry.getValue()));
            }
            this.data = Collections.unmodifiableMap(copy);
        }
    }

    private static Object freeze(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                copy.put(entry.getKey(), freeze(entry.getValue()));
            }
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            for (Object item : list) copy.add(freeze(item));
            return Collections.unmodifiableList(copy);
        }
        return value;
    }

    public String standard() {
        return standard;
    }

    public String platform() {
        return platform;
    }

    public long time() {
        return time;
    }

    public Map<String, Object> data() {
        return data;
    }

    public Map<String, Object> envelope() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("standard", standard);
        out.put("name", name);
        out.put("time", time);
        out.put("platform", platform);
        out.put("data", data);
        return out;
    }

    public String string(String key) {
        Object v = data.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    public boolean bool(String key) {
        Object v = data.get(key);
        return v instanceof Boolean ? (Boolean) v : Boolean.parseBoolean(String.valueOf(v));
    }

    public int integer(String key, int def) {
        Object v = data.get(key);
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (Exception e) {
            return def;
        }
    }

    public long longValue(String key, long def) {
        Object v = data.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return def;
        }
    }

    public double number(String key, double def) {
        Object v = data.get(key);
        if (v instanceof Number) return ((Number) v).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Exception e) {
            return def;
        }
    }

    public List<Object> list(String key) {
        Object v = data.get(key);
        if (!(v instanceof List<?> raw)) return Collections.emptyList();
        @SuppressWarnings("unchecked")
        List<Object> list = (List<Object>) raw;
        return Collections.unmodifiableList(list);
    }
}
