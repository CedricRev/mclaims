package me.cedricrev.mclaims.model;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.EnumMap;
import java.util.Map;
import me.cedricrev.mclaims.api.ClaimFlag;

public record ClaimFlags(Map<ClaimFlag, Boolean> values, String greeting, String farewell) {

    private static final Gson GSON = new Gson();

    public static final ClaimFlags DEFAULT = new ClaimFlags(Map.of(), "", "");

    public ClaimFlags {
        EnumMap<ClaimFlag, Boolean> copy = new EnumMap<>(ClaimFlag.class);
        if (values != null) {
            copy.putAll(values);
        }
        values = Map.copyOf(copy);
        greeting = greeting == null ? "" : greeting;
        farewell = farewell == null ? "" : farewell;
    }

    public boolean get(ClaimFlag flag) {
        return this.values.getOrDefault(flag, flag.defaultValue());
    }

    public ClaimFlags with(ClaimFlag flag, boolean value) {
        EnumMap<ClaimFlag, Boolean> next = new EnumMap<>(ClaimFlag.class);
        next.putAll(this.values);
        next.put(flag, value);
        return new ClaimFlags(next, this.greeting, this.farewell);
    }

    public ClaimFlags withGreeting(String value) {
        return new ClaimFlags(this.values, value == null ? "" : value, this.farewell);
    }

    public ClaimFlags withFarewell(String value) {
        return new ClaimFlags(this.values, this.greeting, value == null ? "" : value);
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        for (Map.Entry<ClaimFlag, Boolean> entry : this.values.entrySet()) {
            root.addProperty(entry.getKey().key(), entry.getValue());
        }
        if (!this.greeting.isEmpty()) {
            root.addProperty("greeting", this.greeting);
        }
        if (!this.farewell.isEmpty()) {
            root.addProperty("farewell", this.farewell);
        }
        return GSON.toJson(root);
    }

    public static ClaimFlags fromJson(String json) {
        if (json == null || json.isBlank()) {
            return DEFAULT;
        }
        try {
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) {
                return DEFAULT;
            }
            JsonObject obj = parsed.getAsJsonObject();
            EnumMap<ClaimFlag, Boolean> map = new EnumMap<>(ClaimFlag.class);
            String greeting = "";
            String farewell = "";
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                String key = entry.getKey();
                JsonElement val = entry.getValue();
                if ("greeting".equals(key) && val.isJsonPrimitive()) {
                    greeting = val.getAsString();
                } else if ("farewell".equals(key) && val.isJsonPrimitive()) {
                    farewell = val.getAsString();
                } else if (val.isJsonPrimitive() && val.getAsJsonPrimitive().isBoolean()) {
                    ClaimFlag flag = ClaimFlag.fromKey(key);
                    if (flag != null) {
                        map.put(flag, val.getAsBoolean());
                    }
                }
            }
            return new ClaimFlags(map, greeting, farewell);
        } catch (RuntimeException e) {
            return DEFAULT;
        }
    }
}
